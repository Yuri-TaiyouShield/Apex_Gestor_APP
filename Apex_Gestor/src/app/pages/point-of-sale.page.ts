import { CommonModule } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonContent,
  IonIcon,
  IonInput,
  IonItem,
  IonNote,
  IonSearchbar,
  IonSelect,
  IonSelectOption,
  IonTextarea
} from '@ionic/angular/standalone';
import { catchError, forkJoin, of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import {
  calculateItemDiscount,
  calculateSaleSummary,
  discountPercentFromValue,
  discountValueFromPercent,
  roundMoney
} from '../core/discount-math';
import { Cliente, CondicaoPagamento, DescontoTipo, Produto } from '../core/models';
import { PdvDraftStateService } from '../core/pdv-draft-state.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { currency } from '../core/view-utils';
import { WorkspaceTabsService } from '../core/workspace-tabs.service';

interface CartItem {
  produto: Produto;
  quantidade: number;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
}

@Component({
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonContent,
    IonCard,
    IonCardHeader,
    IonCardTitle,
    IonCardSubtitle,
    IonCardContent,
    IonSearchbar,
    IonButton,
    IonIcon,
    IonItem,
    IonSelect,
    IonSelectOption,
    IonInput,
    IonTextarea,
    IonNote
  ],
  template: `
    <ion-content>
      <main class="page pdv-page">
        <header class="page-header">
          <div>
            <span class="page-kicker">Ponto de Venda Multiaba</span>
            <h1>Frente de Loja · Pré-venda</h1>
            <p>Preserva carrinho, descontos e observações ao alternar abas. Pagamentos são finalizados no Caixa.</p>
          </div>
          <div class="pdv-header-badges">
            @if (session.activeFilialNome()) {
              <span class="branch-pill">
                <ion-icon name="business-outline" aria-hidden="true"></ion-icon>
                {{ session.activeFilialNome() }}
                @if (session.activeFilialCnpj()) {
                  · {{ session.activeFilialCnpj() }}
                }
              </span>
            }
            @if (cart.length > 0) {
              <ion-button fill="outline" color="warning" (click)="confirmClearDraft()">
                Limpar rascunho
              </ion-button>
            }
          </div>
        </header>

        <section class="pdv-grid">
          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>Catálogo disponível</ion-card-title>
              <ion-card-subtitle>Pesquise por descrição ou código de barras para adicionar ao carrinho.</ion-card-subtitle>
            </ion-card-header>
            <ion-card-content>
              <ion-searchbar
                placeholder="Buscar produto por descrição ou código..."
                [(ngModel)]="search"
                (ngModelChange)="syncDraft()"
              ></ion-searchbar>

              <div class="product-list">
                @for (item of filteredProducts(); track item.idProduto) {
                  <div class="product-row">
                    <div>
                      <strong>{{ item.descricao }}</strong>
                      <span>Estoque: {{ item.quantidadeEstoque }} · {{ money(item.valorVenda) }}</span>
                    </div>
                    <ion-button size="small" (click)="addToCart(item)" [disabled]="item.quantidadeEstoque <= 0">
                      Adicionar
                    </ion-button>
                  </div>
                } @empty {
                  <div class="empty-catalog">Nenhum produto encontrado para esta filial.</div>
                }
              </div>
            </ion-card-content>
          </ion-card>

          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>Resumo da venda em andamento</ion-card-title>
              <ion-card-subtitle>Selecione ou cadastre o cliente sem perder esta venda.</ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              <div class="client-picker-block">
                <div class="client-picker-row">
                  <ion-input
                    label="Filtrar cliente"
                    label-placement="stacked"
                    placeholder="Nome, CPF/CNPJ ou telefone..."
                    [(ngModel)]="clientSearch"
                    (ngModelChange)="syncDraft()"
                  ></ion-input>
                  <ion-button
                    type="button"
                    fill="outline"
                    size="small"
                    class="new-client-btn"
                    (click)="openNewClientTab()"
                  >
                    <ion-icon slot="start" name="people-outline" aria-hidden="true"></ion-icon>
                    + Cadastrar cliente
                  </ion-button>
                </div>

                <ion-item>
                  <ion-select
                    label="Cliente"
                    label-placement="stacked"
                    [(ngModel)]="clientId"
                    (ngModelChange)="syncDraft()"
                  >
                    @for (client of filteredClients(); track client.idCliente) {
                      <ion-select-option [value]="client.idCliente">
                        {{ client.nomeRazao }}{{ client.cpfCnpj ? ' (' + client.cpfCnpj + ')' : '' }}
                      </ion-select-option>
                    }
                  </ion-select>
                </ion-item>
              </div>

              @if (cart.length > 0) {
                <div class="cart-list">
                  @for (item of cart; track item.produto.idProduto) {
                    @let calc = itemSummary(item);
                    <div class="cart-item-card">
                      <div class="cart-row">
                        <div class="cart-info">
                          <strong>{{ item.produto.descricao }}</strong>
                          <span>{{ money(item.produto.valorVenda) }} un · Bruto {{ money(calc.gross) }}</span>
                        </div>
                        <div class="cart-actions">
                          <ion-button fill="outline" size="small" (click)="updateQty(item, -1)">-</ion-button>
                          <span class="qty-badge">{{ item.quantidade }}</span>
                          <ion-button fill="outline" size="small" (click)="updateQty(item, 1)">+</ion-button>
                        </div>
                      </div>
                      <div class="item-discount-row">
                        <label>
                          <span>Desc. %</span>
                          <input
                            type="number"
                            min="0"
                            max="100"
                            step="0.01"
                            [ngModel]="item.descontoPercentual"
                            (ngModelChange)="onItemDiscountPercentChange(item, $event)"
                          />
                        </label>
                        <label>
                          <span>Desc. R$</span>
                          <input
                            type="number"
                            min="0"
                            [max]="calc.gross"
                            step="0.01"
                            [ngModel]="item.descontoValor"
                            (ngModelChange)="onItemDiscountValueChange(item, $event)"
                          />
                        </label>
                        <strong class="item-net">Líquido: {{ money(calc.net) }}</strong>
                      </div>
                    </div>
                  }
                </div>
              } @else {
                <ion-note>Nenhum produto adicionado à venda ainda.</ion-note>
              }

              <section class="discount-panel">
                <div class="panel-head">
                  <strong>Desconto geral da venda</strong>
                  <small>Calculado sobre o subtotal após descontos dos itens.</small>
                </div>
                <div class="discount-inputs">
                  <ion-item>
                    <ion-input
                      type="number"
                      min="0"
                      max="100"
                      step="0.01"
                      label="Percentual (%)"
                      label-placement="stacked"
                      [ngModel]="saleDiscountPercent"
                      (ngModelChange)="onSaleDiscountPercentChange($event)"
                    ></ion-input>
                  </ion-item>
                  <ion-item>
                    <ion-input
                      type="number"
                      min="0"
                      step="0.01"
                      label="Valor fixo (R$)"
                      label-placement="stacked"
                      [ngModel]="saleDiscountValue"
                      (ngModelChange)="onSaleDiscountValueChange($event)"
                    ></ion-input>
                  </ion-item>
                </div>

                @if (saleSummary().totalDiscounts > 0) {
                  <ion-item>
                    <ion-input
                      label="Motivo do desconto"
                      label-placement="stacked"
                      placeholder="Ex.: campanha, condição comercial..."
                      [(ngModel)]="motivoDesconto"
                      (ngModelChange)="syncDraft()"
                    ></ion-input>
                  </ion-item>
                }

                @if (saleSummary().requiresManagerOverride) {
                  <div class="apex-banner is-warning" role="alert">
                    <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                    <span>
                      Desconto total ({{ saleSummary().effectivePercentOnGross | number:'1.1-2' }}% / {{ money(saleSummary().totalDiscounts) }}) acima da alçada padrão (10% ou R$ 50,00). O envio exige perfil Gerente/Dono ou justificativa auditada.
                    </span>
                  </div>
                }
              </section>

              <ion-item>
                <ion-select
                  label="Condição comercial combinada"
                  label-placement="stacked"
                  [(ngModel)]="paymentConditionId"
                  (ngModelChange)="syncDraft()"
                >
                  <ion-select-option [value]="null">Definir no Caixa</ion-select-option>
                  @for (condition of conditions(); track condition.idCondicaoPagamento) {
                    <ion-select-option [value]="condition.idCondicaoPagamento">
                      {{ condition.nome }} ({{ condition.quantidadeParcelas }}x)
                    </ion-select-option>
                  }
                </ion-select>
              </ion-item>

              <section class="notes-panel">
                <strong>Observações operacionais desta venda</strong>
                <ion-item>
                  <ion-textarea
                    label="A. Observações gerais da venda"
                    label-placement="stacked"
                    rows="2"
                    maxlength="500"
                    placeholder="Atendimento, preferências ou orientações desta compra..."
                    [(ngModel)]="observacao"
                    (ngModelChange)="syncDraft()"
                  ></ion-textarea>
                </ion-item>
                <ion-item>
                  <ion-textarea
                    label="B. Informações sobre entrega"
                    label-placement="stacked"
                    rows="2"
                    maxlength="500"
                    placeholder="Preferência de horário, contato no local ou endereço específico desta compra..."
                    [(ngModel)]="observacaoEntrega"
                    (ngModelChange)="syncDraft()"
                  ></ion-textarea>
                </ion-item>
                <ion-item>
                  <ion-textarea
                    label="C. Informações financeiras e comerciais"
                    label-placement="stacked"
                    rows="2"
                    maxlength="500"
                    placeholder="Combinações comerciais. Valores pagos e prazos também devem ser lançados no pagamento."
                    [(ngModel)]="observacaoFinanceira"
                    (ngModelChange)="syncDraft()"
                  ></ion-textarea>
                </ion-item>
              </section>

              <div class="summary-box">
                <div><span>Bruto dos itens</span><strong>{{ money(saleSummary().itemsGross) }}</strong></div>
                <div><span>Descontos nos itens</span><strong>-{{ money(saleSummary().itemDiscountsTotal) }}</strong></div>
                <div><span>Desconto da venda ({{ saleSummary().saleDiscountPercent | number:'1.1-2' }}%)</span><strong>-{{ money(saleSummary().saleDiscountValue) }}</strong></div>
                <div class="summary-total"><span>Total líquido</span><strong>{{ money(saleSummary().finalTotal) }}</strong></div>
              </div>

              <ion-button expand="block" (click)="checkout()" [disabled]="cart.length === 0 || !clientId || submitting()">
                {{ submitting() ? 'Enviando...' : 'Enviar para o Caixa' }}
              </ion-button>

              @if (feedback()) {
                <ion-note [color]="feedbackError() ? 'danger' : 'primary'">{{ feedback() }}</ion-note>
              }
            </ion-card-content>
          </ion-card>
        </section>
      </main>
    </ion-content>
  `,
  styles: [`
    .pdv-page { max-width: 1560px; }
    .pdv-header-badges { align-items: center; display: flex; flex-wrap: wrap; gap: 10px; }
    .branch-pill {
      align-items: center;
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border);
      border-radius: 999px;
      display: inline-flex;
      font-size: 0.8rem;
      font-weight: 600;
      gap: 6px;
      padding: 6px 12px;
    }
    .pdv-grid { display: grid; gap: 16px; grid-template-columns: minmax(0, 1.05fr) minmax(0, 1.15fr); align-items: start; }
    .product-list { display: grid; gap: 10px; max-height: 62vh; overflow-y: auto; padding-right: 4px; }
    .product-row { align-items: center; border-bottom: 1px solid var(--apex-border); display: flex; justify-content: space-between; gap: 12px; padding: 10px 0; }
    .product-row strong { display: block; }
    .product-row span { color: var(--apex-text-muted); font-size: 0.82rem; }
    .client-picker-block { display: grid; gap: 8px; }
    .client-picker-row { align-items: flex-end; display: grid; gap: 8px; grid-template-columns: minmax(0, 1fr) auto; }
    .new-client-btn { white-space: nowrap; }
    .cart-list { display: grid; gap: 10px; }
    .cart-item-card { border: 1px solid var(--apex-border); border-radius: 12px; display: grid; gap: 8px; padding: 10px 12px; }
    .cart-row { align-items: center; display: flex; justify-content: space-between; gap: 10px; }
    .cart-info strong { display: block; }
    .cart-info span { color: var(--apex-text-muted); font-size: 0.8rem; }
    .cart-actions { align-items: center; display: flex; gap: 6px; }
    .qty-badge { font-weight: 700; min-width: 24px; text-align: center; }
    .item-discount-row { align-items: center; display: grid; gap: 8px; grid-template-columns: 1fr 1fr auto; }
    .item-discount-row label { display: grid; font-size: 0.74rem; color: var(--apex-text-muted); gap: 3px; }
    .item-discount-row input {
      background: var(--apex-bg-input);
      border: 1px solid var(--apex-border);
      border-radius: 8px;
      color: var(--apex-text-primary);
      padding: 6px 8px;
      width: 100%;
    }
    .item-net { font-size: 0.86rem; white-space: nowrap; }
    .discount-panel, .notes-panel { border: 1px solid var(--apex-border); border-radius: 12px; display: grid; gap: 8px; padding: 12px; }
    .panel-head small { color: var(--apex-text-muted); display: block; font-size: 0.78rem; }
    .discount-inputs { display: grid; gap: 8px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .summary-box { border-top: 1px solid var(--apex-border); display: grid; gap: 6px; padding-top: 10px; }
    .summary-box > div { display: flex; justify-content: space-between; font-size: 0.9rem; }
    .summary-total { border-top: 1px dashed var(--apex-border); font-size: 1.05rem; padding-top: 6px; }
    .empty-catalog { color: var(--apex-text-muted); padding: 16px 0; }
    @media (max-width: 1040px) { .pdv-grid { grid-template-columns: 1fr; } }
    @media (max-width: 600px) { .client-picker-row, .discount-inputs, .item-discount-row { grid-template-columns: 1fr; } }
  `]
})
export class PointOfSalePage {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);
  private readonly pdvDraft = inject(PdvDraftStateService);
  private readonly workspaceTabs = inject(WorkspaceTabsService, { optional: true });
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  readonly session = inject(SessionService);
  readonly money = currency;

  readonly products = signal<Produto[]>([]);
  readonly clients = signal<Cliente[]>([]);
  readonly conditions = signal<CondicaoPagamento[]>([]);
  readonly feedback = signal('');
  readonly feedbackError = signal(false);
  readonly submitting = signal(false);

  search = '';
  clientSearch = '';
  clientId: number | null = null;
  observacao = '';
  observacaoEntrega = '';
  observacaoFinanceira = '';
  paymentConditionId: number | null = null;
  saleDiscountType: DescontoTipo = 'NENHUM';
  saleDiscountPercent = 0;
  saleDiscountValue = 0;
  motivoDesconto = '';
  cart: CartItem[] = [];

  constructor() {
    this.restoreLocalFromDraft();
    this.loadCatalogs();

    this.workspaceTabs?.entityMutated$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((event) => {
        if (event.entity === 'clients') {
          const created = event.detail as Cliente | undefined;
          this.refreshClientsAndSelect(created?.idCliente);
        }
      });

    const onFilialChanged = () => {
      this.restoreLocalFromDraft();
      this.loadCatalogs(true);
    };
    window.addEventListener('apex-filial-changed', onFilialChanged);
    this.destroyRef.onDestroy(() => window.removeEventListener('apex-filial-changed', onFilialChanged));
  }

  loadCatalogs(forceRefresh = false): void {
    forkJoin({
      products: this.api.list<Produto>('/api/produtos', { refresh: forceRefresh }),
      clients: this.api.list<Cliente>('/api/clientes', { refresh: forceRefresh }),
      conditions: this.api.list<CondicaoPagamento>('/api/condicoes-pagamento', { refresh: forceRefresh }).pipe(
        catchError(() => of([] as CondicaoPagamento[]))
      )
    })
      .pipe(catchError(() => of({ products: [] as Produto[], clients: [] as Cliente[], conditions: [] as CondicaoPagamento[] })))
      .subscribe(({ products, clients, conditions }) => {
        this.products.set(products);
        this.clients.set(clients);
        this.conditions.set(conditions);

        if (!this.clientId || !clients.some((c) => c.idCliente === this.clientId)) {
          this.clientId = clients[0]?.idCliente ?? null;
        }
        this.reconcileCartWithCatalog(products);
      });
  }

  refreshClientsAndSelect(targetClientId?: number): void {
    this.api.list<Cliente>('/api/clientes', { refresh: true })
      .pipe(catchError(() => of([] as Cliente[])))
      .subscribe((clients) => {
        this.clients.set(clients);
        if (targetClientId && clients.some((c) => c.idCliente === targetClientId)) {
          this.clientId = targetClientId;
          this.syncDraft();
          this.toast.success('Lista de clientes atualizada e novo cliente selecionado no PDV.');
        }
      });
  }

  openNewClientTab(): void {
    this.syncDraft();
    this.workspaceTabs?.openChildTab('/clients/new', {}, { title: 'Novo cliente', icon: 'people-outline' });
  }

  filteredProducts(): Produto[] {
    const query = this.search.trim().toLowerCase();
    return this.products().filter(
      (item) =>
        (item.status ?? 1) !== 0 &&
        (!query ||
          item.descricao.toLowerCase().includes(query) ||
          (item.codigoBarras ?? '').toLowerCase().includes(query) ||
          (item.codigoInterno ?? '').toLowerCase().includes(query))
    );
  }

  filteredClients(): Cliente[] {
    const query = this.clientSearch.trim().toLowerCase();
    if (!query) {
      return this.clients();
    }
    return this.clients().filter((c) =>
      c.nomeRazao.toLowerCase().includes(query) ||
      (c.cpfCnpj ?? '').toLowerCase().includes(query) ||
      (c.telefone ?? '').toLowerCase().includes(query)
    );
  }

  addToCart(produto: Produto): void {
    const current = this.cart.find((item) => item.produto.idProduto === produto.idProduto);
    if (current) {
      if (current.quantidade < produto.quantidadeEstoque) {
        current.quantidade += 1;
        this.recalculateItemDiscount(current);
      }
    } else {
      this.cart = [
        ...this.cart,
        {
          produto,
          quantidade: 1,
          descontoTipo: 'NENHUM',
          descontoPercentual: 0,
          descontoValor: 0
        }
      ];
    }
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
  }

  updateQty(item: CartItem, delta: number): void {
    const next = item.quantidade + delta;
    if (next <= 0) {
      this.cart = this.cart.filter((row) => row !== item);
    } else if (next <= item.produto.quantidadeEstoque) {
      item.quantidade = next;
      this.recalculateItemDiscount(item);
    }
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
  }

  itemSummary(item: CartItem) {
    return calculateItemDiscount(
      item.produto.valorVenda,
      item.quantidade,
      item.descontoTipo,
      item.descontoPercentual,
      item.descontoValor
    );
  }

  onItemDiscountPercentChange(item: CartItem, raw: number): void {
    const gross = roundMoney(item.produto.valorVenda * item.quantidade);
    const pct = Math.min(100, Math.max(0, Number(raw) || 0));
    item.descontoTipo = pct > 0 ? 'PERCENTUAL' : 'NENHUM';
    item.descontoPercentual = pct;
    item.descontoValor = discountValueFromPercent(gross, pct);
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
  }

  onItemDiscountValueChange(item: CartItem, raw: number): void {
    const gross = roundMoney(item.produto.valorVenda * item.quantidade);
    const val = Math.min(gross, Math.max(0, roundMoney(Number(raw) || 0)));
    item.descontoTipo = val > 0 ? 'VALOR' : 'NENHUM';
    item.descontoValor = val;
    item.descontoPercentual = discountPercentFromValue(gross, val);
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
  }

  onSaleDiscountPercentChange(raw: number): void {
    const subtotalAfterItems = this.itemsNetBeforeSaleDiscount();
    const pct = Math.min(100, Math.max(0, Number(raw) || 0));
    this.saleDiscountType = pct > 0 ? 'PERCENTUAL' : 'NENHUM';
    this.saleDiscountPercent = pct;
    this.saleDiscountValue = discountValueFromPercent(subtotalAfterItems, pct);
    this.syncDraft();
  }

  onSaleDiscountValueChange(raw: number): void {
    const subtotalAfterItems = this.itemsNetBeforeSaleDiscount();
    const val = Math.min(subtotalAfterItems, Math.max(0, roundMoney(Number(raw) || 0)));
    this.saleDiscountType = val > 0 ? 'VALOR' : 'NENHUM';
    this.saleDiscountValue = val;
    this.saleDiscountPercent = discountPercentFromValue(subtotalAfterItems, val);
    this.syncDraft();
  }

  saleSummary() {
    let itemsGross = 0;
    let itemDiscountsTotal = 0;
    for (const item of this.cart) {
      const calc = this.itemSummary(item);
      itemsGross = roundMoney(itemsGross + calc.gross);
      itemDiscountsTotal = roundMoney(itemDiscountsTotal + calc.discountValue);
    }
    return calculateSaleSummary(
      itemsGross,
      itemDiscountsTotal,
      this.saleDiscountType,
      this.saleDiscountPercent,
      this.saleDiscountValue
    );
  }

  async confirmClearDraft(): Promise<void> {
    const ok = await this.dialog.confirm({
      title: 'Limpar rascunho da venda?',
      message: 'Todos os produtos, descontos e observações preenchidos nesta pré-venda serão apagados.',
      confirmLabel: 'Limpar',
      cancelLabel: 'Manter',
      tone: 'warning'
    });
    if (!ok) {
      return;
    }
    this.pdvDraft.clearDraft();
    this.restoreLocalFromDraft();
    this.workspaceTabs?.setTabDirtyByPath('/pos', false);
  }

  checkout(): void {
    if (!this.clientId || this.cart.length === 0 || this.submitting()) {
      return;
    }
    const summary = this.saleSummary();
    this.submitting.set(true);
    this.feedback.set('');
    this.feedbackError.set(false);

    this.api
      .checkoutVenda({
        clienteId: this.clientId,
        usuarioId: this.auth.user()?.usuarioId ?? 0,
        desconto: this.saleDiscountType === 'PERCENTUAL' ? 0 : summary.saleDiscountValue,
        descontoTipo: this.saleDiscountType,
        descontoPercentual: this.saleDiscountType === 'PERCENTUAL' ? summary.saleDiscountPercent : undefined,
        motivoDesconto: this.motivoDesconto.trim() || undefined,
        observacao: this.observacao.trim() || undefined,
        observacaoEntrega: this.observacaoEntrega.trim() || undefined,
        observacaoFinanceira: this.observacaoFinanceira.trim() || undefined,
        condicaoPagamentoId: this.paymentConditionId ?? undefined,
        itens: this.cart.map((item) => {
          const itemCalc = this.itemSummary(item);
          return {
            produtoId: item.produto.idProduto ?? 0,
            quantidade: item.quantidade,
            descontoTipo: item.descontoTipo,
            descontoValor: item.descontoTipo === 'VALOR' ? itemCalc.discountValue : undefined,
            descontoPercentual: item.descontoTipo === 'PERCENTUAL' ? itemCalc.discountPercent : undefined
          };
        })
      })
      .pipe(
        catchError((error) => {
          this.feedbackError.set(true);
          this.feedback.set(error?.error?.detail || 'Não foi possível enviar a pré-venda ao Caixa.');
          this.submitting.set(false);
          return of(null);
        })
      )
      .subscribe((venda) => {
        this.submitting.set(false);
        if (!venda) {
          return;
        }
        const numero = venda['numeroVenda'] || '#' + (venda['idVenda'] ?? '');
        this.feedbackError.set(false);
        this.feedback.set(`Pré-venda ${numero} enviada para pagamento no Caixa.`);
        this.toast.success(`Pré-venda ${numero} enviada ao Caixa.`);
        this.pdvDraft.clearDraft();
        this.resetFormAfterCheckout();
        this.loadCatalogs(true);
      });
  }

  syncDraft(): void {
    this.pdvDraft.saveDraft({
      selectedClientId: this.clientId,
      clientSearch: this.clientSearch,
      productSearch: this.search,
      observacao: this.observacao,
      observacaoEntrega: this.observacaoEntrega,
      observacaoFinanceira: this.observacaoFinanceira,
      condicaoPagamentoId: this.paymentConditionId,
      descontoTipo: this.saleDiscountType,
      descontoPercentual: this.saleDiscountPercent,
      descontoValor: this.saleDiscountValue,
      motivoDesconto: this.motivoDesconto,
      items: this.cart.map((item) => ({
        produtoId: item.produto.idProduto ?? 0,
        quantidade: item.quantidade,
        descontoTipo: item.descontoTipo,
        descontoPercentual: item.descontoPercentual,
        descontoValor: item.descontoValor
      }))
    });
    this.workspaceTabs?.setTabDirtyByPath('/pos', this.pdvDraft.hasDirtyDraft());
  }

  private itemsNetBeforeSaleDiscount(): number {
    let total = 0;
    for (const item of this.cart) {
      total = roundMoney(total + this.itemSummary(item).net);
    }
    return total;
  }

  private recalculateItemDiscount(item: CartItem): void {
    const gross = roundMoney(item.produto.valorVenda * item.quantidade);
    if (item.descontoTipo === 'PERCENTUAL') {
      item.descontoValor = discountValueFromPercent(gross, item.descontoPercentual);
    } else if (item.descontoTipo === 'VALOR') {
      item.descontoValor = Math.min(gross, item.descontoValor);
      item.descontoPercentual = discountPercentFromValue(gross, item.descontoValor);
    }
  }

  private recalculateSaleDiscountFromType(): void {
    const net = this.itemsNetBeforeSaleDiscount();
    if (this.saleDiscountType === 'PERCENTUAL') {
      this.saleDiscountValue = discountValueFromPercent(net, this.saleDiscountPercent);
    } else if (this.saleDiscountType === 'VALOR') {
      this.saleDiscountValue = Math.min(net, this.saleDiscountValue);
      this.saleDiscountPercent = discountPercentFromValue(net, this.saleDiscountValue);
    }
  }

  private restoreLocalFromDraft(): void {
    const draft = this.pdvDraft.getDraft();
    this.clientId = draft.selectedClientId;
    this.clientSearch = draft.clientSearch;
    this.search = draft.productSearch;
    this.observacao = draft.observacao;
    this.observacaoEntrega = draft.observacaoEntrega;
    this.observacaoFinanceira = draft.observacaoFinanceira;
    this.paymentConditionId = draft.condicaoPagamentoId;
    this.saleDiscountType = draft.descontoTipo;
    this.saleDiscountPercent = draft.descontoPercentual;
    this.saleDiscountValue = draft.descontoValor;
    this.motivoDesconto = draft.motivoDesconto;
    this.cart = [];
  }

  private reconcileCartWithCatalog(products: Produto[]): void {
    const draft = this.pdvDraft.getDraft();
    if (draft.items.length === 0) {
      return;
    }
    const byId = new Map(products.map((p) => [p.idProduto ?? 0, p]));
    const restored: CartItem[] = [];
    for (const item of draft.items) {
      const produto = byId.get(item.produtoId);
      if (produto) {
        const calc = calculateItemDiscount(
          produto.valorVenda,
          item.quantidade,
          item.descontoTipo,
          item.descontoPercentual,
          item.descontoValor
        );
        restored.push({
          produto,
          quantidade: Math.min(item.quantidade, Math.max(1, produto.quantidadeEstoque)),
          descontoTipo: item.descontoTipo,
          descontoPercentual: calc.discountPercent,
          descontoValor: calc.discountValue
        });
      }
    }
    this.cart = restored;
    this.workspaceTabs?.setTabDirtyByPath('/pos', this.pdvDraft.hasDirtyDraft());
  }

  private resetFormAfterCheckout(): void {
    this.cart = [];
    this.saleDiscountType = 'NENHUM';
    this.saleDiscountPercent = 0;
    this.saleDiscountValue = 0;
    this.motivoDesconto = '';
    this.observacao = '';
    this.observacaoEntrega = '';
    this.observacaoFinanceira = '';
    this.paymentConditionId = null;
    this.workspaceTabs?.setTabDirtyByPath('/pos', false);
  }
}
