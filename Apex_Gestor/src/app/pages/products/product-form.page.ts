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
import { buildProdutoPayload } from '../../core/entity-payload';
import {
  applyServerFieldErrors,
  clearServerFieldErrors,
  minNumberValidator,
  nonBlankValidator,
  readControlError
} from '../../core/form-validators';
import { formatQuantity } from '../../core/formatters';
import { Categoria, Fornecedor, GrupoProduto, Produto, UnidadeMedida } from '../../core/models';
import { SessionService } from '../../core/session.service';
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
  PRODUCT_DISABLE_ROLES,
  PRODUCT_LIST_DEFAULTS,
  PRODUCT_PRICE_ROLES
} from './products.constants';

const FRACTIONAL_UNITS = new Set<string>(['KG', 'G', 'L', 'ML', 'M', 'CM', 'M2']);

const PRODUCT_UNIT_OPTIONS: ReadonlyArray<{ code: UnidadeMedida; label: string }> = [
  { code: 'UN', label: 'UN — Unidade' },
  { code: 'KG', label: 'KG — Quilograma' },
  { code: 'G', label: 'G — Grama' },
  { code: 'L', label: 'L — Litro' },
  { code: 'ML', label: 'ML — Mililitro' },
  { code: 'M', label: 'M — Metro' },
  { code: 'CM', label: 'CM — Centímetro' },
  { code: 'M2', label: 'M2 — Metro Quadrado' },
  { code: 'CX', label: 'CX — Caixa' },
  { code: 'PCT', label: 'PCT — Pacote' },
  { code: 'DZ', label: 'DZ — Dúzia' },
  { code: 'PAR', label: 'PAR — Par' }
];

@Component({
  selector: 'app-product-form',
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
      <main class="page product-form-page">
        <apex-page-header
          kicker="Catálogo e Estoque"
          [title]="isEdit() ? 'Editar produto' : 'Novo produto'"
          [subtitle]="isEdit() ? 'Atualize identificação, saldos, precificação e dados fiscais.' : 'Preencha as seções para disponibilizar o item no catálogo e PDV.'"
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
            <apex-skeleton height="22px" width="42%" />
            <apex-skeleton height="40px" width="100%" />
            <apex-skeleton height="40px" width="88%" />
          </section>
        } @else {
          @if (isEdit() && !canUpdatePrice()) {
            <div class="apex-banner is-info" role="status">
              <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
              <div>
                <strong>Preço de venda protegido</strong>
                <p>Seu perfil permite editar dados cadastrais e estoque, mas a alteração do valor de venda ou desativação exige permissão gerencial.</p>
              </div>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar o produto"
            [message]="errorMessage()"
            [errors]="errorDetails()"
            [traceId]="errorTraceId()"
          />

          <form [formGroup]="form" (ngSubmit)="save(false)" class="apex-form-stack" novalidate>
            <apex-form-section step="1" title="Identificação e classificação" description="Descrição, códigos de rastreio, categoria, fornecedor e marca." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="descricao">Descrição do produto <span class="apex-field-req">*</span></label>
                <input id="descricao" type="text" maxlength="60" class="apex-field-control" formControlName="descricao" [class.is-invalid]="hasError(form.controls.descricao)" />
                @if (controlError(form.controls.descricao); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="codigoBarras">Código de barras <span class="apex-field-req">*</span></label>
                <input id="codigoBarras" type="text" maxlength="20" class="apex-field-control apex-mono" formControlName="codigoBarras" [class.is-invalid]="hasError(form.controls.codigoBarras)" />
                @if (controlError(form.controls.codigoBarras); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="categoriaId">Categoria <span class="apex-field-req">*</span></label>
                <select id="categoriaId" class="apex-field-control" formControlName="categoriaId" [class.is-invalid]="hasError(form.controls.categoriaId)">
                  <option [ngValue]="null">Selecione uma categoria...</option>
                  @for (cat of categories(); track cat.idCategoria) {
                    <option [ngValue]="cat.idCategoria">{{ cat.descricao }}</option>
                  }
                </select>
                @if (controlError(form.controls.categoriaId); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="fornecedorId">Fornecedor <span class="apex-field-req">*</span></label>
                <select id="fornecedorId" class="apex-field-control" formControlName="fornecedorId" [class.is-invalid]="hasError(form.controls.fornecedorId)">
                  <option [ngValue]="null">Selecione um fornecedor...</option>
                  @for (sup of suppliers(); track sup.idFornecedor) {
                    <option [ngValue]="sup.idFornecedor">{{ sup.razaoSocial }}</option>
                  }
                </select>
                @if (controlError(form.controls.fornecedorId); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="codigoInterno">Código interno</label>
                <input id="codigoInterno" type="text" maxlength="40" class="apex-field-control apex-mono" formControlName="codigoInterno" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="codigoOriginal">Código original / fabricante</label>
                <input id="codigoOriginal" type="text" maxlength="60" class="apex-field-control apex-mono" formControlName="codigoOriginal" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="marca">Marca</label>
                <input id="marca" type="text" maxlength="45" class="apex-field-control" formControlName="marca" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="grupo">Grupo de produto</label>
                <input id="grupo" type="text" maxlength="60" list="product-groups-list" class="apex-field-control" formControlName="grupo" />
                <datalist id="product-groups-list">
                  @for (grp of productGroups(); track grp.idGrupoProduto) {
                    <option [value]="grp.nome"></option>
                  }
                </datalist>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="subgrupo">Subgrupo</label>
                <input id="subgrupo" type="text" maxlength="60" class="apex-field-control" formControlName="subgrupo" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="unidadeMedida">Unidade de medida</label>
                <input
                  id="unidadeMedida"
                  type="text"
                  maxlength="10"
                  list="product-units-list"
                  class="apex-field-control"
                  formControlName="unidadeMedida"
                  placeholder="UN, CX, KG, L..."
                />
                <datalist id="product-units-list">
                  @for (unit of unitOptions; track unit.code) {
                    <option [value]="unit.code">{{ unit.label }}</option>
                  }
                </datalist>
                <label class="apex-field-hint" style="display: inline-flex; align-items: center; gap: 6px; margin-top: 6px; cursor: pointer;">
                  <input id="permiteVendaFracionada" type="checkbox" formControlName="permiteVendaFracionada" />
                  <span>Permite venda/estoque fracionado (até 4 casas decimais)</span>
                </label>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="embalagem">Embalagem</label>
                <input id="embalagem" type="text" maxlength="40" class="apex-field-control" formControlName="embalagem" />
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
                  <small class="apex-field-hint">Novos produtos iniciam ativos.</small>
                } @else if (!canDisable()) {
                  <small class="apex-field-hint">Inativação requer permissão gerencial.</small>
                }
              </div>
            </apex-form-section>

            <apex-form-section step="2" title="Estoque e logística" description="Saldos físicos, nível mínimo de reposição e localização interna." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="quantidadeEstoque">Estoque atual <span class="apex-field-req">*</span></label>
                <input
                  id="quantidadeEstoque"
                  type="number"
                  [attr.step]="quantityStep()"
                  min="0"
                  class="apex-field-control"
                  formControlName="quantidadeEstoque"
                  [class.is-invalid]="hasError(form.controls.quantidadeEstoque)"
                />
                @if (fractionalMode()) {
                  <small class="apex-field-hint">Fracionamento ativo: {{ stockPreview() }}</small>
                }
                @if (controlError(form.controls.quantidadeEstoque); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="estoqueMinimo">Estoque mínimo <span class="apex-field-req">*</span></label>
                <input
                  id="estoqueMinimo"
                  type="number"
                  [attr.step]="quantityStep()"
                  min="0"
                  class="apex-field-control"
                  formControlName="estoqueMinimo"
                  [class.is-invalid]="hasError(form.controls.estoqueMinimo)"
                />
                @if (controlError(form.controls.estoqueMinimo); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="localizacao">Localização no depósito</label>
                <input id="localizacao" type="text" maxlength="80" class="apex-field-control" formControlName="localizacao" placeholder="Ex.: Corredor B · Prateleira 3" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="dataAquisicao">Data de aquisição</label>
                <input id="dataAquisicao" type="date" class="apex-field-control" formControlName="dataAquisicao" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="pesoBrutoKg">Peso bruto (kg)</label>
                <input id="pesoBrutoKg" type="number" step="0.001" min="0" class="apex-field-control" formControlName="pesoBrutoKg" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="pesoLiquidoKg">Peso líquido (kg)</label>
                <input id="pesoLiquidoKg" type="number" step="0.001" min="0" class="apex-field-control" formControlName="pesoLiquidoKg" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="volumeM3">Volume / Cubagem (m³)</label>
                <input id="volumeM3" type="number" step="0.0001" min="0" class="apex-field-control" formControlName="volumeM3" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="alturaCm">Altura (cm)</label>
                <input id="alturaCm" type="number" step="0.1" min="0" class="apex-field-control" formControlName="alturaCm" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="larguraCm">Largura (cm)</label>
                <input id="larguraCm" type="number" step="0.1" min="0" class="apex-field-control" formControlName="larguraCm" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="comprimentoCm">Comprimento (cm)</label>
                <input id="comprimentoCm" type="number" step="0.1" min="0" class="apex-field-control" formControlName="comprimentoCm" />
              </div>

              <div class="apex-field-group" style="grid-column: 1 / -1;">
                <span class="apex-field-label">Regras logísticas e controle de estoque</span>
                <div class="prod-flags-grid">
                  <label class="prod-flag-item"><input type="checkbox" formControlName="fragil" /><span>Material frágil</span></label>
                  <label class="prod-flag-item"><input type="checkbox" formControlName="exigeExpedicao" /><span>Exige retirada na expedição</span></label>
                  <label class="prod-flag-item"><input type="checkbox" formControlName="disponivelAreaVenda" /><span>Disponível em área de venda (balcão)</span></label>
                  <label class="prod-flag-item"><input type="checkbox" formControlName="controlaLote" /><span>Controla lote</span></label>
                  <label class="prod-flag-item"><input type="checkbox" formControlName="controlaSerie" /><span>Controla número de série</span></label>
                  <label class="prod-flag-item"><input type="checkbox" formControlName="exigeValidade" /><span>Exige controle de validade</span></label>
                </div>
              </div>

              <div class="apex-field-group" style="grid-column: 1 / -1;">
                <label class="apex-field-label" for="cuidadosEspeciais">Cuidados especiais no manuseio/transporte</label>
                <input id="cuidadosEspeciais" type="text" maxlength="250" class="apex-field-control" formControlName="cuidadosEspeciais" placeholder="Ex.: Manter na vertical, não empilhar acima de 3 caixas" />
              </div>
            </apex-form-section>

            <apex-form-section step="3" title="Precificação e margem" description="Custo médio de reposição e valor unitário praticado nas vendas." [columns]="3">
              <div class="apex-field-group">
                <label class="apex-field-label" for="custo">Custo unitário (R$) <span class="apex-field-req">*</span></label>
                <input id="custo" type="number" step="0.01" min="0" class="apex-field-control" formControlName="custo" [class.is-invalid]="hasError(form.controls.custo)" />
                @if (controlError(form.controls.custo); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="valorVenda">Valor de venda (R$) <span class="apex-field-req">*</span></label>
                <input id="valorVenda" type="number" step="0.01" min="0.01" class="apex-field-control" formControlName="valorVenda" [class.is-invalid]="hasError(form.controls.valorVenda)" />
                @if (controlError(form.controls.valorVenda); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="margem">Margem (%)</label>
                <input id="margem" type="number" step="0.01" min="0" class="apex-field-control" formControlName="margem" [class.is-invalid]="hasError(form.controls.margem)" />
                @if (controlError(form.controls.margem); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>
            </apex-form-section>

            <apex-form-section step="4" title="Tributação e observações" description="Classificação fiscal, alíquotas e anotações internas." [columns]="3">
              <div class="apex-field-group">
                <label class="apex-field-label" for="situacaoFiscal">Situação fiscal</label>
                <input id="situacaoFiscal" type="text" maxlength="60" class="apex-field-control" formControlName="situacaoFiscal" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="ncm">NCM</label>
                <input id="ncm" type="text" maxlength="12" class="apex-field-control apex-mono" formControlName="ncm" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="cfop">CFOP</label>
                <input id="cfop" type="text" maxlength="12" class="apex-field-control apex-mono" formControlName="cfop" />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="icms">ICMS (%)</label>
                <input id="icms" type="number" step="0.01" min="0" class="apex-field-control" formControlName="icms" [class.is-invalid]="hasError(form.controls.icms)" />
                @if (controlError(form.controls.icms); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="ipi">IPI (%)</label>
                <input id="ipi" type="number" step="0.01" min="0" class="apex-field-control" formControlName="ipi" [class.is-invalid]="hasError(form.controls.ipi)" />
                @if (controlError(form.controls.ipi); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="pis">PIS (%)</label>
                <input id="pis" type="number" step="0.01" min="0" class="apex-field-control" formControlName="pis" [class.is-invalid]="hasError(form.controls.pis)" />
                @if (controlError(form.controls.pis); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="cofins">COFINS (%)</label>
                <input id="cofins" type="number" step="0.01" min="0" class="apex-field-control" formControlName="cofins" [class.is-invalid]="hasError(form.controls.cofins)" />
                @if (controlError(form.controls.cofins); as err) {
                  <span class="apex-field-error">{{ err }}</span>
                }
              </div>

              <div class="apex-field-group" style="grid-column: 1 / -1;">
                <label class="apex-field-label" for="observacoes">Observações</label>
                <textarea id="observacoes" rows="3" maxlength="500" class="apex-field-control apex-field-textarea" formControlName="observacoes"></textarea>
              </div>
            </apex-form-section>

            <apex-form-actions
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar produto'"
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
    .product-form-page { display: grid; gap: 16px; }
    .prod-flags-grid { display: flex; flex-wrap: wrap; gap: 10px 18px; }
    .prod-flag-item { align-items: center; color: var(--apex-text-secondary); cursor: pointer; display: inline-flex; font-size: var(--apex-font-size-xs); gap: 6px; }
  `]
})
export class ProductFormPage {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly productId = signal<number | null>(null);
  readonly isEdit = computed(() => this.productId() !== null);
  readonly canUpdatePrice = computed(() => this.session.hasAnyRole(PRODUCT_PRICE_ROLES));
  readonly canDisable = computed(() => this.session.hasAnyRole(PRODUCT_DISABLE_ROLES));

  readonly loadingRecord = signal(false);
  readonly saving = signal(false);
  readonly submittedAttempt = signal(false);
  readonly loadedName = signal('');
  readonly errorMessage = signal('');
  readonly errorDetails = signal<string[]>([]);
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly unitOptions = PRODUCT_UNIT_OPTIONS;
  readonly unitCode = signal('');
  readonly fractionalChecked = signal(false);
  readonly currentStockValue = signal<number | null>(0);

  readonly fractionalMode = computed(
    () => this.fractionalChecked() || FRACTIONAL_UNITS.has(this.unitCode().trim().toUpperCase())
  );
  readonly quantityStep = computed(() => (this.fractionalMode() ? '0.0001' : '1'));
  readonly stockPreview = computed(() =>
    formatQuantity(this.currentStockValue() ?? 0, {
      unit: this.unitCode().trim() || 'UN',
      minDecimals: 2,
      maxDecimals: 4
    })
  );

  readonly categories = signal<Categoria[]>([]);
  readonly suppliers = signal<Fornecedor[]>([]);
  readonly productGroups = signal<GrupoProduto[]>([]);

  readonly form = this.fb.group({
    descricao: this.fb.nonNullable.control('', [nonBlankValidator()]),
    codigoBarras: this.fb.nonNullable.control('', [nonBlankValidator()]),
    codigoInterno: this.fb.nonNullable.control(''),
    codigoOriginal: this.fb.nonNullable.control(''),
    marca: this.fb.nonNullable.control(''),
    grupo: this.fb.nonNullable.control(''),
    subgrupo: this.fb.nonNullable.control(''),
    unidadeMedida: this.fb.nonNullable.control(''),
    permiteVendaFracionada: this.fb.nonNullable.control(false),
    embalagem: this.fb.nonNullable.control(''),
    categoriaId: this.fb.control<number | null>(null, [Validators.required]),
    fornecedorId: this.fb.control<number | null>(null, [Validators.required]),
    quantidadeEstoque: this.fb.control<number | null>(0, [Validators.required, minNumberValidator(0, 'Informe 0 ou mais')]),
    estoqueMinimo: this.fb.control<number | null>(0, [Validators.required, minNumberValidator(0, 'Informe 0 ou mais')]),
    localizacao: this.fb.nonNullable.control(''),
    dataAquisicao: this.fb.nonNullable.control(''),
    pesoBrutoKg: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    pesoLiquidoKg: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    volumeM3: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    alturaCm: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    larguraCm: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    comprimentoCm: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    fragil: this.fb.nonNullable.control(false),
    exigeExpedicao: this.fb.nonNullable.control(false),
    disponivelAreaVenda: this.fb.nonNullable.control(true),
    controlaLote: this.fb.nonNullable.control(false),
    controlaSerie: this.fb.nonNullable.control(false),
    exigeValidade: this.fb.nonNullable.control(false),
    cuidadosEspeciais: this.fb.nonNullable.control(''),
    custo: this.fb.control<number | null>(0, [Validators.required, minNumberValidator(0, 'Informe valor >= 0')]),
    valorVenda: this.fb.control<number | null>(null, [Validators.required, minNumberValidator(0.01, 'Valor mínimo é 0,01')]),
    margem: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    situacaoFiscal: this.fb.nonNullable.control(''),
    ncm: this.fb.nonNullable.control(''),
    cfop: this.fb.nonNullable.control(''),
    icms: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    ipi: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    pis: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    cofins: this.fb.control<number | null>(null, [minNumberValidator(0, 'Informe valor >= 0')]),
    observacoes: this.fb.nonNullable.control(''),
    status: this.fb.nonNullable.control<number>(1)
  });

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => {
    const base: ApexBreadcrumb[] = [
      { label: 'Início', link: '/' },
      { label: 'Produtos', link: '/products' }
    ];
    if (this.isEdit()) {
      base.push({ label: this.loadedName().trim() || `#${this.productId()}`, link: `/products/${this.productId()}` });
      base.push({ label: 'Editar' });
    } else {
      base.push({ label: 'Novo produto' });
    }
    return base;
  });

  constructor() {
    this.form.controls.unidadeMedida.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((unit) => {
        const normalized = String(unit ?? '').trim().toUpperCase();
        this.unitCode.set(normalized);
        if (FRACTIONAL_UNITS.has(normalized) && !this.form.controls.permiteVendaFracionada.dirty) {
          this.form.controls.permiteVendaFracionada.setValue(true, { emitEvent: false });
          this.fractionalChecked.set(true);
        }
      });
    this.form.controls.permiteVendaFracionada.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((checked) => this.fractionalChecked.set(Boolean(checked)));
    this.form.controls.quantidadeEstoque.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((qty) => this.currentStockValue.set(qty));

    const idParam = this.route.snapshot?.paramMap?.get('id');
    const id = idParam ? Number(idParam) : NaN;
    if (Number.isFinite(id) && id > 0) {
      this.productId.set(Math.trunc(id));
      this.loadDependenciesAndRecord(Math.trunc(id));
    } else {
      this.form.controls.status.disable({ emitEvent: false });
      this.loadDependencies();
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
    const permiteVendaFracionada = Boolean(
      raw.permiteVendaFracionada || FRACTIONAL_UNITS.has(raw.unidadeMedida.trim().toUpperCase())
    );
    const payload: Partial<Produto> = {
      ...buildProdutoPayload(
        {
          ...raw,
          idProduto: this.productId() ?? undefined,
          permiteVendaFracionada,
          casasDecimaisQuantidade: permiteVendaFracionada ? 4 : 0,
          custo: raw.custo ?? 0,
          valorVenda: raw.valorVenda ?? 0,
          quantidadeEstoque: raw.quantidadeEstoque ?? 0,
          estoqueMinimo: raw.estoqueMinimo ?? 0,
          margem: raw.margem ?? undefined,
          icms: raw.icms ?? undefined,
          ipi: raw.ipi ?? undefined,
          pis: raw.pis ?? undefined,
          cofins: raw.cofins ?? undefined
        },
        { isEdit: this.isEdit() }
      )
    };

    this.saving.set(true);
    const request$ = this.isEdit()
      ? this.api.update<Produto>('/api/produtos', this.productId()!, payload)
      : this.api.create<Produto>('/api/produtos', payload);

    request$
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.saving.set(false))
      )
      .subscribe({
        next: (saved) => {
          this.form.markAsPristine();
          const name = saved?.descricao || raw.descricao;
          this.toast.success(
            this.isEdit()
              ? `Produto "${name}" atualizado com sucesso.`
              : `Produto "${name}" cadastrado com sucesso.`
          );

          if (continueCreating && !this.isEdit()) {
            this.resetForNextEntry();
            return;
          }

          const queryParams = readCrudReturnQueryParams(
            'products',
            resolveAuthUserScope(this.auth),
            PRODUCT_LIST_DEFAULTS,
            { resetPage: !this.isEdit() }
          );
          void this.router.navigate(['/products'], { queryParams });
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível salvar os dados do produto.');
          this.errorMessage.set(parsed.message);
          this.errorDetails.set(flattenApiErrorMessages(parsed).filter((m) => m !== parsed.message));
          this.errorTraceId.set(parsed.traceId);
          applyServerFieldErrors(this.form, parsed.fieldErrors, {
            categoria: 'categoriaId',
            'categoria.idCategoria': 'categoriaId',
            fornecedor: 'fornecedorId',
            'fornecedor.idFornecedor': 'fornecedorId'
          });
        }
      });
  }

  async cancel(): Promise<void> {
    if (this.form.dirty && !this.saving()) {
      const discard = await this.dialog.confirm({
        title: 'Descartar alterações?',
        message: 'Existem alterações não salvas neste produto. Deseja realmente sair?',
        confirmLabel: 'Descartar',
        cancelLabel: 'Continuar editando',
        tone: 'warning'
      });
      if (!discard) return;
    }

    const queryParams = readCrudReturnQueryParams(
      'products',
      resolveAuthUserScope(this.auth),
      PRODUCT_LIST_DEFAULTS
    );
    void this.router.navigate(['/products'], { queryParams });
  }

  private loadDependencies(): void {
    forkJoin({
      categories: this.api.list<Categoria>('/api/categorias').pipe(catchError(() => of([]))),
      suppliers: this.api.list<Fornecedor>('/api/fornecedores').pipe(catchError(() => of([]))),
      groups: this.api.list<GrupoProduto>('/api/grupos-produtos').pipe(catchError(() => of([])))
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ categories, suppliers, groups }) => {
        this.categories.set(categories.filter((c) => c.status !== 0));
        this.suppliers.set(suppliers.filter((s) => s.status !== 0));
        this.productGroups.set(groups.filter((g) => g.status !== 0));
      });
  }

  private loadDependenciesAndRecord(id: number): void {
    this.loadingRecord.set(true);
    forkJoin({
      categories: this.api.list<Categoria>('/api/categorias').pipe(catchError(() => of([]))),
      suppliers: this.api.list<Fornecedor>('/api/fornecedores').pipe(catchError(() => of([]))),
      groups: this.api.list<GrupoProduto>('/api/grupos-produtos').pipe(catchError(() => of([]))),
      product: this.api.getById<Produto>('/api/produtos', id)
    })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingRecord.set(false))
      )
      .subscribe({
        next: ({ categories, suppliers, groups, product }) => {
          const catList = categories.filter((c) => c.status !== 0 || c.idCategoria === product.categoria?.idCategoria);
          if (product.categoria?.idCategoria && !catList.some((c) => c.idCategoria === product.categoria?.idCategoria)) {
            catList.unshift(product.categoria);
          }
          const supList = suppliers.filter((s) => s.status !== 0 || s.idFornecedor === product.fornecedor?.idFornecedor);
          if (product.fornecedor?.idFornecedor && !supList.some((s) => s.idFornecedor === product.fornecedor?.idFornecedor)) {
            supList.unshift(product.fornecedor);
          }

          this.categories.set(catList);
          this.suppliers.set(supList);
          this.productGroups.set(groups.filter((g) => g.status !== 0));

          this.loadedName.set(product.descricao ?? '');
          const dataAquisicao =
            typeof product.dataAquisicao === 'string' && product.dataAquisicao.length >= 10
              ? product.dataAquisicao.slice(0, 10)
              : '';

          const permiteVendaFracionada = Boolean(
            product.permiteVendaFracionada ??
              product.permiteFracionado ??
              FRACTIONAL_UNITS.has(String(product.unidadeMedida ?? '').trim().toUpperCase())
          );

          this.form.patchValue({
            descricao: product.descricao ?? '',
            codigoBarras: product.codigoBarras ?? '',
            codigoInterno: product.codigoInterno ?? '',
            codigoOriginal: product.codigoOriginal ?? '',
            marca: product.marca ?? '',
            grupo: product.grupo ?? '',
            subgrupo: product.subgrupo ?? '',
            unidadeMedida: product.unidadeMedida ?? '',
            permiteVendaFracionada,
            embalagem: product.embalagem ?? '',
            categoriaId: product.categoria?.idCategoria ?? null,
            fornecedorId: product.fornecedor?.idFornecedor ?? null,
            quantidadeEstoque: product.quantidadeEstoque ?? 0,
            estoqueMinimo: product.estoqueMinimo ?? 0,
            localizacao: product.localizacao ?? '',
            dataAquisicao,
            pesoBrutoKg: product.pesoBrutoKg ?? null,
            pesoLiquidoKg: product.pesoLiquidoKg ?? null,
            volumeM3: product.volumeM3 ?? null,
            alturaCm: product.alturaCm ?? null,
            larguraCm: product.larguraCm ?? null,
            comprimentoCm: product.comprimentoCm ?? null,
            fragil: Boolean(product.fragil),
            exigeExpedicao: Boolean(product.exigeExpedicao),
            disponivelAreaVenda: product.disponivelAreaVenda ?? true,
            controlaLote: Boolean(product.controlaLote),
            controlaSerie: Boolean(product.controlaSerie),
            exigeValidade: Boolean(product.exigeValidade),
            cuidadosEspeciais: product.cuidadosEspeciais ?? '',
            custo: product.custo ?? 0,
            valorVenda: product.valorVenda ?? null,
            margem: product.margem ?? null,
            situacaoFiscal: product.situacaoFiscal ?? '',
            ncm: product.ncm ?? '',
            cfop: product.cfop ?? '',
            icms: product.icms ?? null,
            ipi: product.ipi ?? null,
            pis: product.pis ?? null,
            cofins: product.cofins ?? null,
            observacoes: product.observacoes ?? '',
            status: product.status ?? 1
          });
          this.unitCode.set(String(product.unidadeMedida ?? '').trim().toUpperCase());
          this.fractionalChecked.set(permiteVendaFracionada);
          this.currentStockValue.set(product.quantidadeEstoque ?? 0);

          if (!this.canUpdatePrice()) {
            this.form.controls.valorVenda.disable({ emitEvent: false });
          }
          if (!this.canDisable() && product.status !== 0) {
            this.form.controls.status.disable({ emitEvent: false });
          }
          this.form.markAsPristine();
        },
        error: (err: unknown) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o produto.');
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
      quantidadeEstoque: 0,
      estoqueMinimo: 0,
      custo: 0,
      permiteVendaFracionada: false,
      status: 1
    });
    this.unitCode.set('');
    this.fractionalChecked.set(false);
    this.currentStockValue.set(0);
    this.form.controls.status.disable({ emitEvent: false });
    this.form.markAsPristine();
    this.form.markAsUntouched();
  }
}
