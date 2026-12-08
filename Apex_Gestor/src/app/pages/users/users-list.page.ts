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
import { Usuario } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { date } from '../../core/view-utils';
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
  USER_LIST_DEFAULTS,
  USER_MANAGE_ROLES,
  canAssignProfileRole
} from './users.constants';

@Component({
  selector: 'app-users-list',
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
      <main class="page users-list-page">
        <apex-page-header
          kicker="Pessoas e Acessos"
          title="Funcionários e Usuários"
          subtitle="Gerencie colaboradores internos, perfis de acesso RBAC e situação operacional."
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
            Novo funcionário
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores de usuários">
          <apex-kpi-card
            label="Total de usuários"
            [value]="'' + rows().length"
            hint="contas na unidade"
            icon="person-circle-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Usuários ativos"
            [value]="'' + activeCount()"
            hint="habilitados para acesso"
            icon="checkmark-circle-outline"
            tone="emerald"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Inativos"
            [value]="'' + inactiveCount()"
            hint="histórico preservado"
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
            title="Falha ao carregar usuários"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              placeholder="Pesquisar funcionários por nome, login, perfil ou ID..."
              ariaLabel="Pesquisar usuários"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar usuários por status"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            >
              <div filter-controls class="apex-filter-control">
                <label class="apex-filter-label" for="user-profile-filter">Perfil</label>
                <select
                  id="user-profile-filter"
                  class="apex-filter-select"
                  [value]="profileFilter()"
                  (change)="setProfileFilter($event)"
                >
                  <option value="">Todos os perfis</option>
                  @for (prof of availableProfiles(); track prof.id) {
                    <option [value]="prof.id">{{ prof.label }}</option>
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
              rowKey="idUsuario"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="true"
              caption="Listagem de usuários internos"
              emptyIcon="person-circle-outline"
              [emptyTitle]="emptyTitle()"
              [emptyDescription]="emptyDescription()"
              (sortChange)="onSortChange($event)"
              (rowClick)="goToDetail($event)"
            >
              <ng-template #cell let-row let-column="column">
                @switch (column.key) {
                  @case ('nome') {
                    <div class="apex-cell-primary">
                      <strong>{{ row.nome }}</strong>
                      <small>#{{ row.idUsuario }}</small>
                    </div>
                  }
                  @case ('login') {
                    <span class="apex-mono">{{ row.login }}</span>
                  }
                  @case ('perfil') {
                    <apex-status-badge tone="info">
                      {{ row.perfil?.nome || 'Sem perfil' }}
                    </apex-status-badge>
                  }
                  @case ('dataNascimento') {
                    <span>{{ formatDate(row.dataNascimento) }}</span>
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
                  [recordLabel]="row.nome"
                  [canView]="true"
                  [canEdit]="canManageRow(row)"
                  [canDeactivate]="canManageRow(row) && isActive(row)"
                  [canReactivate]="false"
                  [canDelete]="false"
                  [isActive]="isActive(row)"
                  [isLocked]="busyId() === row.idUsuario"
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
                } @else if (canManage()) {
                  <ion-button class="apex-btn-gradient" type="button" (click)="goToNew()">
                    <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                    Cadastrar primeiro usuário
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              itemLabel="usuários"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .users-list-page { display: grid; gap: 16px; }
    .toolbar-stack { display: grid; gap: 12px; }
    .empty-actions { display: flex; justify-content: center; margin-top: 6px; }
  `]
})
export class UsersListPage {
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
    { label: 'Funcionários e Usuários' }
  ];

  readonly columns: ApexTableColumn[] = [
    { key: 'nome', label: 'Nome', sortable: true },
    { key: 'login', label: 'Login', sortable: true },
    { key: 'perfil', label: 'Perfil', sortable: true },
    { key: 'dataNascimento', label: 'Nascimento' },
    { key: 'status', label: 'Status', sortable: true }
  ];

  readonly rows = signal<Usuario[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal('');
  readonly statusFilter = signal('all');
  readonly profileFilter = signal('');
  readonly sortKey = signal(USER_LIST_DEFAULTS.sortKey);
  readonly sortDir = signal<'asc' | 'desc'>(USER_LIST_DEFAULTS.sortDir);
  readonly page = signal(1);
  readonly pageSize = signal(USER_LIST_DEFAULTS.pageSize);

  readonly canManage = computed(() => this.session.hasAnyRole(USER_MANAGE_ROLES));
  readonly activeCount = computed(() => this.rows().filter((r) => this.isActive(r)).length);
  readonly inactiveCount = computed(() => Math.max(0, this.rows().length - this.activeCount()));

  readonly availableProfiles = computed(() => {
    const map = new Map<string, string>();
    for (const item of this.rows()) {
      const id = item.perfil?.idPerfil;
      const nome = item.perfil?.nome;
      if (id && nome) {
        map.set(String(id), nome);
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
      this.profileFilter().trim().length > 0
  );

  readonly filteredRows = computed(() => {
    const q = this.search().trim().toLowerCase();
    const status = this.statusFilter();
    const perfilId = this.profileFilter().trim();

    const filtered = this.rows().filter((row) => {
      if (status === 'active' && !this.isActive(row)) return false;
      if (status === 'inactive' && this.isActive(row)) return false;
      if (perfilId && String(row.perfil?.idPerfil ?? '') !== perfilId) return false;
      if (!q) return true;

      const haystack = [
        row.idUsuario !== undefined ? String(row.idUsuario) : '',
        row.nome,
        row.login,
        row.perfil?.nome
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      return haystack.includes(q);
    });

    const key = this.sortKey();
    const dir = this.sortDir() === 'asc' ? 1 : -1;

    return [...filtered].sort((a, b) => {
      if (key === 'status') {
        return ((this.isActive(a) ? 1 : 0) - (this.isActive(b) ? 1 : 0)) * dir;
      }
      const left =
        key === 'login'
          ? (a.login ?? '')
          : key === 'perfil'
            ? (a.perfil?.nome ?? '')
            : (a.nome ?? '');
      const right =
        key === 'login'
          ? (b.login ?? '')
          : key === 'perfil'
            ? (b.perfil?.nome ?? '')
            : (b.nome ?? '');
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
    this.hasActiveFilters() ? 'Nenhum usuário encontrado' : 'Nenhum usuário cadastrado'
  );

  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Ajuste o termo pesquisado ou limpe os filtros ativos.'
      : 'Cadastre os colaboradores e atribua os perfis operacionais do sistema.'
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
        if (hasAnyCrudQueryParam(query, ['perfilId'])) {
          const parsed = parseCrudQueryParams(query, USER_LIST_DEFAULTS);
          this.applyState(parsed);
          saveCrudListState('users', parsed, resolveAuthUserScope(this.auth));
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
      .list<Usuario>('/api/usuarios', options)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os usuários.');
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of<Usuario[] | null>(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => {
        if (items !== null) {
          this.rows.set(items);
        }
      });
  }

  canManageRow(row: Usuario): boolean {
    if (!this.canManage()) return false;
    return canAssignProfileRole(row.perfil?.nome, this.session.roles());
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

  setProfileFilter(event: Event): void {
    this.profileFilter.set((event.target as HTMLSelectElement).value.trim());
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
    this.profileFilter.set('');
    this.page.set(1);
    this.persistState();
  }

  goToNew(): void {
    if (!this.canManage()) return;
    this.persistState(false);
    void this.router.navigate(['/users/new']);
  }

  goToDetail(row: Usuario): void {
    if (!row.idUsuario) return;
    this.persistState(false);
    void this.router.navigate(['/users', row.idUsuario]);
  }

  goToEdit(row: Usuario): void {
    if (!row.idUsuario || !this.canManageRow(row)) return;
    this.persistState(false);
    void this.router.navigate(['/users', row.idUsuario, 'edit']);
  }

  async confirmDeactivate(row: Usuario): Promise<void> {
    const id = row.idUsuario;
    if (!id || !this.canManageRow(row) || !this.isActive(row)) return;

    const confirmed = await this.dialog.confirm({
      title: 'Desativar usuário?',
      message: `Desativar acesso de "${row.nome}" (${row.login})? Registros de ponto e vendas históricas serão preservados.`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.busyId.set(id);
    this.api
      .patch<Usuario>(`/api/usuarios/${id}/desativar`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) => (item.idUsuario === id ? { ...item, ...updated, status: 0 } : item))
          );
          this.toast.success(`Usuário "${row.nome}" desativado.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o usuário.').message);
        }
      });
  }

  isActive(row: Usuario): boolean {
    return row.status !== 0;
  }

  formatDate(value?: string): string {
    return date(value);
  }

  private hydrateInitialState(): void {
    const query = this.route.snapshot?.queryParams ?? {};
    if (hasAnyCrudQueryParam(query, ['perfilId'])) {
      const parsed = parseCrudQueryParams(query, USER_LIST_DEFAULTS);
      this.applyState(parsed);
      saveCrudListState('users', parsed, resolveAuthUserScope(this.auth));
      return;
    }
    const stored = loadCrudListState('users', resolveAuthUserScope(this.auth));
    if (stored) {
      this.applyState({
        q: stored.q ?? '',
        status: stored.status ?? 'all',
        extra: stored.extra ?? {},
        sortKey: stored.sortKey ?? USER_LIST_DEFAULTS.sortKey,
        sortDir: stored.sortDir ?? USER_LIST_DEFAULTS.sortDir,
        page: stored.page ?? 1,
        pageSize: stored.pageSize ?? USER_LIST_DEFAULTS.pageSize
      });
    }
  }

  private applyState(state: CrudListState): void {
    this.search.set(state.q);
    this.statusFilter.set(state.status);
    this.profileFilter.set(state.extra['perfilId'] ?? '');
    this.sortKey.set(state.sortKey);
    this.sortDir.set(state.sortDir);
    this.page.set(state.page);
    this.pageSize.set(state.pageSize);
  }

  private currentState(): CrudListState {
    const extra: Record<string, string> = {};
    if (this.profileFilter().trim()) {
      extra['perfilId'] = this.profileFilter().trim();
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
    saveCrudListState('users', state, resolveAuthUserScope(this.auth));
    if (!syncUrl) return;
    this.syncingUrl = true;
    void this.router
      .navigate([], {
        relativeTo: this.route,
        queryParams: crudStateToQueryParams(state, USER_LIST_DEFAULTS),
        replaceUrl: true
      })
      .finally(() => {
        this.syncingUrl = false;
      });
  }
}
