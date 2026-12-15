import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { Produto } from '../models/catalog.models';
import { SessionService } from '../session.service';
import { CatalogCacheService } from './catalog-cache.service';
import { IndexedDbLocalStoreAdapter, LocalStoreService, MemoryLocalStoreAdapter } from './local-store.service';

describe('LocalStoreService & CatalogCacheService', () => {
  afterEach(() => {
    delete window.apexDesktop;
  });

  it('auto-selects ElectronLocalStoreAdapter when window.apexDesktop.localDb is present', async () => {
    const localDbSpy = jasmine.createSpyObj('localDb', [
      'status',
      'getDraft',
      'saveDraft',
      'deleteDraft',
      'upsertCatalog',
      'listCatalog',
      'findByBarcode',
      'clearCatalog',
      'enqueueOutbox',
      'listOutbox',
      'claimOutbox',
      'markSynced',
      'markFailed',
      'listHistory',
      'pruneOutbox'
    ]);
    localDbSpy.status.and.resolveTo({
      engine: 'sqlite',
      dbPath: 'C:/apex/local.db',
      schemaVersion: 1,
      counts: { drafts: 1, catalogItems: 2, pendingOutbox: 0, history: 3 }
    });

    window.apexDesktop = { isDesktop: true, localDb: localDbSpy };
    const store = new LocalStoreService();
    expect(store.engine).toBe('electron-sqlite');
    const status = await store.getStatus({ empresaId: 1, filialId: 1 });
    expect(status.engine).toBe('electron-sqlite');
    expect(status.counts.catalogItems).toBe(2);

    localDbSpy.getDraft.and.resolveTo({ scopeKey: 'E1:F1:Uop', updatedAt: 10, draft: { a: 1 } });
    localDbSpy.saveDraft.and.resolveTo({ scopeKey: 'E1:F1:Uop', updatedAt: 11, draft: { a: 2 } });
    localDbSpy.deleteDraft.and.resolveTo(true);
    localDbSpy.upsertCatalog.and.resolveTo(1);
    localDbSpy.listCatalog.and.resolveTo([{ idProduto: 1 }]);
    localDbSpy.findByBarcode.and.resolveTo({ idProduto: 1 });
    localDbSpy.clearCatalog.and.resolveTo(1);
    localDbSpy.enqueueOutbox.and.resolveTo({
      id: 'ob-1',
      empresaId: 1,
      filialId: 1,
      operationType: 'PDV_PRE_VENDA',
      idempotencyKey: 'idem-1',
      endpoint: '/api/v1/pdv/sync/batch',
      method: 'POST',
      payload: {},
      status: 'PENDING',
      attempts: 0,
      nextRetryAt: 0,
      lastError: null,
      createdAt: 1,
      updatedAt: 1
    });
    localDbSpy.listOutbox.and.resolveTo([]);
    localDbSpy.claimOutbox.and.resolveTo(null);
    localDbSpy.markSynced.and.resolveTo({ id: 'ob-1', status: 'SYNCED' });
    localDbSpy.markFailed.and.resolveTo({ id: 'ob-1', status: 'FAILED' });
    localDbSpy.listHistory.and.resolveTo([]);

    const scope = { empresaId: 1, filialId: 1, userLogin: 'op' };
    expect((await store.getDraft(scope))?.scopeKey).toBe('E1:F1:Uop');
    expect((await store.saveDraft(scope, { a: 2 })).draft).toEqual({ a: 2 });
    expect(await store.deleteDraft(scope)).toBeTrue();
    expect(await store.upsertCatalog(scope, [{ idProduto: 1 }])).toBe(1);
    expect((await store.listCatalog(scope, { search: '1' })).length).toBe(1);
    expect(await store.findByBarcode(scope, '123')).toEqual({ idProduto: 1 });
    expect(await store.clearCatalog(scope, 'product')).toBe(1);
    const enq = await store.enqueueOutbox({
      empresaId: 1,
      filialId: 1,
      terminalCodigo: 'CX-1',
      operationType: 'PDV_PRE_VENDA',
      endpoint: '/api/v1/pdv/sync/batch',
      fiscalMode: 'OFFLINE_CAPABLE',
      payload: {}
    });
    expect(enq.terminalCodigo).toBe('CX-1');
    expect(enq.fiscalMode).toBe('OFFLINE_CAPABLE');
    expect(await store.listOutbox(scope)).toEqual([]);
    expect(await store.claimNextOutbox(scope, 100)).toBeNull();
    expect((await store.markOutboxSynced(scope, 'ob-1', { httpStatus: 200 }))?.status).toBe('SYNCED');
    expect((await store.markOutboxFailed(scope, 'ob-1', { error: 'err' }))?.status).toBe('FAILED');
    expect(await store.removeOutboxItem(scope, 'ob-1')).toBeTrue();
    expect(await store.listHistory(scope, 10)).toEqual([]);

    localDbSpy.markSynced.and.resolveTo(null);
    expect(await store.removeOutboxItem(scope, 'missing')).toBeFalse();
  });

  it('MemoryLocalStoreAdapter covers drafts, catalog, outbox lifecycle, and history', async () => {
    const mem = new MemoryLocalStoreAdapter();
    const scope = { empresaId: 2, filialId: 3, userLogin: 'vendedor' };
    const otherScope = { empresaId: 2, filialId: 9, userLogin: 'vendedor' };

    expect(await mem.getDraft(scope)).toBeNull();
    expect(await mem.deleteDraft(scope)).toBeFalse();
    await mem.saveDraft(scope, { items: [1] });
    expect((await mem.getDraft<{ items: number[] }>(scope))?.draft.items).toEqual([1]);
    expect(await mem.deleteDraft(scope)).toBeTrue();

    expect(await mem.upsertCatalog(scope, [{ nome: 'Sem ID' }, { idProduto: 5, descricao: 'Martelo', codigoBarras: '789555', codigoInterno: 'MAR-5' }])).toBe(1);
    expect((await mem.listCatalog(scope, { search: 'mar-5' })).length).toBe(1);
    expect(await mem.findByBarcode(scope, '789555')).not.toBeNull();
    expect(await mem.findByBarcode(scope, '000')).toBeNull();

    const first = await mem.enqueueOutbox({
      empresaId: 2,
      filialId: 3,
      terminalCodigo: 'T1',
      operationType: 'PDV_PRE_VENDA',
      idempotencyKey: 'k-1',
      endpoint: '/sync',
      payload: { ok: true }
    });
    const dup = await mem.enqueueOutbox({
      empresaId: 2,
      filialId: 3,
      terminalCodigo: 'T1',
      operationType: 'PDV_PRE_VENDA',
      idempotencyKey: 'k-1',
      endpoint: '/sync',
      payload: { ok: true }
    });
    expect(dup.id).toBe(first.id);
    expect((await mem.listOutbox(scope, ['PENDING'])).length).toBe(1);

    const claimed = await mem.claimNextOutbox(scope, 100);
    expect(claimed?.status).toBe('SYNCING');
    expect(await mem.claimNextOutbox(scope, 100)).toBeNull();

    await mem.markOutboxFailed(scope, first.id, { status: 'CONFLICT', error: 'Sem estoque', nextRetryAt: 500 });
    expect((await mem.listOutbox(scope, ['CONFLICT'])).length).toBe(1);
    expect(await mem.markOutboxFailed(otherScope, first.id, { error: 'err' })).toBeNull();

    await mem.markOutboxFailed(scope, first.id, { error: 'Rede', nextRetryAt: 200 });
    expect(await mem.claimNextOutbox(scope, 150)).toBeNull();
    expect((await mem.claimNextOutbox(scope, 250))?.id).toBe(first.id);

    const synced = await mem.markOutboxSynced(scope, first.id, { httpStatus: 200, vendaId: 90 });
    expect(synced?.status).toBe('SYNCED');
    expect(await mem.markOutboxSynced(otherScope, first.id, {})).toBeNull();

    const status = await mem.getStatus(scope);
    expect(status.counts.catalogItems).toBe(1);
    expect(status.counts.history).toBe(3);
    expect((await mem.listHistory(scope, 2)).length).toBe(2);

    expect(await mem.removeOutboxItem(otherScope, first.id)).toBeFalse();
    expect(await mem.removeOutboxItem(scope, first.id)).toBeTrue();
    expect(await mem.clearCatalog(scope)).toBe(1);
  });

  it('IndexedDbLocalStoreAdapter covers drafts, outbox, conflict/retry, history, and status', async () => {
    if (typeof globalThis.indexedDB === 'undefined') {
      return;
    }
    const idb = new IndexedDbLocalStoreAdapter('web-indexeddb');
    const scope = { empresaId: 77, filialId: 4, userLogin: 'caixa1' };
    const wrongScope = { empresaId: 77, filialId: 5, userLogin: 'caixa1' };

    await idb.deleteDraft(scope);
    expect(await idb.deleteDraft(scope)).toBeFalse();
    await idb.saveDraft(scope, { total: 42 });
    expect((await idb.getDraft<{ total: number }>(scope))?.draft.total).toBe(42);
    expect(await idb.getDraft(wrongScope)).toBeNull();
    expect(await idb.deleteDraft(scope)).toBeTrue();

    expect(await idb.findByBarcode(scope, '   ')).toBeNull();
    await idb.clearCatalog(scope, 'product');
    expect(await idb.upsertCatalog(scope, [{ descricao: 'Sem ID' }, { idProduto: 30, descricao: 'Furadeira', codigoInterno: 'FUR-30', ean: '7893030303030' }], 'product')).toBe(1);
    expect((await idb.listCatalog(scope, { entityType: 'product', search: 'fur-30' })).length).toBe(1);

    const idemKey = `idb-key-${Date.now()}`;
    const enq = await idb.enqueueOutbox({
      empresaId: 77,
      filialId: 4,
      terminalCodigo: 'CX-77',
      operationType: 'PDV_PRE_VENDA',
      idempotencyKey: idemKey,
      endpoint: '/api/v1/pdv/sync/batch',
      payload: { v: 1 }
    });
    const dup = await idb.enqueueOutbox({
      empresaId: 77,
      filialId: 4,
      terminalCodigo: 'CX-77',
      operationType: 'PDV_PRE_VENDA',
      idempotencyKey: idemKey,
      endpoint: '/api/v1/pdv/sync/batch',
      payload: { v: 1 }
    });
    expect(dup.id).toBe(enq.id);

    const claimed = await idb.claimNextOutbox(scope, Date.now());
    expect(claimed?.id).toBe(enq.id);
    await idb.markOutboxFailed(scope, enq.id, { status: 'CONFLICT', error: 'Conflito', conflictCode: 'C1', serverOperacaoId: 12, httpStatus: 409 });
    expect((await idb.listOutbox(scope, ['CONFLICT'])).length).toBeGreaterThan(0);
    expect(await idb.markOutboxFailed(wrongScope, enq.id, { error: 'x' })).toBeNull();

    await idb.markOutboxSynced(scope, enq.id, { httpStatus: 200, message: 'OK', vendaId: 50, numeroVenda: 'V-50', receiptCode: 'R-50' });
    expect(await idb.markOutboxSynced(wrongScope, enq.id, {})).toBeNull();

    const status = await idb.getStatus(scope);
    expect(status.engine).toBe('web-indexeddb');
    expect(status.counts.history).toBeGreaterThanOrEqual(2);
    expect((await idb.listHistory(scope, 10)).length).toBeGreaterThanOrEqual(2);

    expect(await idb.removeOutboxItem(wrongScope, enq.id)).toBeFalse();
    expect(await idb.removeOutboxItem(scope, enq.id)).toBeTrue();
    await idb.clearCatalog(scope, 'product');
  });

  it('LocalStoreService selects web-indexeddb by default and delegates calls cleanly', async () => {
    delete window.apexDesktop;
    const store = new LocalStoreService();
    expect(['web-indexeddb', 'memory']).toContain(store.engine);
    const scope = { empresaId: 91, filialId: 1, userLogin: 'tester' };
    await store.saveDraft(scope, { step: 1 });
    expect((await store.getDraft<{ step: number }>(scope))?.draft.step).toBe(1);
    expect(await store.deleteDraft(scope)).toBeTrue();
    await store.clearCatalog(scope, 'product');
    expect(await store.upsertCatalog(scope, [{ idProduto: 9, descricao: 'Item 9' }], 'product')).toBe(1);
    expect((await store.listCatalog(scope, { entityType: 'product' })).length).toBe(1);
    expect(await store.findByBarcode(scope, 'missing', 'product')).toBeNull();
    const rec = await store.enqueueOutbox({
      empresaId: 91,
      filialId: 1,
      terminalCodigo: 'T91',
      operationType: 'PDV_PRE_VENDA',
      endpoint: '/sync',
      payload: {}
    });
    expect((await store.listOutbox(scope)).some((r) => r.id === rec.id)).toBeTrue();
    await store.claimNextOutbox(scope, Date.now());
    await store.markOutboxFailed(scope, rec.id, { error: 'fail' });
    await store.markOutboxSynced(scope, rec.id, { message: 'ok' });
    expect((await store.listHistory(scope)).length).toBeGreaterThan(0);
    expect(await store.removeOutboxItem(scope, rec.id)).toBeTrue();
    expect((await store.getStatus(scope)).counts.catalogItems).toBe(1);
    await store.clearCatalog(scope, 'product');
  });

  it('persists and queries IndexedDB catalog scoped by empresaId + filialId', async () => {
    if (typeof globalThis.indexedDB === 'undefined') {
      return;
    }
    const idb = new IndexedDbLocalStoreAdapter('web-indexeddb');
    await idb.clearCatalog({ empresaId: 88, filialId: 1 }, 'product');
    await idb.clearCatalog({ empresaId: 88, filialId: 2 }, 'product');

    await idb.upsertCatalog(
      { empresaId: 88, filialId: 1 },
      [{ idProduto: 10, descricao: 'Queijo Mussarela', codigoBarras: '7890001112223', valorVenda: 45, quantidadeEstoque: 10 }],
      'product'
    );
    await idb.upsertCatalog(
      { empresaId: 88, filialId: 2 },
      [{ idProduto: 20, descricao: 'Cafe Torrado', codigoBarras: '7890009998887', valorVenda: 22, quantidadeEstoque: 5 }],
      'product'
    );

    const f1Hit = await idb.findByBarcode<{ descricao: string }>({ empresaId: 88, filialId: 1 }, '7890001112223');
    const f1Cross = await idb.findByBarcode<{ descricao: string }>({ empresaId: 88, filialId: 1 }, '7890009998887');
    expect(f1Hit?.descricao).toBe('Queijo Mussarela');
    expect(f1Cross).toBeNull();
  });

  it('CatalogCacheService caches active products and resolves barcode/internal code/id', async () => {
    const adapter = new MemoryLocalStoreAdapter();
    TestBed.configureTestingModule({
      providers: [
        { provide: LocalStoreService, useValue: adapter },
        {
          provide: SessionService,
          useValue: { activeEmpresaId: signal(1), activeFilialId: signal(2) }
        },
        CatalogCacheService
      ]
    });

    const cache = TestBed.inject(CatalogCacheService);
    const products: Produto[] = [
      {
        idProduto: 101,
        descricao: 'Picanha Bovina',
        codigoBarras: '7891234567890',
        codigoInterno: 'CARNE-01',
        unidadeMedida: 'KG',
        permiteFracionado: true,
        valorVenda: 79.9,
        quantidadeEstoque: 15,
        status: 1
      },
      {
        idProduto: 102,
        descricao: 'Produto Inativo',
        codigoBarras: '7890000000000',
        valorVenda: 10,
        quantidadeEstoque: 5,
        status: 0
      }
    ];

    const cachedCount = await cache.cacheProducts(products);
    expect(cachedCount).toBe(1);
    expect(cache.cachedCount()).toBe(1);

    const byBarcode = await cache.findByCodeOrBarcode('7891234567890');
    const byInternal = await cache.findByCodeOrBarcode('CARNE-01');
    const inactive = await cache.findByCodeOrBarcode('7890000000000');
    expect(byBarcode?.idProduto).toBe(101);
    expect(byInternal?.idProduto).toBe(101);
    expect(inactive).toBeNull();

    const cachedClients = await cache.cacheClients([
      { idCliente: 7, nomeRazao: 'Mercado Esperanca', cpfCnpj: '12345678000199', status: 1 },
      { idCliente: 8, nomeRazao: 'Inativo', status: 0 }
    ]);
    expect(cachedClients).toBe(1);
    expect((await cache.listCachedClients('Esperanca'))[0].idCliente).toBe(7);

    const cachedConds = await cache.cachePaymentConditions([
      { idCondicaoPagamento: 3, nome: '30 dias', tipoPagamento: 'BOLETO', quantidadeParcelas: 1, prazoDias: 30, percentual: 0, status: 1 }
    ]);
    expect(cachedConds).toBe(1);
    expect((await cache.listCachedPaymentConditions())[0].nome).toBe('30 dias');

    const cachedMethods = await cache.cachePaymentMethods([
      { idFormaPagamento: 2, nome: 'PIX', modalidadePadrao: 'PIX', status: 1 }
    ]);
    expect(cachedMethods).toBe(1);
    expect((await cache.listCachedPaymentMethods())[0].nome).toBe('PIX');
  });
});
