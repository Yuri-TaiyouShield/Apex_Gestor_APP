import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonContent } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../core/crud-list-state';
import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  minNumberValidator,
  nonBlankValidator,
  readControlError
} from '../core/form-validators';
import { CondicaoPagamento } from '../core/models';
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
  PAYMENT_CONDITION_LIST_DEFAULTS,
  PAYMENT_CONDITION_TYPES
} from './payment-conditions.constants';

@Component({
  selector: 'app-payment-condition-form',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    IonContent,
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
      <main class="page payment-condition-form-page">
        <apex-page-header
          kicker="Financeiro e PDV"
          [title]="isEdit() ? 'Editar condição de pagamento' : 'Nova condição de pagamento'"
          subtitle="Defina parcelas, prazo em dias, fator percentual e restrições operacionais."
          [breadcrumbs]="breadcrumbs()"
        >
          @if (isEdit()) {
            <apex-status-badge [tone]="form.controls.status.value === 0 ? 'neutral' : 'success'">
              {{ form.controls.status.value === 0 ? 'Inativa' : 'Ativa' }}
            </apex-status-badge>
          }
        </apex-page-header>

        @if (loadingRecord()) {
          <section class="toolbar-card apex-skeleton-card" aria-busy="true">
            <apex-skeleton height="22px" width="40%" />
            <apex-skeleton height="40px" width="100%" />
          </section>
        } @else {
          <apex-error-summary
            title="Não foi possível salvar a condição"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form" (ngSubmit)="save(false)" class="apex-form-stack" novalidate>
            <apex-form-section step="1" title="Identificação e modalidade" description="Nome comercial exibido no PDV e modalidade base." [columns]="3">
              <div class="apex-field-group">
                <label class="apex-field-label" for="nome">Nome <span class="apex-field-req">*</span></label>
                <input id="nome" type="text" maxlength="100" class="apex-field-control" formControlName="nome" [class.is-invalid]="hasError(form.controls.nome)" />
                @if (controlError(form.controls.nome); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="tipoPagamento">Modalidade <span class="apex-field-req">*</span></label>
                <select id="tipoPagamento" class="apex-field-control" formControlName="tipoPagamento">
                  @for (opt of paymentTypes; track opt.value) {
                    <option [value]="opt.value">{{ opt.label }}</option>
                  }
                </select>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="status">Status</label>
                <select id="status" class="apex-field-control" formControlName="status">
                  <option [ngValue]="1">Ativa</option>
                  @if (isEdit()) {
                    <option [ngValue]="0">Inativa</option>
                  }
                </select>
                @if (!isEdit()) {
                  <small class="apex-field-hint">Novas condições iniciam ativas.</small>
                }
              </div>
            </apex-form-section>

            <apex-form-section step="2" title="Regras de parcelamento" description="Quantidade de parcelas, carência ou prazo médio e percentual." [columns]="3">
              <div class="apex-field-group">
                <label class="apex-field-label" for="quantidadeParcelas">Parcelas <span class="apex-field-req">*</span></label>
                <input id="quantidadeParcelas" type="number" step="1" min="1" class="apex-field-control" formControlName="quantidadeParcelas" [class.is-invalid]="hasError(form.controls.quantidadeParcelas)" />
                @if (controlError(form.controls.quantidadeParcelas); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="prazoDias">Prazo (dias) <span class="apex-field-req">*</span></label>
                <input id="prazoDias" type="number" step="1" min="0" class="apex-field-control" formControlName="prazoDias" [class.is-invalid]="hasError(form.controls.prazoDias)" />
                @if (controlError(form.controls.prazoDias); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="percentual">Percentual (%) <span class="apex-field-req">*</span></label>
                <input id="percentual" type="number" step="0.01" min="0" class="apex-field-control" formControlName="percentual" [class.is-invalid]="hasError(form.controls.percentual)" />
                @if (controlError(form.controls.percentual); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group" style="grid-column: 1 / -1;">
                <label class="apex-field-label" for="restricoes">Restrições operacionais</label>
                <input id="restricoes" type="text" maxlength="255" class="apex-field-control" formControlName="restricoes" placeholder="Ex.: Somente acima de R$ 300,00 ou aprovação gerencial" />
              </div>
            </apex-form-section>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar condição'"
              [saveAndContinueLabel]="isEdit() ? null : 'Salvar e continuar'"
              [loading]="saving()"
              (submitted)="save(false)"
              (saveAndContinue)="save(true)"
              (cancelled)="cancel()"
            />
          </form>
        }
      </main>
    </ion-content>
  `,
  styles: [`.payment-condition-form-page { display: grid; gap: 16px; }`]
})
export class PaymentConditionFormPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly paymentTypes = PAYMENT_CONDITION_TYPES;
  readonly conditionId = signal<number | null>(null);
  readonly isEdit = computed(() => this.conditionId() !== null);
  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly loadedName = signal('');
  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly form = this.fb.group({
    nome: this.fb.nonNullable.control('', [nonBlankValidator()]),
    tipoPagamento: this.fb.nonNullable.control('DINHEIRO', [nonBlankValidator()]),
    quantidadeParcelas: this.fb.control<number | null>(1, [Validators.required, minNumberValidator(1, 'Mínimo 1 parcela')]),
    prazoDias: this.fb.control<number | null>(0, [Validators.required, minNumberValidator(0, 'Informe 0 ou mais')]),
    percentual: this.fb.control<number | null>(100, [Validators.required, minNumberValidator(0, 'Informe 0 ou mais')]),
    restricoes: this.fb.nonNullable.control(''),
    status: this.fb.nonNullable.control<number>(1)
  });

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: 'Condições de Pagamento', link: '/payment-conditions' }
    ];
    if (this.isEdit()) {
      base.push({ label: this.loadedName().trim() || `#${this.conditionId()}` });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Nova condição' });
    }
    return base;
  });

  constructor() {
    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(id) && id > 0) {
      this.conditionId.set(Math.trunc(id));
      this.loadExisting(Math.trunc(id));
    } else {
      this.form.controls.status.disable({ emitEvent: false });
    }
  }

  hasError(control: AbstractControl): boolean {
    return control.invalid && (control.touched || this.submittedAttempt());
  }

  controlError(control: AbstractControl): string | null {
    return readControlError(control, this.submittedAttempt());
  }

  save(continueCreating: boolean): void {
    if (this.saving()) return;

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
    const payload: Partial<CondicaoPagamento> = {
      nome: raw.nome.trim(),
      tipoPagamento: raw.tipoPagamento,
      quantidadeParcelas: Math.max(1, Math.trunc(Number(raw.quantidadeParcelas ?? 1))),
      prazoDias: Math.max(0, Math.trunc(Number(raw.prazoDias ?? 0))),
      percentual: Math.max(0, Number(raw.percentual ?? 100)),
      restricoes: raw.restricoes.trim() || undefined,
      status: Number(raw.status ?? 1)
    };

    this.saving.set(true);
    const request$ = this.isEdit()
      ? this.api.update<CondicaoPagamento>('/api/condicoes-pagamento', this.conditionId()!, payload)
      : this.api.create<CondicaoPagamento>('/api/condicoes-pagamento', payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          this.form.markAsPristine();
          const label = saved?.nome || raw.nome;
          this.toast.success(
            this.isEdit()
              ? `Condição "${label}" atualizada com sucesso.`
              : `Condição "${label}" cadastrada com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const queryParams = readCrudReturnQueryParams(
            'paymentConditions',
            resolveAuthUserScope(this.auth),
            PAYMENT_CONDITION_LIST_DEFAULTS,
            { resetPage: !this.isEdit() }
          );
          void this.router.navigate(['/payment-conditions'], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar a condição de pagamento.');
          this.errorMessage.set(parsed.message);
          this.errorDetails.set(flattenApiErrorMessages(parsed).filter((m) => m !== parsed.message));
          this.errorTraceId.set(parsed.traceId);
          applyServerFieldErrors(this.form, parsed.fieldErrors);
        }
      });
  }

  async cancel(): Promise<void> {
    if (this.form.dirty && !this.saving()) {
      const discard = await this.dialog.confirm({
        title: 'Descartar alterações?',
        message: 'Existem alterações não salvas nesta condição. Deseja realmente sair?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) return;
    }

    const queryParams = readCrudReturnQueryParams(
      'paymentConditions',
      resolveAuthUserScope(this.auth),
      PAYMENT_CONDITION_LIST_DEFAULTS
    );
    void this.router.navigate(['/payment-conditions'], { queryParams });
  }

  private loadExisting(id: number): void {
    this.loadingRecord.set(true);
    this.api
      .list<CondicaoPagamento>('/api/condicoes-pagamento')
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: (items) => {
          const match = items.find((c) => c.idCondicaoPagamento === id);
          if (!match) {
            this.errorMessage.set('Condição de pagamento não encontrada.');
            return;
          }
          this.loadedName.set(match.nome ?? '');
          this.form.patchValue({
            nome: match.nome ?? '',
            tipoPagamento: match.tipoPagamento ?? 'DINHEIRO',
            quantidadeParcelas: match.quantidadeParcelas ?? 1,
            prazoDias: match.prazoDias ?? 0,
            percentual: match.percentual ?? 100,
            restricoes: match.restricoes ?? '',
            status: match.status ?? 1
          });
          this.form.markAsPristine();
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar a condição.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  private resetForNextEntry(): void {
    this.submittedAttempt.set(false);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.form.reset({
      tipoPagamento: 'DINHEIRO',
      quantidadeParcelas: 1,
      prazoDias: 0,
      percentual: 100,
      status: 1
    });
    this.form.controls.status.disable({ emitEvent: false });
    this.form.markAsPristine();
    this.form.markAsUntouched();
  }
}
