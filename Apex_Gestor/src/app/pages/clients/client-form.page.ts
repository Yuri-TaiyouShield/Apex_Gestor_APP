import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormArray,
  FormBuilder,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators
} from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonContent, IonIcon } from '@ionic/angular/standalone';
import { finalize } from 'rxjs';

import { flattenApiErrorMessages, parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { buildClientePayload } from '../../core/entity-payload';
import {
  cepValidator,
  cpfCnpjValidator,
  nonBlankValidator,
  optionalEmailValidator,
  phoneBrValidator,
  secondaryAddressGroupValidator
} from '../../core/form-validators';
import { Cliente, Endereco, RegiaoEntrega } from '../../core/models';

type ClientAddressFormGroup = FormGroup<{
  idEndereco: FormControl<number | null>;
  cep: FormControl<string>;
  uf: FormControl<string>;
  estado: FormControl<string>;
  cidade: FormControl<string>;
  bairro: FormControl<string>;
  logradouro: FormControl<string>;
  numero: FormControl<string>;
  complemento: FormControl<string>;
  referencia: FormControl<string>;
  instrucoesAcesso: FormControl<string>;
  regiaoEntregaId: FormControl<number | null>;
  padraoEntrega: FormControl<boolean>;
}>;
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { WorkspaceTabsService } from '../../core/workspace-tabs.service';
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
  CLIENT_DISABLE_ROLES,
  readClientsReturnQueryParams,
  resolveClientUserScope
} from './clients.constants';

@Component({
  selector: 'app-client-form',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    IonButton,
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
      <main class="page client-form-page">
        <apex-page-header
          kicker="Cadastros CRM"
          [title]="pageTitle()"
          [subtitle]="pageSubtitle()"
          [breadcrumbs]="breadcrumbs()"
        >
          @if (isEdit()) {
            <apex-status-badge [tone]="statusTone()">
              {{ statusLabel() }}
            </apex-status-badge>
          }
        </apex-page-header>

        @if (loadingRecord()) {
          <section class="toolbar-card skeleton-card" aria-busy="true">
            <apex-skeleton height="22px" width="40%" />
            <apex-skeleton height="40px" width="100%" />
            <apex-skeleton height="40px" width="100%" />
            <apex-skeleton height="40px" width="80%" />
          </section>
        } @else {
          @if (anonimizado()) {
            <div class="lgpd-banner is-locked" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Cliente anonimizado conforme LGPD</strong>
                <p>Registros anonimizados permanecem somente para leitura e auditoria histórica.</p>
              </div>
            </div>
          } @else if (dadosMascarados()) {
            <div class="lgpd-banner is-info" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Campos pessoais e endereços protegidos para o seu perfil</strong>
                <p>Dados pessoais e endereços ficam em modo somente leitura e serão preservados sem alteração ao salvar.</p>
              </div>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar o cliente"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form" (ngSubmit)="save(false)" class="client-form" novalidate>
            <apex-form-section
              step="1"
              title="Identificação e situação fiscal"
              description="Defina o tipo de pessoa, documento principal e situação cadastral."
              [columns]="2"
            >
              <div class="field-group">
                <label class="field-label" for="tipoDocumento">
                  Tipo de pessoa <span class="req" aria-hidden="true">*</span>
                </label>
                <select id="tipoDocumento" class="field-control" formControlName="tipoDocumento">
                  <option [ngValue]="1">Pessoa Física (CPF)</option>
                  <option [ngValue]="2">Pessoa Jurídica (CNPJ)</option>
                </select>
                @if (controlError(form.controls.tipoDocumento); as err) {
                  <span class="field-error">{{ err }}</span>
                }
              </div>

              <div class="field-group">
                <label class="field-label" for="cpfCnpj">
                  {{ docLabel() }} <span class="req" aria-hidden="true">*</span>
                </label>
                <input
                  id="cpfCnpj"
                  type="text"
                  maxlength="18"
                  class="field-control"
                  formControlName="cpfCnpj"
                  [placeholder]="docPlaceholder()"
                  [class.is-invalid]="hasError(form.controls.cpfCnpj)"
                />
                @if (controlError(form.controls.cpfCnpj); as err) {
                  <span class="field-error">{{ err }}</span>
                }
              </div>

              <div class="field-group">
                <label class="field-label" for="nomeRazao">
                  {{ nomeLabel() }} <span class="req" aria-hidden="true">*</span>
                </label>
                <input
                  id="nomeRazao"
                  type="text"
                  maxlength="100"
                  class="field-control"
                  formControlName="nomeRazao"
                  placeholder="Ex.: Mercado Aurora Ltda ou João Silva"
                  [class.is-invalid]="hasError(form.controls.nomeRazao)"
                />
                @if (controlError(form.controls.nomeRazao); as err) {
                  <span class="field-error">{{ err }}</span>
                }
              </div>

              <div class="field-group">
                <label class="field-label" for="nomeFantasia">Nome fantasia / apelido</label>
                <input
                  id="nomeFantasia"
                  type="text"
                  maxlength="100"
                  class="field-control"
                  formControlName="nomeFantasia"
                  placeholder="Opcional"
                />
              </div>

              <div class="field-group">
                <label class="field-label" for="rgIe">RG / Inscrição Estadual</label>
                <input
                  id="rgIe"
                  type="text"
                  maxlength="20"
                  class="field-control"
                  formControlName="rgIe"
                  placeholder="Isento ou número do documento"
                />
              </div>

              <div class="field-group">
                <label class="field-label" for="situacaoFiscal">Situação fiscal</label>
                <input
                  id="situacaoFiscal"
                  type="text"
                  maxlength="60"
                  list="fiscal-options"
                  class="field-control"
                  formControlName="situacaoFiscal"
                  placeholder="Ex.: Regular, Isento, Simples Nacional"
                />
                <datalist id="fiscal-options">
                  <option value="Regular"></option>
                  <option value="Isento"></option>
                  <option value="Contribuinte ICMS"></option>
                  <option value="Simples Nacional"></option>
                </datalist>
              </div>

              <div class="field-group">
                <label class="field-label" for="status">Status cadastral</label>
                <select id="status" class="field-control" formControlName="status">
                  <option [ngValue]="1">Ativo</option>
                  @if (canSelectInactiveStatus()) {
                    <option [ngValue]="0">Inativo</option>
                  }
                </select>
                @if (!isEdit()) {
                  <small class="field-hint">Novos cadastros iniciam ativos na empresa.</small>
                } @else if (!canDisable()) {
                  <small class="field-hint">Somente perfis autorizados podem desativar o cadastro.</small>
                }
              </div>
            </apex-form-section>

            <apex-form-section
              step="2"
              title="Contatos"
              description="Canais principais para faturamento, cobrança e relacionamento."
              [columns]="3"
            >
              <div class="field-group">
                <label class="field-label" for="telefone">
                  Telefone principal <span class="req" aria-hidden="true">*</span>
                </label>
                <input
                  id="telefone"
                  type="tel"
                  maxlength="15"
                  class="field-control"
                  formControlName="telefone"
                  placeholder="(61) 3333-0000"
                  [class.is-invalid]="hasError(form.controls.telefone)"
                />
                @if (controlError(form.controls.telefone); as err) {
                  <span class="field-error">{{ err }}</span>
                }
              </div>

              <div class="field-group">
                <label class="field-label" for="celular">Celular / WhatsApp</label>
                <input
                  id="celular"
                  type="tel"
                  maxlength="15"
                  class="field-control"
                  formControlName="celular"
                  placeholder="(61) 99999-0000"
                />
              </div>

              <div class="field-group">
                <label class="field-label" for="email">E-mail</label>
                <input
                  id="email"
                  type="email"
                  maxlength="120"
                  class="field-control"
                  formControlName="email"
                  placeholder="contato@empresa.com.br"
                  [class.is-invalid]="hasError(form.controls.email)"
                />
                @if (controlError(form.controls.email); as err) {
                  <span class="field-error">{{ err }}</span>
                }
              </div>
            </apex-form-section>

            <apex-form-section
              step="3"
              title="Endereços"
              description="O endereço principal é obrigatório; adicione endereços extras de entrega quando necessário."
              [columns]="1"
            >
              <div formArrayName="enderecos" class="addresses-stack">
                @for (addrGroup of enderecosArray.controls; track $index) {
                  <div [formGroupName]="$index" class="address-block">
                    <div class="address-head">
                      <strong>
                        {{ $index === 0 ? 'Endereço principal' : 'Endereço adicional #' + ($index + 1) }}
                      </strong>
                      @if ($index > 0 && !dadosMascarados() && !anonimizado()) {
                        <ion-button
                          size="small"
                          fill="clear"
                          color="danger"
                          type="button"
                          (click)="removeAddress($index)"
                        >
                          <ion-icon slot="start" name="trash-outline" aria-hidden="true"></ion-icon>
                          Remover
                        </ion-button>
                      }
                    </div>

                    <div class="address-grid">
                      <div class="field-group">
                        <label class="field-label" [for]="'cep-' + $index">
                          CEP @if ($index === 0) { <span class="req" aria-hidden="true">*</span> }
                        </label>
                        <input
                          [id]="'cep-' + $index"
                          type="text"
                          maxlength="9"
                          class="field-control"
                          formControlName="cep"
                          placeholder="70000-000"
                          [class.is-invalid]="hasError(addrGroup.controls.cep)"
                        />
                        @if (controlError(addrGroup.controls.cep); as err) {
                          <span class="field-error">{{ err }}</span>
                        }
                      </div>

                      <div class="field-group span-2">
                        <label class="field-label" [for]="'logradouro-' + $index">Logradouro</label>
                        <input
                          [id]="'logradouro-' + $index"
                          type="text"
                          maxlength="100"
                          class="field-control"
                          formControlName="logradouro"
                          placeholder="Av. Central, Quadra, Rua..."
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'numero-' + $index">Número</label>
                        <input
                          [id]="'numero-' + $index"
                          type="text"
                          maxlength="10"
                          class="field-control"
                          formControlName="numero"
                          placeholder="S/N"
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'complemento-' + $index">Complemento</label>
                        <input
                          [id]="'complemento-' + $index"
                          type="text"
                          maxlength="100"
                          class="field-control"
                          formControlName="complemento"
                          placeholder="Sala, Bloco..."
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'bairro-' + $index">Bairro</label>
                        <input
                          [id]="'bairro-' + $index"
                          type="text"
                          maxlength="100"
                          class="field-control"
                          formControlName="bairro"
                          placeholder="Bairro"
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'cidade-' + $index">Cidade</label>
                        <input
                          [id]="'cidade-' + $index"
                          type="text"
                          maxlength="45"
                          class="field-control"
                          formControlName="cidade"
                          placeholder="Cidade"
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'uf-' + $index">UF</label>
                        <input
                          [id]="'uf-' + $index"
                          type="text"
                          maxlength="2"
                          class="field-control"
                          formControlName="uf"
                          placeholder="DF"
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'estado-' + $index">Estado</label>
                        <input
                          [id]="'estado-' + $index"
                          type="text"
                          maxlength="45"
                          class="field-control"
                          formControlName="estado"
                          placeholder="Distrito Federal"
                        />
                      </div>

                      <div class="field-group span-2">
                        <label class="field-label" [for]="'referencia-' + $index">Ponto de referência</label>
                        <input
                          [id]="'referencia-' + $index"
                          type="text"
                          maxlength="160"
                          class="field-control"
                          formControlName="referencia"
                          placeholder="Ex.: Próximo ao mercado, portão azul..."
                        />
                      </div>

                      <div class="field-group span-2">
                        <label class="field-label" [for]="'instrucoes-' + $index">Instruções de acesso / descarga</label>
                        <input
                          [id]="'instrucoes-' + $index"
                          type="text"
                          maxlength="200"
                          class="field-control"
                          formControlName="instrucoesAcesso"
                          placeholder="Ex.: Caminhão até 3/4, horário comercial, avisar porteiro"
                        />
                      </div>

                      <div class="field-group">
                        <label class="field-label" [for]="'regiao-' + $index">Região de entrega</label>
                        <select
                          [id]="'regiao-' + $index"
                          class="field-control"
                          formControlName="regiaoEntregaId"
                        >
                          <option [ngValue]="null">Identificar pelo CEP</option>
                          @for (reg of regioes(); track reg.id ?? reg.codigo) {
                            <option [ngValue]="reg.id">{{ reg.nome }}</option>
                          }
                        </select>
                      </div>

                      <div class="field-group">
                        <span class="field-label">Preferência logística</span>
                        <label class="log-check-inline">
                          <input type="checkbox" formControlName="padraoEntrega" />
                          <span>Endereço padrão de entrega</span>
                        </label>
                      </div>
                    </div>
                  </div>
                }

                @if (!dadosMascarados() && !anonimizado()) {
                  <div class="add-address-row">
                    <ion-button fill="outline" size="small" type="button" (click)="addAddress()">
                      <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                      Adicionar endereço
                    </ion-button>
                  </div>
                }
              </div>
            </apex-form-section>

            <div class="lgpd-banner is-info" role="note">
              <ion-icon name="alert-circle-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Observações comerciais e de entrega ficam na venda</strong>
                <p>Informações operacionais específicas de cada atendimento devem ser registradas diretamente no PDV ou no Histórico de Vendas.</p>
              </div>
            </div>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar cliente'"
              [saveAndContinueLabel]="isEdit() ? null : 'Salvar e continuar'"
              [loading]="saving()"
              [disabled]="anonimizado()"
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
    .client-form-page {
      display: grid;
      gap: 16px;
    }

    .skeleton-card {
      display: grid;
      gap: 12px;
      padding: 20px;
    }

    .lgpd-banner {
      align-items: flex-start;
      border-radius: var(--apex-radius-md);
      display: flex;
      gap: 12px;
      padding: 12px 16px;
    }

    .lgpd-banner ion-icon {
      flex: 0 0 auto;
      font-size: 1.35rem;
      margin-top: 2px;
    }

    .lgpd-banner strong {
      display: block;
      font-size: var(--apex-font-size-sm);
    }

    .lgpd-banner p {
      color: var(--apex-text-secondary);
      font-size: var(--apex-font-size-xs);
      margin: 2px 0 0;
    }

    .lgpd-banner.is-locked {
      background: var(--apex-status-warning-bg);
      border: 1px solid var(--apex-status-warning-border);
      color: var(--apex-status-warning);
    }

    .lgpd-banner.is-info {
      background: var(--apex-status-info-bg);
      border: 1px solid var(--apex-status-info-border);
      color: var(--apex-status-info);
    }

    .client-form {
      display: grid;
      gap: 16px;
    }

    .field-group {
      display: grid;
      gap: 5px;
    }

    .field-label {
      color: var(--apex-text-secondary);
      font-size: var(--apex-font-size-xs);
      font-weight: 650;
    }

    .req {
      color: var(--apex-status-danger);
    }

    .field-control {
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border-default);
      border-radius: var(--apex-radius-md);
      color: var(--apex-text-primary);
      font-family: inherit;
      font-size: var(--apex-font-size-sm);
      min-height: var(--apex-control-height);
      padding: 8px 12px;
      transition: border-color var(--apex-duration-fast) var(--apex-ease), box-shadow var(--apex-duration-fast) var(--apex-ease);
      width: 100%;
    }

    .field-control:disabled {
      cursor: not-allowed;
      opacity: 0.65;
    }

    .field-control:focus {
      border-color: var(--apex-brand-primary);
      box-shadow: 0 0 0 2px color-mix(in srgb, var(--apex-brand-primary) 20%, transparent);
      outline: none;
    }

    .field-control.is-invalid {
      border-color: var(--apex-status-danger);
    }

    .field-textarea {
      min-height: 88px;
      resize: vertical;
    }

    .field-hint {
      color: var(--apex-text-muted);
      font-size: var(--apex-font-size-2xs);
    }

    .field-error {
      color: var(--apex-status-danger);
      font-size: var(--apex-font-size-xs);
      font-weight: 600;
    }

    .addresses-stack {
      display: grid;
      gap: 14px;
    }

    .address-block {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-subtle);
      border-radius: var(--apex-radius-md);
      display: grid;
      gap: 12px;
      padding: 14px;
    }

    .address-head {
      align-items: center;
      display: flex;
      justify-content: space-between;
    }

    .address-head strong {
      color: var(--apex-text-primary);
      font-size: var(--apex-font-size-sm);
    }

    .address-grid {
      display: grid;
      gap: 12px 14px;
      grid-template-columns: repeat(4, minmax(0, 1fr));
    }

    .span-2 {
      grid-column: span 2;
    }

    .add-address-row {
      display: flex;
      justify-content: flex-start;
    }
    .log-check-inline {
      align-items: center;
      color: var(--apex-text-secondary);
      cursor: pointer;
      display: inline-flex;
      font-size: var(--apex-font-size-xs);
      gap: 6px;
      min-height: var(--apex-control-height);
    }

    @media (max-width: 960px) {
      .address-grid {
        grid-template-columns: repeat(2, minmax(0, 1fr));
      }
    }

    @media (max-width: 580px) {
      .address-grid {
        grid-template-columns: minmax(0, 1fr);
      }

      .span-2 {
        grid-column: span 1;
      }
    }

    @media (prefers-reduced-motion: reduce) {
      .field-control {
        transition: none;
      }
    }
  `]
})
export class ClientFormPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService, { optional: true });
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly workspaceTabs = inject(WorkspaceTabsService, { optional: true });

  readonly clientId = signal<number | null>(null);
  readonly isEdit = computed(() => this.clientId() !== null);
  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly anonimizado = signal(false);
  readonly dadosMascarados = signal(false);
  readonly loadedClientName = signal('');
  readonly loadedDataCadastro = signal<string | undefined>(undefined);
  readonly loadedStatus = signal<number>(1);

  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);
  readonly docType = signal<number>(1);
  readonly regioes = signal<RegiaoEntrega[]>([]);

  readonly canDisable = computed(() =>
    this.session ? this.session.hasAnyRole(CLIENT_DISABLE_ROLES) : true
  );

  readonly canSelectInactiveStatus = computed(() =>
    this.isEdit() && (this.canDisable() || this.loadedStatus() === 0)
  );

  readonly form = this.fb.group({
    tipoDocumento: this.fb.nonNullable.control<number>(1, [Validators.required]),
    nomeRazao: this.fb.nonNullable.control('', [nonBlankValidator()]),
    nomeFantasia: this.fb.nonNullable.control(''),
    cpfCnpj: this.fb.nonNullable.control('', [
      nonBlankValidator(),
      cpfCnpjValidator(() => this.docType())
    ]),
    rgIe: this.fb.nonNullable.control(''),
    situacaoFiscal: this.fb.nonNullable.control(''),
    status: this.fb.nonNullable.control<number>(1),
    telefone: this.fb.nonNullable.control('', [nonBlankValidator(), phoneBrValidator(true)]),
    celular: this.fb.nonNullable.control('', [phoneBrValidator(false)]),
    email: this.fb.nonNullable.control('', [optionalEmailValidator()]),
    enderecos: this.fb.array<ClientAddressFormGroup>([this.createAddressGroup({}, true)])
  });

  readonly pageTitle = computed(() => (this.isEdit() ? 'Editar cliente' : 'Novo cliente'));
  readonly pageSubtitle = computed(() =>
    this.isEdit()
      ? 'Atualize os dados cadastrais, contatos e endereços do cliente.'
      : 'Preencha as informações cadastrais em seções organizadas.'
  );

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: 'Clientes', link: '/clients' }
    ];
    if (this.isEdit()) {
      const label = this.loadedClientName().trim() || `#${this.clientId()}`;
      base.push({ label, link: `/clients/${this.clientId()}` });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Novo cliente' });
    }
    return base;
  });

  readonly docLabel = computed(() => (this.docType() === 2 ? 'CNPJ' : 'CPF'));
  readonly nomeLabel = computed(() => (this.docType() === 2 ? 'Razão social' : 'Nome completo'));
  readonly docPlaceholder = computed(() =>
    this.docType() === 2 ? '00.000.000/0001-00' : '000.000.000-00'
  );

  readonly statusLabel = computed(() => {
    if (this.anonimizado()) {
      return 'Anonimizado';
    }
    return this.form.controls.status.value === 0 ? 'Inativo' : 'Ativo';
  });

  readonly statusTone = computed<'success' | 'warning' | 'neutral'>(() => {
    if (this.anonimizado()) {
      return 'warning';
    }
    return this.form.controls.status.value === 0 ? 'neutral' : 'success';
  });

  get enderecosArray(): FormArray<ClientAddressFormGroup> {
    return this.form.controls.enderecos;
  }

  constructor() {
    this.api.list?.<RegiaoEntrega>('/api/logistica/regioes')?.subscribe({
      next: (rows) => this.regioes.set(rows.filter((r) => r.ativo)),
      error: () => undefined
    });
    this.form.controls.tipoDocumento.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => {
        this.docType.set(Number(value) || 1);
        this.form.controls.cpfCnpj.updateValueAndValidity({ emitEvent: false });
      });

    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        const routePath = this.router.url.split('?')[0] || '/clients/new';
        this.workspaceTabs?.setTabDirtyByPath(routePath, this.form.dirty);
      });

    const idParam = this.route.snapshot?.paramMap?.get('id');
    const parsedId = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(parsedId) && parsedId > 0) {
      this.clientId.set(Math.trunc(parsedId));
      this.loadExisting(Math.trunc(parsedId));
    } else {
      this.form.controls.status.setValue(1, { emitEvent: false });
      this.form.controls.status.disable({ emitEvent: false });
    }
  }

  addAddress(initial: Partial<Endereco> = {}): void {
    if (this.dadosMascarados() || this.anonimizado()) {
      return;
    }
    const required = this.enderecosArray.length === 0;
    this.enderecosArray.push(this.createAddressGroup(initial, required));
  }

  removeAddress(index: number): void {
    if (this.dadosMascarados() || this.anonimizado()) {
      return;
    }
    if (index <= 0 || index >= this.enderecosArray.length) {
      return;
    }
    this.enderecosArray.removeAt(index);
    this.form.markAsDirty();
  }

  hasError(control: AbstractControl): boolean {
    return control.invalid && (control.touched || this.submittedAttempt());
  }

  controlError(control: AbstractControl): string | null {
    if (!this.hasError(control)) {
      return null;
    }
    const errors = control.errors;
    if (!errors) {
      return null;
    }
    if (typeof errors['server'] === 'string') {
      return errors['server'];
    }
    if (errors['required']) {
      return 'Campo obrigatório.';
    }
    if (typeof errors['requiredForAddress'] === 'string') {
      return errors['requiredForAddress'];
    }
    if (typeof errors['invalidDocument'] === 'string') {
      return errors['invalidDocument'];
    }
    if (typeof errors['invalidCep'] === 'string') {
      return errors['invalidCep'];
    }
    if (typeof errors['invalidEmail'] === 'string') {
      return errors['invalidEmail'];
    }
    return 'Valor inválido.';
  }

  save(continueCreating: boolean): void {
    if (this.anonimizado() || this.saving()) {
      return;
    }

    this.submittedAttempt.set(true);
    this.clearServerErrors();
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
    const payload = buildClientePayload(
      {
        ...raw,
        idCliente: this.clientId() ?? undefined,
        dataCadastro: this.loadedDataCadastro(),
        enderecos: raw.enderecos.map((end) => ({
          ...end,
          idEndereco: end.idEndereco ?? undefined
        }))
      },
      { isEdit: this.isEdit() }
    );

    this.saving.set(true);
    const request$ = this.isEdit()
      ? this.api.update<Cliente>('/api/clientes', this.clientId()!, payload)
      : this.api.create<Cliente>('/api/clientes', payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          this.form.markAsPristine();
          const name = saved?.nomeRazao || raw.nomeRazao;
          this.toast.success(
            this.isEdit()
              ? `Cliente "${name}" atualizado com sucesso.`
              : `Cliente "${name}" cadastrado com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const routePath = this.router.url.split('?')[0] || '/clients/new';
          this.workspaceTabs?.setTabDirtyByPath(routePath, false);
          const sourceTab = this.route.snapshot?.queryParamMap?.get('sourceTab') ?? null;
          if (!this.isEdit() && sourceTab && this.workspaceTabs?.completeChildTabAndReturn(sourceTab, 'clients', saved)) {
            return;
          }
          if (!this.isEdit()) {
            this.workspaceTabs?.notifyEntityMutated('clients', saved);
          }

          const queryParams = readClientsReturnQueryParams(this.userScope(), {
            resetPage: !this.isEdit()
          });
          void this.router.navigate(['/clients'], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar os dados do cliente.');
          this.errorMessage.set(parsed.message);
          this.errorDetails.set(
            flattenApiErrorMessages(parsed).filter((item) => item !== parsed.message)
          );
          this.errorTraceId.set(parsed.traceId);
          this.applyFieldErrors(parsed.fieldErrors);
        }
      });
  }

  async cancel(): Promise<void> {
    if (this.form.dirty && !this.saving()) {
      const discard = await this.dialog.confirm({
        title: 'Descartar alterações?',
        message: 'Existem alterações não salvas neste cadastro. Deseja realmente sair sem salvar?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) {
        return;
      }
    }

    const routePath = this.router.url.split('?')[0] || '/clients/new';
    this.workspaceTabs?.setTabDirtyByPath(routePath, false);
    const sourceTab = this.route.snapshot?.queryParamMap?.get('sourceTab') ?? null;
    if (sourceTab && this.workspaceTabs) {
      const currentTabId = this.workspaceTabs.activeTabId();
      if (currentTabId) {
        void this.workspaceTabs.closeTab(currentTabId, true);
        return;
      }
    }

    const queryParams = readClientsReturnQueryParams(this.userScope());
    void this.router.navigate(['/clients'], { queryParams });
  }

  private loadExisting(id: number): void {
    this.loadingRecord.set(true);
    this.errorMessage.set('');
    this.api
      .getById<Cliente>('/api/clientes', id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: (client) => {
          this.loadedClientName.set(client.nomeRazao ?? '');
          this.loadedDataCadastro.set(client.dataCadastro);
          this.loadedStatus.set(client.status ?? 1);
          this.anonimizado.set(Boolean(client.anonimizado));
          this.dadosMascarados.set(Boolean(client.dadosMascarados));
          const resolvedType = Number(client.tipoDocumento ?? 1) || 1;
          this.docType.set(resolvedType);

          this.form.patchValue({
            tipoDocumento: resolvedType,
            nomeRazao: client.nomeRazao ?? '',
            nomeFantasia: client.nomeFantasia ?? '',
            cpfCnpj: client.cpfCnpj ?? '',
            rgIe: client.rgIe ?? '',
            situacaoFiscal: client.situacaoFiscal ?? '',
            status: client.status ?? 1,
            telefone: client.telefone ?? '',
            celular: client.celular ?? '',
            email: client.email ?? ''
          });

          this.enderecosArray.clear();
          const list = client.enderecos && client.enderecos.length > 0 ? client.enderecos : [{} as Endereco];
          list.forEach((addr, idx) => {
            this.enderecosArray.push(this.createAddressGroup(addr, idx === 0));
          });

          if (client.anonimizado) {
            this.form.disable({ emitEvent: false });
          } else {
            if (!this.canDisable() && (client.status ?? 1) !== 0) {
              this.form.controls.status.disable({ emitEvent: false });
            }
            if (client.dadosMascarados) {
              this.lockMaskedPiiControls();
            }
            this.form.markAsPristine();
          }
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar os dados do cliente.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
        }
      });
  }

  private lockMaskedPiiControls(): void {
    this.form.controls.tipoDocumento.disable({ emitEvent: false });
    this.form.controls.cpfCnpj.disable({ emitEvent: false });
    this.form.controls.telefone.disable({ emitEvent: false });
    this.form.controls.celular.disable({ emitEvent: false });
    this.form.controls.email.disable({ emitEvent: false });
    this.enderecosArray.disable({ emitEvent: false });
  }

  private resetForNextEntry(): void {
    this.submittedAttempt.set(false);
    this.errorMessage.set('');
    this.errorDetails.set([]);
    this.errorTraceId.set(undefined);
    this.docType.set(1);
    this.form.reset({
      tipoDocumento: 1,
      nomeRazao: '',
      nomeFantasia: '',
      cpfCnpj: '',
      rgIe: '',
      situacaoFiscal: '',
      status: 1,
      telefone: '',
      celular: '',
      email: ''
    });
    this.form.controls.status.disable({ emitEvent: false });
    this.enderecosArray.clear();
    this.enderecosArray.push(this.createAddressGroup({}, true));
    this.form.markAsPristine();
    this.form.markAsUntouched();
  }

  private applyFieldErrors(fieldErrors: Record<string, string>): void {
    for (const [path, msg] of Object.entries(fieldErrors)) {
      const control = this.form.get(path);
      if (control) {
        control.setErrors({ ...(control.errors ?? {}), server: msg });
        control.markAsTouched();
      }
    }
  }

  private clearServerErrors(): void {
    const clearControl = (control: AbstractControl): void => {
      if (control.errors && 'server' in control.errors) {
        const rest = { ...control.errors };
        delete rest['server'];
        control.setErrors(Object.keys(rest).length > 0 ? rest : null);
      }
      if (control instanceof FormGroup || control instanceof FormArray) {
        Object.values(control.controls).forEach(clearControl);
      }
    };
    clearControl(this.form);
  }

  private createAddressGroup(addr: Partial<Endereco>, isPrimary: boolean): ClientAddressFormGroup {
    return this.fb.group(
      {
        idEndereco: this.fb.control<number | null>(addr.idEndereco ?? null),
        cep: this.fb.nonNullable.control(addr.cep ?? '', [cepValidator(isPrimary)]),
        uf: this.fb.nonNullable.control(addr.uf ?? ''),
        estado: this.fb.nonNullable.control(addr.estado ?? ''),
        cidade: this.fb.nonNullable.control(addr.cidade ?? ''),
        bairro: this.fb.nonNullable.control(addr.bairro ?? ''),
        logradouro: this.fb.nonNullable.control(addr.logradouro ?? ''),
        numero: this.fb.nonNullable.control(addr.numero ?? ''),
        complemento: this.fb.nonNullable.control(addr.complemento ?? ''),
        referencia: this.fb.nonNullable.control(addr.referencia ?? ''),
        instrucoesAcesso: this.fb.nonNullable.control(addr.instrucoesAcesso ?? ''),
        regiaoEntregaId: this.fb.control<number | null>(addr.regiaoEntregaId ?? null),
        padraoEntrega: this.fb.nonNullable.control(Boolean(addr.padraoEntrega ?? isPrimary))
      },
      isPrimary ? undefined : { validators: secondaryAddressGroupValidator() }
    );
  }

  private userScope(): string | number | undefined {
    return resolveClientUserScope(this.auth);
  }
}
