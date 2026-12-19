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
import { Despesa } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { currency, date } from '../../core/view-utils';
import {
  ApexBreadcrumb,
  ApexDataTableComponent,
  ApexErrorSummaryComponent,
  ApexExtraAction,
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
  EXPENSE_CANCEL_ROLES,
  EXPENSE_LIST_DEFAULTS,
  EXPENSE_MANAGE_ROLES,
  EXPENSE_SETTLE_ROLES,
  expenseStateLabel,
  expenseStateTone,
  resolveExpenseState,
  todayLocalIsoDate
} from './expenses.constants';

@Component({
  selector: 'app-expenses-list',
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
      <main class="page expenses-list-page">
        <apex-page-header
          kicker="Financeiro e Contas a Pagar"
          title="Despesas"
          subtitle="Controle lançamentos, vencimentos, competência gerencial, pagamentos e cancelamentos."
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
            Nova despesa
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores de despesas">
          <apex-kpi-card
            label="Total lançado"
            [value]="'' + rows().length"
            hint="despesas no período"
            icon="receipt-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Em aberto"
            [value]="'' + openCount()"
            hint="aguardando quitação"
            icon="time-outline"
            [tone]="overdueCount() > 0 ? 'amber' : 'cyan'"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Vencidas"
            [value]="'' + overdueCount()"
            hint="prioridade de pagamento"
            icon="warning-outline"
            [tone]="overdueCount() > 0 ? 'rose' : 'cyan'"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Total filtrado"
            [value]="formatMoney(filteredAmount())"
            [hint]="filteredRows().length + ' registros na visão'"
            icon="cash-outline"
            tone="emerald"
            [loading]="loading()"
          />
        </section>

        @if (loadErrorMessage()) {
          <apex-error-summary
            title="Falha ao carregar despesas"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              placeholder="Pesquisar despesas por descrição, tipo, plano de contas ou centro de custo..."
              ariaLabel="Pesquisar despesas"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar despesas por situação"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            >
              <div filter-controls class="apex-filter-control">
                <label class="apex-filter-label" for="expense-type-filter">Tipo de despesa</label>
                <select
                  id="expense-type-filter"
                  class="apex-filter-select"
                  [value]="tipoDespesaFilter()"
                  (change)="setTipoDespesaFilter($event)"
                >
                  <option value="">Todos os tipos</option>
                  @for (tipo of availableTypes(); track tipo.id) {
                    <option [value]="tipo.id">{{ tipo.label }}</option>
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
              rowKey="idDespesa"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="true"
              caption="Listagem de despesas cadastradas"
              emptyIcon="receipt-outline"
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
                      @if (row.centroCustoNome) {
                        <small>Centro: {{ row.centroCustoNome }}</small>
                      }
                    </div>
                  }
                  @case ('tipoDespesa') {
                    <span>{{ row.tipoDespesa?.nome || row.tipoDespesaNome || '-' }}</span>
                  }
                  @case ('planoContaNome') {
                    <span>{{ row.planoContaNome || '-' }}</span>
                  }
                  @case ('dataVencimento') {
                    <span>{{ formatDate(row.dataVencimento) }}</span>
                  }
                  @case ('valor') {
                    <strong class="apex-mono">{{ formatMoney(row.valor) }}</strong>
                  }
                  @case ('status') {
                    <apex-status-badge [tone]="stateTone(row)">
                      {{ stateLabel(row) }}
                    </apex-status-badge>
                  }
                }
              </ng-template>

              <ng-template #actions let-row>
                <apex-record-actions
                  [recordLabel]="row.descricao"
                  [canView]="true"
                  [canEdit]="canModifyExpense(row)"
                  [canDeactivate]="false"
                  [canReactivate]="false"
                  [canDelete]="false"
                  [isLocked]="busyId() === row.idDespesa"
                  [compactMenu]="true"
                  [extraActions]="extraActionsFor(row)"
                  (viewed)="goToDetail(row)"
                  (edited)="goToEdit(row)"
                  (extraAction)="handleExtraAction($event, row)"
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
                    Lançar primeira despesa
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              itemLabel="despesas"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .expenses-list-page { display: grid; gap: 16px; }
    .toolbar-stack { display: grid; gap: 12px; }
    .empty-actions { display: flex; justify-content: center; margin-top: 6px; }
  `]
})
export class ExpensesListPage {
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
    { label: 'Despesas' }
  ];

  readonly columns: ApexTableColumn[] = [
    { key: 'descricao', label: 'Descrição', sortable: true },
    { key: 'tipoDespesa', label: 'Tipo', sortable: true },
    { key: 'planoContaNome', label: 'Conta gerencial' },
    { key: 'dataVencimento', label: 'Vencimento', sortable: true },
    { key: 'valor', label: 'Valor', sortable: true, align: 'right' },
    { key: 'status', label: 'Situação', sortable: true }
  ];

  readonly rows = signal<Despesa[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal('');
  readonly statusFilter = signal('all');
  readonly tipoDespesaFilter = signal('');
  readonly sortKey = signal(EXPENSE_LIST_DEFAULTS.sortKey);
  readonly sortDir = signal<'asc' | 'desc'>(EXPENSE_LIST_DEFAULTS.sortDir);
  readonly page = signal(1);
  readonly pageSize = signal(EXPENSE_LIST_DEFAULTS.pageSize);

  readonly canManage = computed(() => this.session.hasAnyRole(EXPENSE_MANAGE_ROLES));
  readonly canSettle = computed(() => this.session.hasAnyRole(EXPENSE_SETTLE_ROLES));
  readonly canCancel = computed(() => this.session.hasAnyRole(EXPENSE_CANCEL_ROLES));

  readonly openCount = computed(
    () => this.rows().filter((r) => {
      const state = resolveExpenseState(r);
      return state === 'open' || state === 'overdue';
    }).length
  );
  readonly overdueCount = computed(
    () => this.rows().filter((r) => resolveExpenseState(r) === 'overdue').length
  );
  readonly paidCount = computed(
    () => this.rows().filter((r) => resolveExpenseState(r) === 'paid').length
  );
  readonly cancelledCount = computed(
    () => this.rows().filter((r) => resolveExpenseState(r) === 'cancelled').length
  );

  readonly availableTypes = computed(() => {
    const map = new Map<string, string>();
    for (const item of this.rows()) {
      const id = item.tipoDespesa?.idTipoDespesa ?? item.tipoDespesaId;
      const label = item.tipoDespesa?.nome || item.tipoDespesaNome;
      if (id && label) {
        map.set(String(id), label);
      }
    }
    return Array.from(map.entries())
      .map(([id, label]) => ({ id, label }))
      .sort((a, b) => a.label.localeCompare(b.label, 'pt-BR'));
  });

  readonly statusOptions = computed<ApexFilterOption[]>(() => [
    { value: 'all', label: 'Todas', count: this.rows().length },
    { value: 'open', label: 'Em aberto', count: this.openCount() },
    { value: 'overdue', label: 'Vencidas', count: this.overdueCount() },
    { value: 'paid', label: 'Pagas', count: this.paidCount() },
    { value: 'cancelled', label: 'Canceladas', count: this.cancelledCount() }
  ]);

  readonly hasActiveFilters = computed(
    () =>
      this.search().trim().length > 0 ||
      this.statusFilter() !== 'all' ||
      this.tipoDespesaFilter().trim().length > 0
  );

  readonly filteredRows = computed(() => {
    const q = this.search().trim().toLowerCase();
    const status = this.statusFilter();
    const tipoId = this.tipoDespesaFilter().trim();
    const today = todayLocalIsoDate();

    const filtered = this.rows().filter((row) => {
      const state = resolveExpenseState(row, today);
      if (status === 'open' && state !== 'open' && state !== 'overdue') return false;
      if (status === 'overdue' && state !== 'overdue') return false;
      if (status === 'paid' && state !== 'paid') return false;
      if (status === 'cancelled' && state !== 'cancelled') return false;

      const rowTipoId = String(row.tipoDespesa?.idTipoDespesa ?? row.tipoDespesaId ?? '');
      if (tipoId && rowTipoId !== tipoId) return false;

      if (!q) return true;
      const haystack = [
        row.idDespesa !== undefined ? String(row.idDespesa) : '',
        row.descricao,
        row.tipoDespesa?.nome,
        row.tipoDespesaNome,
        row.planoContaNome,
        row.planoContaCodigo,
        row.centroCustoNome,
        row.centroCustoCodigo
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      return haystack.includes(q);
    });

    const key = this.sortKey();
    const dir = this.sortDir() === 'asc' ? 1 : -1;

    return [...filtered].sort((a, b) => {
      if (key === 'valor') {
        return ((a.valor ?? 0) - (b.valor ?? 0)) * dir;
      }
      if (key === 'status') {
        return this.stateLabel(a).localeCompare(this.stateLabel(b), 'pt-BR') * dir;
      }
      const left =
        key === 'dataVencimento'
          ? (a.dataVencimento ?? '')
          : key === 'tipoDespesa'
            ? (a.tipoDespesa?.nome ?? a.tipoDespesaNome ?? '')
            : (a.descricao ?? '');
      const right =
        key === 'dataVencimento'
          ? (b.dataVencimento ?? '')
          : key === 'tipoDespesa'
            ? (b.tipoDespesa?.nome ?? b.tipoDespesaNome ?? '')
            : (b.descricao ?? '');
      return left.localeCompare(right, 'pt-BR', { sensitivity: 'base' }) * dir;
    });
  });

  readonly filteredAmount = computed(() =>
    this.filteredRows().reduce((sum, item) => sum + (Number(item.valor) || 0), 0)
  );

  readonly safePage = computed(() => {
    const totalPages = Math.max(1, Math.ceil(this.filteredRows().length / this.pageSize()));
    return Math.min(Math.max(1, this.page()), totalPages);
  });

  readonly pagedRows = computed(() => {
    const start = (this.safePage() - 1) * this.pageSize();
    return this.filteredRows().slice(start, start + this.pageSize());
  });

  readonly emptyTitle = computed(() =>
    this.hasActiveFilters() ? 'Nenhuma despesa encontrada' : 'Nenhuma despesa lançada'
  );

  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Ajuste a pesquisa ou limpe os filtros aplicados.'
      : 'Registre despesas operacionais para acompanhar vencimentos, DRE e fluxo de caixa.'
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
        if (hasAnyCrudQueryParam(query, ['tipoDespesaId'])) {
          const parsed = parseCrudQueryParams(query, EXPENSE_LIST_DEFAULTS);
          this.applyState(parsed);
          saveCrudListState('expenses', parsed, resolveAuthUserScope(this.auth));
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
      .list<Despesa>('/api/despesas', options)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar as despesas.');
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of<Despesa[] | null>(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => {
        if (items !== null) {
          this.rows.set(items);
        }
      });
  }

  canModifyExpense(row: Despesa): boolean {
    return this.canManage() && row.status !== 0 && !row.dataPagamento;
  }

  extraActionsFor(row: Despesa): ApexExtraAction[] {
    if (row.status === 0 || this.busyId() === row.idDespesa) {
      return [];
    }
    const actions: ApexExtraAction[] = [];
    if (this.canSettle() && !row.dataPagamento) {
      actions.push({ id: 'pay', label: 'Marcar como paga', icon: 'checkmark-circle-outline', tone: 'success' });
    }
    if (this.canCancel()) {
      actions.push({ id: 'cancel', label: 'Cancelar despesa', icon: 'ban-outline', tone: 'danger' });
    }
    return actions;
  }

  handleExtraAction(actionId: string, row: Despesa): void {
    if (actionId === 'pay') {
      void this.promptSettle(row);
    } else if (actionId === 'cancel') {
      void this.confirmCancel(row);
    }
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

  setTipoDespesaFilter(event: Event): void {
    this.tipoDespesaFilter.set((event.target as HTMLSelectElement).value.trim());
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
    this.tipoDespesaFilter.set('');
    this.page.set(1);
    this.persistState();
  }

  goToNew(): void {
    if (!this.canManage()) return;
    this.persistState(false);
    void this.router.navigate(['/expenses/new']);
  }

  goToDetail(row: Despesa): void {
    if (!row.idDespesa) return;
    this.persistState(false);
    void this.router.navigate(['/expenses', row.idDespesa]);
  }

  goToEdit(row: Despesa): void {
    if (!row.idDespesa || !this.canModifyExpense(row)) return;
    this.persistState(false);
    void this.router.navigate(['/expenses', row.idDespesa, 'edit']);
  }

  async promptSettle(row: Despesa): Promise<void> {
    const id = row.idDespesa;
    if (!id || !this.canSettle() || row.status === 0 || row.dataPagamento) return;

    const paymentDate = await this.dialog.prompt({
      title: 'Confirmar quitação de despesa',
      message: `Informe a data de pagamento para "${row.descricao}" (${this.formatMoney(row.valor)}).`,
      label: 'Data do pagamento (AAAA-MM-DD)',
      initialValue: todayLocalIsoDate(),
      placeholder: '2026-04-15',
      required: true,
      requiredMessage: 'Informe a data do pagamento.',
      confirmLabel: 'Confirmar pagamento',
      cancelLabel: 'Voltar'
    });
    if (!paymentDate) return;

    const trimmed = paymentDate.trim();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
      this.toast.danger('Data inválida. Use o formato AAAA-MM-DD.');
      return;
    }

    this.busyId.set(id);
    this.api
      .pagarDespesa(id, trimmed)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) => (item.idDespesa === id ? { ...item, ...updated } : item))
          );
          this.toast.success(`Despesa "${row.descricao}" marcada como paga.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível quitar a despesa.').message);
        }
      });
  }

  async confirmCancel(row: Despesa): Promise<void> {
    const id = row.idDespesa;
    if (!id || !this.canCancel() || row.status === 0) return;

    const confirmed = await this.dialog.confirm({
      title: 'Cancelar despesa?',
      message: `Cancelar "${row.descricao}" (${this.formatMoney(row.valor)})? O lançamento permanecerá visível apenas para auditoria.`,
      confirmLabel: 'Cancelar despesa',
      cancelLabel: 'Manter',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.busyId.set(id);
    this.api
      .patch<Despesa>(`/api/despesas/${id}/cancelar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) => (item.idDespesa === id ? { ...item, ...updated, status: 0 } : item))
          );
          this.toast.success(`Despesa "${row.descricao}" cancelada.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível cancelar a despesa.').message);
        }
      });
  }

  stateLabel(row: Despesa): string {
    return expenseStateLabel(resolveExpenseState(row));
  }

  stateTone(row: Despesa) {
    return expenseStateTone(resolveExpenseState(row));
  }

  formatMoney(value?: number): string {
    return currency(value);
  }

  formatDate(value?: string): string {
    return date(value);
  }

  private hydrateInitialState(): void {
    const query = this.route.snapshot?.queryParams ?? {};
    if (hasAnyCrudQueryParam(query, ['tipoDespesaId'])) {
      const parsed = parseCrudQueryParams(query, EXPENSE_LIST_DEFAULTS);
      this.applyState(parsed);
      saveCrudListState('expenses', parsed, resolveAuthUserScope(this.auth));
      return;
    }
    const stored = loadCrudListState('expenses', resolveAuthUserScope(this.auth));
    if (stored) {
      this.applyState({
        q: stored.q ?? '',
        status: stored.status ?? 'all',
        extra: stored.extra ?? {},
        sortKey: stored.sortKey ?? EXPENSE_LIST_DEFAULTS.sortKey,
        sortDir: stored.sortDir ?? EXPENSE_LIST_DEFAULTS.sortDir,
        page: stored.page ?? 1,
        pageSize: stored.pageSize ?? EXPENSE_LIST_DEFAULTS.pageSize
      });
    }
  }

  private applyState(state: CrudListState): void {
    this.search.set(state.q);
    this.statusFilter.set(state.status);
    this.tipoDespesaFilter.set(state.extra['tipoDespesaId'] ?? '');
    this.sortKey.set(state.sortKey);
    this.sortDir.set(state.sortDir);
    this.page.set(state.page);
    this.pageSize.set(state.pageSize);
  }

  private currentState(): CrudListState {
    const extra: Record<string, string> = {};
    if (this.tipoDespesaFilter().trim()) {
      extra['tipoDespesaId'] = this.tipoDespesaFilter().trim();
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
    saveCrudListState('expenses', state, resolveAuthUserScope(this.auth));
    if (!syncUrl) return;
    this.syncingUrl = true;
    void this.router
      .navigate([], {
        relativeTo: this.route,
        queryParams: crudStateToQueryParams(state, EXPENSE_LIST_DEFAULTS),
        replaceUrl: true
      })
      .finally(() => {
        this.syncingUrl = false;
      });
  }
}
