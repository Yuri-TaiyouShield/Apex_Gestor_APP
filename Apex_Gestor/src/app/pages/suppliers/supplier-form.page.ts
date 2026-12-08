import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AbstractControl, FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { readCrudReturnQueryParams, resolveAuthUserScope } from '../../core/crud-list-state';
import { buildFornecedorPayload } from '../../core/entity-payload';
import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  cnpjValidator,
  createAddressFormGroup,
  nonBlankValidator,
  optionalEmailValidator,
  readControlError
} from '../../core/form-validators';
import { Fornecedor } from '../../core/models';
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
import { SUPPLIER_LIST_DEFAULTS } from './suppliers.constants';

@Component({
  selector: 'app-supplier-form',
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
      <main class="page supplier-form-page">
        <apex-page-header
          kicker="Compras e Suprimentos"
          [title]="isEdit() ? 'Editar fornecedor' : 'Novo fornecedor'"
          [subtitle]="isEdit() ? 'Atualize os dados fiscais, contatos e endereço.' : 'Preencha os dados cadastrais do fornecedor em seções.'"
          [breadcrumbs]="breadcrumbs()"
        >
          @if (isEdit()) {
            <apex-status-badge [tone]="form.controls.status.value === 0 ? 'neutral' : 'success'">
              {{ form.controls.status.value === 0 ? 'Inativo' : 'Ativo' }}
            </apex-status-badge>
          }
        </apex-page-header>

        @if (loadingRecord()) {
          <section class="toolbar-card apex-skeleton-card" aria-busy="true">
            <apex-skeleton height="22px" width="40%" />
            <apex-skeleton height="40px" width="100%" />
            <apex-skeleton height="40px" width="90%" />
          </section>
        } @else {
          @if (dadosMascarados()) {
            <div class="apex-banner is-info" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Dados sensíveis e bancários protegidos</strong>
                <p>Campos mascarados permanecem somente para leitura e serão preservados no servidor.</p>
              </div>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar o fornecedor"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form" (ngSubmit)="save(false)" class="apex-form-stack" novalidate>
            <apex-form-section step="1" title="Identificação e dados fiscais" description="Razão social, CNPJ e enquadramento tributário." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="razaoSocial">Razão social <span class="apex-field-req">*</span></label>
                <input id="razaoSocial" type="text" maxlength="100" class="apex-field-control" formControlName="razaoSocial" [class.is-invalid]="hasError(form.controls.razaoSocial)" />
                @if (controlError(form.controls.razaoSocial); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="nomeFantasia">Nome fantasia <span class="apex-field-req">*</span></label>
                <input id="nomeFantasia" type="text" maxlength="45" class="apex-field-control" formControlName="nomeFantasia" [class.is-invalid]="hasError(form.controls.nomeFantasia)" />
                @if (controlError(form.controls.nomeFantasia); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="cnpj">CNPJ <span class="apex-field-req">*</span></label>
                <input id="cnpj" type="text" maxlength="18" class="apex-field-control" formControlName="cnpj" placeholder="00.000.000/0001-00" [class.is-invalid]="hasError(form.controls.cnpj)" />
                @if (controlError(form.controls.cnpj); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="inscricaoEstadual">Inscrição Estadual</label>
                <input id="inscricaoEstadual" type="text" maxlength="20" class="apex-field-control" formControlName="inscricaoEstadual" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="situacaoFiscal">Situação fiscal</label>
                <input id="situacaoFiscal" type="text" maxlength="60" class="apex-field-control" formControlName="situacaoFiscal" placeholder="Ex.: Lucro Real, Simples Nacional" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="status">Status cadastral</label>
                <select id="status" class="apex-field-control" formControlName="status">
                  <option [ngValue]="1">Ativo</option>
                  @if (isEdit()) {
                    <option [ngValue]="0">Inativo</option>
                  }
                </select>
                @if (!isEdit()) {
                  <small class="apex-field-hint">Novos fornecedores iniciam ativos.</small>
                }
              </div>
            </apex-form-section>

            <apex-form-section step="2" title="Contatos comerciais" description="Telefone, WhatsApp e e-mail do fornecedor." [columns]="3">
              <div class="apex-field-group">
                <label class="apex-field-label" for="telefone">Telefone principal <span class="apex-field-req">*</span></label>
                <input id="telefone" type="tel" maxlength="15" class="apex-field-control" formControlName="telefone" [class.is-invalid]="hasError(form.controls.telefone)" />
                @if (controlError(form.controls.telefone); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="celular">Celular</label>
                <input id="celular" type="tel" maxlength="15" class="apex-field-control" formControlName="celular" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="email">E-mail</label>
                <input id="email" type="email" maxlength="120" class="apex-field-control" formControlName="email" [class.is-invalid]="hasError(form.controls.email)" />
                @if (controlError(form.controls.email); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>
            </apex-form-section>

            <apex-form-section step="3" title="Endereço" description="Endereço fiscal do fornecedor." [columns]="1">
              <div formGroupName="endereco" class="apex-address-grid">
                <div class="apex-field-group">
                  <label class="apex-field-label" for="cep">CEP <span class="apex-field-req">*</span></label>
                  <input id="cep" type="text" maxlength="9" class="apex-field-control" formControlName="cep" [class.is-invalid]="hasError(form.controls.endereco.controls.cep)" />
                  @if (controlError(form.controls.endereco.controls.cep); as err) {
                    <span class="apex-field-error">{{ err }}</span>
                  }
                </div>
                <div class="apex-field-group span-2">
                  <label class="apex-field-label" for="logradouro">Logradouro</label>
                  <input id="logradouro" type="text" maxlength="100" class="apex-field-control" formControlName="logradouro" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="numero">Número</label>
                  <input id="numero" type="text" maxlength="10" class="apex-field-control" formControlName="numero" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="complemento">Complemento</label>
                  <input id="complemento" type="text" maxlength="100" class="apex-field-control" formControlName="complemento" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="bairro">Bairro</label>
                  <input id="bairro" type="text" maxlength="100" class="apex-field-control" formControlName="bairro" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="cidade">Cidade</label>
                  <input id="cidade" type="text" maxlength="45" class="apex-field-control" formControlName="cidade" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="uf">UF</label>
                  <input id="uf" type="text" maxlength="2" class="apex-field-control" formControlName="uf" placeholder="SP" />
                </div>
                <div class="apex-field-group">
                  <label class="apex-field-label" for="estado">Estado</label>
                  <input id="estado" type="text" maxlength="45" class="apex-field-control" formControlName="estado" />
                </div>
              </div>
            </apex-form-section>

            <apex-form-section step="4" title="Condições comerciais e bancárias" description="Prazos de pagamento, dados para repasse e observações." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="condicoesPagamento">Condições de pagamento</label>
                <input id="condicoesPagamento" type="text" maxlength="255" class="apex-field-control" formControlName="condicoesPagamento" placeholder="Ex.: 28/56 dias ou boleto 30d" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="dadosBancarios">Dados bancários / PIX</label>
                <input id="dadosBancarios" type="text" maxlength="255" class="apex-field-control" formControlName="dadosBancarios" />
              </div>

              <div class="apex-field-group" style="grid-column: 1 / -1;">
                <label class="apex-field-label" for="observacoes">Observações</label>
                <textarea id="observacoes" rows="3" maxlength="500" class="apex-field-control apex-field-textarea" formControlName="observacoes"></textarea>
              </div>
            </apex-form-section>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar fornecedor'"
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
  styles: [`
    .supplier-form-page { display: grid; gap: 16px; }
  `]
})
export class SupplierFormPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly supplierId = signal<number | null>(null);
  readonly isEdit = computed(() => this.supplierId() !== null);
  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly dadosMascarados = signal(false);
  readonly loadedName = signal('');
  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly form = this.fb.group({
    razaoSocial: this.fb.nonNullable.control('', [nonBlankValidator()]),
    nomeFantasia: this.fb.nonNullable.control('', [nonBlankValidator()]),
    cnpj: this.fb.nonNullable.control('', [nonBlankValidator(), cnpjValidator()]),
    inscricaoEstadual: this.fb.nonNullable.control(''),
    situacaoFiscal: this.fb.nonNullable.control(''),
    status: this.fb.nonNullable.control<number>(1),
    telefone: this.fb.nonNullable.control('', [nonBlankValidator()]),
    celular: this.fb.nonNullable.control(''),
    email: this.fb.nonNullable.control('', [optionalEmailValidator()]),
    condicoesPagamento: this.fb.nonNullable.control(''),
    dadosBancarios: this.fb.nonNullable.control(''),
    observacoes: this.fb.nonNullable.control(''),
    endereco: createAddressFormGroup(this.fb, {}, true)
  });

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: 'Fornecedores', link: '/suppliers' }
    ];
    if (this.isEdit()) {
      base.push({ label: this.loadedName().trim() || `#${this.supplierId()}`, link: `/suppliers/${this.supplierId()}` });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Novo fornecedor' });
    }
    return base;
  });

  constructor() {
    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(id) && id > 0) {
      this.supplierId.set(Math.trunc(id));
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
    const payload = buildFornecedorPayload(
      {
        ...raw,
        idFornecedor: this.supplierId() ?? undefined,
        endereco: {
          ...raw.endereco,
          idEndereco: raw.endereco.idEndereco ?? undefined
        }
      },
      { isEdit: this.isEdit() }
    );

    this.saving.set(true);
    const request$ = this.isEdit()
      ? this.api.update<Fornecedor>('/api/fornecedores', this.supplierId()!, payload)
      : this.api.create<Fornecedor>('/api/fornecedores', payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          this.form.markAsPristine();
          const name = saved?.razaoSocial || raw.razaoSocial;
          this.toast.success(
            this.isEdit()
              ? `Fornecedor "${name}" atualizado com sucesso.`
              : `Fornecedor "${name}" cadastrado com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const queryParams = readCrudReturnQueryParams(
            'suppliers',
            resolveAuthUserScope(this.auth),
            SUPPLIER_LIST_DEFAULTS,
            { resetPage: !this.isEdit() }
          );
          void this.router.navigate(['/suppliers'], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar os dados do fornecedor.');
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
        message: 'Existem alterações não salvas neste fornecedor. Deseja realmente sair?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) return;
    }

    const queryParams = readCrudReturnQueryParams(
      'suppliers',
      resolveAuthUserScope(this.auth),
      SUPPLIER_LIST_DEFAULTS
    );
    void this.router.navigate(['/suppliers'], { queryParams });
  }

  private loadExisting(id: number): void {
    this.loadingRecord.set(true);
    this.api
      .getById<Fornecedor>('/api/fornecedores', id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: (supplier) => {
          this.loadedName.set(supplier.razaoSocial ?? '');
          this.dadosMascarados.set(Boolean(supplier.dadosMascarados));
          this.form.patchValue({
            razaoSocial: supplier.razaoSocial ?? '',
            nomeFantasia: supplier.nomeFantasia ?? '',
            cnpj: supplier.cnpj ?? '',
            inscricaoEstadual: supplier.inscricaoEstadual ?? '',
            situacaoFiscal: supplier.situacaoFiscal ?? '',
            status: supplier.status ?? 1,
            telefone: supplier.telefone ?? '',
            celular: supplier.celular ?? '',
            email: supplier.email ?? '',
            condicoesPagamento: supplier.condicoesPagamento ?? '',
            dadosBancarios: supplier.dadosBancarios ?? '',
            observacoes: supplier.observacoes ?? '',
            endereco: {
              idEndereco: supplier.endereco?.idEndereco ?? null,
              cep: supplier.endereco?.cep ?? '',
              uf: supplier.endereco?.uf ?? '',
              estado: supplier.endereco?.estado ?? '',
              cidade: supplier.endereco?.cidade ?? '',
              bairro: supplier.endereco?.bairro ?? '',
              logradouro: supplier.endereco?.logradouro ?? '',
              numero: supplier.endereco?.numero ?? '',
              complemento: supplier.endereco?.complemento ?? ''
            }
          });
          if (supplier.dadosMascarados) {
            this.form.controls.cnpj.disable({ emitEvent: false });
            this.form.controls.telefone.disable({ emitEvent: false });
            this.form.controls.celular.disable({ emitEvent: false });
            this.form.controls.email.disable({ emitEvent: false });
            this.form.controls.dadosBancarios.disable({ emitEvent: false });
            this.form.controls.endereco.disable({ emitEvent: false });
          }
          this.form.markAsPristine();
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o fornecedor.');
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
    this.form.reset({ status: 1 });
    this.form.controls.status.disable({ emitEvent: false });
    this.form.markAsPristine();
    this.form.markAsUntouched();
  }
}
