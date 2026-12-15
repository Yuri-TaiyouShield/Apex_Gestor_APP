import { CommonModule } from '@angular/common';
import { Component, DestroyRef, ElementRef, HostListener, ViewChild, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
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
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../core/api-error';
import { ApexApiService } from '../core/apex-api.service';
import { QuotesApiService } from '../core/api/quotes-api.service';
import { AuthService } from '../core/auth.service';
import {
  calculateItemDiscount,
  calculateSaleSummary,
  discountPercentFromValue,
  discountValueFromPercent,
  roundMoney
} from '../core/discount-math';
import { formatQuantity } from '../core/formatters';
import { HardwareManagerService } from '../core/hardware/hardware-manager.service';
import { Cliente, CondicaoPagamento, DescontoTipo, Endereco, Produto } from '../core/models';
import {
  ClassificarModalidadeResponse,
  DisponibilidadeDia,
  DisponibilidadeSlotResponse,
  ModalidadeEntrega,
  groupDisponibilidadeByDay
} from '../core/models/logistics.models';
import { CriarOrcamentoComercialRequest } from '../core/models/commercial.models';
import { CatalogCacheService } from '../core/offline/catalog-cache.service';
import { draftRt } from '../core/offline/pdv-draft-persistence';
import { SyncOutboxService } from '../core/offline/sync-outbox.service';
import { PdvDraftStateService } from '../core/pdv-draft-state.service';
import { PdvShortcutsService, parseQtyBarcodeInput } from '../core/pdv/pdv-shortcuts.service';
import { CommercialDocumentPrintService, PosDraftPrintInput } from '../core/printing/commercial-document-print.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { currency } from '../core/view-utils';
import { WorkspaceTabsService } from '../core/workspace-tabs.service';
import { ApexPrintPreviewModalComponent } from '../shared/ui/apex-print-preview-modal.component';
import { PdvHardwarePanelComponent } from './pos/pdv-hardware-panel.component';
import { PdvOutboxDrawerComponent } from './pos/pdv-outbox-drawer.component';
import { PdvShortcutsBarComponent } from './pos/pdv-shortcuts-bar.component';

interface CartItem {
  produto: Produto;
  quantidade: number;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
  modalidadeEntrega?: ModalidadeEntrega;
  modalidadeMotivo?: string;
}

const FRACTIONAL_UNITS = new Set<string>(['KG', 'G', 'L', 'ML', 'M', 'CM', 'M2']);

@Component({
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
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
    IonNote,
    ApexPrintPreviewModalComponent,
    PdvShortcutsBarComponent,
    PdvOutboxDrawerComponent,
    PdvHardwarePanelComponent
  ],
  template: `
    <ion-content>
      <main class="page pdv-page">
        <header class="page-header">
          <div>
            <span class="page-kicker">Ponto de Venda Multiaba · Offline-First</span>
            <h1>Frente de Loja · Pré-venda</h1>
            <p>Persistência local multi-plataforma, atalhos F1–F10, leitura de código/balança e fila com Idempotency-Key.</p>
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
            @if (catalogCache.cachedCount() > 0) {
              <span class="branch-pill">Cache local: {{ catalogCache.cachedCount() }} itens</span>
            }
            @if (cart.length > 0) {
              <ion-button fill="outline" color="warning" (click)="confirmClearDraft()">
                Limpar rascunho (Alt+⌫)
              </ion-button>
            }
          </div>
        </header>

        <app-pdv-shortcuts-bar />
        <app-pdv-outbox-drawer />
        <app-pdv-hardware-panel (scaleWeightCaptured)="applyScaleWeightToLastItem($event)" />

        <div class="pdv-stage-strip" role="status">
          <span class="apex-pill apex-pill--warning">
            Rascunho Local {{ cart.length > 0 ? '(' + cart.length + ' item(ns))' : '(vazio)' }}
          </span>
          <span class="stage-sep">·</span>
          <a routerLink="/quotes" class="apex-pill apex-pill--info stage-link">
            Orçamentos Salvos (sem baixa de estoque)
          </a>
          <span class="stage-sep">·</span>
          <span class="apex-pill apex-pill--success">
            Venda / Pré-venda (envio ao Caixa)
          </span>
        </div>

        @if (catalogError()) {
          <div class="apex-banner is-warning" role="alert">
            <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
            <span class="banner-text">{{ catalogError() }}</span>
            <ion-button size="small" fill="outline" (click)="loadCatalogs(true)">Tentar novamente</ion-button>
          </div>
        }

        <section class="pdv-grid">
          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>Catálogo disponível</ion-card-title>
              <ion-card-subtitle>
                Use <strong>F2</strong> para buscar ou digite <code>qtd*código</code> (ex: <code>2.5*789...</code>) e pressione Enter.
              </ion-card-subtitle>
            </ion-card-header>
            <ion-card-content>
              <ion-searchbar
                #barcodeSearchInput
                placeholder="F2: Buscar descrição, código ou qtd*código..."
                [(ngModel)]="search"
                (ngModelChange)="syncDraft()"
                (keydown.enter)="handleBarcodeEnter()"
              ></ion-searchbar>

              <div class="product-list">
                @for (item of filteredProducts(); track item.idProduto) {
                  <div class="product-row">
                    <div>
                      <strong>{{ item.descricao }}</strong>
                      <span>
                        Estoque: {{ formatQty(item.quantidadeEstoque, item) }} · {{ money(item.valorVenda) }}
                        @if (item.codigoBarras) { · EAN {{ item.codigoBarras }} }
                      </span>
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
                    #clientSearchInput
                    label="Filtrar cliente (F3)"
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
                          <span>{{ money(item.produto.valorVenda) }}/{{ item.produto.unidadeMedida || 'UN' }} · Bruto {{ money(calc.gross) }}</span>
                        </div>
                        <div class="cart-actions">
                          <ion-button fill="outline" size="small" (click)="updateQty(item, -qtyStep(item.produto))">-</ion-button>
                          <input
                            class="qty-input"
                            type="number"
                            [min]="qtyStep(item.produto)"
                            [max]="item.produto.quantidadeEstoque"
                            [step]="qtyStep(item.produto)"
                            [ngModel]="item.quantidade"
                            (ngModelChange)="setItemQuantity(item, $event)"
                            [attr.aria-label]="'Quantidade de ' + item.produto.descricao"
                          />
                          <ion-button fill="outline" size="small" (click)="updateQty(item, qtyStep(item.produto))">+</ion-button>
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
                      <div class="item-logistics-row">
                        <label>
                          <span>Fluxo do item</span>
                          <select
                            class="logistics-select"
                            [ngModel]="item.modalidadeEntrega ?? tipoEntrega"
                            (ngModelChange)="onItemModalidadeChange(item, $event)"
                          >
                            <option value="RETIRADA_IMEDIATA">No Ato (Balcão)</option>
                            <option value="RETIRADA_EXPEDICAO">Retira Expedição</option>
                            <option value="ENTREGA_DOMICILIO">Entrega Domicílio</option>
                          </select>
                        </label>
                        @if (item.modalidadeMotivo) {
                          <small class="logistics-hint">{{ item.modalidadeMotivo }}</small>
                        }
                      </div>
                    </div>
                  }
                </div>
              } @else {
                <ion-note>Nenhum produto adicionado à venda ainda.</ion-note>
              }

              @if (cart.length > 0) {
                <section class="logistics-panel">
                  <div class="panel-head logistics-head">
                    <div>
                      <strong>Separação e Entrega (3 Fluxos)</strong>
                      <small>
                        @if (classificacaoGlobal(); as cls) {
                          Sugestão: {{ modalidadeLabel(cls.modalidadeDominante) }}{{ cls.pedidoHibrido ? ' (Híbrido)' : '' }} · {{ cls.pesoTotalKg | number:'1.1-2' }} kg · {{ cls.volumeTotalM3 | number:'1.2-3' }} m³
                        } @else {
                          Fluxo rápido: selecione 1-clique ou ajuste por item.
                        }
                      </small>
                    </div>
                    <div class="logistics-quick-actions">
                      <ion-button size="small" [fill]="tipoEntrega === 'RETIRADA_IMEDIATA' ? 'solid' : 'outline'" (click)="applyGlobalModalidade('RETIRADA_IMEDIATA')">
                        Tudo no Ato
                      </ion-button>
                      <ion-button size="small" [fill]="tipoEntrega === 'RETIRADA_EXPEDICAO' ? 'solid' : 'outline'" (click)="applyGlobalModalidade('RETIRADA_EXPEDICAO')">
                        Tudo Expedição
                      </ion-button>
                      <ion-button size="small" [fill]="tipoEntrega === 'ENTREGA_DOMICILIO' ? 'solid' : 'outline'" (click)="applyGlobalModalidade('ENTREGA_DOMICILIO')">
                        Tudo Entrega
                      </ion-button>
                    </div>
                  </div>

                  @if (requiresDeliveryDetails()) {
                    <div class="logistics-delivery-grid">
                      <div class="logistics-field">
                        <label for="pdv-end-entrega">Endereço do cliente</label>
                        <select id="pdv-end-entrega" class="logistics-select" [(ngModel)]="enderecoEntregaId" (ngModelChange)="syncDraft()">
                          <option [ngValue]="null">Endereço principal / a confirmar</option>
                          @for (end of selectedClientAddresses(); track end.idEndereco ?? $index) {
                            <option [ngValue]="end.idEndereco ?? null">
                              {{ end.logradouro || 'Endereço' }}{{ end.numero ? ', ' + end.numero : '' }} · {{ end.bairro || end.cidade || '' }}
                            </option>
                          }
                        </select>
                      </div>
                      <div class="logistics-field">
                        <label for="pdv-data-entrega">Data prevista</label>
                        <input
                          id="pdv-data-entrega"
                          type="date"
                          class="logistics-select"
                          [(ngModel)]="dataEntregaPrevista"
                          (ngModelChange)="onDeliveryDateChange()"
                        />
                      </div>
                      <div class="logistics-field">
                        <label for="pdv-janela-entrega">Janela disponível</label>
                        <select id="pdv-janela-entrega" class="logistics-select" [(ngModel)]="janelaEntregaId" (ngModelChange)="syncDraft()">
                          <option [ngValue]="null">Qualquer horário</option>
                          @for (slot of availableWindows(); track slot.janelaId) {
                            <option [ngValue]="slot.janelaId" [disabled]="slot.bloqueado || slot.vagasRestantes <= 0">
                              {{ slot.janelaNome }} ({{ slot.bloqueado ? 'Bloqueada' : slot.vagasRestantes + ' vagas' }})
                            </option>
                          }
                        </select>
                      </div>
                      <div class="logistics-field">
                        <label for="pdv-frete">Valor do frete (R$)</label>
                        <input
                          id="pdv-frete"
                          type="number"
                          min="0"
                          step="0.01"
                          class="logistics-select"
                          [(ngModel)]="valorFrete"
                          (ngModelChange)="syncDraft()"
                        />
                      </div>
                    </div>
                  }
                </section>
              }

              <section class="discount-panel">
                <div class="panel-head">
                  <strong>Desconto geral da venda (F6)</strong>
                  <small>Calculado sobre o subtotal após descontos dos itens.</small>
                </div>
                <div class="discount-inputs">
                  <ion-item>
                    <ion-input
                      #discountPercentInput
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
                  #paymentConditionSelect
                  label="Condição comercial combinada (F7)"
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
                @if (valorFrete > 0) {
                  <div><span>Frete</span><strong>{{ money(valorFrete) }}</strong></div>
                }
                <div class="summary-total"><span>Total líquido</span><strong>{{ money(roundMoneyValue(saleSummary().finalTotal + (valorFrete || 0))) }}</strong></div>
              </div>

              <div class="checkout-actions">
                <ion-button expand="block" (click)="checkout()" [disabled]="cart.length === 0 || !clientId || submitting() || savingQuote()">
                  {{ submitting() ? 'Processando...' : (outbox.isOnline() ? 'Enviar para o Caixa (F8)' : 'Enfileirar Pré-venda Offline (F8)') }}
                </ion-button>
                <ion-button
                  expand="block"
                  fill="outline"
                  color="secondary"
                  (click)="saveAsQuote()"
                  [disabled]="cart.length === 0 || !clientId || submitting() || savingQuote() || !outbox.isOnline()"
                >
                  <ion-icon slot="start" name="document-text-outline" aria-hidden="true"></ion-icon>
                  {{ savingQuote() ? 'Salvando orçamento...' : 'Salvar como Orçamento (sem baixa de estoque)' }}
                </ion-button>
                <div class="print-actions-row">
                  <ion-button expand="block" fill="outline" (click)="openPrintPreview()" [disabled]="cart.length === 0">
                    <ion-icon slot="start" name="eye-outline" aria-hidden="true"></ion-icon>
                    Visualizar Impressão (A4/80mm/58mm)
                  </ion-button>
                  <ion-button expand="block" fill="outline" (click)="printDraftReceipt()" [disabled]="cart.length === 0">
                    <ion-icon slot="start" name="receipt-outline" aria-hidden="true"></ion-icon>
                    Imprimir ESC/POS (F10)
                  </ion-button>
                </div>
              </div>

              @if (feedback()) {
                <ion-note [color]="feedbackError() ? 'danger' : 'primary'">{{ feedback() }}</ion-note>
              }
            </ion-card-content>
          </ion-card>
        </section>

        <apex-print-preview-modal />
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
    .qty-input { width: 74px; text-align: center; background: var(--apex-bg-input); border: 1px solid var(--apex-border); border-radius: 8px; padding: 5px 6px; color: var(--apex-text-primary); font-weight: 700; }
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
    .discount-panel, .notes-panel, .logistics-panel { border: 1px solid var(--apex-border); border-radius: 12px; display: grid; gap: 8px; padding: 12px; }
    .item-logistics-row { align-items: center; display: flex; flex-wrap: wrap; gap: 8px; justify-content: space-between; }
    .item-logistics-row label { align-items: center; color: var(--apex-text-muted); display: inline-flex; font-size: 0.74rem; gap: 6px; }
    .logistics-select { background: var(--apex-bg-input); border: 1px solid var(--apex-border); border-radius: 8px; color: var(--apex-text-primary); font-size: 0.8rem; padding: 5px 8px; }
    .logistics-hint { color: var(--apex-text-muted); font-size: 0.74rem; }
    .logistics-head { align-items: center; display: flex; flex-wrap: wrap; gap: 8px; justify-content: space-between; }
    .logistics-quick-actions { display: flex; flex-wrap: wrap; gap: 6px; }
    .logistics-delivery-grid { display: grid; gap: 8px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .logistics-field { display: grid; gap: 4px; }
    .logistics-field label { color: var(--apex-text-muted); font-size: 0.74rem; font-weight: 600; }
    .panel-head small { color: var(--apex-text-muted); display: block; font-size: 0.78rem; }
    .discount-inputs { display: grid; gap: 8px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .summary-box { border-top: 1px solid var(--apex-border); display: grid; gap: 6px; padding-top: 10px; }
    .summary-box > div { display: flex; justify-content: space-between; font-size: 0.9rem; }
    .summary-total { border-top: 1px dashed var(--apex-border); font-size: 1.05rem; padding-top: 6px; }
    .checkout-actions { display: grid; gap: 8px; }
    .print-actions-row { display: grid; gap: 8px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .pdv-stage-strip { align-items: center; display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
    .stage-sep { color: var(--apex-text-muted); }
    .stage-link { text-decoration: none; }
    .banner-text { flex: 1 1 auto; }
    .empty-catalog { color: var(--apex-text-muted); padding: 16px 0; }
    @media (max-width: 1040px) { .pdv-grid { grid-template-columns: 1fr; } }
    @media (max-width: 600px) { .client-picker-row, .discount-inputs, .item-discount-row, .print-actions-row { grid-template-columns: 1fr; } }
  `]
})
export class PointOfSalePage {
  private readonly api = inject(ApexApiService);
  private readonly quotesApi = inject(QuotesApiService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly pdvDraft = inject(PdvDraftStateService);
  private readonly workspaceTabs = inject(WorkspaceTabsService, { optional: true });
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly destroyRef = inject(DestroyRef);
  private destroyed = false;
  readonly catalogCache = inject(CatalogCacheService);
  readonly outbox = inject(SyncOutboxService);
  readonly shortcuts = inject(PdvShortcutsService);
  readonly hardware = inject(HardwareManagerService);
  readonly session = inject(SessionService);
  readonly money = currency;

  @ViewChild('barcodeSearchInput', { read: ElementRef }) barcodeSearchEl?: ElementRef<HTMLElement>;
  @ViewChild('clientSearchInput', { read: ElementRef }) clientSearchEl?: ElementRef<HTMLElement>;
  @ViewChild('discountPercentInput', { read: ElementRef }) discountInputEl?: ElementRef<HTMLElement>;
  @ViewChild('paymentConditionSelect', { read: ElementRef }) paymentSelectEl?: ElementRef<HTMLElement>;

  readonly products = signal<Produto[]>([]);
  readonly clients = signal<Cliente[]>([]);
  readonly conditions = signal<CondicaoPagamento[]>([]);
  readonly feedback = signal('');
  readonly feedbackError = signal(false);
  readonly catalogError = signal('');
  readonly submitting = signal(false);
  readonly savingQuote = signal(false);
  readonly classificacaoGlobal = signal<ClassificarModalidadeResponse | null>(null);
  readonly disponibilidadeDia = signal<DisponibilidadeDia | null>(null);

  search = '';
  clientSearch = '';
  clientId: number | null = null;
  observacao = '';
  observacaoEntrega = '';
  observacaoFinanceira = '';
  paymentConditionId: number | null = null;
  tipoEntrega: ModalidadeEntrega = 'RETIRADA_IMEDIATA';
  enderecoEntregaId: number | null = null;
  valorFrete = 0;
  dataEntregaPrevista = '';
  janelaEntregaId: number | null = null;
  saleDiscountType: DescontoTipo = 'NENHUM';
  saleDiscountPercent = 0;
  saleDiscountValue = 0;
  motivoDesconto = '';
  cart: CartItem[] = [];

  constructor() {
    this.pdvDraft.useRuntime(draftRt);
    this.restoreLocalFromDraft();
    void this.pdvDraft.hydrateCurrentScope().then(() => {
      if (this.destroyed) {
        return;
      }
      const fallbackClientId = this.clientId;
      const existingCart = this.cart;
      this.restoreLocalFromDraft();
      if (!this.clientId && fallbackClientId && this.clients().some((c) => c.idCliente === fallbackClientId)) {
        this.clientId = fallbackClientId;
      }
      if (this.products().length > 0) {
        this.reconcileCartWithCatalog(this.products());
      }
      if (this.cart.length === 0 && existingCart.length > 0) {
        this.cart = existingCart;
      }
    });
    this.loadCatalogs();

    effect(() => {
      this.pdvDraft.version();
      if (this.cart.length === 0 && this.products().length > 0 && this.pdvDraft.getDraft().items.length > 0) {
        this.restoreLocalFromDraft();
        this.reconcileCartWithCatalog(this.products());
      }
    });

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
      void this.pdvDraft.hydrateCurrentScope().then(() => {
        this.restoreLocalFromDraft();
        this.loadCatalogs(true);
      });
    };
    window.addEventListener('apex-filial-changed', onFilialChanged);
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      window.removeEventListener('apex-filial-changed', onFilialChanged);
    });
  }

  @HostListener('window:keydown', ['$event'])
  handleShortcut(event: KeyboardEvent): void {
    const action = this.shortcuts.resolveAction(event, { hasOpenModal: Boolean(this.dialog.active()) });
    if (!action) {
      return;
    }
    switch (action) {
      case 'HELP':
        this.shortcuts.toggleHelp();
        break;
      case 'FOCUS_BARCODE':
        this.focusField(this.barcodeSearchEl);
        break;
      case 'SELECT_CLIENT':
        this.focusField(this.clientSearchEl);
        break;
      case 'EDIT_QTY':
        void this.promptLastItemQuantity();
        break;
      case 'APPLY_DISCOUNT':
        this.focusField(this.discountInputEl);
        break;
      case 'PAYMENT_SPLIT':
        this.focusField(this.paymentSelectEl);
        break;
      case 'FINALIZE_SALE':
        void this.confirmAndCheckout();
        break;
      case 'CASHIER_DRAWER':
        void this.hardware.openCashDrawer().then((res) => {
          this.toast.success(res.simulated ? 'Gaveta acionada (simulador ESC/POS).' : 'Gaveta aberta.');
        });
        break;
      case 'REPRINT_RECEIPT':
        void this.printDraftReceipt();
        break;
      case 'CANCEL_SALE':
        void this.confirmClearDraft();
        break;
      case 'ESCAPE':
        this.shortcuts.closeHelp();
        break;
    }
  }

  loadCatalogs(forceRefresh = false): void {
    this.catalogError.set('');
    forkJoin({
      products: this.api.list<Produto>('/api/produtos', { refresh: forceRefresh }).pipe(
        catchError(() => of(null as Produto[] | null))
      ),
      clients: this.api.list<Cliente>('/api/clientes', { refresh: forceRefresh }).pipe(
        catchError(() => of(null as Cliente[] | null))
      ),
      conditions: this.api.list<CondicaoPagamento>('/api/condicoes-pagamento', { refresh: forceRefresh }).pipe(
        catchError(() => of(null as CondicaoPagamento[] | null))
      )
    })
      .subscribe(async ({ products, clients, conditions }) => {
        const anyFailed = products === null || clients === null || conditions === null;

        if (products !== null) {
          this.products.set(products);
          void this.catalogCache.cacheProducts(products);
        } else {
          const cached = await this.catalogCache.listCachedProducts();
          this.products.set(cached.map((c) => ({ ...c, status: c.status ?? 1 }) as Produto));
        }

        let resolvedClients: Cliente[] = [];
        if (clients !== null) {
          resolvedClients = clients;
          void this.catalogCache.cacheClients(clients);
        } else {
          resolvedClients = await this.catalogCache.listCachedClients();
        }
        if (resolvedClients.length === 0 && (clients === null || !this.outbox.isOnline())) {
          resolvedClients = [{ idCliente: 1, nomeRazao: 'Consumidor Final', status: 1 }];
        }
        this.clients.set(resolvedClients);

        if (conditions !== null) {
          this.conditions.set(conditions);
          void this.catalogCache.cachePaymentConditions(conditions);
        } else {
          const cachedConditions = await this.catalogCache.listCachedPaymentConditions();
          this.conditions.set(cachedConditions);
        }

        if (anyFailed) {
          this.catalogError.set(
            this.outbox.isOnline()
              ? 'Falha ao atualizar catálogo/clientes no servidor. Exibindo dados do cache local.'
              : 'Modo offline ativo: utilizando catálogo, clientes e condições em cache local.'
          );
        }

        if (!this.clientId || !resolvedClients.some((c) => c.idCliente === this.clientId)) {
          this.clientId = resolvedClients[0]?.idCliente ?? null;
        }
        this.reconcileCartWithCatalog(this.products());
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

  async handleBarcodeEnter(): Promise<void> {
    const parsed = parseQtyBarcodeInput(this.search);
    if (!parsed) {
      return;
    }

    const scanResult = this.hardware.parseBarcode(parsed.code);
    let lookupCode = parsed.code;
    let quantityToAdd = parsed.quantity;

    if (scanResult.isScaleLabel && scanResult.productCode) {
      lookupCode = scanResult.productCode;
      if (!parsed.hasExplicitQuantity && scanResult.weightKg && scanResult.weightKg > 0) {
        quantityToAdd = scanResult.weightKg;
      }
    }

    const normalized = lookupCode.toLowerCase();
    let target = this.products().find(
      (p) =>
        (p.status ?? 1) !== 0 &&
        ((p.codigoBarras ?? '').trim().toLowerCase() === normalized ||
          (p.codigoInterno ?? '').trim().toLowerCase() === normalized ||
          String(p.idProduto ?? '') === normalized)
    );

    if (!target) {
      const cached = await this.catalogCache.findByCodeOrBarcode(lookupCode);
      if (cached) {
        target = { ...cached, status: cached.status ?? 1 } as Produto;
      }
    }

    if (!target) {
      this.toast.danger(`Produto não encontrado para o código "${lookupCode}".`);
      return;
    }

    this.addToCart(target, quantityToAdd);
    this.search = '';
    this.syncDraft();
  }

  filteredProducts(): Produto[] {
    const parsed = parseQtyBarcodeInput(this.search);
    const query = (parsed?.code ?? this.search).trim().toLowerCase();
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

  isFractionalProduct(produto: Produto): boolean {
    if (produto.permiteVendaFracionada ?? produto.permiteFracionado) {
      return true;
    }
    const unit = (produto.unidadeMedida ?? '').trim().toUpperCase();
    return FRACTIONAL_UNITS.has(unit);
  }

  qtyStep(produto: Produto): number {
    return this.isFractionalProduct(produto) ? 0.001 : 1;
  }

  formatQty(value: number, produto: Produto): string {
    return formatQuantity(value, {
      minDecimals: this.isFractionalProduct(produto) ? 3 : 0,
      maxDecimals: this.isFractionalProduct(produto) ? 3 : 0,
      unit: produto.unidadeMedida || 'UN'
    });
  }

  addToCart(produto: Produto, requestedQty = 1): void {
    const qty = this.normalizeQtyForProduct(produto, requestedQty);
    if (qty <= 0) {
      return;
    }
    const stock = Math.max(0, Number(produto.quantidadeEstoque || 0));
    if (stock <= 0) {
      this.toast.danger(`Produto "${produto.descricao}" sem saldo em estoque.`);
      return;
    }

    const current = this.cart.find((item) => item.produto.idProduto === produto.idProduto);
    if (current) {
      const next = this.normalizeQtyForProduct(produto, current.quantidade + qty);
      if (next <= stock) {
        current.quantidade = next;
        this.recalculateItemDiscount(current);
      } else {
        const maxAllowed = this.normalizeQtyForProduct(produto, stock);
        if (maxAllowed > 0 && current.quantidade < maxAllowed) {
          current.quantidade = maxAllowed;
          this.recalculateItemDiscount(current);
        }
        this.toast.danger(`Quantidade limitada ao estoque disponível (${this.formatQty(stock, produto)}).`);
      }
    } else {
      const clampedQty = this.normalizeQtyForProduct(produto, Math.min(qty, stock));
      if (clampedQty <= 0) {
        return;
      }
      if (clampedQty < qty) {
        this.toast.danger(`Quantidade ajustada ao estoque disponível (${this.formatQty(stock, produto)}).`);
      }
      this.cart = [
        ...this.cart,
        {
          produto,
          quantidade: clampedQty,
          descontoTipo: 'NENHUM',
          descontoPercentual: 0,
          descontoValor: 0
        }
      ];
    }
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
    this.classifyCartModalities();
  }

  updateQty(item: CartItem, delta: number): void {
    const next = this.normalizeQtyForProduct(item.produto, item.quantidade + delta);
    if (next <= 0) {
      this.cart = this.cart.filter((row) => row !== item);
    } else if (next <= item.produto.quantidadeEstoque) {
      item.quantidade = next;
      this.recalculateItemDiscount(item);
    }
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
    this.classifyCartModalities();
  }

  setItemQuantity(item: CartItem, raw: number): void {
    const parsed = this.normalizeQtyForProduct(item.produto, Number(raw));
    if (parsed <= 0) {
      return;
    }
    item.quantidade = Math.min(parsed, item.produto.quantidadeEstoque);
    this.recalculateItemDiscount(item);
    this.recalculateSaleDiscountFromType();
    this.syncDraft();
    this.classifyCartModalities();
  }

  applyScaleWeightToLastItem(weightKg: number): void {
    const last = this.cart[this.cart.length - 1];
    if (!last) {
      return;
    }
    this.setItemQuantity(last, weightKg);
    this.toast.success(`Peso ${weightKg.toFixed(3)} kg aplicado em ${last.produto.descricao}.`);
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

  async confirmAndCheckout(): Promise<void> {
    if (!this.clientId || this.cart.length === 0 || this.submitting()) {
      return;
    }
    const totalComFrete = roundMoney(this.saleSummary().finalTotal + (this.valorFrete || 0));
    const freteSuffix = this.valorFrete > 0 ? ` (inclui frete de ${this.money(this.valorFrete)})` : '';
    const ok = await this.dialog.confirm({
      title: 'Confirmar envio da venda?',
      message: `Total líquido: ${this.money(totalComFrete)}${freteSuffix} (${this.cart.length} item(ns)).`,
      confirmLabel: this.outbox.isOnline() ? 'Enviar ao Caixa' : 'Enfileirar Offline',
      cancelLabel: 'Revisar',
      tone: 'primary'
    });
    if (ok) {
      this.checkout();
    }
  }

  checkout(): void {
    if (!this.clientId || this.cart.length === 0 || this.submitting()) {
      return;
    }
    const summary = this.saleSummary();
    const idempotencyKey = this.pdvDraft.getDraft().transactionUuid;
    const payload = {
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
      ...(this.tipoEntrega !== 'RETIRADA_IMEDIATA' || this.cart.some((i) => i.modalidadeEntrega && i.modalidadeEntrega !== 'RETIRADA_IMEDIATA')
        ? {
            tipoEntrega: this.tipoEntrega,
            enderecoEntregaId: this.enderecoEntregaId ?? undefined,
            valorFrete: this.valorFrete > 0 ? roundMoney(this.valorFrete) : undefined,
            dataEntregaPrevista: this.dataEntregaPrevista || undefined,
            janelaEntregaId: this.janelaEntregaId ?? undefined
          }
        : {}),
      itens: this.cart.map((item) => {
        const itemCalc = this.itemSummary(item);
        return {
          produtoId: item.produto.idProduto ?? 0,
          quantidade: item.quantidade,
          descontoTipo: item.descontoTipo,
          descontoValor: item.descontoTipo === 'VALOR' ? itemCalc.discountValue : undefined,
          descontoPercentual: item.descontoTipo === 'PERCENTUAL' ? itemCalc.discountPercent : undefined,
          ...(item.modalidadeEntrega ? { modalidadeEntrega: item.modalidadeEntrega } : {})
        };
      }),
      idempotencyKey
    };

    if (!this.outbox.isOnline()) {
      void this.enqueueOfflineSale(payload, idempotencyKey);
      return;
    }

    this.submitting.set(true);
    this.feedback.set('');
    this.feedbackError.set(false);

    this.api
      .checkoutVenda(payload)
      .pipe(
        catchError((error) => {
          const status = Number(error?.status ?? 0);
          if (status === 0 || status >= 500) {
            void this.enqueueOfflineSale(payload, idempotencyKey);
            return of(null);
          }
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
        void this.printDraftReceipt(`Pré-venda ${numero}`);
        this.pdvDraft.clearDraft();
        this.resetFormAfterCheckout();
        this.loadCatalogs(true);
      });
  }

  saveAsQuote(): void {
    if (!this.clientId || this.cart.length === 0 || this.submitting() || this.savingQuote() || !this.outbox.isOnline()) {
      return;
    }
    const summary = this.saleSummary();
    const client = this.clients().find((c) => c.idCliente === this.clientId);
    const condition = this.conditions().find((c) => c.idCondicaoPagamento === this.paymentConditionId);
    const notesParts = [
      this.observacao.trim() ? `Geral: ${this.observacao.trim()}` : '',
      this.observacaoEntrega.trim() ? `Entrega: ${this.observacaoEntrega.trim()}` : '',
      this.observacaoFinanceira.trim() ? `Comercial: ${this.observacaoFinanceira.trim()}` : ''
    ].filter(Boolean);
    const validity = new Date(Date.now() + 7 * 86_400_000).toISOString().slice(0, 10);
    const idempotencyKey = this.pdvDraft.getDraft().transactionUuid;

    const payload: CriarOrcamentoComercialRequest = {
      clienteId: this.clientId,
      clienteNome: client?.nomeRazao || 'Consumidor Final',
      clienteDocumento: client?.cpfCnpj || undefined,
      clienteTelefone: client?.telefone || client?.celular || undefined,
      vendedorUsuarioId: this.auth.user()?.usuarioId ?? undefined,
      validade: validity,
      descontoGeralPct: summary.saleDiscountPercent,
      valorFrete: roundMoney(Number(this.valorFrete || 0)),
      modalidadeEntrega: this.tipoEntrega,
      condicaoPagamentoDescricao: condition?.nome || undefined,
      observacoes: notesParts.length > 0 ? notesParts.join(' | ') : undefined,
      itens: this.cart.map((item) => {
        const calc = this.itemSummary(item);
        return {
          produtoId: item.produto.idProduto ?? undefined,
          codigoItem: item.produto.codigoInterno ?? item.produto.codigoBarras ?? undefined,
          descricaoItem: item.produto.descricao,
          unidadeMedida: item.produto.unidadeMedida || 'UN',
          quantidade: item.quantidade,
          valorUnitario: item.produto.valorVenda,
          descontoPercentual: calc.discountPercent
        };
      }),
      idempotencyKey
    };

    this.savingQuote.set(true);
    this.feedback.set('');
    this.feedbackError.set(false);
    this.quotesApi
      .create(payload, idempotencyKey)
      .pipe(
        catchError((error) => {
          const parsed = parseApiError(error, 'Não foi possível salvar o orçamento comercial.');
          this.feedbackError.set(true);
          this.feedback.set(parsed.message);
          this.toast.danger(parsed.message);
          return of(null);
        }),
        finalize(() => this.savingQuote.set(false))
      )
      .subscribe((saved) => {
        if (!saved) {
          return;
        }
        this.feedbackError.set(false);
        this.feedback.set(`Orçamento ${saved.numeroOrcamento} salvo sem baixa de estoque.`);
        this.toast.success(`Orçamento ${saved.numeroOrcamento} salvo com sucesso.`);
        this.pdvDraft.clearDraft();
        this.resetFormAfterCheckout();
        void this.router.navigate(['/quotes', saved.id]);
      });
  }

  openPrintPreview(): void {
    if (this.cart.length === 0) {
      return;
    }
    this.printService.openPreview(this.buildDraftPrintInput('COMPROVANTE DE PRÉ-VENDA'), '80MM');
  }

  async printDraftReceipt(title = 'COMPROVANTE DE PRE-VENDA'): Promise<void> {
    if (this.cart.length === 0) {
      const reprinted = await this.hardware.reprintLastReceipt();
      if (reprinted) {
        this.toast.success(reprinted.simulated ? 'Último comprovante reimpresso (simulador).' : 'Último comprovante reimpresso.');
      }
      return;
    }
    const doc = this.buildDraftPrintInput(title);
    const result = await this.printService.printEscPos(doc, { format: '80MM', openDrawer: false });
    this.toast.success(result.simulated ? 'Comprovante ESC/POS gerado no simulador.' : 'Comprovante enviado para impressora.');
  }

  private buildDraftPrintInput(title: string) {
    const summary = this.saleSummary();
    const client = this.clients().find((c) => c.idCliente === this.clientId);
    const condition = this.conditions().find((c) => c.idCondicaoPagamento === this.paymentConditionId);
    const obsParts = [
      this.observacao.trim(),
      this.observacaoEntrega.trim() ? `Entrega: ${this.observacaoEntrega.trim()}` : '',
      this.observacaoFinanceira.trim() ? `Financeiro: ${this.observacaoFinanceira.trim()}` : ''
    ].filter(Boolean);

    const input: PosDraftPrintInput = {
      title,
      companyName: this.session.activeFilialNome() || 'Apex Gestor PDV',
      companyCnpj: this.session.activeFilialCnpj() || undefined,
      sellerName: this.auth.user()?.login || undefined,
      clientName: client?.nomeRazao || 'Consumidor Final',
      clientDocument: client?.cpfCnpj || undefined,
      clientPhone: client?.telefone || client?.celular || undefined,
      paymentCondition: condition ? `${condition.nome} (${condition.quantidadeParcelas}x)` : 'A definir no Caixa',
      observations: obsParts.length > 0 ? obsParts.join(' | ') : undefined,
      items: this.cart.map((item) => {
        const calc = this.itemSummary(item);
        return {
          code: item.produto.codigoInterno ?? item.produto.codigoBarras ?? undefined,
          name: item.produto.descricao,
          quantity: item.quantidade,
          unit: item.produto.unidadeMedida || 'UN',
          unitPrice: item.produto.valorVenda,
          discountValue: calc.discountValue,
          discountPercent: calc.discountPercent,
          subtotal: calc.net
        };
      }),
      subtotal: summary.itemsGross,
      discount: summary.totalDiscounts,
      total: summary.finalTotal
    };
    return this.printService.fromPosDraft(input);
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
      tipoEntrega: this.tipoEntrega,
      enderecoEntregaId: this.enderecoEntregaId,
      valorFrete: this.valorFrete,
      dataEntregaPrevista: this.dataEntregaPrevista,
      janelaEntregaId: this.janelaEntregaId,
      descontoTipo: this.saleDiscountType,
      descontoPercentual: this.saleDiscountPercent,
      descontoValor: this.saleDiscountValue,
      motivoDesconto: this.motivoDesconto,
      items: this.cart.map((item) => ({
        produtoId: item.produto.idProduto ?? 0,
        quantidade: item.quantidade,
        descontoTipo: item.descontoTipo,
        descontoPercentual: item.descontoPercentual,
        descontoValor: item.descontoValor,
        modalidadeEntrega: item.modalidadeEntrega
      }))
    });
    this.workspaceTabs?.setTabDirtyByPath('/pos', this.pdvDraft.hasDirtyDraft());
  }

  private async enqueueOfflineSale(
    payload: {
      clienteId: number;
      usuarioId: number;
      desconto: number;
      descontoTipo: DescontoTipo;
      descontoPercentual?: number;
      motivoDesconto?: string;
      observacao?: string;
      observacaoEntrega?: string;
      observacaoFinanceira?: string;
      condicaoPagamentoId?: number;
      itens: Array<{
        produtoId: number;
        quantidade: number;
        descontoTipo: DescontoTipo;
        descontoValor?: number;
        descontoPercentual?: number;
      }>;
    },
    idempotencyKey: string
  ): Promise<void> {
    this.submitting.set(true);
    try {
      const record = await this.outbox.enqueueSale({
        operationType: 'PDV_PRE_VENDA',
        idempotencyKey,
        venda: payload,
        autoFlush: false
      });
      this.feedbackError.set(false);
      this.feedback.set(`Pré-venda salva na fila offline (Chave ${record.idempotencyKey.slice(0, 8)}…).`);
      this.toast.success('Pré-venda enfileirada no Outbox offline com Idempotency-Key.');
      await this.printDraftReceipt('PRE-VENDA OFFLINE (NAO FISCAL)');
      this.pdvDraft.clearDraft();
      this.resetFormAfterCheckout();
    } catch (err) {
      this.feedbackError.set(true);
      this.feedback.set(err instanceof Error ? err.message : 'Falha ao enfileirar venda offline.');
    } finally {
      this.submitting.set(false);
    }
  }

  private async promptLastItemQuantity(): Promise<void> {
    const last = this.cart[this.cart.length - 1];
    if (!last) {
      return;
    }
    const answer = await this.dialog.prompt({
      title: `Quantidade · ${last.produto.descricao}`,
      label: `Informe a quantidade (${last.produto.unidadeMedida || 'UN'})`,
      initialValue: String(last.quantidade),
      required: true,
      confirmLabel: 'Atualizar',
      cancelLabel: 'Cancelar'
    });
    if (!answer) {
      return;
    }
    const parsed = Number(answer.replace(',', '.'));
    if (Number.isFinite(parsed) && parsed > 0) {
      this.setItemQuantity(last, parsed);
    }
  }

  private focusField(ref?: ElementRef<HTMLElement>): void {
    const host = ref?.nativeElement;
    if (!host) {
      return;
    }
    const inner = host.querySelector('input, select, textarea') as HTMLElement | null;
    (inner ?? host).focus();
  }

  private normalizeQtyForProduct(produto: Produto, raw: number): number {
    if (!Number.isFinite(raw) || raw <= 0) {
      return 0;
    }
    if (this.isFractionalProduct(produto)) {
      return Number(raw.toFixed(3));
    }
    return Math.max(1, Math.round(raw));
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
    this.tipoEntrega = draft.tipoEntrega ?? 'RETIRADA_IMEDIATA';
    this.enderecoEntregaId = draft.enderecoEntregaId ?? null;
    this.valorFrete = Number(draft.valorFrete ?? 0);
    this.dataEntregaPrevista = draft.dataEntregaPrevista ?? '';
    this.janelaEntregaId = draft.janelaEntregaId ?? null;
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
        const stock = Math.max(0, Number(produto.quantidadeEstoque || 0));
        const restoredQty = this.normalizeQtyForProduct(
          produto,
          stock > 0 ? Math.min(item.quantidade, stock) : item.quantidade
        );
        if (restoredQty <= 0) {
          continue;
        }
        const calc = calculateItemDiscount(
          produto.valorVenda,
          restoredQty,
          item.descontoTipo,
          item.descontoPercentual,
          item.descontoValor
        );
        restored.push({
          produto,
          quantidade: restoredQty,
          descontoTipo: item.descontoTipo,
          descontoPercentual: calc.discountPercent,
          descontoValor: calc.discountValue,
          modalidadeEntrega: item.modalidadeEntrega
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
    this.tipoEntrega = 'RETIRADA_IMEDIATA';
    this.enderecoEntregaId = null;
    this.valorFrete = 0;
    this.dataEntregaPrevista = '';
    this.janelaEntregaId = null;
    this.classificacaoGlobal.set(null);
    this.disponibilidadeDia.set(null);
    this.workspaceTabs?.setTabDirtyByPath('/pos', false);
  }

  roundMoneyValue(value: number): number {
    return roundMoney(value);
  }

  modalidadeLabel(mod: ModalidadeEntrega): string {
    if (mod === 'ENTREGA_DOMICILIO') return 'Entrega Domicílio';
    if (mod === 'RETIRADA_EXPEDICAO') return 'Retira Expedição';
    return 'No Ato';
  }

  selectedClientAddresses(): Endereco[] {
    const client = this.clients().find((c) => c.idCliente === this.clientId);
    return client?.enderecos ?? [];
  }

  requiresDeliveryDetails(): boolean {
    return (
      this.tipoEntrega === 'ENTREGA_DOMICILIO' ||
      this.cart.some((i) => i.modalidadeEntrega === 'ENTREGA_DOMICILIO')
    );
  }

  availableWindows(): DisponibilidadeSlotResponse[] {
    return this.disponibilidadeDia()?.slots ?? [];
  }

  applyGlobalModalidade(mod: ModalidadeEntrega): void {
    this.tipoEntrega = mod;
    for (const item of this.cart) {
      item.modalidadeEntrega = mod;
    }
    if (mod === 'ENTREGA_DOMICILIO' && !this.dataEntregaPrevista) {
      this.dataEntregaPrevista = new Date(Date.now() + 86_400_000).toISOString().slice(0, 10);
      this.onDeliveryDateChange();
    }
    this.syncDraft();
  }

  onItemModalidadeChange(item: CartItem, mod: ModalidadeEntrega): void {
    item.modalidadeEntrega = mod;
    const mods = new Set(this.cart.map((c) => c.modalidadeEntrega ?? this.tipoEntrega));
    if (mods.has('ENTREGA_DOMICILIO')) {
      this.tipoEntrega = 'ENTREGA_DOMICILIO';
    } else if (mods.has('RETIRADA_EXPEDICAO')) {
      this.tipoEntrega = 'RETIRADA_EXPEDICAO';
    } else {
      this.tipoEntrega = 'RETIRADA_IMEDIATA';
    }
    this.syncDraft();
  }

  onDeliveryDateChange(): void {
    this.syncDraft();
    if (!this.dataEntregaPrevista || !this.outbox.isOnline() || !this.api.consultarDisponibilidadeLogistica) {
      return;
    }
    const selectedAddr = this.selectedClientAddresses().find((e) => e.idEndereco === this.enderecoEntregaId);
    this.api
      .consultarDisponibilidadeLogistica({
        dataInicio: this.dataEntregaPrevista,
        dataFim: this.dataEntregaPrevista,
        regiaoId: selectedAddr?.regiaoEntregaId ?? undefined,
        modalidade: 'ENTREGA_DOMICILIO'
      })
      .pipe(catchError(() => of([] as DisponibilidadeSlotResponse[])))
      .subscribe((slots) => {
        const days = groupDisponibilidadeByDay(slots);
        this.disponibilidadeDia.set(days[0] ?? null);
      });
  }

  classifyCartModalities(): void {
    if (this.cart.length === 0) {
      this.classificacaoGlobal.set(null);
      return;
    }
    if (!this.outbox.isOnline() || !this.api.classificarModalidade) {
      return;
    }
    this.api
      .classificarModalidade({
        clienteSolicitaEntrega: this.requiresDeliveryDetails(),
        itens: this.cart.map((i) => ({
          produtoId: i.produto.idProduto ?? 0,
          quantidade: i.quantidade,
          ...(i.modalidadeEntrega ? { modalidadeSolicitada: i.modalidadeEntrega } : {})
        }))
      })
      .pipe(catchError(() => of(null)))
      .subscribe((res) => {
        if (!res) return;
        this.classificacaoGlobal.set(res);
        const byProd = new Map((res.itens ?? []).map((c) => [c.produtoId, c]));
        for (const item of this.cart) {
          const hit = byProd.get(item.produto.idProduto ?? 0);
          if (hit) {
            item.modalidadeMotivo = hit.motivo;
            if (!item.modalidadeEntrega) {
              item.modalidadeEntrega = hit.modalidadeSugerida;
            }
          }
        }
      });
  }
}
