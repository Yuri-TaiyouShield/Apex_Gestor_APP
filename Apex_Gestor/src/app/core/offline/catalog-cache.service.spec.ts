import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { Cliente, Produto } from '../models/catalog.models';
import { CondicaoPagamento, FormaPagamento } from '../models/sales-pdv.models';
import { SessionService } from '../session.service';
import { CatalogCacheService } from './catalog-cache.service';
import { LocalStoreService, MemoryLocalStoreAdapter } from './local-store.service';
import { classifyOfflineOperation } from './offline.models';

describe('CatalogCacheService & offline policy', () => {
  let cache: CatalogCacheService;
  let empresaSignal: ReturnType<typeof signal<number | null>>;
  let filialSignal: ReturnType<typeof signal<number | null>>;

  beforeEach(() => {
    empresaSignal = signal<number | null>(3);
    filialSignal = signal<number | null>(5);

    TestBed.configureTestingModule({
      providers: [
        { provide: LocalStoreService, useValue: new MemoryLocalStoreAdapter() },
        {
          provide: SessionService,
          useValue: { activeEmpresaId: empresaSignal, activeFilialId: filialSignal }
        },
        CatalogCacheService
      ]
    });
    cache = TestBed.inject(CatalogCacheService);
  });

  it('caches and queries products, clients, payment conditions, and payment methods, then clears scope', async () => {
    const products: Produto[] = [
      {
        idProduto: 10,
        descricao: 'Arroz 5kg',
        codigoBarras: '7890000000101',
        codigoInterno: 'ARR-5',
        valorVenda: 28.5,
        quantidadeEstoque: 12,
        permiteFracionado: false,
        status: 1
      },
      {
        idProduto: 11,
        descricao: 'Carne Bovina 11',
        codigoBarras: undefined,
        codigoInterno: 'CAR-1',
        unidadeMedida: 'KG',
        permiteFracionado: true,
        valorVenda: 45,
        quantidadeEstoque: 5,
        status: 1
      },
      {
        idProduto: 0,
        descricao: 'Invalido',
        valorVenda: 1,
        quantidadeEstoque: 1,
        status: 1
      }
    ];

    expect(await cache.cacheProducts(products)).toBe(2);
    expect(cache.cachedCount()).toBe(2);
    expect(cache.lastSyncedAt()).not.toBeNull();

    // Search query should not overwrite total cachedCount
    expect((await cache.listCachedProducts('Arroz')).length).toBe(1);
    expect(cache.cachedCount()).toBe(2);
    expect((await cache.listCachedProducts()).length).toBe(2);

    expect(await cache.findByBarcode('   ')).toBeNull();
    expect(await cache.findByCodeOrBarcode('   ')).toBeNull();
    expect((await cache.findByCodeOrBarcode('7890000000101'))?.descricao).toBe('Arroz 5kg');
    expect((await cache.findByCodeOrBarcode('11'))?.descricao).toBe('Carne Bovina 11');
    expect((await cache.findByCodeOrBarcode('arr-5'))?.idProduto).toBe(10);
    expect(await cache.findByCodeOrBarcode('NOPE')).toBeNull();

    const clients: Cliente[] = [
      { idCliente: 1, nomeRazao: 'Consumidor Final', status: 1 },
      { idCliente: 2, nomeRazao: 'Padaria Norte', cpfCnpj: '11222333000181', status: 1 },
      { idCliente: 3, nomeRazao: 'Inativo', status: 0 }
    ];
    expect(await cache.cacheClients(clients)).toBe(2);
    expect(cache.cachedClientsCount()).toBe(2);
    expect((await cache.listCachedClients('Padaria')).length).toBe(1);
    expect(cache.cachedClientsCount()).toBe(2);
    expect((await cache.listCachedClients()).length).toBe(2);

    const conditions: CondicaoPagamento[] = [
      { idCondicaoPagamento: 5, nome: 'A Vista', tipoPagamento: 'DINHEIRO', quantidadeParcelas: 1, prazoDias: 0, percentual: 0, status: 1 },
      { idCondicaoPagamento: 6, nome: 'Inativa', tipoPagamento: 'BOLETO', quantidadeParcelas: 1, prazoDias: 30, percentual: 0, status: 0 }
    ];
    expect(await cache.cachePaymentConditions(conditions)).toBe(1);
    expect((await cache.listCachedPaymentConditions()).length).toBe(1);

    const methods: FormaPagamento[] = [
      { idFormaPagamento: 1, nome: 'Dinheiro', modalidadePadrao: 'DINHEIRO', aceitaTroco: true, status: 1 },
      { idFormaPagamento: 2, nome: 'Desativada', status: 0 }
    ];
    expect(await cache.cachePaymentMethods(methods)).toBe(1);
    expect((await cache.listCachedPaymentMethods()).length).toBe(1);

    const cleared = await cache.clearCurrentScope();
    expect(cleared).toBe(6);
    expect(cache.cachedCount()).toBe(0);
    expect(cache.cachedClientsCount()).toBe(0);
    expect(cache.cachedConditionsCount()).toBe(0);
    expect(cache.cachedPaymentMethodsCount()).toBe(0);
  });

  it('falls back to scope 1/1 when activeEmpresaId or activeFilialId are null and classifies operations', async () => {
    empresaSignal.set(null);
    filialSignal.set(null);
    expect(await cache.listCachedProducts()).toEqual([]);

    expect(classifyOfflineOperation('PDV_VENDA_DIRETA')).toBe('OFFLINE_CAPABLE');
    expect(classifyOfflineOperation('CAIXA_RECEBIMENTO')).toBe('OFFLINE_CAPABLE');
    expect(classifyOfflineOperation('NFCE_CONTINGENCY_OFFLINE')).toBe('CONTINGENCY_CONDITIONAL');
    expect(classifyOfflineOperation('UNKNOWN_OP')).toBe('ONLINE_ONLY');
  });
});
