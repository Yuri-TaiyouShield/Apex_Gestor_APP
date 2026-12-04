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
});
