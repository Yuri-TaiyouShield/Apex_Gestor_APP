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
