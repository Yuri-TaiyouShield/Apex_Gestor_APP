import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { IonButton, IonCard, IonCardContent, IonContent, IonIcon } from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, Observable, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { ApexApiService } from '../../core/apex-api.service';
import { QuotesApiService } from '../../core/api/quotes-api.service';
import { AuthService } from '../../core/auth.service';
import { roundMoney } from '../../core/discount-math';
import { formatCurrencyBrl } from '../../core/formatters';
import { HasUnsavedChanges } from '../../core/guards/unsaved-changes.guard';
import { Cliente, ModalidadeEntrega, Produto, UnidadeMedida } from '../../core/models';
import {
  CriarOrcamentoComercialRequest,
  OrcamentoComercial,
  OrcamentoComercialItemRequest
} from '../../core/models/commercial.models';
import { ToastService } from '../../core/ui/toast.service';
import { ApexErrorSummaryComponent } from '../../shared/ui/error-summary/apex-error-summary.component';
import { ApexFormActionsComponent } from '../../shared/ui/form-actions/apex-form-actions.component';
import { ApexFormSectionComponent } from '../../shared/ui/form-section/apex-form-section.component';
import { ApexBreadcrumb, ApexPageHeaderComponent } from '../../shared/ui/page-header/apex-page-header.component';
import { ApexSkeletonComponent } from '../../shared/ui/skeleton/apex-skeleton.component';
import { isQuoteEditable } from './quotes.constants';

interface QuoteDraftRow {
  localId: number;
  produtoId: number | null;
  codigoItem: string;
  descricaoItem: string;
  unidadeMedida: UnidadeMedida | string;
  quantidade: number;
  valorUnitario: number;
  descontoPercentual: number;
}

const UNITS: ReadonlyArray<UnidadeMedida> = ['UN', 'KG', 'G', 'L', 'ML', 'M', 'CM', 'M2', 'CX', 'PCT', 'DZ', 'PAR'];
const FRACTIONAL_UNITS = new Set<string>(['KG', 'G', 'L', 'ML', 'M', 'CM', 'M2']);

function defaultValidityIsoDate(): string {
  return new Date(Date.now() + 7 * 86_400_000).toISOString().slice(0, 10);
}

@Component({
  selector: 'app-quote-form',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexErrorSummaryComponent,
    ApexFormActionsComponent,
    ApexFormSectionComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ion-content>
      <main class="page quote-form-page">
        <apex-page-header
          kicker="Orçamento Comercial · Sem Impacto no Estoque"
          [title]="isEdit() ? 'Editar orçamento' : 'Novo orçamento comercial'"
          subtitle="Quantidades fracionadas por unidade, snapshot congelado de preços e validade configurável."
          [breadcrumbs]="breadcrumbs()"
        />

        @if (loading()) {
          <ion-card class="toolbar-card">
            <ion-card-content class="apex-skeleton-card">
              <apex-skeleton height="24px" width="42%" />
              <apex-skeleton height="44px" width="100%" />
            </ion-card-content>
          </ion-card>
        } @else {
          @if (nonEditableReason()) {
            <div class="apex-banner is-warning" role="alert">
              <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
              <span>{{ nonEditableReason() }}</span>
            </div>
          }

          <apex-error-summary
            title="Não foi possível salvar o orçamento"
            [message]="errorMessage()"
            [traceId]="errorTraceId()"
          />

          <div class="apex-form-stack">
            <apex-form-section step="1" title="Cliente e validade" description="Selecione um cliente cadastrado ou informe dados avulsos." [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-client-select">Cliente cadastrado</label>
                <select
                  id="quote-client-select"
                  class="apex-field-control"
                  [ngModel]="clienteId"
                  (ngModelChange)="onClientSelected($event)"
                  [disabled]="!!nonEditableReason()"
                >
                  <option [ngValue]="null">Consumidor / Informar manualmente</option>
                  @for (c of clients(); track c.idCliente) {
                    <option [ngValue]="c.idCliente">{{ c.nomeRazao }}{{ c.cpfCnpj ? ' (' + c.cpfCnpj + ')' : '' }}</option>
                  }
                </select>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-validade">Validade <span class="apex-field-req">*</span></label>
                <input
                  id="quote-validade"
                  type="date"
                  class="apex-field-control"
                  [(ngModel)]="validade"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-client-name">Nome / Razão Social <span class="apex-field-req">*</span></label>
                <input
                  id="quote-client-name"
                  type="text"
                  maxlength="120"
                  class="apex-field-control"
                  [(ngModel)]="clienteNome"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-client-doc">CPF / CNPJ</label>
                <input
                  id="quote-client-doc"
                  type="text"
                  maxlength="18"
                  class="apex-field-control"
                  [(ngModel)]="clienteDocumento"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-client-phone">Telefone / WhatsApp</label>
                <input
                  id="quote-client-phone"
                  type="text"
                  maxlength="20"
                  class="apex-field-control"
                  [(ngModel)]="clienteTelefone"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-condicao">Condição de pagamento</label>
                <input
                  id="quote-condicao"
                  type="text"
                  maxlength="120"
                  placeholder="Ex.: À vista, 30/60 dias, PIX..."
                  class="apex-field-control"
                  [(ngModel)]="condicaoPagamentoDescricao"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>
            </apex-form-section>

            <apex-form-section step="2" title="Itens do orçamento (fracionado e unidade)" description="Adicione produtos do catálogo ou itens manuais com quantidade fracionada." [columns]="1">
              @if (!nonEditableReason()) {
                <div class="catalog-picker">
                  <select class="apex-field-control" [(ngModel)]="selectedProductId">
                    <option [ngValue]="null">Selecionar produto do catálogo...</option>
                    @for (p of products(); track p.idProduto) {
                      <option [ngValue]="p.idProduto">
                        {{ p.descricao }} · {{ formatMoney(p.valorVenda) }}/{{ p.unidadeMedida || 'UN' }}
                      </option>
                    }
                  </select>
                  <ion-button type="button" fill="outline" (click)="addCatalogProduct()" [disabled]="!selectedProductId">
                    <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                    Adicionar produto
                  </ion-button>
                  <ion-button type="button" fill="clear" (click)="addManualRow()">
                    + Item manual
                  </ion-button>
                </div>
              }

              @if (rows.length === 0) {
                <p class="empty-hint">Nenhum item adicionado ainda.</p>
              } @else {
                <div class="items-editor">
                  @for (row of rows; track row.localId) {
                    <div class="item-row-card">
                      <div class="item-grid">
                        <div class="apex-field-group">
                          <label class="apex-field-label" [for]="'quote-item-desc-' + row.localId">Descrição</label>
                          <input
                            [id]="'quote-item-desc-' + row.localId"
                            type="text"
                            maxlength="180"
                            class="apex-field-control"
                            [(ngModel)]="row.descricaoItem"
                            (ngModelChange)="markDirty()"
                            [disabled]="!!nonEditableReason()"
                          />
                        </div>
                        <div class="apex-field-group">
                          <label class="apex-field-label" [for]="'quote-item-un-' + row.localId">UN</label>
                          <select
                            [id]="'quote-item-un-' + row.localId"
                            class="apex-field-control"
                            [(ngModel)]="row.unidadeMedida"
                            (ngModelChange)="markDirty()"
                            [disabled]="!!nonEditableReason()"
                          >
                            @for (u of units; track u) {
                              <option [value]="u">{{ u }}</option>
                            }
                          </select>
                        </div>
                        <div class="apex-field-group">
                          <label class="apex-field-label" [for]="'quote-item-qty-' + row.localId">Qtd</label>
                          <input
                            [id]="'quote-item-qty-' + row.localId"
                            type="number"
                            min="0.0001"
                            [step]="rowQtyStep(row)"
                            class="apex-field-control"
                            [(ngModel)]="row.quantidade"
                            (ngModelChange)="markDirty()"
                            [disabled]="!!nonEditableReason()"
                          />
                        </div>
                        <div class="apex-field-group">
                          <label class="apex-field-label" [for]="'quote-item-unit-' + row.localId">Unitário (R$)</label>
                          <input
                            [id]="'quote-item-unit-' + row.localId"
                            type="number"
                            min="0.01"
                            step="0.01"
                            class="apex-field-control"
                            [(ngModel)]="row.valorUnitario"
                            (ngModelChange)="markDirty()"
                            [disabled]="!!nonEditableReason()"
                          />
                        </div>
                        <div class="apex-field-group">
                          <label class="apex-field-label" [for]="'quote-item-disc-' + row.localId">Desc. %</label>
                          <input
                            [id]="'quote-item-disc-' + row.localId"
                            type="number"
                            min="0"
                            max="100"
                            step="0.01"
                            class="apex-field-control"
                            [(ngModel)]="row.descontoPercentual"
                            (ngModelChange)="markDirty()"
                            [disabled]="!!nonEditableReason()"
                          />
                        </div>
                        <div class="item-subtotal">
                          <span>Subtotal</span>
                          <strong>{{ formatMoney(rowNetTotal(row)) }}</strong>
                          @if (!nonEditableReason()) {
                            <ion-button size="small" fill="clear" color="danger" (click)="removeRow(row.localId)" aria-label="Remover item">
                              <ion-icon slot="icon-only" name="trash-outline" aria-hidden="true"></ion-icon>
                            </ion-button>
                          }
                        </div>
                      </div>
                    </div>
                  }
                </div>
              }
            </apex-form-section>

            <apex-form-section step="3" title="Desconto geral, frete e observações" [columns]="2">
              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-desc-geral">Desconto geral (%)</label>
                <input
                  id="quote-desc-geral"
                  type="number"
                  min="0"
                  max="100"
                  step="0.01"
                  class="apex-field-control"
                  [(ngModel)]="descontoGeralPct"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-frete">Frete (R$)</label>
                <input
                  id="quote-frete"
                  type="number"
                  min="0"
                  step="0.01"
                  class="apex-field-control"
                  [(ngModel)]="valorFrete"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-modalidade">Modalidade de entrega</label>
                <select
                  id="quote-modalidade"
                  class="apex-field-control"
                  [(ngModel)]="modalidadeEntrega"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                >
                  <option value="RETIRADA_IMEDIATA">Retirada no Ato (Balcão)</option>
                  <option value="RETIRADA_EXPEDICAO">Retira na Expedição</option>
                  <option value="ENTREGA_DOMICILIO">Entrega em Domicílio</option>
                </select>
              </div>

              <div class="apex-field-group">
                <label class="apex-field-label" for="quote-prazo-dias">Prazo estimado de entrega (dias)</label>
                <input
                  id="quote-prazo-dias"
                  type="number"
                  min="0"
                  step="1"
                  class="apex-field-control"
                  [(ngModel)]="prazoEntregaDias"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                />
              </div>

              <div class="apex-field-group span-full">
                <label class="apex-field-label" for="quote-obs">Observações</label>
                <textarea
                  id="quote-obs"
                  class="apex-field-control apex-field-textarea"
                  [(ngModel)]="observacoes"
                  (ngModelChange)="markDirty()"
                  [disabled]="!!nonEditableReason()"
                ></textarea>
              </div>

              <div class="totals-card span-full">
                <div><span>Bruto dos itens</span><strong>{{ formatMoney(totals().gross) }}</strong></div>
                <div><span>Total descontos</span><strong>-{{ formatMoney(totals().totalDiscount) }}</strong></div>
                <div><span>Frete</span><strong>{{ formatMoney(totals().freight) }}</strong></div>
                <div class="grand-total"><span>Total líquido do orçamento</span><strong>{{ formatMoney(totals().net) }}</strong></div>
              </div>
            </apex-form-section>

            <apex-form-actions
              cancelLabel="Cancelar"
              [submitLabel]="isEdit() ? 'Salvar alterações' : 'Salvar orçamento'"
              [loading]="saving()"
              [disabled]="!!nonEditableReason() || rows.length === 0 || !clienteNome.trim() || !validade"
              (cancelled)="cancel()"
              (submitted)="save()"
            />
          </div>
        }
      </main>
    </ion-content>
  `,
  styles: [`
    .quote-form-page { display: grid; gap: 14px; }
    .catalog-picker { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    .catalog-picker select { flex: 1 1 280px; }
    .items-editor { display: grid; gap: 10px; }
    .item-row-card { border: 1px solid var(--apex-border-default); border-radius: var(--apex-radius-md); padding: 10px; }
    .item-grid { align-items: end; display: grid; gap: 8px; grid-template-columns: minmax(180px, 2fr) 90px 100px 115px 95px auto; }
    .item-subtotal { align-items: center; display: flex; gap: 6px; justify-content: flex-end; }
    .item-subtotal span { color: var(--apex-text-muted); font-size: var(--apex-font-size-xs); }
    .span-full { grid-column: 1 / -1; }
    .totals-card { background: var(--apex-bg-surface-muted); border: 1px solid var(--apex-border-subtle); border-radius: var(--apex-radius-md); display: grid; gap: 6px; padding: 12px; }
    .totals-card > div { display: flex; justify-content: space-between; font-size: 0.9rem; }
    .grand-total { border-top: 1px dashed var(--apex-border-default); font-size: 1.05rem; padding-top: 6px; }
    .empty-hint { color: var(--apex-text-muted); margin: 0; }
    @media (max-width: 960px) { .item-grid { grid-template-columns: 1fr 1fr; } }
  `]
})
export class QuoteFormPage implements HasUnsavedChanges {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly api = inject(ApexApiService);
  private readonly quotesApi = inject(QuotesApiService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  readonly units = UNITS;
  readonly products = signal<Produto[]>([]);
  readonly clients = signal<Cliente[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly dirty = signal(false);
  readonly isEdit = signal(false);
  readonly nonEditableReason = signal('');
  readonly errorMessage = signal('');
  readonly errorTraceId = signal<string | undefined>(undefined);

  readonly breadcrumbs = computed<ApexBreadcrumb[]>(() => [
    { label: 'Início', link: '/' },
    { label: 'Orçamentos', link: '/quotes' },
    { label: this.isEdit() ? 'Editar orçamento' : 'Novo orçamento' }
  ]);

  private editId: number | null = null;
  private nextLocalId = 1;

  selectedProductId: number | null = null;
  clienteId: number | null = null;
  clienteNome = 'Consumidor Final';
  clienteDocumento = '';
  clienteTelefone = '';
  validade = defaultValidityIsoDate();
  condicaoPagamentoDescricao = '';
  descontoGeralPct = 0;
  valorFrete = 0;
  modalidadeEntrega: ModalidadeEntrega = 'RETIRADA_IMEDIATA';
  prazoEntregaDias: number | null = null;
  observacoes = '';
  rows: QuoteDraftRow[] = [];

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const idParam = params.get('id');
      const parsedId = idParam ? Number(idParam) : 0;
      if (parsedId > 0) {
        this.isEdit.set(true);
        this.editId = parsedId;
      } else {
        this.isEdit.set(false);
        this.editId = null;
      }
      this.loadInitialData();
    });
  }

  hasUnsavedChanges(): boolean {
    return this.dirty() && !this.saving();
  }

  markDirty(): void {
    this.dirty.set(true);
  }

  loadInitialData(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.nonEditableReason.set('');

    const quoteReq$: Observable<OrcamentoComercial | null> = this.editId
      ? this.quotesApi.getById(this.editId)
      : of(null);

    forkJoin({
      products: this.api.list<Produto>('/api/produtos').pipe(catchError(() => of([] as Produto[]))),
      clients: this.api.list<Cliente>('/api/clientes').pipe(catchError(() => of([] as Cliente[]))),
      quote: quoteReq$.pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Não foi possível carregar o orçamento para edição.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        })
      )
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ products, clients, quote }) => {
        this.products.set(products.filter((p) => (p.status ?? 1) !== 0));
        this.clients.set(clients);

        if (quote) {
          this.clienteId = quote.clienteId ?? null;
          this.clienteNome = quote.clienteNome;
          this.clienteDocumento = quote.clienteDocumento ?? '';
          this.clienteTelefone = quote.clienteTelefone ?? '';
          this.validade = quote.validade || defaultValidityIsoDate();
          this.condicaoPagamentoDescricao = quote.condicaoPagamentoDescricao ?? '';
          this.descontoGeralPct = Number(quote.descontoAplicadoPct ?? 0);
          this.valorFrete = Number(quote.valorFrete ?? 0);
          this.modalidadeEntrega = quote.modalidadeEntrega ?? 'RETIRADA_IMEDIATA';
          this.prazoEntregaDias = quote.prazoEntregaDias ?? null;
          this.observacoes = quote.observacoes ?? '';
          this.rows = quote.itens.map((item) => ({
            localId: this.nextLocalId++,
            produtoId: item.produtoId ?? null,
            codigoItem: item.codigoItem ?? '',
            descricaoItem: item.descricaoItem,
            unidadeMedida: item.unidadeMedida || 'UN',
            quantidade: Number(item.quantidade || 1),
            valorUnitario: Number(item.valorUnitario || 0),
            descontoPercentual: Number(item.descontoPercentual ?? 0)
          }));
          if (!isQuoteEditable(quote.status)) {
            this.nonEditableReason.set(
              `Orçamento com status ${quote.status} não pode ser editado. Apenas RASCUNHO ou ENVIADO permitem alteração.`
            );
          }
        }
        this.dirty.set(false);
      });
  }

  onClientSelected(clientId: number | null): void {
    this.clienteId = clientId;
    if (clientId) {
      const client = this.clients().find((c) => c.idCliente === clientId);
      if (client) {
        this.clienteNome = client.nomeRazao;
        this.clienteDocumento = client.cpfCnpj ?? '';
        this.clienteTelefone = client.telefone ?? client.celular ?? '';
      }
    }
    this.markDirty();
  }

  addCatalogProduct(): void {
    const prod = this.products().find((p) => p.idProduto === this.selectedProductId);
    if (!prod) {
      return;
    }
    this.rows = [
      ...this.rows,
      {
        localId: this.nextLocalId++,
        produtoId: prod.idProduto ?? null,
        codigoItem: prod.codigoInterno ?? prod.codigoBarras ?? '',
        descricaoItem: prod.descricao,
        unidadeMedida: prod.unidadeMedida || 'UN',
        quantidade: 1,
        valorUnitario: Number(prod.valorVenda || 0),
        descontoPercentual: 0
      }
    ];
    this.selectedProductId = null;
    this.markDirty();
  }

  addManualRow(): void {
    this.rows = [
      ...this.rows,
      {
        localId: this.nextLocalId++,
        produtoId: null,
        codigoItem: '',
        descricaoItem: '',
        unidadeMedida: 'UN',
        quantidade: 1,
        valorUnitario: 0,
        descontoPercentual: 0
      }
    ];
    this.markDirty();
  }

  removeRow(localId: number): void {
    this.rows = this.rows.filter((r) => r.localId !== localId);
    this.markDirty();
  }

  rowQtyStep(row: QuoteDraftRow): number {
    return FRACTIONAL_UNITS.has(String(row.unidadeMedida || '').toUpperCase()) ? 0.001 : 1;
  }

  rowNetTotal(row: QuoteDraftRow): number {
    const gross = roundMoney(Math.max(0, Number(row.quantidade) || 0) * Math.max(0, Number(row.valorUnitario) || 0));
    const pct = Math.min(100, Math.max(0, Number(row.descontoPercentual) || 0));
    const desc = roundMoney((gross * pct) / 100);
    return roundMoney(Math.max(0, gross - desc));
  }

  totals(): { gross: number; totalDiscount: number; freight: number; net: number } {
    let gross = 0;
    let itemsNet = 0;
    for (const row of this.rows) {
      const rowGross = roundMoney(Math.max(0, Number(row.quantidade) || 0) * Math.max(0, Number(row.valorUnitario) || 0));
      gross = roundMoney(gross + rowGross);
      itemsNet = roundMoney(itemsNet + this.rowNetTotal(row));
    }
    const itemDiscounts = roundMoney(Math.max(0, gross - itemsNet));
    const generalPct = Math.min(100, Math.max(0, Number(this.descontoGeralPct) || 0));
    const generalDiscount = roundMoney((itemsNet * generalPct) / 100);
    const freight = Math.max(0, roundMoney(Number(this.valorFrete) || 0));
    const net = roundMoney(Math.max(0, itemsNet - generalDiscount + freight));
    return {
      gross,
      totalDiscount: roundMoney(itemDiscounts + generalDiscount),
      freight,
      net
    };
  }

  save(): void {
    if (this.saving() || this.nonEditableReason() || this.rows.length === 0 || !this.clienteNome.trim()) {
      return;
    }

    const itens: OrcamentoComercialItemRequest[] = this.rows.map((r) => ({
      produtoId: r.produtoId,
      codigoItem: r.codigoItem.trim() || undefined,
      descricaoItem: r.descricaoItem.trim(),
      unidadeMedida: r.unidadeMedida || 'UN',
      quantidade: Number(r.quantidade),
      valorUnitario: Number(r.valorUnitario),
      descontoPercentual: Number(r.descontoPercentual || 0)
    }));

    const payload: CriarOrcamentoComercialRequest = {
      clienteId: this.clienteId,
      clienteNome: this.clienteNome.trim(),
      clienteDocumento: this.clienteDocumento.trim() || undefined,
      clienteTelefone: this.clienteTelefone.trim() || undefined,
      vendedorUsuarioId: this.auth.user()?.usuarioId ?? undefined,
      validade: this.validade,
      descontoGeralPct: Number(this.descontoGeralPct || 0),
      valorFrete: Number(this.valorFrete || 0),
      modalidadeEntrega: this.modalidadeEntrega,
      prazoEntregaDias: this.prazoEntregaDias,
      condicaoPagamentoDescricao: this.condicaoPagamentoDescricao.trim() || undefined,
      observacoes: this.observacoes.trim() || undefined,
      itens
    };

    this.saving.set(true);
    this.errorMessage.set('');
    this.errorTraceId.set(undefined);

    const request$ = this.editId
      ? this.quotesApi.update(this.editId, payload)
      : this.quotesApi.create(payload);

    request$
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Não foi possível salvar o orçamento.');
          this.errorMessage.set(parsed.message);
          this.errorTraceId.set(parsed.traceId);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((saved) => {
        if (!saved) {
          return;
        }
        this.dirty.set(false);
        this.toast.success(
          this.editId
            ? `Orçamento ${saved.numeroOrcamento} atualizado.`
            : `Orçamento ${saved.numeroOrcamento} salvo com sucesso.`
        );
        void this.router.navigate(['/quotes', saved.id]);
      });
  }

  cancel(): void {
    if (this.editId) {
      void this.router.navigate(['/quotes', this.editId]);
      return;
    }
    void this.router.navigate(['/quotes']);
  }

  formatMoney = (v: number) => formatCurrencyBrl(v);
}
