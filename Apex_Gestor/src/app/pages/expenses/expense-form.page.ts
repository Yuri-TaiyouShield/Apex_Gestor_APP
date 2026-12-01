import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonContent, IonIcon } from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { buildDespesaPayload } from '../../core/entity-payload';
import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  minNumberValidator,
  nonBlankValidator,
  readControlError
} from '../../core/form-validators';
import {
  CentroCustoResponse,
  Despesa,
  PlanoContasResponse,
  TipoDespesa
} from '../../core/models';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexErrorSummaryComponent,
  ApexFormActionsComponent,
  ApexFormSectionComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import {
  EXPENSE_LIST_DEFAULTS,
  expenseStateLabel,
  expenseStateTone,
  resolveExpenseState,
  todayLocalIsoDate
} from './expenses.constants';

@Component({
  selector: 'app-expense-form',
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
      <main class="page expense-form-page">
        <apex-page-header
          kicker="Financeiro e Contas a Pagar"
          [title]="isEdit() ? 'Editar despesa' : 'Nova despesa'"
          [subtitle]="isEdit() ? 'Atualize descrição, datas, valor e classificação gerencial.' : 'Preencha vencimento, competência e enquadramento financeiro.'"
          [breadcrumbs]="breadcrumbs()"
        >
          @if (loadedExpense(); as current) {
            <apex-status-badge [tone]="stateTone(current)">
              {{ stateLabel(current) }}
            </apex-status-badge>
          }
        </apex-page-header>

        @if (loadingRecord()) {
          <section class="toolbar-card apex-skeleton-card" aria-busy="true">
            <apex-skeleton height="22px" width="40%" />
            <apex-skeleton height="40px" width="100%" />
          </section>
        } @else {
          @if (lockedRecord()) {
            <div class="apex-banner is-warning" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Lançamento fechado para edição</strong>
                <p>Despesas pagas ou canceladas permanecem bloqueadas para preservar a integridade contábil e a trilha de auditoria.</p>
              </div>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar a despesa"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form" (ngSubmit)="save(false)" class="apex-form-stack" novalidate>
            <apex-form-section step="1" title="Dados da obrigação e datas" description="Descrição, valor nominal e datas de vencimento, competência e emissão." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="descricao">Descrição <span class="apex-field-req">*</span></label>
                <input id="descricao" type="text" maxlength="255" class="apex-field-control" formControlName="descricao" [class.is-invalid]="hasError(form.controls.descricao)" />
                @if (controlError(form.controls.descricao); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="valor">Valor (R$) <span class="apex-field-req">*</span></label>
                <input id="valor" type="number" step="0.01" min="0.01" class="apex-field-control" formControlName="valor" [class.is-invalid]="hasError(form.controls.valor)" />
                @if (controlError(form.controls.valor); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="dataVencimento">Data de vencimento <span class="apex-field-req">*</span></label>
                <input id="dataVencimento" type="date" class="apex-field-control" formControlName="dataVencimento" [class.is-invalid]="hasError(form.controls.dataVencimento)" />
                @if (controlError(form.controls.dataVencimento); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="dataCompetencia">Data de competência</label>
                <input id="dataCompetencia" type="date" class="apex-field-control" formControlName="dataCompetencia" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="dataEmissao">Data de emissão</label>
                <input id="dataEmissao" type="date" class="apex-field-control" formControlName="dataEmissao" />
              </div>
            </apex-form-section>

            <apex-form-section step="2" title="Classificação gerencial" description="Enquadramento por tipo de despesa, plano de contas DRE e centro de custo." [columns]="3">
              <div class="apex-field-group">
                <label class="apex-field-label" for="tipoDespesaId">Tipo de despesa</label>
                <select id="tipoDespesaId" class="apex-field-control" formControlName="tipoDespesaId">
                  <option [ngValue]="null">Padrão (Despesas Gerais)</option>
                  @for (tipo of expenseTypes(); track tipo.idTipoDespesa) {
                    <option [ngValue]="tipo.idTipoDespesa">{{ tipo.nome }}</option>
                  }
                </select>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="planoContaId">Plano de contas gerencial</label>
                <select id="planoContaId" class="apex-field-control" formControlName="planoContaId">
                  <option [ngValue]="null">Classificação automática</option>
                  @for (conta of accounts(); track conta.idPlanoConta) {
                    <option [ngValue]="conta.idPlanoConta">{{ conta.codigo }} · {{ conta.nome }}</option>
                  }
                </select>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="centroCustoId">Centro de custo</label>
                <select id="centroCustoId" class="apex-field-control" formControlName="centroCustoId">
                  <option [ngValue]="null">Não informado</option>
                  @for (cc of costCenters(); track cc.idCentroCusto) {
                    <option [ngValue]="cc.idCentroCusto">{{ cc.codigo }} · {{ cc.nome }}</option>
                  }
                </select>
              </div>
            </apex-form-section>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar despesa'"
              [saveAndContinueLabel]="isEdit() ? null : 'Salvar e continuar'"
              [loading]="saving()"
              [disabled]="lockedRecord()"
              (submitted)="save(false)"
              (saveAndContinue)="save(true)"
              (cancelled)="cancel()"
            />
          </form>
        }
      </main>
    </ion-content>
  `,
  styles: [`.expense-form-page { display: grid; gap: 16px; }`]
})
export class ExpenseFormPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly expenseId = signal<number | null>(null);
  readonly isEdit = computed(() => this.expenseId() !== null);
  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly loadedExpense = signal<Despesa | null>(null);
  readonly lockedRecord = computed(() => {
    const exp = this.loadedExpense();
    return Boolean(exp && (exp.status === 0 || exp.dataPagamento));
  });

  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly expenseTypes = signal<TipoDespesa[]>([]);
  readonly accounts = signal<PlanoContasResponse[]>([]);
  readonly costCenters = signal<CentroCustoResponse[]>([]);

  readonly form = this.fb.group({
    descricao: this.fb.nonNullable.control('', [nonBlankValidator()]),
    valor: this.fb.control<number | null>(null, [Validators.required, minNumberValidator(0.01, 'Valor mínimo é 0,01')]),
    dataVencimento: this.fb.nonNullable.control(todayLocalIsoDate(), [nonBlankValidator()]),
    dataCompetencia: this.fb.nonNullable.control(todayLocalIsoDate()),
    dataEmissao: this.fb.nonNullable.control(todayLocalIsoDate()),
    tipoDespesaId: this.fb.control<number | null>(null),
    planoContaId: this.fb.control<number | null>(null),
    centroCustoId: this.fb.control<number | null>(null)
  });

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: 'Despesas', link: '/expenses' }
    ];
    if (this.isEdit()) {
      base.push({
        label: this.loadedExpense()?.descricao?.trim() || `#${this.expenseId()}`,
        link: `/expenses/${this.expenseId()}`
      });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Nova despesa' });
    }
    return base;
  });

  constructor() {
    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(id) && id > 0) {
      this.expenseId.set(Math.trunc(id));
      this.loadDependenciesAndRecord(Math.trunc(id));
    } else {
      this.loadDependencies();
    }
  }

  hasError(control: AbstractControl): boolean {
    return control.invalid && (control.touched || this.submittedAttempt());
  }

  controlError(control: AbstractControl): string | null {
    return readControlError(control, this.submittedAttempt());
  }

  stateLabel(row: Despesa): string {
    return expenseStateLabel(resolveExpenseState(row));
  }

  stateTone(row: Despesa) {
    return expenseStateTone(resolveExpenseState(row));
  }

  save(continueCreating: boolean): void {
    if (this.saving() || this.lockedRecord()) return;

    this.submittedAttempt.set(true);
    clearServerFieldErrors(this.form);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.form.markAllAsTouched();
    this.form.updateValueAndValidity();

    if (this.form.invalid) {
      this.errorMessage.set('Preencha os campos obrigatórios destacados antes de salvar.');
      return;
    }

    const raw = this.form.getRawValue();
    const payload = buildDespesaPayload({
      ...raw,
      valor: raw.valor ?? 0,
      tipoDespesaId: raw.tipoDespesaId ?? undefined,
      planoContaId: raw.planoContaId ?? undefined,
      centroCustoId: raw.centroCustoId ?? undefined
    });

    this.saving.set(true);
    const request$ = this.isEdit()
      ? this.api.update<Despesa>('/api/despesas', this.expenseId()!, payload)
      : this.api.create<Despesa>('/api/despesas', payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          this.form.markAsPristine();
          const label = saved?.descricao || raw.descricao;
          this.toast.success(
            this.isEdit()
              ? `Despesa "${label}" atualizada com sucesso.`
              : `Despesa "${label}" lançada com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const queryParams = readCrudReturnQueryParams(
            'expenses',
            resolveAuthUserScope(this.auth),
            EXPENSE_LIST_DEFAULTS,
            { resetPage: !this.isEdit() }
          );
          void this.router.navigate(['/expenses'], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar a despesa.');
          this.errorMessage.set(parsed.message);
          this.errorDetails.set(flattenApiErrorMessages(parsed).filter((m) => m !== parsed.message));
          this.errorTraceId.set(parsed.traceId);
          applyServerFieldErrors(this.form, parsed.fieldErrors);
        }
      });
  }

  async cancel(): Promise<void> {
    if (this.form.dirty && !this.saving() && !this.lockedRecord()) {
      const discard = await this.dialog.confirm({
        title: 'Descartar alterações?',
        message: 'Existem alterações não salvas nesta despesa. Deseja realmente sair?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) return;
    }

    const queryParams = readCrudReturnQueryParams(
      'expenses',
      resolveAuthUserScope(this.auth),
      EXPENSE_LIST_DEFAULTS
    );
    void this.router.navigate(['/expenses'], { queryParams });
  }

  private loadDependencies(): void {
    forkJoin({
      tipos: this.api.list<TipoDespesa>('/api/despesas/tipos?somenteAtivos=true').pipe(catchError(() => of([]))),
      contas: this.api.listPlanoContas(true).pipe(catchError(() => of([]))),
      centros: this.api.listCentrosCusto(true).pipe(catchError(() => of([])))
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ tipos, contas, centros }) => {
        this.expenseTypes.set(tipos.filter((t) => t.status !== 0));
        this.accounts.set(contas.filter((c) => c.aceitaLancamento !== false));
        this.costCenters.set(centros);
      });
  }

  private loadDependenciesAndRecord(id: number): void {
    this.loadingRecord.set(true);
    forkJoin({
      tipos: this.api.list<TipoDespesa>('/api/despesas/tipos?somenteAtivos=false').pipe(catchError(() => of([]))),
      contas: this.api.listPlanoContas(false).pipe(catchError(() => of([]))),
      centros: this.api.listCentrosCusto(false).pipe(catchError(() => of([]))),
      expense: this.api.getById<Despesa>('/api/despesas', id)
    })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: ({ tipos, contas, centros, expense }) => {
          const tipoId = expense.tipoDespesa?.idTipoDespesa ?? expense.tipoDespesaId ?? null;
          const visibleTypes = tipos.filter((t) => t.status !== 0 || t.idTipoDespesa === tipoId);
          if (tipoId && !visibleTypes.some((t) => t.idTipoDespesa === tipoId)) {
            visibleTypes.unshift({
              idTipoDespesa: tipoId,
              nome: expense.tipoDespesa?.nome ?? expense.tipoDespesaNome ?? `Tipo #${tipoId}`,
              status: 1
            });
          }

          this.expenseTypes.set(visibleTypes);
          this.accounts.set(
            contas.filter((c) => (c.aceitaLancamento !== false && c.ativo !== false) || c.idPlanoConta === expense.planoContaId)
          );
          this.costCenters.set(
            centros.filter((c) => c.ativo !== false || c.idCentroCusto === expense.centroCustoId)
          );

          this.loadedExpense.set(expense);
          this.form.patchValue({
            descricao: expense.descricao ?? '',
            valor: expense.valor ?? null,
            dataVencimento: expense.dataVencimento?.slice(0, 10) ?? todayLocalIsoDate(),
            dataCompetencia: expense.dataCompetencia?.slice(0, 10) ?? '',
            dataEmissao: expense.dataEmissao?.slice(0, 10) ?? '',
            tipoDespesaId: tipoId,
            planoContaId: expense.planoContaId ?? null,
            centroCustoId: expense.centroCustoId ?? null
          });

          if (expense.status === 0 || expense.dataPagamento) {
            this.form.disable({ emitEvent: false });
          }
          this.form.markAsPristine();
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar a despesa.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  private resetForNextEntry(): void {
    const today = todayLocalIsoDate();
    this.submittedAttempt.set(false);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.form.reset({
      dataVencimento: today,
      dataCompetencia: today,
      dataEmissao: today,
      tipoDespesaId: null,
      planoContaId: null,
      centroCustoId: null
    });
    this.form.markAsPristine();
    this.form.markAsUntouched();
  }
}
