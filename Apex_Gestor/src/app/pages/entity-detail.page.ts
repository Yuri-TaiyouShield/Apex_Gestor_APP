import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../core/crud-list-state';
import { ENTITY_CONFIGS } from '../core/entity-config';
import { EntityConfig, Menu } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { currency, date, getNestedValue } from '../core/view-utils';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../shared/ui';
import {
  TIER_B_ROLE_POLICIES,
  canManageEntityRow,
  entityBasePath,
  entityListDefaults,
  entityRowLabel,
  entityStatusKey
} from './entity-crud.constants';

type Row = Record<string, unknown>;

@Component({
  selector: 'app-entity-detail',
  standalone: true,
  imports: [
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page entity-detail-page">
        <apex-page-header
          kicker="Configurações e Cadastros"
          [title]="headerTitle()"
          [subtitle]="config().subtitle"
          [breadcrumbs]="breadcrumbs()"
        >
          <ion-button fill="outline" type="button" (click)="goBack()">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Voltar à listagem
          </ion-button>

          @if (record(); as item) {
            @if (canEditRow(item)) {
              <ion-button class="apex-btn-gradient" type="button" (click)="goToEdit()">
                <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                Editar
              </ion-button>
            }
            @if (canDisableRow(item)) {
              <ion-button fill="outline" color="danger" type="button" [disabled]="mutating()" (click)="deactivate(item)">
                <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                Desativar
              </ion-button>
            }
          }
        </apex-page-header>

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="38%" />
              <apex-skeleton height="18px" width="60%" />
            </ion-card-content>
          </ion-card>
        } @else if (errorMessage()) {
          <apex-error-summary title="Registro não disponível" [message]="errorMessage()" [traceId]="errorTraceId()" />
          <apex-empty-state icon="albums-outline" title="Não foi possível exibir este registro" description="Retorne à listagem para escolher outro item.">
            <ion-button fill="outline" type="button" (click)="goBack()">Voltar à listagem</ion-button>
          </apex-empty-state>
        } @else {
          @if (record(); as item) {
            <ion-card class="data-card">
              <ion-card-content class="apex-form-stack">
                <div class="apex-section-head">
                  <h2>Dados cadastrais</h2>
                  <apex-status-badge [tone]="isActive(item) ? 'success' : 'neutral'">
                    {{ isActive(item) ? 'Ativo' : 'Inativo' }}
                  </apex-status-badge>
                </div>
                <dl class="apex-spec-grid">
                  @for (column of config().columns; track column.key) {
                    <div>
                      <dt>{{ column.label }}</dt>
                      <dd>{{ formatValue(item, column.key, column.format) }}</dd>
                    </div>
                  }
                </dl>
              </ion-card-content>
            </ion-card>

            @if (entityKey() === 'profiles') {
              <ion-card class="data-card">
                <ion-card-content class="apex-form-stack">
                  <div class="apex-section-head">
                    <h2>Menus vinculados ao perfil</h2>
                  </div>

                  @if (canEditRow(item) && availableMenus().length > 0) {
                    <div class="menu-link-bar">
                      <select
                        class="apex-filter-select"
                        aria-label="Selecionar menu para vincular"
                        [(ngModel)]="selectedMenuId"
                      >
                        <option [ngValue]="null">Selecione um menu para vincular...</option>
                        @for (menu of availableMenus(); track menu.idMenu) {
                          <option [ngValue]="menu.idMenu">{{ menu.nome }} ({{ menu.link }})</option>
                        }
                      </select>
                      <ion-button type="button" class="apex-btn-gradient" [disabled]="!selectedMenuId || mutating()" (click)="linkMenu()">
                        <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                        Vincular menu
                      </ion-button>
                    </div>
                  }

                  @if (linkedMenus().length === 0) {
                    <p class="apex-field-hint">Nenhum menu explicitamente vinculado a este perfil.</p>
                  } @else {
                    <div class="linked-menus-grid">
                      @for (menu of linkedMenus(); track menu.idMenu) {
                        <div class="linked-menu-chip">
                          <div>
                            <strong>{{ menu.nome }}</strong>
                            <small class="apex-mono">{{ menu.link }}</small>
                          </div>
                          @if (canEditRow(item) && menu.idMenu) {
                            <ion-button fill="clear" size="small" color="danger" [disabled]="mutating()" (click)="unlinkMenu(menu.idMenu)">
                              Remover
                            </ion-button>
                          }
                        </div>
                      }
                    </div>
                  }
                </ion-card-content>
              </ion-card>
            }
          }
        }
      </main>
    </ion-content>
  `,
  styles: [`
    .entity-detail-page { display: grid; gap: 16px; }
    .menu-link-bar { align-items: center; display: flex; flex-wrap: wrap; gap: 10px; }
    .linked-menus-grid { display: grid; gap: 10px; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); }
    .linked-menu-chip {
      align-items: center;
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      display: flex;
      justify-content: space-between;
      padding: 10px 12px;
    }
    .linked-menu-chip small { color: var(--apex-text-muted); display: block; font-size: 0.78rem; }
  `]
})
export class EntityDetailPage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly entityKey = signal('categories');
  readonly recordId = signal<number | null>(null);
  readonly config = computed<EntityConfig>(
    () => ENTITY_CONFIGS[this.entityKey()] ?? ENTITY_CONFIGS['categories']
  );

  readonly record = signal<Row | null>(null);
  readonly allMenus = signal<Menu[]>([]);
  readonly loading = signal(false);
  readonly mutating = signal(false);
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);
  selectedMenuId: number | null = null;

  readonly linkedMenus = computed<Menu[]>(() => {
    const rec = this.record();
    const raw = rec?.['menus'];
    return Array.isArray(raw) ? (raw as Menu[]) : [];
  });

  readonly availableMenus = computed(() => {
    const linkedIds = new Set(this.linkedMenus().map((m) => m.idMenu));
    return this.allMenus().filter((m) => m.idMenu && !linkedIds.has(m.idMenu));
  });

  readonly headerTitle = computed(() => {
    const rec = this.record();
    return rec ? entityRowLabel(rec, this.recordId()) : `Detalhes · ${this.config().title}`;
  });

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: this.config().title, link: entityBasePath(this.entityKey()) },
    { label: this.headerTitle() }
  ]);

  constructor() {
    const key = String(this.route.snapshot?.data?.['entity'] ?? 'categories');
    this.entityKey.set(key);
    const id = Number(this.route.snapshot?.paramMap?.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.errorMessage.set('Identificador de registro inválido.');
      return;
    }
    this.recordId.set(Math.trunc(id));
    this.load(Math.trunc(id));
  }

  isActive(row: Row): boolean {
    return Number(row[entityStatusKey(this.entityKey())] ?? 1) !== 0;
  }

  canEditRow(row: Row): boolean {
    const policy = TIER_B_ROLE_POLICIES[this.entityKey()];
    return Boolean(
      policy &&
      this.session.hasAnyRole(policy.edit) &&
      canManageEntityRow(this.entityKey(), row, this.session.roles())
    );
  }

  canDisableRow(row: Row): boolean {
    const policy = TIER_B_ROLE_POLICIES[this.entityKey()];
    return Boolean(
      this.config().deactivatePath &&
      policy &&
      policy.disable.length > 0 &&
      this.session.hasAnyRole(policy.disable) &&
      this.isActive(row) &&
      canManageEntityRow(this.entityKey(), row, this.session.roles())
    );
  }

  formatValue(row: Row, key: string, format?: string): string {
    if (key === 'status' || key === 'exibir' || format === 'status') {
      return this.isActive(row) ? 'Ativo' : 'Inativo';
    }
    const val = getNestedValue(row, key);
    if (format === 'currency') return currency(val);
    if (format === 'date') return date(val);
    return String(val ?? '-');
  }

  goBack(): void {
    const key = this.entityKey();
    const queryParams = readCrudReturnQueryParams(key, resolveAuthUserScope(this.auth), entityListDefaults(key));
    void this.router.navigate([entityBasePath(key)], { queryParams });
  }

  goToEdit(): void {
    const rec = this.record();
    const id = this.recordId();
    if (!rec || !id || !this.canEditRow(rec)) return;
    void this.router.navigate([entityBasePath(this.entityKey()), id, 'edit']);
  }

  async deactivate(row: Row): Promise<void> {
    const id = this.recordId();
    const deactivatePath = this.config().deactivatePath;
    if (!id || !deactivatePath || !this.canDisableRow(row)) return;

    const confirmed = await this.dialog.confirm({
      title: 'Desativar registro?',
      message: `Desativar "${entityRowLabel(row, id)}"?`,
      confirmLabel: 'Desativar',
      cancelLabel: 'Cancelar',
      tone: 'danger'
    });
    if (!confirmed) return;

    const statusField = entityStatusKey(this.entityKey());
    this.mutating.set(true);
    this.api
      .patch<Row>(deactivatePath(id))
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.record.set({ ...row, ...updated, [statusField]: updated?.[statusField] ?? 0 });
          this.toast.success('Registro desativado.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desativar o registro.').message);
        }
      });
  }

  linkMenu(): void {
    const perfilId = this.recordId();
    if (!perfilId || !this.selectedMenuId) return;
    this.mutating.set(true);
    this.api
      .create<Row>(`/api/perfis/${perfilId}/menus/${this.selectedMenuId}`, {})
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.record.set(updated);
          this.selectedMenuId = null;
          this.toast.success('Menu vinculado ao perfil.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível vincular o menu.').message);
        }
      });
  }

  unlinkMenu(menuId: number): void {
    const perfilId = this.recordId();
    if (!perfilId) return;
    this.mutating.set(true);
    this.api
      .delete<Row>(`/api/perfis/${perfilId}/menus/${menuId}`)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.mutating.set(false))
      )
      .subscribe({
        next: (updated) => {
          this.record.set(updated);
          this.toast.success('Menu desvinculado do perfil.');
        },
        error: (err: unknown) => {
          this.toast.danger(parseApiError(err, 'Não foi possível desvincular o menu.').message);
        }
      });
  }

  private load(id: number): void {
    this.loading.set(true);
    const key = this.entityKey();
    const record$ =
      key === 'expenseTypes'
        ? this.api.list<Row>('/api/despesas/tipos?somenteAtivos=false')
        : this.api.getById<Row>(this.config().endpoint, id);

    forkJoin({
      record: record$,
      menus: key === 'profiles' ? this.api.list<Menu>('/api/menus').pipe(catchError(() => of([] as Menu[]))) : of([] as Menu[])
    })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false))
      )
      .subscribe({
        next: ({ record, menus }) => {
          const item = Array.isArray(record)
            ? record.find((entry) => Number(entry[this.config().idKey]) === id) ?? null
            : record;
          if (!item) {
            this.errorMessage.set('Registro não encontrado.');
            return;
          }
          this.record.set(item);
          this.allMenus.set(menus);
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o registro.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }
}
