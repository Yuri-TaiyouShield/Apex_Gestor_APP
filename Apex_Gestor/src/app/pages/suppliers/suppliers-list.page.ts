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
import { formatDocumentDisplay, onlyDigits } from '../../core/form-validators';
import { Fornecedor } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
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
import { SUPPLIER_LIST_DEFAULTS, SUPPLIER_WRITE_ROLES } from './suppliers.constants';

@Component({
  selector: 'app-suppliers-list',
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
      <main class="page suppliers-list-page">
        <apex-page-header
          kicker="Compras e Suprimentos"
          title="Fornecedores"
          subtitle="Gerencie os fornecedores parceiros para entradas fiscais, compras e reposição."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="load({ refresh: true })" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
          <ion-button
            class="apex-btn-gradient"
            type="button"
            [disabled]="!canWrite()"
            (click)="goToNew()"
          >
            <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
            Novo fornecedor
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores de fornecedores">
          <apex-kpi-card
            label="Total de fornecedores"
            [value]="'' + rows().length"
            hint="cadastros na empresa"
            icon="business-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Fornecedores ativos"
            [value]="'' + activeCount()"
            hint="aptos para pedidos e NF"
            icon="checkmark-circle-outline"
            tone="emerald"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Inativos"
            [value]="'' + inactiveCount()"
            hint="preservados no histórico"
            icon="ban-outline"
            [tone]="inactiveCount() > 0 ? 'amber' : 'cyan'"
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
            title="Falha ao carregar fornecedores"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              placeholder="Pesquisar fornecedores por razão social, fantasia, CNPJ, telefone ou cidade..."
              ariaLabel="Pesquisar fornecedores"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar fornecedores por status"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            >
              <div filter-controls class="apex-filter-control">
                <label class="apex-filter-label" for="supplier-uf-filter">UF</label>
                <select
                  id="supplier-uf-filter"
                  class="apex-filter-select"
                  [value]="ufFilter()"
                  (change)="setUfFilter($event)"
                >
                  <option value="">Todas as UFs</option>
                  @for (uf of availableUfs(); track uf) {
                    <option [value]="uf">{{ uf }}</option>
                  }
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
              rowKey="idFornecedor"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="true"
              caption="Listagem de fornecedores cadastrados"
              emptyIcon="business-outline"
              [emptyTitle]="emptyTitle()"
              [emptyDescription]="emptyDescription()"
              (sortChange)="onSortChange($event)"
              (rowClick)="goToDetail($event)"
            >
              <ng-template #cell let-row let-column="column">
                @switch (column.key) {
                  @case ('razaoSocial') {
                    <div class="apex-cell-primary">
                      <strong>{{ row.razaoSocial }}</strong>
                      @if (row.nomeFantasia) {
                        <small>{{ row.nomeFantasia }}</small>
                      }
                      @if (row.dadosMascarados) {
                        <div>
                          <apex-status-badge tone="info">PII mascarado</apex-status-badge>
                        </div>
                      }
                    </div>
                  }
                  @case ('cnpj') {
                    <span class="apex-mono">{{ formatDoc(row.cnpj) }}</span>
                  }
                  @case ('telefone') {
                    <span>{{ row.telefone || row.celular || '-' }}</span>
                  }
                  @case ('email') {
                    <span>{{ row.email || '-' }}</span>
                  }
                  @case ('cidadeUf') {
                    <span>{{ formatCityUf(row) }}</span>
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
                  [recordLabel]="row.razaoSocial"
                  [canView]="true"
                  [canEdit]="canWrite()"
                  [canDeactivate]="canWrite() && isActive(row)"
                  [canReactivate]="false"
                  [canDelete]="false"
                  [isActive]="isActive(row)"
                  [isLocked]="busyId() === row.idFornecedor"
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
                } @else if (canWrite()) {
                  <ion-button class="apex-btn-gradient" type="button" (click)="goToNew()">
                    <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                    Cadastrar primeiro fornecedor
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              itemLabel="fornecedores"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .suppliers-list-page { display: grid; gap: 16px; }
    .toolbar-stack { display: grid; gap: 12px; }
    .empty-actions { display: flex; justify-content: center; margin-top: 6px; }
  `]
})
export class SuppliersListPage {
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
    { label: 'Fornecedores' }
  ];

  readonly columns: ApexTableColumn[] = [
    { key: 'razaoSocial', label: 'Fornecedor', sortable: true },
    { key: 'cnpj', label: 'CNPJ', sortable: true },
    { key: 'telefone', label: 'Telefone' },
    { key: 'email', label: 'E-mail' },
    { key: 'cidadeUf', label: 'Cidade / UF' },
    { key: 'status', label: 'Status', sortable: true }
  ];

  readonly rows = signal<Fornecedor[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal('');
  readonly statusFilter = signal('all');
  readonly ufFilter = signal('');
  readonly sortKey = signal(SUPPLIER_LIST_DEFAULTS.sortKey);
  readonly sortDir = signal<'asc' | 'desc'>(SUPPLIER_LIST_DEFAULTS.sortDir);
  readonly page = signal(1);
  readonly pageSize = signal(SUPPLIER_LIST_DEFAULTS.pageSize);

  readonly canWrite = computed(() => this.session.hasAnyRole(SUPPLIER_WRITE_ROLES));
  readonly activeCount = computed(() => this.rows().filter((r) => this.isActive(r)).length);
  readonly inactiveCount = computed(() => Math.max(0, this.rows().length - this.activeCount()));

  readonly availableUfs = computed(() => {
    const ufs = new Set<string>();
    for (const row of this.rows()) {
      const uf = (row.endereco?.uf || row.endereco?.estado || '').trim().toUpperCase();
      if (/^[A-Z]{2}$/.test(uf)) {
        ufs.add(uf);
      }
    }
    return Array.from(ufs).sort((a, b) => a.localeCompare(b));
  });

  readonly statusOptions = computed<ApexFilterOption[]>(() => [
    { value: 'all', label: 'Todos', count: this.rows().length },
    { value: 'active', label: 'Ativos', count: this.activeCount() },
    { value: 'inactive', label: 'Inativos', count: this.inactiveCount() }
  ]);

  readonly hasActiveFilters = computed(() =>
    this.search().trim().length > 0
    || this.statusFilter() !== 'all'
    || this.ufFilter().trim().length > 0
  );

  readonly filteredRows = computed(() => {
    const term = this.search().trim().toLowerCase();
    const digitsTerm = onlyDigits(term);
    const status = this.statusFilter();
    const uf = this.ufFilter().trim().toUpperCase();

    const filtered = this.rows().filter((row) => {
      const active = this.isActive(row);
      if (status === 'active' && !active) return false;
      if (status === 'inactive' && active) return false;
      if (uf && (row.endereco?.uf || row.endereco?.estado || '').trim().toUpperCase() !== uf) {
        return false;
      }
      if (!term) return true;
      const candidates = [
        row.idFornecedor,
        row.razaoSocial,
        row.nomeFantasia,
        row.cnpj,
        row.telefone,
        row.celular,
        row.email,
        row.endereco?.cidade,
        row.endereco?.uf
      ];
      if (candidates.some((v) => String(v ?? '').toLowerCase().includes(term))) {
        return true;
      }
      if (digitsTerm.length >= 3) {
        return [row.cnpj, row.telefone, row.celular].some((v) => onlyDigits(String(v ?? '')).includes(digitsTerm));
      }
      return false;
    });

    const key = this.sortKey();
    const mult = this.sortDir() === 'desc' ? -1 : 1;
    return [...filtered].sort((a, b) => {
      if (key === 'status') {
        return ((this.isActive(a) ? 1 : 0) - (this.isActive(b) ? 1 : 0)) * mult;
      }
      const aVal = key === 'cnpj' ? (a.cnpj ?? '') : a.razaoSocial;
      const bVal = key === 'cnpj' ? (b.cnpj ?? '') : b.razaoSocial;
      return String(aVal).localeCompare(String(bVal), 'pt-BR', { sensitivity: 'base', numeric: true }) * mult;
    });
  });

  readonly totalPages = computed(() =>
    Math.max(1, Math.ceil(this.filteredRows().length / Math.max(1, this.pageSize())))
  );
  readonly safePage = computed(() => Math.min(Math.max(1, this.page()), this.totalPages()));
  readonly pagedRows = computed(() => {
    const start = (this.safePage() - 1) * this.pageSize();
    return this.filteredRows().slice(start, start + this.pageSize());
  });

  readonly emptyTitle = computed(() =>
    this.hasActiveFilters()
      ? 'Nenhum fornecedor encontrado para os filtros informados'
      : 'Nenhum fornecedor cadastrado ainda'
  );
  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Ajuste o termo pesquisado ou limpe os filtros para ver todos os fornecedores.'
      : 'Cadastre seu primeiro fornecedor para registrar notas fiscais e produtos.'
  );

  private activeLoadSub: Subscription | null = null;
  private syncingUrl = false;
  private skipInitialWillEnter = true;

  constructor() {
    this.hydrateInitialState();
    if (this.route.queryParams) {
      this.route.queryParams
        .pipe(skip(1), takeUntilDestroyed(this.destroyRef))
        .subscribe((params) => {
          if (this.syncingUrl) {
            this.syncingUrl = false;
            return;
          }
          this.applyState(parseCrudQueryParams(params, SUPPLIER_LIST_DEFAULTS));
          saveCrudListState('suppliers', this.currentState(), resolveAuthUserScope(this.auth));
        });
    }
    this.load({ refresh: true });
    this.destroyRef.onDestroy(() => this.activeLoadSub?.unsubscribe());
  }

  ionViewWillEnter(): void {
    if (this.skipInitialWillEnter) {
      this.skipInitialWillEnter = false;
      return;
    }
    this.load({ refresh: true });
  }

  load(options: { refresh?: boolean } = {}): void {
    this.activeLoadSub?.unsubscribe();
    this.loading.set(true);
    this.loadErrorMessage.set('');
    this.loadErrorTraceId.set(undefined);

    this.activeLoadSub = this.api
      .list<Fornecedor>('/api/fornecedores', { refresh: options.refresh })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os fornecedores.');
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of([] as Fornecedor[]);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => this.rows.set(Array.isArray(items) ? items : []));
  }

  setSearch(value: string): void {
    this.search.set(value);
    this.page.set(1);
    this.persistState();
  }

  setStatusFilter(value: string): void {
    this.statusFilter.set(value);
    this.page.set(1);
    this.persistState();
  }

  setUfFilter(event: Event): void {
    this.ufFilter.set((event.target as HTMLSelectElement).value.trim().toUpperCase());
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
    this.ufFilter.set('');
    this.page.set(1);
    this.persistState();
  }

  goToNew(): void {
    if (!this.canWrite()) return;
    this.persistState(false);
    void this.router.navigate(['/suppliers/new']);
  }

  goToDetail(row: Fornecedor): void {
    if (!row.idFornecedor) return;
    this.persistState(false);
    void this.router.navigate(['/suppliers', row.idFornecedor]);
  }

  goToEdit(row: Fornecedor): void {
    if (!row.idFornecedor || !this.canWrite()) return;
    this.persistState(false);
    void this.router.navigate(['/suppliers', row.idFornecedor, 'edit']);
  }

  async confirmDeactivate(row: Fornecedor): Promise<void> {
    const id = row.idFornecedor;
    if (!id || !this.canWrite() || !this.isActive(row)) return;

    const confirmed = await this.dialog.confirm({
      title: 'Desativar fornecedor?',
      message: `Desativar "${row.razaoSocial}"? Entradas fiscais e histórico de produtos vinculados serão preservados.`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.busyId.set(id);
    this.api
      .patch<Fornecedor>(`/api/fornecedores/${id}/desativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) => (item.idFornecedor === id ? { ...item, ...updated, status: 0 } : item))
          );
          this.toast.success(`Fornecedor "${row.razaoSocial}" desativado.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o fornecedor.').message);
        }
      });
  }

  isActive(row: Fornecedor): boolean {
    return row.status !== 0;
  }

  formatDoc(value?: string): string {
    return formatDocumentDisplay(value);
  }

  formatCityUf(row: Fornecedor): string {
    const city = row.endereco?.cidade?.trim();
    const state = (row.endereco?.uf || row.endereco?.estado || '').trim();
    if (city && state) return `${city} / ${state}`;
    return city || state || '-';
  }

  private hydrateInitialState(): void {
    const query = this.route.snapshot?.queryParams ?? {};
    if (hasAnyCrudQueryParam(query, ['uf'])) {
      const parsed = parseCrudQueryParams(query, SUPPLIER_LIST_DEFAULTS);
      this.applyState(parsed);
      saveCrudListState('suppliers', parsed, resolveAuthUserScope(this.auth));
      return;
    }
    const stored = loadCrudListState('suppliers', resolveAuthUserScope(this.auth));
    if (stored) {
      this.applyState({
        q: stored.q ?? '',
        status: stored.status ?? 'all',
        extra: stored.extra ?? {},
        sortKey: stored.sortKey ?? SUPPLIER_LIST_DEFAULTS.sortKey,
        sortDir: stored.sortDir ?? SUPPLIER_LIST_DEFAULTS.sortDir,
        page: stored.page ?? 1,
        pageSize: stored.pageSize ?? SUPPLIER_LIST_DEFAULTS.pageSize
      });
    }
  }

  private applyState(state: CrudListState): void {
    this.search.set(state.q);
    this.statusFilter.set(state.status);
    this.ufFilter.set((state.extra['uf'] ?? '').toUpperCase());
    this.sortKey.set(state.sortKey);
    this.sortDir.set(state.sortDir);
    this.page.set(state.page);
    this.pageSize.set(state.pageSize);
  }

  private currentState(): CrudListState {
    return {
      q: this.search(),
      status: this.statusFilter(),
      extra: this.ufFilter().trim() ? { uf: this.ufFilter().trim().toUpperCase() } : {},
      sortKey: this.sortKey(),
      sortDir: this.sortDir(),
      page: this.page(),
      pageSize: this.pageSize()
    };
  }

  private persistState(syncUrl = true): void {
    const state = this.currentState();
    saveCrudListState('suppliers', state, resolveAuthUserScope(this.auth));
    if (!syncUrl) return;
    this.syncingUrl = true;
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: crudStateToQueryParams(state, SUPPLIER_LIST_DEFAULTS),
      replaceUrl: true
    }).finally(() => {
      this.syncingUrl = false;
    });
  }
}
