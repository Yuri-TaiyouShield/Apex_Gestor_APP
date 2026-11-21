import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { Subscription, catchError, finalize, of, skip } from 'rxjs';

import { parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import {
  CrudListState,
  crudStateToQueryParams,
  hasAnyCrudQueryParam,
  loadCrudListState,
  parseCrudQueryParams,
  resolveAuthUserScope,
  saveCrudListState
} from '../core/crud-list-state';
import { CondicaoPagamento } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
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
} from '../shared/ui';
import {
  PAYMENT_CONDITION_LIST_DEFAULTS,
  PAYMENT_CONDITION_MANAGE_ROLES,
  PAYMENT_CONDITION_TYPES
} from './payment-conditions.constants';

@Component({
  selector: 'app-payment-conditions',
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
      <main class="page payment-conditions-page">
        <apex-page-header
          kicker="Financeiro e PDV"
          title="Condições de Pagamento"
          subtitle="Gerencie regras de parcelamento, prazos em dias e acréscimos ou descontos."
          [breadcrumbs]="breadcrumbs"
        >
          <ion-button fill="outline" type="button" (click)="load({ refresh: true })" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
          <ion-button
            class="apex-btn-gradient"
            type="button"
            [disabled]="!canManage()"
            (click)="goToNew()"
          >
            <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
            Nova condição
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores de condições de pagamento">
          <apex-kpi-card
            label="Total de condições"
            [value]="'' + rows().length"
            hint="regras configuradas"
            icon="card-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Condições ativas"
            [value]="'' + activeCount()"
            hint="disponíveis no PDV"
            icon="checkmark-circle-outline"
            tone="emerald"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Inativas"
            [value]="'' + inactiveCount()"
            hint="histórico preservado"
            icon="ban-outline"
            [tone]="inactiveCount() > 0 ? 'amber' : 'cyan'"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Resultado atual"
            [value]="'' + filteredRows().length"
            hint="conforme pesquisa e filtros"
            icon="filter-outline"
            tone="cyan"
            [loading]="loading()"
          />
        </section>

        @if (loadErrorMessage()) {
          <apex-error-summary
            title="Falha ao carregar condições de pagamento"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              placeholder="Pesquisar condições por nome, tipo ou restrição..."
              ariaLabel="Pesquisar condições de pagamento"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar condições por status"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            >
              <div filter-controls class="apex-filter-control">
                <label class="apex-filter-label" for="payment-type-filter">Modalidade</label>
                <select
                  id="payment-type-filter"
                  class="apex-filter-select"
                  [value]="typeFilter()"
                  (change)="setTypeFilter($event)"
                >
                  <option value="">Todas modalidades</option>
                  @for (opt of paymentTypes; track opt.value) {
                    <option [value]="opt.value">{{ opt.label }}</option>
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
              rowKey="idCondicaoPagamento"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="canManage()"
              caption="Listagem de condições de pagamento"
              emptyIcon="card-outline"
              [emptyTitle]="emptyTitle()"
              [emptyDescription]="emptyDescription()"
              (sortChange)="onSortChange($event)"
              (rowClick)="goToEdit($event)"
            >
              <ng-template #cell let-row let-column="column">
                @switch (column.key) {
                  @case ('nome') {
                    <div class="apex-cell-primary">
                      <strong>{{ row.nome }}</strong>
                      @if (row.restricoes) {
                        <small>{{ row.restricoes }}</small>
                      }
                    </div>
                  }
                  @case ('tipoPagamento') {
                    <span>{{ formatTypeLabel(row.tipoPagamento) }}</span>
                  }
                  @case ('quantidadeParcelas') {
                    <span class="apex-mono">{{ row.quantidadeParcelas }}×</span>
                  }
                  @case ('prazoDias') {
                    <span class="apex-mono">{{ row.prazoDias }} dias</span>
                  }
                  @case ('percentual') {
                    <span class="apex-mono">{{ row.percentual }}%</span>
                  }
                  @case ('status') {
                    <apex-status-badge [tone]="isActive(row) ? 'success' : 'neutral'">
                      {{ isActive(row) ? 'Ativa' : 'Inativa' }}
                    </apex-status-badge>
                  }
                }
              </ng-template>

              <ng-template #actions let-row>
                <apex-record-actions
                  [recordLabel]="row.nome"
                  [canView]="false"
                  [canEdit]="canManage()"
                  [canDeactivate]="canManage() && isActive(row)"
                  [canReactivate]="false"
                  [canDelete]="false"
                  [isActive]="isActive(row)"
                  [isLocked]="busyId() === row.idCondicaoPagamento"
                  [compactMenu]="true"
                  (edited)="goToEdit(row)"
                  (toggledStatus)="confirmDeactivate(row)"
                />
              </ng-template>

              <div empty-actions class="empty-actions">
                @if (hasActiveFilters()) {
                  <ion-button fill="outline" type="button" (click)="resetFilters()">
                    Limpar pesquisa e filtros
                  </ion-button>
                } @else if (canManage()) {
                  <ion-button class="apex-btn-gradient" type="button" (click)="goToNew()">
                    <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                    Cadastrar primeira condição
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              itemLabel="condições"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .payment-conditions-page { display: grid; gap: 16px; }
    .toolbar-stack { display: grid; gap: 12px; }
    .empty-actions { display: flex; justify-content: center; margin-top: 6px; }
  `]
})
export class PaymentConditionsPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly paymentTypes = PAYMENT_CONDITION_TYPES;
  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Condições de Pagamento' }
  ];

  readonly columns: ApexTableColumn[] = [
    { key: 'nome', label: 'Condição', sortable: true },
    { key: 'tipoPagamento', label: 'Modalidade', sortable: true },
    { key: 'quantidadeParcelas', label: 'Parcelas', sortable: true, align: 'right' },
    { key: 'prazoDias', label: 'Prazo', sortable: true, align: 'right' },
    { key: 'percentual', label: 'Percentual', align: 'right' },
    { key: 'status', label: 'Status', sortable: true }
  ];

  readonly rows = signal<CondicaoPagamento[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal('');
  readonly statusFilter = signal('all');
  readonly typeFilter = signal('');
  readonly sortKey = signal(PAYMENT_CONDITION_LIST_DEFAULTS.sortKey);
  readonly sortDir = signal<'asc' | 'desc'>(PAYMENT_CONDITION_LIST_DEFAULTS.sortDir);
  readonly page = signal(1);
  readonly pageSize = signal(PAYMENT_CONDITION_LIST_DEFAULTS.pageSize);

  readonly canManage = computed(() => this.session.hasAnyRole(PAYMENT_CONDITION_MANAGE_ROLES));
  readonly activeCount = computed(() => this.rows().filter((r) => this.isActive(r)).length);
  readonly inactiveCount = computed(() => Math.max(0, this.rows().length - this.activeCount()));

  readonly statusOptions = computed<ApexFilterOption[]>(() => [
    { value: 'all', label: 'Todas', count: this.rows().length },
    { value: 'active', label: 'Ativas', count: this.activeCount() },
    { value: 'inactive', label: 'Inativas', count: this.inactiveCount() }
  ]);

  readonly hasActiveFilters = computed(
    () =>
      this.search().trim().length > 0 ||
      this.statusFilter() !== 'all' ||
      this.typeFilter().trim().length > 0
  );

  readonly filteredRows = computed(() => {
    const q = this.search().trim().toLowerCase();
    const status = this.statusFilter();
    const tipo = this.typeFilter().trim().toUpperCase();

    const filtered = this.rows().filter((row) => {
      if (status === 'active' && !this.isActive(row)) return false;
      if (status === 'inactive' && this.isActive(row)) return false;
      if (tipo && String(row.tipoPagamento ?? '').toUpperCase() !== tipo) return false;
      if (!q) return true;
      return [row.nome, row.tipoPagamento, row.restricoes]
        .filter(Boolean)
        .join(' ')
        .toLowerCase()
        .includes(q);
    });

    const key = this.sortKey();
    const dir = this.sortDir() === 'asc' ? 1 : -1;
    return [...filtered].sort((a, b) => {
      if (key === 'quantidadeParcelas') {
        return ((a.quantidadeParcelas ?? 0) - (b.quantidadeParcelas ?? 0)) * dir;
      }
      if (key === 'prazoDias') {
        return ((a.prazoDias ?? 0) - (b.prazoDias ?? 0)) * dir;
      }
      if (key === 'status') {
        return ((this.isActive(a) ? 1 : 0) - (this.isActive(b) ? 1 : 0)) * dir;
      }
      const left = key === 'tipoPagamento' ? (a.tipoPagamento ?? '') : (a.nome ?? '');
      const right = key === 'tipoPagamento' ? (b.tipoPagamento ?? '') : (b.nome ?? '');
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
    this.hasActiveFilters() ? 'Nenhuma condição encontrada' : 'Nenhuma condição cadastrada'
  );

  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Ajuste a pesquisa ou limpe os filtros ativos.'
      : 'Cadastre uma condição de pagamento para uso no PDV e recebimentos.'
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
        if (hasAnyCrudQueryParam(query, ['tipo'])) {
          const parsed = parseCrudQueryParams(query, PAYMENT_CONDITION_LIST_DEFAULTS);
          this.applyState(parsed);
          saveCrudListState('paymentConditions', parsed, resolveAuthUserScope(this.auth));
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
      .list<CondicaoPagamento>('/api/condicoes-pagamento', options)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar as condições de pagamento.');
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of<CondicaoPagamento[] | null>(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => {
        if (items !== null) {
          this.rows.set(items);
        }
      });
  }

  isActive(row: CondicaoPagamento): boolean {
    return row.status !== 0;
  }

  formatTypeLabel(type?: string): string {
    return this.paymentTypes.find((t) => t.value === type)?.label ?? type ?? '-';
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

  setTypeFilter(event: Event): void {
    this.typeFilter.set((event.target as HTMLSelectElement).value.trim().toUpperCase());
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
    this.typeFilter.set('');
    this.page.set(1);
    this.persistState();
  }

  goToNew(): void {
    if (!this.canManage()) return;
    this.persistState(false);
    void this.router.navigate(['/payment-conditions/new']);
  }

  goToEdit(row: CondicaoPagamento): void {
    if (!row.idCondicaoPagamento || !this.canManage()) return;
    this.persistState(false);
    void this.router.navigate(['/payment-conditions', row.idCondicaoPagamento, 'edit']);
  }

  async confirmDeactivate(row: CondicaoPagamento): Promise<void> {
    const id = row.idCondicaoPagamento;
    if (!id || !this.canManage() || !this.isActive(row)) return;

    const confirmed = await this.dialog.confirm({
      title: 'Inativar condição de pagamento?',
      message: `Inativar "${row.nome}"? Vendas passadas com esta condição permanecem preservadas.`,
      confirmLabel: 'Inativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.busyId.set(id);
    this.api
      .patch<CondicaoPagamento>(`/api/condicoes-pagamento/${id}/inativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) => (item.idCondicaoPagamento === id ? { ...item, ...updated, status: 0 } : item))
          );
          this.toast.success(`Condição "${row.nome}" inativada.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível inativar a condição.').message);
        }
      });
  }

  private hydrateInitialState(): void {
    const query = this.route.snapshot?.queryParams ?? {};
    if (hasAnyCrudQueryParam(query, ['tipo'])) {
      const parsed = parseCrudQueryParams(query, PAYMENT_CONDITION_LIST_DEFAULTS);
      this.applyState(parsed);
      saveCrudListState('paymentConditions', parsed, resolveAuthUserScope(this.auth));
      return;
    }
    const stored = loadCrudListState('paymentConditions', resolveAuthUserScope(this.auth));
    if (stored) {
      this.applyState({
        q: stored.q ?? '',
        status: stored.status ?? 'all',
        extra: stored.extra ?? {},
        sortKey: stored.sortKey ?? PAYMENT_CONDITION_LIST_DEFAULTS.sortKey,
        sortDir: stored.sortDir ?? PAYMENT_CONDITION_LIST_DEFAULTS.sortDir,
        page: stored.page ?? 1,
        pageSize: stored.pageSize ?? PAYMENT_CONDITION_LIST_DEFAULTS.pageSize
      });
    }
  }

  private applyState(state: CrudListState): void {
    this.search.set(state.q);
    this.statusFilter.set(state.status);
    this.typeFilter.set((state.extra['tipo'] ?? '').toUpperCase());
    this.sortKey.set(state.sortKey);
    this.sortDir.set(state.sortDir);
    this.page.set(state.page);
    this.pageSize.set(state.pageSize);
  }

  private currentState(): CrudListState {
    const extra: Record<string, string> = {};
    if (this.typeFilter().trim()) {
      extra['tipo'] = this.typeFilter().trim().toUpperCase();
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
    saveCrudListState('paymentConditions', state, resolveAuthUserScope(this.auth));
    if (!syncUrl) return;
    this.syncingUrl = true;
    void this.router
      .navigate([], {
        relativeTo: this.route,
        queryParams: crudStateToQueryParams(state, PAYMENT_CONDITION_LIST_DEFAULTS),
        replaceUrl: true
      })
      .finally(() => {
        this.syncingUrl = false;
      });
  }
}
