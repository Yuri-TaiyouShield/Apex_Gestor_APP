import { Injectable, inject, signal } from '@angular/core';

import { Cliente, Produto } from '../models/catalog.models';
import { CondicaoPagamento, FormaPagamento } from '../models/sales-pdv.models';
import { SessionService } from '../session.service';
import { LocalStoreService } from './local-store.service';
import { CachedCatalogProduct } from './offline.models';

@Injectable({ providedIn: 'root' })
export class CatalogCacheService {
  private readonly localStore = inject(LocalStoreService);
  private readonly session = inject(SessionService);

  readonly cachedCount = signal(0);
  readonly cachedClientsCount = signal(0);
  readonly cachedConditionsCount = signal(0);
  readonly cachedPaymentMethodsCount = signal(0);
  readonly lastSyncedAt = signal<number | null>(null);

  private currentScope(): { empresaId: number; filialId: number } {
    return {
      empresaId: this.session.activeEmpresaId() ?? 1,
      filialId: this.session.activeFilialId() ?? 1
    };
  }

  async cacheProducts(products: Produto[]): Promise<number> {
    const scope = this.currentScope();
    const active = products
      .filter((p) => (p.status ?? 1) !== 0 && Number(p.idProduto ?? 0) > 0)
      .map((p): CachedCatalogProduct & Record<string, unknown> => ({
        id: Number(p.idProduto),
        idProduto: Number(p.idProduto),
        descricao: p.descricao,
        codigoBarras: p.codigoBarras ?? null,
        codigoInterno: p.codigoInterno ?? null,
        unidadeMedida: p.unidadeMedida ?? 'UN',
        permiteVendaFracionada: Boolean(p.permiteVendaFracionada ?? p.permiteFracionado),
        permiteFracionado: Boolean(p.permiteVendaFracionada ?? p.permiteFracionado),
        casasDecimaisQuantidade: p.casasDecimaisQuantidade ?? ((p.permiteVendaFracionada ?? p.permiteFracionado) ? 3 : 0),
        valorVenda: Number(p.valorVenda || 0),
        quantidadeEstoque: Number(p.quantidadeEstoque || 0),
        status: p.status ?? 1
      }));

    const count = await this.localStore.upsertCatalog(scope, active, 'product');
    this.cachedCount.set(count);
    this.lastSyncedAt.set(Date.now());
    return count;
  }

  async listCachedProducts(search = '', limit = 250): Promise<CachedCatalogProduct[]> {
    const items = await this.localStore.listCatalog<CachedCatalogProduct>(this.currentScope(), {
      entityType: 'product',
      search,
      limit
    });
    if (!search) {
      this.cachedCount.set(items.length);
    }
    return items;
  }

  async cacheClients(clients: Cliente[]): Promise<number> {
    const scope = this.currentScope();
    const active = clients
      .filter((c) => (c.status ?? 1) !== 0 && Number(c.idCliente ?? 0) > 0)
      .map((c): Record<string, unknown> => ({
        id: Number(c.idCliente),
        idCliente: Number(c.idCliente),
        nome: c.nomeRazao,
        nomeRazao: c.nomeRazao,
        nomeFantasia: c.nomeFantasia ?? null,
        cpfCnpj: c.cpfCnpj ?? null,
        telefone: c.telefone ?? null,
        celular: c.celular ?? null,
        email: c.email ?? null,
        status: c.status ?? 1
      }));

    const count = await this.localStore.upsertCatalog(scope, active, 'client');
    this.cachedClientsCount.set(count);
    this.lastSyncedAt.set(Date.now());
    return count;
  }

  async listCachedClients(search = '', limit = 250): Promise<Cliente[]> {
    const items = await this.localStore.listCatalog<Cliente>(this.currentScope(), {
      entityType: 'client',
      search,
      limit
    });
    if (!search) {
      this.cachedClientsCount.set(items.length);
    }
    return items;
  }

  async cachePaymentConditions(conditions: CondicaoPagamento[]): Promise<number> {
    const scope = this.currentScope();
    const active = conditions
      .filter((c) => (c.status ?? 1) !== 0 && Number(c.idCondicaoPagamento ?? 0) > 0)
      .map((c): Record<string, unknown> => ({
        id: Number(c.idCondicaoPagamento),
        idCondicaoPagamento: Number(c.idCondicaoPagamento),
        nome: c.nome,
        tipoPagamento: c.tipoPagamento,
        quantidadeParcelas: Number(c.quantidadeParcelas || 1),
        prazoDias: Number(c.prazoDias || 0),
        percentual: Number(c.percentual || 0),
        status: c.status ?? 1
      }));

    const count = await this.localStore.upsertCatalog(scope, active, 'payment_condition');
    this.cachedConditionsCount.set(count);
    this.lastSyncedAt.set(Date.now());
    return count;
  }

  async listCachedPaymentConditions(limit = 100): Promise<CondicaoPagamento[]> {
    const items = await this.localStore.listCatalog<CondicaoPagamento>(this.currentScope(), {
      entityType: 'payment_condition',
      limit
    });
    this.cachedConditionsCount.set(items.length);
    return items;
  }

  async cachePaymentMethods(methods: FormaPagamento[]): Promise<number> {
    const scope = this.currentScope();
    const active = methods
      .filter((m) => (m.status ?? 1) !== 0 && Number(m.idFormaPagamento ?? 0) > 0)
      .map((m): Record<string, unknown> => ({
        id: Number(m.idFormaPagamento),
        idFormaPagamento: Number(m.idFormaPagamento),
        nome: m.nome,
        descricao: m.descricao ?? null,
        tipoPagamento: m.tipoPagamento,
        status: m.status ?? 1,
        geraRecebivel: m.geraRecebivel,
        baixaAutomatica: m.baixaAutomatica,
        permiteParcelamento: m.permiteParcelamento,
        maxParcelas: m.maxParcelas,
        prazoRepasseDias: m.prazoRepasseDias,
        taxaPercentualPadrao: m.taxaPercentualPadrao,
        aceitaTroco: m.aceitaTroco,
        modalidadePadrao: m.modalidadePadrao
      }));

    const count = await this.localStore.upsertCatalog(scope, active, 'payment_method');
    this.cachedPaymentMethodsCount.set(count);
    this.lastSyncedAt.set(Date.now());
    return count;
  }

  async listCachedPaymentMethods(limit = 100): Promise<FormaPagamento[]> {
    const items = await this.localStore.listCatalog<FormaPagamento>(this.currentScope(), {
      entityType: 'payment_method',
      limit
    });
    this.cachedPaymentMethodsCount.set(items.length);
    return items;
  }

  async findByBarcode(barcode: string): Promise<CachedCatalogProduct | null> {
    const trimmed = String(barcode || '').trim();
    if (!trimmed) {
      return null;
    }
    return this.localStore.findByBarcode<CachedCatalogProduct>(this.currentScope(), trimmed, 'product');
  }

  async findByCodeOrBarcode(code: string): Promise<CachedCatalogProduct | null> {
    const trimmed = String(code || '').trim();
    if (!trimmed) {
      return null;
    }
    const exactBarcode = await this.findByBarcode(trimmed);
    if (exactBarcode) {
      return exactBarcode;
    }
    const candidates = await this.listCachedProducts(trimmed, 50);
    const normalized = trimmed.toLowerCase();
    return candidates.find(
      (item) =>
        (item.codigoBarras ?? '').trim().toLowerCase() === normalized ||
        (item.codigoInterno ?? '').trim().toLowerCase() === normalized ||
        String(item.idProduto) === normalized
    ) ?? null;
  }

  async clearCurrentScope(): Promise<number> {
    const scope = this.currentScope();
    const [p, c, cond, pm] = await Promise.all([
      this.localStore.clearCatalog(scope, 'product'),
      this.localStore.clearCatalog(scope, 'client'),
      this.localStore.clearCatalog(scope, 'payment_condition'),
      this.localStore.clearCatalog(scope, 'payment_method')
    ]);
    this.cachedCount.set(0);
    this.cachedClientsCount.set(0);
    this.cachedConditionsCount.set(0);
    this.cachedPaymentMethodsCount.set(0);
    return p + c + cond + pm;
  }
}
