import { HttpClient, HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { ApiTransportService } from '../api/api-transport.service';
import { ApiConfigService } from '../api-config.service';
import { SessionService } from '../session.service';
import { LocalStoreService, MemoryLocalStoreAdapter } from './local-store.service';
import { SyncOutboxService, computeExponentialBackoffMs } from './sync-outbox.service';

describe('SyncOutboxService', () => {
  let service: SyncOutboxService;
  let httpMock: HttpTestingController;
  let adapter: MemoryLocalStoreAdapter;
  let transportSpy: jasmine.SpyObj<ApiTransportService>;

  beforeEach(() => {
    adapter = new MemoryLocalStoreAdapter();
    transportSpy = jasmine.createSpyObj<ApiTransportService>('ApiTransportService', ['invalidateOperationalSaleData']);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LocalStoreService, useValue: adapter },
        { provide: ApiTransportService, useValue: transportSpy },
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => `http://localhost:8080${p}` } },
        { provide: SessionService, useValue: { activeEmpresaId: signal(1), activeFilialId: signal(1) } },
        SyncOutboxService
      ]
    });

    service = TestBed.inject(SyncOutboxService);
    httpMock = TestBed.inject(HttpTestingController);
    TestBed.inject(HttpClient);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('blocks ONLINE_ONLY operations and unconfigured CONTINGENCIA_NFCE offline', () => {
    expect(() => service.assertOperationAllowed('NFE_55_STANDARD')).toThrowError(/conexão online/);
    expect(() => service.assertOperationAllowed('TEF_ONLINE_AUTH')).toThrowError(/conexão online/);
    expect(() => service.assertOperationAllowed('PIX_WEBHOOK_CONFIRMATION')).toThrowError(/conexão online/);
    expect(() =>
      service.assertOperationAllowed('CONTINGENCIA_NFCE', { nfceContingenciaConfigurada: false })
    ).toThrowError(/certificado A1 e CSC/);

    expect(
      service.assertOperationAllowed('CONTINGENCIA_NFCE', { nfceContingenciaConfigurada: true })
    ).toBe('CONTINGENCY_CONDITIONAL');
  });

  it('enqueues FIFO with UUID Idempotency-Key, deduplicates replay, and marks SYNCED', async () => {
    service.isOnline.set(false);
    const fixedKey = '11111111-2222-4333-8444-555555555555';

    const first = await service.enqueueSale({
      idempotencyKey: fixedKey,
      venda: { clienteId: 1, desconto: 0, itens: [{ produtoId: 10, quantidade: 2 }] }
    });
    const duplicate = await service.enqueueSale({
      idempotencyKey: fixedKey,
      venda: { clienteId: 1, desconto: 0, itens: [{ produtoId: 10, quantidade: 2 }] }
    });

    expect(duplicate.id).toBe(first.id);
    expect(service.pendingCount()).toBe(1);

    service.isOnline.set(true);
    const flushPromise = service.flushQueue();
    await Promise.resolve();
    await Promise.resolve();

    const req = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    expect(req.request.headers.get('Idempotency-Key')).toBe(fixedKey);
    req.flush({
      terminalCodigo: 'PDV-WEB',
      totalReceived: 1,
      syncedCount: 1,
      duplicateCount: 0,
      conflictCount: 0,
      receipts: [
        {
          operacaoId: 77,
          idempotencyKey: fixedKey,
          operationType: 'PDV_PRE_VENDA',
          outcome: 'SYNCED',
          status: 'SYNCED',
          fiscalMode: 'OFFLINE_CAPABLE',
          vendaId: 501,
          numeroVenda: 'V-1-00000501',
          receiptCode: 'SYNC-1-1-ABCD1234',
          processedAt: '2026-12-04T01:00:00'
        }
      ]
    });

    const receipts = await flushPromise;
    expect(receipts.length).toBe(1);
    expect(service.pendingCount()).toBe(0);
    expect(transportSpy.invalidateOperationalSaleData).toHaveBeenCalled();
    expect(service.outboxItems()[0].receiptCode).toBe('SYNC-1-1-ABCD1234');
  });

  it('applies exponential backoff on network errors and exposes CONFLICT resolution', async () => {
    expect(computeExponentialBackoffMs(0)).toBe(2000);
    expect(computeExponentialBackoffMs(2)).toBe(8000);

    service.isOnline.set(false);
    const item = await service.enqueueSale({
      idempotencyKey: 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee',
      venda: { clienteId: 1, desconto: 0, itens: [{ produtoId: 10, quantidade: 99 }] }
    });

    // 1. Network error -> FAILED with backoff
    service.isOnline.set(true);
    const p1 = service.flushQueue(1000);
    await Promise.resolve();
    await Promise.resolve();
    const req1 = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    req1.flush('Service Unavailable', { status: 503, statusText: 'Service Unavailable' });
    await p1;

    expect(service.failedCount()).toBe(1);
    expect(service.outboxItems()[0].nextRetryAt).toBe(3000);

    // 2. Retry after backoff -> server returns domain CONFLICT
    const p2 = service.flushQueue(3500);
    await Promise.resolve();
    await Promise.resolve();
    const req2 = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    req2.flush({
      terminalCodigo: 'PDV-WEB',
      totalReceived: 1,
      syncedCount: 0,
      duplicateCount: 0,
      conflictCount: 1,
      receipts: [
        {
          operacaoId: 88,
          idempotencyKey: item.idempotencyKey,
          operationType: 'PDV_PRE_VENDA',
          outcome: 'CONFLICT',
          status: 'CONFLICT',
          fiscalMode: 'OFFLINE_CAPABLE',
          conflictCode: 'INSUFFICIENT_STOCK',
          conflictReason: 'Estoque insuficiente',
          processedAt: '2026-12-04T01:05:00'
        }
      ]
    });
    await p2;

    expect(service.conflictCount()).toBe(1);
    expect(service.outboxItems()[0].serverOperacaoId).toBe(88);

    // 3. Explicit operator resolution via DISCARD
    const resolvePromise = service.resolveConflict(item.id, 'DISCARD', 'Venda cancelada pelo cliente');
    await Promise.resolve();
    await Promise.resolve();
    const resolveReq = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/operations/88/resolve');
    resolveReq.flush({
      operacaoId: 88,
      idempotencyKey: item.idempotencyKey,
      operationType: 'PDV_PRE_VENDA',
      outcome: 'SYNCED',
      status: 'DISCARDED',
      fiscalMode: 'OFFLINE_CAPABLE',
      processedAt: '2026-12-04T01:06:00'
    });
    await resolvePromise;

    expect(service.conflictCount()).toBe(0);
    expect(service.outboxItems().length).toBe(0);
    expect(HttpErrorResponse).toBeDefined();
  });

  it('handles terminal code, cashier receipts, duplicate receipts, empty receipts, HTTP 4xx conflicts, and local conflict resolutions', async () => {
    service.setTerminalCodigo('   ');
    expect(service.getTerminalCodigo()).toBe('PDV-WEB');
    service.setTerminalCodigo('  CX-05-TERMINAL-LONGO  ');
    expect(service.getTerminalCodigo()).toBe('CX-05-TERMINAL-LONGO');

    service.isOnline.set(false);
    expect(await service.flushQueue()).toEqual([]);

    // Enqueue cashOnly and standard cashier receipts
    const rCash = await service.enqueueCashierReceipt({
      targetVendaId: 10,
      expectedCashierSessionId: 2,
      cashOnly: true,
      recebimento: { pagamentos: [{ formaPagamentoId: 1, valor: 50 }] },
      autoFlush: false
    });
    expect(rCash.operationType).toBe('CAIXA_RECEBIMENTO_DINHEIRO');

    const rCard = await service.enqueueCashierReceipt({
      targetVendaId: 11,
      cashOnly: false,
      recebimento: { pagamentos: [{ formaPagamentoId: 2, valor: 80 }] },
      autoFlush: false
    });
    expect(rCard.operationType).toBe('CAIXA_RECEBIMENTO');

    // Online flush: 1st item -> empty receipts (FAILED with backoff > now), 2nd -> HTTP 422 (CONFLICT, continues)
    service.isOnline.set(true);
    const baseNow = Date.now();
    const flushPromise = service.flushQueue(baseNow);
    // Concurrent flushQueue deduplicates on flushInFlight
    const concurrentPromise = service.flushQueue(baseNow);

    await Promise.resolve();
    await Promise.resolve();

    const req1 = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    req1.flush({ terminalCodigo: 'CX-05-TERMINAL-LONGO', totalReceived: 1, syncedCount: 0, duplicateCount: 0, conflictCount: 0, receipts: [] });

    await new Promise((r) => setTimeout(r, 15));
    const req2 = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    req2.flush({ detail: 'Sessao de caixa fechada' }, { status: 422, statusText: 'Unprocessable Entity' });

    const [resA, resB] = await Promise.all([flushPromise, concurrentPromise]);
    expect(resA).toEqual(resB);
    expect(service.failedCount()).toBe(1);
    expect(service.conflictCount()).toBe(1);

    // Local ACK_MANUAL on item without serverOperacaoId
    await service.resolveConflict(rCard.id, 'ACK_MANUAL', 'Conferido manualmente');
    expect(service.conflictCount()).toBe(0);

    // Local RETRY on failed item without serverOperacaoId
    service.isOnline.set(false);
    await service.resolveConflict(rCash.id, 'RETRY', '', { expectedCashierSessionId: 99 });
    expect(service.outboxItems().find((i) => i.idempotencyKey === rCash.idempotencyKey)?.payload.expectedCashierSessionId).toBe(99);

    // Flush returns DUPLICATE_ALREADY_PROCESSED
    service.isOnline.set(true);
    const pDup = service.flushQueue(Date.now() + 10_000);
    await Promise.resolve();
    await Promise.resolve();
    const reqDup = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    reqDup.flush({
      terminalCodigo: 'CX-05-TERMINAL-LONGO',
      totalReceived: 1,
      syncedCount: 0,
      duplicateCount: 1,
      conflictCount: 0,
      receipts: [
        {
          operacaoId: 91,
          idempotencyKey: rCash.idempotencyKey,
          operationType: 'CAIXA_RECEBIMENTO_DINHEIRO',
          outcome: 'DUPLICATE_ALREADY_PROCESSED',
          status: 'SYNCED',
          fiscalMode: 'OFFLINE_CAPABLE',
          vendaId: 10,
          receiptCode: 'DUP-10',
          processedAt: '2026-12-06T12:00:00'
        }
      ]
    });
    await pDup;
    expect(service.pendingCount()).toBe(0);
    expect(service.lastSyncAt()).not.toBeNull();

    // Missing outbox item resolve is a no-op
    await service.resolveConflict('non-existent', 'DISCARD');

    // Local DISCARD without serverOperacaoId
    service.isOnline.set(false);
    const localOnly = await service.enqueueSale({
      venda: { clienteId: 1, desconto: 0, itens: [{ produtoId: 1, quantidade: 1 }] },
      autoFlush: false
    });
    await service.resolveConflict(localOnly.id, 'DISCARD');
    expect(service.outboxItems().some((i) => i.id === localOnly.id)).toBeFalse();
    expect(service.pendingCount()).toBe(0);
  });

  it('handles server conflict resolution returning persistent CONFLICT and resolved RETRY, plus window events', async () => {
    service.isOnline.set(false);
    const sale = await service.enqueueSale({
      idempotencyKey: 'bbbbbbbb-cccc-4ddd-8eee-ffffffffffff',
      venda: { clienteId: 1, desconto: 0, itens: [{ produtoId: 1, quantidade: 5 }] },
      autoFlush: false
    });

    service.isOnline.set(true);
    const p1 = service.flushQueue();
    await Promise.resolve();
    await Promise.resolve();
    const req = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/batch');
    req.flush({
      terminalCodigo: 'PDV-WEB',
      totalReceived: 1,
      syncedCount: 0,
      duplicateCount: 0,
      conflictCount: 1,
      receipts: [
        {
          operacaoId: 200,
          idempotencyKey: sale.idempotencyKey,
          operationType: 'PDV_PRE_VENDA',
          outcome: 'CONFLICT',
          status: 'CONFLICT',
          fiscalMode: 'OFFLINE_CAPABLE',
          conflictCode: 'STOCK',
          conflictReason: 'Saldo insuficiente',
          processedAt: '2026-12-06T12:00:00'
        }
      ]
    });
    await p1;

    // Server RETRY still returns CONFLICT
    const r1 = service.resolveConflict(sale.id, 'RETRY', 'Tentar de novo');
    await Promise.resolve();
    await Promise.resolve();
    const res1 = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/operations/200/resolve');
    res1.flush({
      operacaoId: 200,
      idempotencyKey: sale.idempotencyKey,
      operationType: 'PDV_PRE_VENDA',
      outcome: 'CONFLICT',
      status: 'CONFLICT',
      fiscalMode: 'OFFLINE_CAPABLE',
      conflictCode: 'STOCK',
      conflictReason: 'Ainda sem estoque',
      processedAt: '2026-12-06T12:01:00'
    });
    await r1;
    expect(service.conflictCount()).toBe(1);

    // Server RETRY succeeds
    const r2 = service.resolveConflict(sale.id, 'RETRY', 'Estoque ajustado');
    await Promise.resolve();
    await Promise.resolve();
    const res2 = httpMock.expectOne('http://localhost:8080/api/v1/pdv/sync/operations/200/resolve');
    res2.flush({
      operacaoId: 200,
      idempotencyKey: sale.idempotencyKey,
      operationType: 'PDV_PRE_VENDA',
      outcome: 'SYNCED',
      status: 'SYNCED',
      fiscalMode: 'OFFLINE_CAPABLE',
      vendaId: 777,
      numeroVenda: 'V-777',
      receiptCode: 'REC-777',
      processedAt: '2026-12-06T12:02:00'
    });
    await r2;
    expect(service.conflictCount()).toBe(0);

    // Window offline/online/filial events
    window.dispatchEvent(new Event('offline'));
    expect(service.isOnline()).toBeFalse();
    window.dispatchEvent(new Event('apex-filial-changed'));
    window.dispatchEvent(new Event('online'));
    expect(service.isOnline()).toBeTrue();
  });
});
