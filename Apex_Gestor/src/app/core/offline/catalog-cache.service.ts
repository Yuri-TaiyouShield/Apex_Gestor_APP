import { Injectable, inject, signal } from '@angular/core';

import { Produto } from '../models/catalog.models';
import { SessionService } from '../session.service';
import { LocalStoreService } from './local-store.service';
import { CachedCatalogProduct } from './offline.models';

@Injectable({ providedIn: 'root' })
export class CatalogCacheService {
  private readonly localStore = inject(LocalStoreService);
  private readonly session = inject(SessionService);

  readonly cachedCount = signal(0);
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
        idProduto: Number(p.idProduto),
        descricao: p.descricao,
        codigoBarras: p.codigoBarras ?? null,
        codigoInterno: p.codigoInterno ?? null,
        unidadeMedida: p.unidadeMedida ?? 'UN',
        permiteFracionado: Boolean(p.permiteFracionado),
        casasDecimaisQuantidade: p.casasDecimaisQuantidade ?? (p.permiteFracionado ? 3 : 0),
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
    const removed = await this.localStore.clearCatalog(this.currentScope(), 'product');
    this.cachedCount.set(0);
    return removed;
  }
}
