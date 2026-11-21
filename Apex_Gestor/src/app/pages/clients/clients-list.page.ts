import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { Subscription, catchError, finalize, of, skip } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { Cliente } from '../../core/models';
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
import {
  CLIENT_DISABLE_ROLES,
  CLIENT_WRITE_ROLES,
  ClientStatusFilter,
  ClientsListState,
  DEFAULT_CLIENTS_LIST_STATE,
  clientsStateToQueryParams,
  formatDocumentDisplay,
  loadClientsListState,
  onlyDigits,
  resolveClientUserScope,
  saveClientsListState
} from './clients.constants';

@Component({
  selector: 'app-clients-list',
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
      <main class="page clients-list-page">
        <apex-page-header
          kicker="Cadastros CRM"
          title="Clientes"
          subtitle="Gerencie os clientes cadastrados, contatos, endereços e situação cadastral."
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
            Novo cliente
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores de clientes">
          <apex-kpi-card
            label="Total de clientes"
            [value]="'' + rows().length"
            hint="cadastros na empresa"
            icon="people-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Clientes ativos"
            [value]="'' + activeCount()"
            hint="em operação comercial"
            icon="checkmark-circle-outline"
            tone="emerald"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Inativos"
            [value]="'' + inactiveCount()"
            hint="preservados para histórico"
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
            title="Falha ao carregar clientes"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              placeholder="Pesquisar clientes por nome, CPF/CNPJ, telefone, e-mail ou cidade..."
              ariaLabel="Pesquisar clientes por nome, CPF/CNPJ, telefone, e-mail ou cidade"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar clientes por status"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            >
              <div filter-controls class="uf-filter">
                <label class="filter-label" for="client-uf-filter">UF</label>
                <select
                  id="client-uf-filter"
                  class="filter-select"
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
          <ion-card-content class="table-card-body">
            <apex-data-table
              [columns]="columns"
              [rows]="pagedRows()"
              rowKey="idCliente"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="true"
              caption="Listagem de clientes cadastrados"
              emptyIcon="people-outline"
              [emptyTitle]="emptyTitle()"
              [emptyDescription]="emptyDescription()"
              (sortChange)="onSortChange($event)"
              (rowClick)="goToDetail($event)"
            >
              <ng-template #cell let-row let-column="column">
                @switch (column.key) {
                  @case ('nomeRazao') {
                    <div class="client-primary">
                      <strong>{{ row.nomeRazao }}</strong>
                      @if (row.nomeFantasia) {
                        <small>{{ row.nomeFantasia }}</small>
                      }
                      @if (row.anonimizado || row.dadosMascarados) {
                        <div class="lgpd-tags">
                          @if (row.anonimizado) {
                            <apex-status-badge tone="warning">Anonimizado LGPD</apex-status-badge>
                          } @else if (row.dadosMascarados) {
                            <apex-status-badge tone="info">PII mascarado</apex-status-badge>
                          }
                        </div>
                      }
                    </div>
                  }
                  @case ('cpfCnpj') {
                    <span class="mono-cell">{{ formatDoc(row.cpfCnpj) }}</span>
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
                    @if (row.anonimizado) {
                      <apex-status-badge tone="warning">Anonimizado</apex-status-badge>
                    } @else if (isClientActive(row)) {
                      <apex-status-badge tone="success">Ativo</apex-status-badge>
                    } @else {
                      <apex-status-badge tone="neutral">Inativo</apex-status-badge>
                    }
                  }
                }
              </ng-template>

              <ng-template #actions let-row>
                <apex-record-actions
                  [recordLabel]="row.nomeRazao"
                  [canView]="true"
                  [canEdit]="canEdit()"
                  [canDeactivate]="canDisable()"
                  [canReactivate]="canEdit()"
                  [canDelete]="false"
                  [isActive]="isClientActive(row)"
                  [isLocked]="!!row.anonimizado || busyId() === row.idCliente"
                  [compactMenu]="true"
                  (viewed)="goToDetail(row)"
                  (edited)="goToEdit(row)"
                  (toggledStatus)="confirmToggleStatus(row)"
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
                    Cadastrar primeiro cliente
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              itemLabel="clientes"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .clients-list-page {
      display: grid;
      gap: 16px;
    }

    .toolbar-stack {
      display: grid;
      gap: 12px;
    }

    .uf-filter {
      align-items: center;
      display: inline-flex;
      gap: 8px;
    }

    .filter-label {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
      font-weight: 650;
    }

    .filter-select {
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-sm);
      color: var(--apex-text-primary);
      font-family: inherit;
      font-size: var(--apex-font-size-xs);
      min-height: 32px;
      padding: 4px 10px;
    }

    .table-card-body {
      display: grid;
      gap: 14px;
    }

    .client-primary {
      display: grid;
      gap: 2px;
    }

    .client-primary strong {
      color: var(--apex-text-primary);
      font-weight: 700;
    }

    .client-primary small {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-xs);
    }

    .lgpd-tags {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      margin-top: 2px;
    }

    .mono-cell {
      font-family: var(--apex-font-mono);
      font-size: var(--apex-font-size-xs);
      white-space: nowrap;
    }

    .empty-actions {
      display: flex;
      justify-content: center;
      margin-top: 6px;
    }
  `]
})
export class ClientsListPage {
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
    { label: 'Clientes' }
  ];

  readonly columns: ApexTableColumn[] = [
    { key: 'nomeRazao', label: 'Cliente', sortable: true },
    { key: 'cpfCnpj', label: 'CPF/CNPJ', sortable: true },
    { key: 'telefone', label: 'Telefone' },
    { key: 'email', label: 'E-mail' },
    { key: 'cidadeUf', label: 'Cidade / UF' },
    { key: 'status', label: 'Status', sortable: true }
  ];

  readonly rows = signal<Cliente[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal(DEFAULT_CLIENTS_LIST_STATE.q);
  readonly statusFilter = signal<ClientStatusFilter>(DEFAULT_CLIENTS_LIST_STATE.status);
  readonly ufFilter = signal(DEFAULT_CLIENTS_LIST_STATE.uf);
  readonly sortKey = signal(DEFAULT_CLIENTS_LIST_STATE.sortKey);
  readonly sortDir = signal<'asc' | 'desc'>(DEFAULT_CLIENTS_LIST_STATE.sortDir);
  readonly page = signal(DEFAULT_CLIENTS_LIST_STATE.page);
  readonly pageSize = signal(DEFAULT_CLIENTS_LIST_STATE.pageSize);

  readonly canCreate = computed(() => this.session.hasAnyRole(CLIENT_WRITE_ROLES));
  readonly canEdit = computed(() => this.session.hasAnyRole(CLIENT_WRITE_ROLES));
  readonly canDisable = computed(() => this.session.hasAnyRole(CLIENT_DISABLE_ROLES));

  readonly activeCount = computed(() => this.rows().filter((row) => this.isClientActive(row)).length);
  readonly inactiveCount = computed(() => Math.max(0, this.rows().length - this.activeCount()));

  readonly availableUfs = computed(() => {
    const ufs = new Set<string>();
    for (const row of this.rows()) {
      for (const end of row.enderecos ?? []) {
        const uf = (end.uf || end.estado || '').trim().toUpperCase();
        if (/^[A-Z]{2}$/.test(uf)) {
          ufs.add(uf);
        }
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
      const active = this.isClientActive(row);
      if (status === 'active' && !active) {
        return false;
      }
      if (status === 'inactive' && active) {
        return false;
      }
      if (uf) {
        const hasUf = (row.enderecos ?? []).some(
          (end) => (end.uf || end.estado || '').trim().toUpperCase() === uf
        );
        if (!hasUf) {
          return false;
        }
      }
      if (!term) {
        return true;
      }
      const addressCandidates = (row.enderecos ?? []).flatMap((end) => [
        end.cidade,
        end.uf,
        end.estado,
        end.bairro
      ]);
      const candidates = [
        row.idCliente,
        row.nomeRazao,
        row.nomeFantasia,
        row.cpfCnpj,
        row.telefone,
        row.celular,
        row.email,
        ...addressCandidates
      ];
      if (candidates.some((value) => String(value ?? '').toLowerCase().includes(term))) {
        return true;
      }
      if (digitsTerm.length >= 3) {
        const digitCandidates = [row.cpfCnpj, row.telefone, row.celular];
        return digitCandidates.some((val) => onlyDigits(String(val ?? '')).includes(digitsTerm));
      }
      return false;
    });

    const key = this.sortKey();
    const multiplier = this.sortDir() === 'desc' ? -1 : 1;
    return [...filtered].sort((a, b) => {
      if (key === 'status') {
        const aVal = this.isClientActive(a) ? 1 : 0;
        const bVal = this.isClientActive(b) ? 1 : 0;
        return (aVal - bVal) * multiplier;
      }
      const aText = String(this.sortValue(a, key) ?? '');
      const bText = String(this.sortValue(b, key) ?? '');
      return aText.localeCompare(bText, 'pt-BR', { sensitivity: 'base', numeric: true }) * multiplier;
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
      ? 'Nenhum cliente encontrado para os filtros informados'
      : 'Nenhum cliente cadastrado ainda'
  );

  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Ajuste o termo pesquisado ou limpe os filtros para visualizar todos os clientes.'
      : 'Cadastre o primeiro cliente para iniciar vendas, financeiro e histórico CRM.'
  );

  private activeLoadSub: Subscription | null = null;
  private syncingUrl = false;
  private skipInitialWillEnter = true;

  constructor() {
    this.hydrateInitialState();
    this.listenQueryParamChanges();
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
      .list<Cliente>('/api/clientes', { refresh: options.refresh })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os clientes da empresa.');
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of([] as Cliente[]);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => {
        this.rows.set(Array.isArray(items) ? items : []);
      });
  }

  private listenQueryParamChanges(): void {
    if (!this.route.queryParams) {
      return;
    }
    this.route.queryParams
      .pipe(skip(1), takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        if (this.syncingUrl) {
          this.syncingUrl = false;
          return;
        }
        this.applyQueryParamsRecord(params);
        saveClientsListState(this.currentStateSnapshot(), this.userScope());
      });
  }

  setSearch(value: string): void {
    this.search.set(value);
    this.page.set(1);
    this.persistState();
  }

  setStatusFilter(value: string): void {
    if (value === 'all' || value === 'active' || value === 'inactive') {
      this.statusFilter.set(value);
      this.page.set(1);
      this.persistState();
    }
  }

  setUfFilter(event: Event): void {
    const value = (event.target as HTMLSelectElement).value.trim().toUpperCase();
    this.ufFilter.set(value);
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
    if (!this.canCreate()) {
      return;
    }
    this.persistState({ syncUrl: false });
    void this.router.navigate(['/clients/new']);
  }

  goToDetail(client: Cliente): void {
    if (!client.idCliente) {
      return;
    }
    this.persistState({ syncUrl: false });
    void this.router.navigate(['/clients', client.idCliente]);
  }

  goToEdit(client: Cliente): void {
    if (!client.idCliente || !this.canEdit() || client.anonimizado) {
      return;
    }
    this.persistState({ syncUrl: false });
    void this.router.navigate(['/clients', client.idCliente, 'edit']);
  }

  async confirmToggleStatus(client: Cliente): Promise<void> {
    const id = client.idCliente;
    if (!id || client.anonimizado) {
      return;
    }

    const currentlyActive = this.isClientActive(client);
    if (currentlyActive && !this.canDisable()) {
      this.toast.warning('Seu perfil não tem permissão para desativar clientes.');
      return;
    }
    if (!currentlyActive && !this.canEdit()) {
      this.toast.warning('Seu perfil não tem permissão para reativar clientes.');
      return;
    }

    const confirmed = await this.dialog.confirm({
      title: currentlyActive ? 'Desativar cliente?' : 'Reativar cliente?',
      message: currentlyActive
        ? `Desativar "${client.nomeRazao}"? O histórico de vendas e registros fiscais será preservado.`
        : `Reativar "${client.nomeRazao}" para voltar a operar normalmente?`,
      confirmLabel: currentlyActive ? 'Desativar' : 'Reativar',
      cancelLabel: 'Cancelar',
      tone: currentlyActive ? 'danger' : 'primary'
    });

    if (!confirmed) {
      return;
    }

    this.busyId.set(id);
    const request$ = currentlyActive
      ? this.api.patch<Cliente>(`/api/clientes/${id}/desativar`)
      : this.api.reactivate<Cliente>(`/api/clientes/${id}/reativar`);

    request$
      .pipe(finalize(() => this.busyId.set(null)))
      .subscribe({
        next: (updated) => {
          const fallbackStatus = currentlyActive ? 0 : 1;
          this.rows.update((items) =>
            items.map((item) =>
              item.idCliente === id
                ? { ...item, ...updated, status: updated?.status ?? fallbackStatus }
                : item
            )
          );
          this.toast.success(
            currentlyActive
              ? `Cliente "${client.nomeRazao}" desativado.`
              : `Cliente "${client.nomeRazao}" reativado.`
          );
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível atualizar o status do cliente.');
          this.toast.danger(parsed.message);
        }
      });
  }

  isClientActive(client: Cliente): boolean {
    return client.status !== 0 && !client.anonimizado;
  }

  formatDoc(value?: string): string {
    return formatDocumentDisplay(value);
  }

  formatCityUf(client: Cliente): string {
    const primary = client.enderecos?.[0];
    if (!primary) {
      return '-';
    }
    const city = primary.cidade?.trim();
    const state = (primary.uf || primary.estado || '').trim();
    if (city && state) {
      return `${city} / ${state}`;
    }
    return city || state || '-';
  }

  private sortValue(client: Cliente, key: string): unknown {
    if (key === 'cpfCnpj') {
      return client.cpfCnpj ?? '';
    }
    return client.nomeRazao;
  }

  private userScope(): string | number | undefined {
    return resolveClientUserScope(this.auth);
  }

  private hydrateInitialState(): void {
    const query = this.route.snapshot?.queryParams ?? {};
    const hasQueryParams = ['q', 'status', 'uf', 'sort', 'dir', 'page', 'size'].some(
      (k) => query[k] !== undefined
    );

    if (hasQueryParams) {
      this.applyQueryParamsRecord(query);
      saveClientsListState(this.currentStateSnapshot(), this.userScope());
      return;
    }

    const stored = loadClientsListState(this.userScope());
    if (!stored) {
      return;
    }
    if (typeof stored.q === 'string') {
      this.search.set(stored.q);
    }
    if (stored.status === 'active' || stored.status === 'inactive' || stored.status === 'all') {
      this.statusFilter.set(stored.status);
    }
    if (typeof stored.uf === 'string') {
      this.ufFilter.set(stored.uf);
    }
    if (typeof stored.sortKey === 'string' && stored.sortKey) {
      this.sortKey.set(stored.sortKey);
    }
    if (stored.sortDir === 'asc' || stored.sortDir === 'desc') {
      this.sortDir.set(stored.sortDir);
    }
    if (typeof stored.page === 'number' && stored.page > 0) {
      this.page.set(stored.page);
    }
    if (typeof stored.pageSize === 'number' && stored.pageSize > 0) {
      this.pageSize.set(stored.pageSize);
    }
  }

  private applyQueryParamsRecord(query: Record<string, unknown>): void {
    this.search.set(typeof query['q'] === 'string' ? query['q'] : '');
    const status = query['status'];
    this.statusFilter.set(status === 'active' || status === 'inactive' ? status : 'all');
    this.ufFilter.set(typeof query['uf'] === 'string' ? query['uf'].toUpperCase() : '');
    this.sortKey.set(
      typeof query['sort'] === 'string' && query['sort'] ? query['sort'] : DEFAULT_CLIENTS_LIST_STATE.sortKey
    );
    this.sortDir.set(query['dir'] === 'desc' ? 'desc' : 'asc');
    const parsedPage = Number(query['page']);
    this.page.set(Number.isFinite(parsedPage) && parsedPage > 0 ? Math.trunc(parsedPage) : 1);
    const parsedSize = Number(query['size']);
    this.pageSize.set(
      Number.isFinite(parsedSize) && parsedSize > 0 ? Math.trunc(parsedSize) : DEFAULT_CLIENTS_LIST_STATE.pageSize
    );
  }

  private currentStateSnapshot(): ClientsListState {
    return {
      q: this.search(),
      status: this.statusFilter(),
      uf: this.ufFilter(),
      sortKey: this.sortKey(),
      sortDir: this.sortDir(),
      page: this.page(),
      pageSize: this.pageSize()
    };
  }

  private persistState(options: { syncUrl?: boolean } = {}): void {
    const state = this.currentStateSnapshot();
    saveClientsListState(state, this.userScope());
    if (options.syncUrl === false) {
      return;
    }
    const queryParams = clientsStateToQueryParams(state);
    this.syncingUrl = true;
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams,
      replaceUrl: true
    }).finally(() => {
      this.syncingUrl = false;
    });
  }
}
