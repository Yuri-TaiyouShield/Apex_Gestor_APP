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
import { ENTITY_CONFIGS } from '../core/entity-config';
import { EntityConfig } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { currency, date, getNestedValue } from '../core/view-utils';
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
  TIER_B_ROLE_POLICIES,
  canManageEntityRow,
  entityBasePath,
  entityListDefaults,
  entityRowLabel,
  entityStatusKey,
  isGlobalCatalogRow
} from './entity-crud.constants';

type Row = Record<string, unknown>;

@Component({
  selector: 'app-entity-list',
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
      <main class="page entity-list-page">
        <apex-page-header
          kicker="Configurações e Cadastros"
          [title]="config().title"
          [subtitle]="config().subtitle"
          [breadcrumbs]="breadcrumbs()"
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
            {{ newButtonLabel() }}
          </ion-button>
        </apex-page-header>

        <section class="metric-grid" aria-label="Indicadores do módulo">
          <apex-kpi-card
            label="Total"
            [value]="'' + rows().length"
            hint="registros cadastrados"
            icon="albums-outline"
            tone="blue"
            [loading]="loading()"
          />
          <apex-kpi-card
            label="Ativos"
            [value]="'' + activeCount()"
            hint="em uso operacional"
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
            hint="conforme pesquisa e status"
            icon="filter-outline"
            tone="cyan"
            [loading]="loading()"
          />
        </section>

        @if (loadErrorMessage()) {
          <apex-error-summary
            title="Falha ao carregar registros"
            [message]="loadErrorMessage()"
            [traceId]="loadErrorTraceId()"
          />
        }

        <ion-card class="toolbar-card">
          <ion-card-content class="toolbar-stack">
            <apex-search-bar
              [value]="search()"
              [placeholder]="config().searchPlaceholder || 'Pesquisar registros por ID, nome ou descrição...'"
              [ariaLabel]="'Pesquisar ' + config().title"
              [loading]="loading()"
              (valueChange)="setSearch($event)"
            />

            <apex-filter-bar
              [status]="statusFilter()"
              [options]="statusOptions()"
              [totalCount]="rows().length"
              [filteredCount]="filteredRows().length"
              [hasActiveFilters]="hasActiveFilters()"
              ariaLabel="Filtrar por status"
              (statusChange)="setStatusFilter($event)"
              (resetFilters)="resetFilters()"
            />
          </ion-card-content>
        </ion-card>

        <ion-card class="data-card">
          <ion-card-content class="apex-table-body">
            <apex-data-table
              [columns]="tableColumns()"
              [rows]="pagedRows()"
              [rowKey]="config().idKey"
              [loading]="loading()"
              [sortKey]="sortKey()"
              [sortDirection]="sortDir()"
              [clickableRows]="true"
              [caption]="'Listagem de ' + config().title"
              emptyIcon="albums-outline"
              [emptyTitle]="emptyTitle()"
              [emptyDescription]="emptyDescription()"
              (sortChange)="onSortChange($event)"
              (rowClick)="goToDetail($event)"
            >
              <ng-template #cell let-row let-column="column">
                @if (isStatusColumn(column.key)) {
                  <div class="apex-cell-primary">
                    <apex-status-badge [tone]="isActive(row) ? 'success' : 'neutral'">
                      {{ isActive(row) ? 'Ativo' : 'Inativo' }}
                    </apex-status-badge>
                    @if (isGlobalRow(row)) {
                      <div><apex-status-badge tone="info">Padrão do sistema</apex-status-badge></div>
                    }
                  </div>
                } @else {
                  <span>{{ formatCell(row, column.key) }}</span>
                }
              </ng-template>

              <ng-template #actions let-row>
                <apex-record-actions
                  [recordLabel]="rowLabel(row)"
                  [canView]="true"
                  [canEdit]="canEditRow(row)"
                  [canDeactivate]="canDisableRow(row)"
                  [canReactivate]="false"
                  [canDelete]="false"
                  [isActive]="isActive(row)"
                  [isLocked]="busyId() === rowId(row)"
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
                    {{ newButtonLabel() }}
                  </ion-button>
                }
              </div>
            </apex-data-table>

            <apex-pagination
              [page]="safePage()"
              [pageSize]="pageSize()"
              [totalItems]="filteredRows().length"
              [itemLabel]="config().title.toLowerCase()"
              (pageChange)="setPage($event)"
              (pageSizeChange)="setPageSize($event)"
            />
          </ion-card-content>
        </ion-card>
      </main>
    </ion-content>
  `,
  styles: [`
    .entity-list-page { display: grid; gap: 16px; }
    .toolbar-stack { display: grid; gap: 12px; }
    .empty-actions { display: flex; justify-content: center; margin-top: 6px; }
  `]
})
export class EntityListPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly entityKey = signal('categories');
  readonly config = computed<EntityConfig>(
    () => ENTITY_CONFIGS[this.entityKey()] ?? ENTITY_CONFIGS['categories']
  );

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: this.config().title }
  ]);

  readonly tableColumns = computed<ApexTableColumn[]>(() =>
    this.config().columns.map((col) => ({
      key: col.key,
      label: col.label,
      sortable: true
    }))
  );

  readonly rows = signal<Row[]>([]);
  readonly loading = signal(false);
  readonly busyId = signal<string | number | null>(null);
  readonly loadErrorMessage = signal('');
  readonly loadErrorTraceId = signal<string | undefined>(undefined);

  readonly search = signal('');
  readonly statusFilter = signal('all');
  readonly sortKey = signal('');
  readonly sortDir = signal<'asc' | 'desc'>('asc');
  readonly page = signal(1);
  readonly pageSize = signal(20);

  readonly canCreate = computed(() => {
    const policy = TIER_B_ROLE_POLICIES[this.entityKey()];
    return policy ? this.session.hasAnyRole(policy.create) : false;
  });

  readonly canEdit = computed(() => {
    const policy = TIER_B_ROLE_POLICIES[this.entityKey()];
    return policy ? this.session.hasAnyRole(policy.edit) : false;
  });

  readonly canDisable = computed(() => {
    const policy = TIER_B_ROLE_POLICIES[this.entityKey()];
    return Boolean(
      this.config().deactivatePath &&
      policy &&
      policy.disable.length > 0 &&
      this.session.hasAnyRole(policy.disable)
    );
  });

  readonly activeCount = computed(() => this.rows().filter((r) => this.isActive(r)).length);
  readonly inactiveCount = computed(() => Math.max(0, this.rows().length - this.activeCount()));

  readonly statusOptions = computed<ApexFilterOption[]>(() => [
    { value: 'all', label: 'Todos', count: this.rows().length },
    { value: 'active', label: 'Ativos', count: this.activeCount() },
    { value: 'inactive', label: 'Inativos', count: this.inactiveCount() }
  ]);

  readonly hasActiveFilters = computed(
    () => this.search().trim().length > 0 || this.statusFilter() !== 'all'
  );

  readonly filteredRows = computed(() => {
    const q = this.search().trim().toLowerCase();
    const status = this.statusFilter();
    const cfg = this.config();

    const filtered = this.rows().filter((row) => {
      const active = this.isActive(row);
      if (status === 'active' && !active) return false;
      if (status === 'inactive' && active) return false;
      if (!q) return true;
      return cfg.searchKeys.some((key) =>
        String(getNestedValue(row, key) ?? '').toLowerCase().includes(q)
      );
    });

    const key = this.sortKey() || cfg.idKey;
    const dir = this.sortDir() === 'asc' ? 1 : -1;

    return [...filtered].sort((a, b) => {
      const leftRaw = getNestedValue(a, key);
      const rightRaw = getNestedValue(b, key);
      if (typeof leftRaw === 'number' && typeof rightRaw === 'number') {
        return (leftRaw - rightRaw) * dir;
      }
      return String(leftRaw ?? '').localeCompare(String(rightRaw ?? ''), 'pt-BR', { numeric: true }) * dir;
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

  readonly newButtonLabel = computed(() => {
    const singular = this.config().singularTitle;
    return singular ? `Novo ${singular.toLowerCase()}` : 'Novo registro';
  });

  readonly emptyTitle = computed(() =>
    this.hasActiveFilters() ? 'Nenhum registro encontrado' : 'Nenhum registro cadastrado'
  );

  readonly emptyDescription = computed(() =>
    this.hasActiveFilters()
      ? 'Ajuste a busca ou limpe os filtros ativos.'
      : `Cadastre itens em ${this.config().title} para disponibilizá-los no sistema.`
  );

  private syncingUrl = false;
  private skipInitialWillEnter = true;
  private loadSubscription: Subscription | null = null;

  constructor() {
    this.route.data.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((data) => {
      const nextKey = String(data['entity'] ?? 'categories');
      this.entityKey.set(nextKey);
      this.skipInitialWillEnter = true;
      this.hydrateInitialState();
      this.load({ refresh: true });
    });

    this.route.queryParams
      ?.pipe(skip(1), takeUntilDestroyed(this.destroyRef))
      .subscribe((query) => {
        if (this.syncingUrl) return;
        const defaults = entityListDefaults(this.entityKey());
        if (hasAnyCrudQueryParam(query)) {
          const parsed = parseCrudQueryParams(query, defaults);
          this.applyState(parsed);
          saveCrudListState(this.entityKey(), parsed, resolveAuthUserScope(this.auth));
        }
      });
  }

  ionViewWillEnter(): void {
    if (this.skipInitialWillEnter) {
      this.skipInitialWillEnter = false;
      return;
    }
    this.load({ refresh: true });
  }

  load(options: { refresh?: boolean } = {}): void {
    this.loadSubscription?.unsubscribe();
    this.loading.set(true);
    this.loadErrorMessage.set('');
    this.loadErrorTraceId.set(undefined);

    const endpoint = this.resolveListEndpoint();
    this.loadSubscription = this.api
      .list<Row>(endpoint, options)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((err: unknown) => {
          const parsed = parseApiError(err, `Não foi possível carregar ${this.config().title}.`);
          this.loadErrorMessage.set(parsed.message);
          this.loadErrorTraceId.set(parsed.traceId);
          return of<Row[] | null>(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((items) => {
        if (items !== null) {
          this.rows.set(Array.isArray(items) ? items : []);
        }
      });
  }

  rowId(row: Row): string | number | null {
    const val = row[this.config().idKey];
    return typeof val === 'string' || typeof val === 'number' ? val : null;
  }

  rowLabel(row: Row): string {
    return entityRowLabel(row, this.rowId(row));
  }

  isStatusColumn(key: string): boolean {
    return key === 'status' || key === 'exibir';
  }

  isGlobalRow(row: Row): boolean {
    return isGlobalCatalogRow(this.entityKey(), row);
  }

  isActive(row: Row): boolean {
    return Number(row[entityStatusKey(this.entityKey())] ?? 1) !== 0;
  }

  canEditRow(row: Row): boolean {
    return this.canEdit() && canManageEntityRow(this.entityKey(), row, this.session.roles());
  }

  canDisableRow(row: Row): boolean {
    return (
      this.canDisable() &&
      this.isActive(row) &&
      canManageEntityRow(this.entityKey(), row, this.session.roles())
    );
  }

  formatCell(row: Row, key: string): string {
    const col = this.config().columns.find((c) => c.key === key);
    const val = getNestedValue(row, key);
    if (col?.format === 'currency') return currency(val);
    if (col?.format === 'date') return date(val);
    return String(val ?? '-');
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
    this.page.set(1);
    this.persistState();
  }

  goToNew(): void {
    if (!this.canCreate()) return;
    this.persistState(false);
    void this.router.navigate([entityBasePath(this.entityKey()), 'new']);
  }

  goToDetail(row: Row): void {
    const id = this.rowId(row);
    if (id === null) return;
    this.persistState(false);
    void this.router.navigate([entityBasePath(this.entityKey()), id]);
  }

  goToEdit(row: Row): void {
    const id = this.rowId(row);
    if (id === null || !this.canEditRow(row)) return;
    this.persistState(false);
    void this.router.navigate([entityBasePath(this.entityKey()), id, 'edit']);
  }

  async confirmDeactivate(row: Row): Promise<void> {
    const id = this.rowId(row);
    const deactivatePath = this.config().deactivatePath;
    if (id === null || !deactivatePath || !this.canDisableRow(row)) return;

    const label = this.rowLabel(row);
    const confirmed = await this.dialog.confirm({
      title: 'Desativar registro?',
      message: `Desativar "${label}"? O registro permanecerá no histórico e em referências já vinculadas.`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    const statusField = entityStatusKey(this.entityKey());
    this.busyId.set(id);
    this.api
      .patch<Row>(deactivatePath(id))
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busyId.set(null))
      )
      .subscribe({
        next: (updated) => {
          this.rows.update((items) =>
            items.map((item) =>
              this.rowId(item) === id
                ? { ...item, ...updated, [statusField]: updated?.[statusField] ?? 0 }
                : item
            )
          );
          this.toast.success(`"${label}" desativado.`);
          this.load({ refresh: true });
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o registro.').message);
        }
      });
  }

  private resolveListEndpoint(): string {
    if (this.entityKey() === 'expenseTypes') {
      return '/api/despesas/tipos?somenteAtivos=false';
    }
    return this.config().endpoint;
  }

  private hydrateInitialState(): void {
    const defaults = entityListDefaults(this.entityKey());
    const query = this.route.snapshot?.queryParams ?? {};
    if (hasAnyCrudQueryParam(query)) {
      const parsed = parseCrudQueryParams(query, defaults);
      this.applyState(parsed);
      saveCrudListState(this.entityKey(), parsed, resolveAuthUserScope(this.auth));
      return;
    }
    const stored = loadCrudListState(this.entityKey(), resolveAuthUserScope(this.auth));
    if (stored) {
      this.applyState({
        q: stored.q ?? '',
        status: stored.status ?? 'all',
        extra: {},
        sortKey: stored.sortKey ?? defaults.sortKey,
        sortDir: stored.sortDir ?? defaults.sortDir,
        page: stored.page ?? 1,
        pageSize: stored.pageSize ?? defaults.pageSize
      });
      return;
    }
    this.applyState({
      q: '',
      status: defaults.status,
      extra: {},
      sortKey: defaults.sortKey,
      sortDir: defaults.sortDir,
      page: 1,
      pageSize: defaults.pageSize
    });
  }

  private applyState(state: CrudListState): void {
    this.search.set(state.q);
    this.statusFilter.set(state.status);
    this.sortKey.set(state.sortKey);
    this.sortDir.set(state.sortDir);
    this.page.set(state.page);
    this.pageSize.set(state.pageSize);
  }

  private currentState(): CrudListState {
    return {
      q: this.search(),
      status: this.statusFilter(),
      extra: {},
      sortKey: this.sortKey(),
      sortDir: this.sortDir(),
      page: this.page(),
      pageSize: this.pageSize()
    };
  }

  private persistState(syncUrl = true): void {
    const defaults = entityListDefaults(this.entityKey());
    const state = this.currentState();
    saveCrudListState(this.entityKey(), state, resolveAuthUserScope(this.auth));
    if (!syncUrl) return;
    this.syncingUrl = true;
    void this.router
      .navigate([], {
        relativeTo: this.route,
        queryParams: crudStateToQueryParams(state, defaults),
        replaceUrl: true
      })
      .finally(() => {
        this.syncingUrl = false;
      });
  }
}
