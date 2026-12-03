import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { Subscription, catchError, finalize, of, skip } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import {
  CrudListState,
  crudStateToQueryParams,
  hasAnyCrudQueryParam,
  loadCrudListState,
  parseCrudQueryParams,
  resolveAuthUserScope,
  saveCrudListState
} from '../../core/crud-list-state';
import { formatQuantity } from '../../core/formatters';
import { Produto } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { currency } from '../../core/view-utils';
import {
  ApexBreadcrumb,
  ApexDataTableComponent,
  ApexErrorSummaryComponent,
  ApexFilterBarComponent,
  ApexFilterOption,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexPaginationComponent,
  ApexRecordActionsComponent,
  ApexSearchBarComponent,
  ApexStatusBadgeComponent,
  ApexTableColumn,
  ApexTableSortChange
} from '../../shared/ui';
import {
  PRODUCT_CREATE_ROLES,
  PRODUCT_DISABLE_ROLES,
  PRODUCT_EDIT_ROLES,
  PRODUCT_LIST_DEFAULTS
} from './products.constants';

@Component({
  selector: 'app-products-list',
  standalone: true,
  imports: [
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexDataTableComponent,
    ApexErrorSummaryComponent,
    ApexFilterBarComponent,
    ApexKpiCardComponent,
    ApexPageHeaderComponent,
    ApexPaginationComponent,
    ApexRecordActionsComponent,
    ApexSearchBarComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page products-list-page">
        <apex-page-header
          kicker="Catálogo e Estoque"
          title="Produtos"
          subtitle="Gerencie os produtos cadastrados, preços de venda, categorias e níveis de estoque."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="load({ refresh: true })" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
          <ion-button
            class="apex-btn-gradient"
            type="button"
            [disabled]="!canCreate()"
            (click)="goToNew()"
          >
            <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
            Novo produto
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores de produtos">
          <apex-kpi-card
            label="Total de produtos"
            [value]="'' + rows().length"
            hint="itens na unidade"
            icon="cube-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Produtos ativos"
            [value]="'' + activeCount()"
            hint="disponíveis para venda"
            icon="checkmark-circle-outline"
            tone="emerald"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Estoque em alerta"
            [value]="'' + lowStockCount()"
            hint="abaixo do mínimo ou zerado"
            icon="warning-outline"
            [tone]="lowStockCount() > 0 ? 'amber' : 'cyan'"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Resultado atual"
            [value]="'' + filteredRows().length"
            hint="conforme busca e filtros"
            icon="filter-outline"
            tone="cyan"
            [loading]="loading()"
          />
        </section>

        @if (loadErrorMessage()) {
          <apex-error-summary
            title="Falha ao carregar produtos"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              placeholder="Pesquisar produtos por descrição, código de barras, código interno, marca ou fornecedor..."
              ariaLabel="Pesquisar produtos"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar produtos por status"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            >
              <div filter-controls class="apex-filter-control">
                <label class="apex-filter-label" for="product-category-filter">Categoria</label>
                <select
                  id="product-category-filter"
                  class="apex-filter-select"
                  [value]="categoryFilter()"
                  (change)="setCategoryFilter($event)"
                >
                  <option value="">Todas categorias</option>
                  @for (cat of availableCategories(); track cat.id) {
                    <option [value]="cat.id">{{ cat.label }}</option>
                  }
                </select>
              </div>

              <div filter-controls class="apex-filter-control">
                <label class="apex-filter-label" for="product-stock-filter">Estoque</label>
                <select
                  id="product-stock-filter"
                  class="apex-filter-select"
                  [value]="stockStateFilter()"
                  (change)="setStockStateFilter($event)"
                >
                  <option value="">Todo estoque</option>
                  <option value="low">Abaixo do mínimo</option>
                  <option value="empty">Sem saldo (0)</option>
                </select>
              </div>
            </apex-filter-bar>
          </ion-card-content>
        </ion-card>

        <ion-card class="data-card">
          <ion-card-content class="apex-table-body">
            <apex-data-table
              [columns]="columns"
              [rows]="pagedRows()"
              rowKey="idProduto"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="true"
              caption="Listagem de produtos cadastrados"
              emptyIcon="cube-outline"
              [emptyTitle]="emptyTitle()"
              [emptyDescription]="emptyDescription()"
              (sortChange)="onSortChange($event)"
              (rowClick)="goToDetail($event)"
            >
              <ng-template #cell let-row let-column="column">
                @switch (column.key) {
                  @case ('descricao') {
                    <div class="apex-cell-primary">
                      <strong>{{ row.descricao }}</strong>
                      @if (row.marca || row.codigoInterno) {
                        <small>{{ row.marca || '' }}{{ row.marca && row.codigoInterno ? ' · ' : '' }}{{ row.codigoInterno ? 'Cód. ' + row.codigoInterno : '' }}</small>
                      }
                      @if (isLowStock(row) && isActive(row)) {
                        <div>
                          <apex-status-badge [tone]="row.quantidadeEstoque <= 0 ? 'danger' : 'warning'">
                            {{ row.quantidadeEstoque <= 0 ? 'Sem estoque' : 'Estoque baixo' }}
                          </apex-status-badge>
                        </div>
                      }
                    </div>
                  }
                  @case ('codigoBarras') {
                    <span class="apex-mono">{{ row.codigoBarras || '-' }}</span>
                  }
                  @case ('categoria') {
                    <span>{{ row.categoria?.descricao || '-' }}</span>
                  }
                  @case ('fornecedor') {
                    <span>{{ row.fornecedor?.razaoSocial || '-' }}</span>
                  }
                  @case ('quantidadeEstoque') {
                    <span class="apex-mono">
                      {{ formatStock(row.quantidadeEstoque, row.unidadeMedida || 'UN') }}
                      @if (row.estoqueMinimo !== undefined && row.estoqueMinimo !== null) {
                        <small class="apex-field-hint"> / mín. {{ formatStock(row.estoqueMinimo) }}</small>
                      }
                    </span>
                  }
                  @case ('valorVenda') {
                    <strong class="apex-mono">{{ formatMoney(row.valorVenda) }}</strong>
                  }
                  @case ('status') {
                    <apex-status-badge [tone]="isActive(row) ? 'success' : 'neutral'">
                      {{ isActive(row) ? 'Ativo' : 'Inativo' }}
                    </apex-status-badge>
                  }
                }
              </ng-template>

              <ng-template #actions let-row>
                <apex-record-actions
                  [recordLabel]="row.descricao"
                  [canView]="true"
                  [canEdit]="canEdit()"
                  [canDeactivate]="canDisable() && isActive(row)"
                  [canReactivate]="false"
                  [canDelete]="false"
                  [isActive]="isActive(row)"
                  [isLocked]="busyId() === row.idProduto"
                  [compactMenu]="true"
                  (viewed)="goToDetail(row)"
                  (edited)="goToEdit(row)"
                  (toggledStatus)="confirmDeactivate(row)"
                />
              </ng-template>

              <div empty-actions class="empty-actions">
                @if (hasActiveFilters()) {
                  <ion-button fill="outline" type="button" (click)="resetFilters()">
                    Limpar pesquisa e filtros
                  </ion-button>
                } @else if (canCreate()) {
                  <ion-button class="apex-btn-gradient" type="button" (click)="goToNew()">
                    <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                    Cadastrar primeiro produto
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              itemLabel="produtos"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .products-list-page { display: grid; gap: 16px; }
    .toolbar-stack { display: grid; gap: 12px; }
    .empty-actions { display: flex; justify-content: center; margin-top: 6px; }
  `]
})
export class ProductsListPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Produtos' }
  ];

  readonly columns: ApexTableColumn[] = [
    { key: 'descricao', label: 'Produto', sortable: true },
    { key: 'codigoBarras', label: 'Código barras', sortable: true },
    { key: 'categoria', label: 'Categoria', sortable: true },
    { key: 'fornecedor', label: 'Fornecedor' },
    { key: 'quantidadeEstoque', label: 'Estoque', sortable: true, align: 'right' },
    { key: 'valorVenda', label: 'Venda', sortable: true, align: 'right' },
    { key: 'status', label: 'Status', sortable: true }
  ];

  readonly rows = signal<Produto[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal('');
  readonly statusFilter = signal('all');
  readonly categoryFilter = signal('');
  readonly stockStateFilter = signal('');
  readonly sortKey = signal(PRODUCT_LIST_DEFAULTS.sortKey);
  readonly sortDir = signal<'asc' | 'desc'>(PRODUCT_LIST_DEFAULTS.sortDir);
  readonly page = signal(1);
  readonly pageSize = signal(PRODUCT_LIST_DEFAULTS.pageSize);

  readonly canCreate = computed(() => this.session.hasAnyRole(PRODUCT_CREATE_ROLES));
  readonly canEdit = computed(() => this.session.hasAnyRole(PRODUCT_EDIT_ROLES));
  readonly canDisable = computed(() => this.session.hasAnyRole(PRODUCT_DISABLE_ROLES));

  readonly activeCount = computed(() => this.rows().filter((r) => this.isActive(r)).length);
  readonly inactiveCount = computed(() => Math.max(0, this.rows().length - this.activeCount()));
  readonly lowStockCount = computed(
    () => this.rows().filter((r) => this.isActive(r) && this.isLowStock(r)).length
  );

  readonly availableCategories = computed(() => {
    const map = new Map<string, string>();
    for (const item of this.rows()) {
      const catId = item.categoria?.idCategoria;
      const catName = item.categoria?.descricao;
      if (catId && catName) {
        map.set(String(catId), catName);
      }
    }
    return Array.from(map.entries())
      .map(([id, label]) => ({ id, label }))
      .sort((a, b) => a.label.localeCompare(b.label, 'pt-BR'));
  });

  readonly statusOptions = computed<ApexFilterOption[]>(() => [
    { value: 'all', label: 'Todos', count: this.rows().length },
    { value: 'active', label: 'Ativos', count: this.activeCount() },
    { value: 'inactive', label: 'Inativos', count: this.inactiveCount() }
  ]);

  readonly hasActiveFilters = computed(
    () =>
      this.search().trim().length > 0 ||
      this.statusFilter() !== 'all' ||
      this.categoryFilter().trim().length > 0 ||
      this.stockStateFilter().trim().length > 0
  );

  readonly filteredRows = computed(() => {
    const q = this.search().trim().toLowerCase();
    const status = this.statusFilter();
    const catId = this.categoryFilter().trim();
    const stockState = this.stockStateFilter().trim();

    const filtered = this.rows().filter((row) => {
      if (status === 'active' && !this.isActive(row)) return false;
      if (status === 'inactive' && this.isActive(row)) return false;
      if (catId && String(row.categoria?.idCategoria ?? '') !== catId) return false;
      if (stockState === 'empty' && (row.quantidadeEstoque ?? 0) > 0) return false;
      if (stockState === 'low' && !this.isLowStock(row)) return false;

      if (!q) return true;
      const haystack = [
        row.idProduto !== undefined ? String(row.idProduto) : '',
        row.descricao,
        row.codigoBarras,
        row.codigoInterno,
        row.codigoOriginal,
        row.marca,
        row.grupo,
        row.categoria?.descricao,
        row.fornecedor?.razaoSocial
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      return haystack.includes(q);
    });

    const key = this.sortKey();
    const dir = this.sortDir() === 'asc' ? 1 : -1;

    return [...filtered].sort((a, b) => {
      if (key === 'quantidadeEstoque') {
        return ((a.quantidadeEstoque ?? 0) - (b.quantidadeEstoque ?? 0)) * dir;
      }
      if (key === 'valorVenda') {
        return ((a.valorVenda ?? 0) - (b.valorVenda ?? 0)) * dir;
      }
      if (key === 'status') {
        return ((this.isActive(a) ? 1 : 0) - (this.isActive(b) ? 1 : 0)) * dir;
      }
      const left =
        key === 'categoria'
          ? (a.categoria?.descricao ?? '')
          : key === 'codigoBarras'
            ? (a.codigoBarras ?? '')
            : (a.descricao ?? '');
      const right =
        key === 'categoria'
          ? (b.categoria?.descricao ?? '')
          : key === 'codigoBarras'
            ? (b.codigoBarras ?? '')
            : (b.descricao ?? '');
      return left.localeCompare(right, 'pt-BR', { sensitivity: 'base' }) * dir;
    });
  });

  readonly safePage = computed(() => {
    const totalPages = Math.max(1, Math.ceil(this.filteredRows().length / this.pageSize()));
    return Math.min(Math.max(1, this.page()), totalPages);
  });

  readonly pagedRows = computed(() => {
    const start = (this.safePage() - 1) * this.pageSize();
    return this.filteredRows().slice(start, start + this.pageSize());
  });

  readonly emptyTitle = computed(() =>
    this.hasActiveFilters() ? 'Nenhum produto encontrado' : 'Nenhum produto cadastrado'
  );

  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Tente ajustar o termo pesquisado ou limpar os filtros aplicados.'
      : 'Cadastre os produtos do catálogo para operar vendas no PDV, entrada de NF e estoque.'
  );

  private syncingUrl = false;
  private skipInitialWillEnter = true;
  private loadSubscription: Subscription | null = null;

  constructor() {
    this.hydrateInitialState();
    this.route.queryParams
      ?.pipe(skip(1), takeUntilDestroyed(this.destroyRef))
      .subscribe((query) => {
        if (this.syncingUrl) return;
        if (hasAnyCrudQueryParam(query, ['categoriaId', 'stockState'])) {
          const parsed = parseCrudQueryParams(query, PRODUCT_LIST_DEFAULTS);
          this.applyState(parsed);
          saveCrudListState('products', parsed, resolveAuthUserScope(this.auth));
        }
      });
    this.load({ refresh: true });
  }

  ionViewWillEnter(): void {
    if (this.skipInitialWillEnter) {
      this.skipInitialWillEnter = false;
      return;
    }
    this.load({ refresh: true });
  }

  load(options?: { refresh?: boolean }): void {
    this.loadSubscription?.unsubscribe();
    this.loading.set(true);
    this.loadErrorMessage.set('');
    this.loadErrorTraceId.set(undefined);

    this.loadSubscription = this.api
      .list<Produto>('/api/produtos', options)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os produtos cadastrados.');
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of<Produto[] | null>(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => {
        if (items !== null) {
          this.rows.set(items);
        }
      });
  }

  setSearch(value: string): void {
    this.search.set(value);
    this.page.set(1);
    this.persistState();
  }

  setStatusFilter(next: string): void {
    this.statusFilter.set(next);
    this.page.set(1);
    this.persistState();
  }

  setCategoryFilter(event: Event): void {
    this.categoryFilter.set((event.target as HTMLSelectElement).value.trim());
    this.page.set(1);
    this.persistState();
  }

  setStockStateFilter(event: Event): void {
    this.stockStateFilter.set((event.target as HTMLSelectElement).value.trim());
    this.page.set(1);
    this.persistState();
  }

  onSortChange(change: ApexTableSortChange): void {
    this.sortKey.set(change.key);
    this.sortDir.set(change.direction);
    this.persistState();
  }

  setPage(nextPage: number): void {
    this.page.set(Math.max(1, nextPage));
    this.persistState();
  }

  setPageSize(nextSize: number): void {
    this.pageSize.set(nextSize);
    this.page.set(1);
    this.persistState();
  }

  resetFilters(): void {
    this.search.set('');
    this.statusFilter.set('all');
    this.categoryFilter.set('');
    this.stockStateFilter.set('');
    this.page.set(1);
    this.persistState();
  }

  goToNew(): void {
    if (!this.canCreate()) return;
    this.persistState(false);
    void this.router.navigate(['/products/new']);
  }

  goToDetail(row: Produto): void {
    if (!row.idProduto) return;
    this.persistState(false);
    void this.router.navigate(['/products', row.idProduto]);
  }

  goToEdit(row: Produto): void {
    if (!row.idProduto || !this.canEdit()) return;
    this.persistState(false);
    void this.router.navigate(['/products', row.idProduto, 'edit']);
  }

  async confirmDeactivate(row: Produto): Promise<void> {
    const id = row.idProduto;
    if (!id || !this.canDisable() || !this.isActive(row)) return;

    const confirmed = await this.dialog.confirm({
      title: 'Desativar produto?',
      message: `Desativar "${row.descricao}"? Movimentações de estoque e histórico de vendas serão preservados.`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.busyId.set(id);
    this.api
      .patch<Produto>(`/api/produtos/${id}/desativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) => (item.idProduto === id ? { ...item, ...updated, status: 0 } : item))
          );
          this.toast.success(`Produto "${row.descricao}" desativado.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o produto.').message);
        }
      });
  }

  isActive(row: Produto): boolean {
    return row.status !== 0;
  }

  isLowStock(row: Produto): boolean {
    const min = row.estoqueMinimo ?? 0;
    return (row.quantidadeEstoque ?? 0) <= min;
  }

  formatMoney(value?: number): string {
    return currency(value);
  }

  formatStock(value?: number, unit?: string): string {
    return formatQuantity(value ?? 0, { unit, minDecimals: 0, maxDecimals: 4 });
  }

  private hydrateInitialState(): void {
    const query = this.route.snapshot?.queryParams ?? {};
    if (hasAnyCrudQueryParam(query, ['categoriaId', 'stockState'])) {
      const parsed = parseCrudQueryParams(query, PRODUCT_LIST_DEFAULTS);
      this.applyState(parsed);
      saveCrudListState('products', parsed, resolveAuthUserScope(this.auth));
      return;
    }
    const stored = loadCrudListState('products', resolveAuthUserScope(this.auth));
    if (stored) {
      this.applyState({
        q: stored.q ?? '',
        status: stored.status ?? 'all',
        extra: stored.extra ?? {},
        sortKey: stored.sortKey ?? PRODUCT_LIST_DEFAULTS.sortKey,
        sortDir: stored.sortDir ?? PRODUCT_LIST_DEFAULTS.sortDir,
        page: stored.page ?? 1,
        pageSize: stored.pageSize ?? PRODUCT_LIST_DEFAULTS.pageSize
      });
    }
  }

  private applyState(state: CrudListState): void {
    this.search.set(state.q);
    this.statusFilter.set(state.status);
    this.categoryFilter.set(state.extra['categoriaId'] ?? '');
    this.stockStateFilter.set(state.extra['stockState'] ?? '');
    this.sortKey.set(state.sortKey);
    this.sortDir.set(state.sortDir);
    this.page.set(state.page);
    this.pageSize.set(state.pageSize);
  }

  private currentState(): CrudListState {
    const extra: Record<string, string> = {};
    if (this.categoryFilter().trim()) {
      extra['categoriaId'] = this.categoryFilter().trim();
    }
    if (this.stockStateFilter().trim()) {
      extra['stockState'] = this.stockStateFilter().trim();
    }
    return {
      q: this.search(),
      status: this.statusFilter(),
      extra,
      sortKey: this.sortKey(),
      sortDir: this.sortDir(),
      page: this.page(),
      pageSize: this.pageSize()
    };
  }

  private persistState(syncUrl = true): void {
    const state = this.currentState();
    saveCrudListState('products', state, resolveAuthUserScope(this.auth));
    if (!syncUrl) return;
    this.syncingUrl = true;
    void this.router
      .navigate([], {
        relativeTo: this.route,
        queryParams: crudStateToQueryParams(state, PRODUCT_LIST_DEFAULTS),
        replaceUrl: true
      })
      .finally(() => {
        this.syncingUrl = false;
      });
  }
}
