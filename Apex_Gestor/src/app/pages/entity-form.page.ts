import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormControl, FormGroup, ReactiveFormsModule, ValidatorFn } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonContent, IonIcon } from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../core/crud-list-state';
import { ENTITY_CONFIGS } from '../core/entity-config';
import { normalizeEntityPayload } from '../core/entity-payload';
import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  minNumberValidator,
  nonBlankValidator,
  readControlError
} from '../core/form-validators';
import { CentroCustoResponse, EntityConfig, EntityField, PlanoContasResponse } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexErrorSummaryComponent,
  ApexFormActionsComponent,
  ApexFormSectionComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../shared/ui';
import {
  canManageEntityRow,
  entityBasePath,
  entityListDefaults,
  entityRowLabel,
  entityStatusKey,
  isGlobalCatalogRow
} from './entity-crud.constants';

@Component({
  selector: 'app-entity-form',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    IonContent,
    IonIcon,
    ApexErrorSummaryComponent,
    ApexFormActionsComponent,
    ApexFormSectionComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page entity-form-page">
        <apex-page-header
          kicker="Configurações e Cadastros"
          [title]="pageTitle()"
          [subtitle]="config().subtitle"
          [breadcrumbs]="breadcrumbs()"
        >
          @if (isEdit()) {
            <apex-status-badge [tone]="statusControlValue() === 0 ? 'neutral' : 'success'">
              {{ statusControlValue() === 0 ? 'Inativo' : 'Ativo' }}
            </apex-status-badge>
          }
        </apex-page-header>

        @if (loadingRecord()) {
          <section class="toolbar-card apex-skeleton-card" aria-busy="true">
            <apex-skeleton height="22px" width="40%" />
            <apex-skeleton height="40px" width="100%" />
          </section>
        } @else {
          @if (lockedReason()) {
            <div class="apex-banner is-warning" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Registro protegido para alteração</strong>
                <p>{{ lockedReason() }}</p>
              </div>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar o registro"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form()" (ngSubmit)="save(false)" class="apex-form-stack" novalidate>
            <apex-form-section step="1" title="Dados principais" description="Informações essenciais do cadastro." [columns]="2">
              @for (field of config().fields; track field.key) {
                <div class="apex-field-group">
                  <label class="apex-field-label" [for]="field.key">
                    {{ field.label }}
                    @if (field.required) {
                      <span class="apex-field-req">*</span>
                    }
                  </label>

                  @if (field.key === 'exibir') {
                    <select [id]="field.key" class="apex-field-control" [formControlName]="field.key">
                      <option [ngValue]="1">Sim (Exibir no menu)</option>
                      <option [ngValue]="0">Não (Oculto)</option>
                    </select>
                  } @else {
                    <input
                      [id]="field.key"
                      [type]="field.type === 'number' ? 'number' : field.type === 'date' ? 'date' : 'text'"
                      [min]="field.type === 'number' ? '0' : null"
                      class="apex-field-control"
                      [formControlName]="field.key"
                      [placeholder]="field.placeholder || ''"
                      [class.is-invalid]="hasError(field.key)"
                    />
                  }

                  @if (controlError(field.key); as err) {
                    <span class="apex-field-error">{{ err }}</span>
                  }
                </div>
              }

              @if (entityKey() === 'expenseTypes') {
                <div class="apex-field-group">
                  <label class="apex-field-label" for="naturezaDespesa">Natureza da despesa</label>
                  <select id="naturezaDespesa" class="apex-field-control" formControlName="naturezaDespesa">
                    <option value="">Não classificada</option>
                    <option value="DESPESA_OPERACIONAL">Despesa Operacional</option>
                    <option value="CUSTO_FIXO">Custo Fixo</option>
                    <option value="CUSTO_VARIAVEL">Custo Variável</option>
                    <option value="DESPESA_FINANCEIRA">Despesa Financeira</option>
                    <option value="INVESTIMENTO">Investimento</option>
                  </select>
                </div>

                <div class="apex-field-group">
                  <label class="apex-field-label" for="planoContaId">Conta gerencial padrão</label>
                  <select id="planoContaId" class="apex-field-control" formControlName="planoContaId">
                    <option [ngValue]="null">Sem vínculo automático</option>
                    @for (conta of accounts(); track conta.idPlanoConta) {
                      <option [ngValue]="conta.idPlanoConta">{{ conta.codigo }} · {{ conta.nome }}</option>
                    }
                  </select>
                </div>

                <div class="apex-field-group">
                  <label class="apex-field-label" for="centroCustoId">Centro de custo padrão</label>
                  <select id="centroCustoId" class="apex-field-control" formControlName="centroCustoId">
                    <option [ngValue]="null">Sem centro padrão</option>
                    @for (cc of costCenters(); track cc.idCentroCusto) {
                      <option [ngValue]="cc.idCentroCusto">{{ cc.codigo }} · {{ cc.nome }}</option>
                    }
                  </select>
                </div>
              }

              @if (entityKey() !== 'menus') {
                <div class="apex-field-group">
                  <label class="apex-field-label" for="status">Status</label>
                  <select id="status" class="apex-field-control" formControlName="status">
                    <option [ngValue]="1">Ativo</option>
                    @if (canEditStatusInForm() || (isEdit() && statusControlValue() === 0)) {
                      <option [ngValue]="0">Inativo</option>
                    }
                  </select>
                  @if (!isEdit()) {
                    <small class="apex-field-hint">Novos registros iniciam ativos.</small>
                  } @else if (!canEditStatusInForm()) {
                    <small class="apex-field-hint">Inativação disponível diretamente na listagem ou página de detalhes.</small>
                  }
                </div>
              }
            </apex-form-section>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar registro'"
              [saveAndContinueLabel]="isEdit() ? null : 'Salvar e continuar'"
              [loading]="saving()"
              [disabled]="!!lockedReason()"
              (submitted)="save(false)"
              (saveAndContinue)="save(true)"
              (cancelled)="cancel()"
            />
          </form>
        }
      </main>
    </ion-content>
  `,
  styles: [`.entity-form-page { display: grid; gap: 16px; }`]
})
export class EntityFormPage {
  private readonly fb = inject(FormBuilder);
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
  readonly isEdit = computed(() => this.recordId() !== null);
  readonly canEditStatusInForm = computed(
    () => this.isEdit() && (this.entityKey() === 'expenseTypes' || this.entityKey() === 'profiles')
  );
  readonly config = computed<EntityConfig>(
    () => ENTITY_CONFIGS[this.entityKey()] ?? ENTITY_CONFIGS['categories']
  );

  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly loadedLabel = signal('');
  readonly lockedReason = signal('');
  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly accounts = signal<PlanoContasResponse[]>([]);
  readonly costCenters = signal<CentroCustoResponse[]>([]);
  readonly form = signal<FormGroup>(this.buildFormGroup(ENTITY_CONFIGS['categories'], 'categories'));

  readonly pageTitle = computed(() =>
    this.isEdit() ? `Editar ${this.config().title}` : `Novo registro · ${this.config().title}`
  );

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: this.config().title, link: entityBasePath(this.entityKey()) }
    ];
    if (this.isEdit()) {
      base.push({
        label: this.loadedLabel().trim() || `#${this.recordId()}`,
        link: `${entityBasePath(this.entityKey())}/${this.recordId()}`
      });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Novo registro' });
    }
    return base;
  });

  constructor() {
    const routeData = this.route.snapshot?.data ?? {};
    const key = String(routeData['entity'] ?? 'categories');
    this.entityKey.set(key);

    const cfg = ENTITY_CONFIGS[key] ?? ENTITY_CONFIGS['categories'];
    const group = this.buildFormGroup(cfg, key);
    this.form.set(group);

    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(id) && id > 0) {
      this.recordId.set(Math.trunc(id));
      this.loadExisting(Math.trunc(id));
    } else {
      group.get('status')?.disable({ emitEvent: false });
      this.loadExpenseTypeRefs();
    }
  }

  statusControlValue(): number {
    const key = entityStatusKey(this.entityKey());
    return Number(this.form().get(key)?.value ?? 1);
  }

  hasError(key: string): boolean {
    const ctrl = this.form().get(key);
    return Boolean(ctrl && ctrl.invalid && (ctrl.touched || this.submittedAttempt()));
  }

  controlError(key: string): string | null {
    const ctrl = this.form().get(key);
    return ctrl ? readControlError(ctrl, this.submittedAttempt()) : null;
  }

  save(continueCreating: boolean): void {
    if (this.saving() || this.lockedReason()) return;

    const currentForm = this.form();
    this.submittedAttempt.set(true);
    clearServerFieldErrors(currentForm);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    currentForm.markAllAsTouched();
    currentForm.updateValueAndValidity();

    if (currentForm.invalid) {
      this.errorMessage.set('Preencha os campos obrigatórios destacados antes de salvar.');
      return;
    }

    const raw = currentForm.getRawValue() as Record<string, unknown>;
    const payload = this.buildPayload(raw);

    this.saving.set(true);
    const endpoint = this.config().endpoint;
    const request$ = this.isEdit()
      ? this.api.update<Record<string, unknown>>(endpoint, this.recordId()!, payload)
      : this.api.create<Record<string, unknown>>(endpoint, payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          currentForm.markAsPristine();
          const label = entityRowLabel(saved ?? raw, this.recordId());
          this.toast.success(
            this.isEdit() ? `"${label}" atualizado com sucesso.` : `"${label}" cadastrado com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const key = this.entityKey();
          const queryParams = readCrudReturnQueryParams(
            key,
            resolveAuthUserScope(this.auth),
            entityListDefaults(key),
            { resetPage: !this.isEdit() }
          );
          void this.router.navigate([entityBasePath(key)], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar os dados.');
          this.errorMessage.set(parsed.message);
          this.errorDetails.set(flattenApiErrorMessages(parsed).filter((m) => m !== parsed.message));
          this.errorTraceId.set(parsed.traceId);
          applyServerFieldErrors(currentForm, parsed.fieldErrors);
        }
      });
  }

  async cancel(): Promise<void> {
    if (this.form().dirty && !this.saving() && !this.lockedReason()) {
      const discard = await this.dialog.confirm({
        title: 'Descartar alterações?',
        message: 'Existem alterações não salvas neste cadastro. Deseja realmente sair?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) return;
    }

    const key = this.entityKey();
    const queryParams = readCrudReturnQueryParams(
      key,
      resolveAuthUserScope(this.auth),
      entityListDefaults(key)
    );
    void this.router.navigate([entityBasePath(key)], { queryParams });
  }

  private buildFormGroup(config: EntityConfig, entityKey: string): FormGroup {
    const controls: Record<string, FormControl<unknown>> = {};
    for (const field of config.fields) {
      controls[field.key] = new FormControl<unknown>(
        this.defaultValueForField(field),
        this.validatorsForField(field)
      );
    }
    if (entityKey === 'expenseTypes') {
      controls['naturezaDespesa'] = new FormControl<unknown>('');
      controls['planoContaId'] = new FormControl<unknown>(null);
      controls['centroCustoId'] = new FormControl<unknown>(null);
    }
    if (entityKey !== 'menus') {
      controls['status'] = new FormControl<unknown>(1);
    }
    return this.fb.group(controls);
  }

  private defaultValueForField(field: EntityField): unknown {
    if (field.key === 'exibir') return 1;
    if (field.key === 'tipoPagamento') return 1;
    return field.type === 'number' ? null : '';
  }

  private validatorsForField(field: EntityField): ValidatorFn[] {
    const list: ValidatorFn[] = [];
    if (field.required) {
      list.push(field.type === 'number' ? minNumberValidator(0, 'Informe um número válido') : nonBlankValidator());
    }
    if (field.type === 'number') {
      list.push(minNumberValidator(0, 'Informe valor maior ou igual a zero'));
    }
    return list;
  }

  private buildPayload(raw: Record<string, unknown>): Record<string, unknown> {
    const key = this.entityKey();
    if (key === 'expenseTypes') {
      const payload: Record<string, unknown> = {
        nome: String(raw['nome'] ?? '').trim(),
        status: Number(raw['status'] ?? 1)
      };
      const nat = String(raw['naturezaDespesa'] ?? '').trim();
      if (nat) payload['naturezaDespesa'] = nat;
      if (raw['planoContaId']) payload['planoContaId'] = Number(raw['planoContaId']);
      if (raw['centroCustoId']) payload['centroCustoId'] = Number(raw['centroCustoId']);
      return payload;
    }

    const normalized = normalizeEntityPayload({ key }, raw, { isEdit: this.isEdit() });
    if (key === 'menus') {
      normalized['exibir'] = Number(raw['exibir'] ?? 1);
      delete normalized['status'];
    }
    return normalized;
  }

  private loadExpenseTypeRefs(): void {
    if (this.entityKey() !== 'expenseTypes') return;
    forkJoin({
      accounts: this.api.listPlanoContas(true).pipe(catchError(() => of([]))),
      centers: this.api.listCentrosCusto(true).pipe(catchError(() => of([])))
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ accounts, centers }) => {
        this.accounts.set(accounts.filter((a) => a.aceitaLancamento !== false));
        this.costCenters.set(centers);
      });
  }

  private loadExisting(id: number): void {
    this.loadingRecord.set(true);
    const key = this.entityKey();
    const record$ =
      key === 'expenseTypes'
        ? this.api.list<Record<string, unknown>>('/api/despesas/tipos?somenteAtivos=false')
        : this.api.getById<Record<string, unknown>>(this.config().endpoint, id);

    forkJoin({
      record: record$,
      accounts: key === 'expenseTypes' ? this.api.listPlanoContas(false).pipe(catchError(() => of([]))) : of([]),
      centers: key === 'expenseTypes' ? this.api.listCentrosCusto(false).pipe(catchError(() => of([]))) : of([])
    })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: ({ record, accounts, centers }) => {
          const item = Array.isArray(record)
            ? record.find((entry) => Number(entry[this.config().idKey]) === id)
            : record;
          if (!item) {
            this.errorMessage.set('Registro não encontrado.');
            return;
          }

          if (key === 'expenseTypes') {
            this.accounts.set(
              accounts.filter((a) => (a.aceitaLancamento !== false && a.ativo !== false) || a.idPlanoConta === item['planoContaId'])
            );
            this.costCenters.set(
              centers.filter((c) => c.ativo !== false || c.idCentroCusto === item['centroCustoId'])
            );
          }

          this.loadedLabel.set(entityRowLabel(item, id));
          this.form().patchValue(item);

          if (!canManageEntityRow(key, item, this.session.roles())) {
            const reason = isGlobalCatalogRow(key, item)
              ? 'Registros padrão do catálogo global não podem ser editados pela unidade.'
              : 'Somente proprietários ou SYSADMIN podem alterar perfis administrativos superiores.';
            this.lockedReason.set(reason);
            this.form().disable({ emitEvent: false });
          } else if (!this.canEditStatusInForm()) {
            this.form().get('status')?.disable({ emitEvent: false });
          }

          this.form().markAsPristine();
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o registro.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  private resetForNextEntry(): void {
    const key = this.entityKey();
    const cfg = this.config();
    const nextGroup = this.buildFormGroup(cfg, key);
    nextGroup.get('status')?.disable({ emitEvent: false });
    this.submittedAttempt.set(false);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.form.set(nextGroup);
  }
}
