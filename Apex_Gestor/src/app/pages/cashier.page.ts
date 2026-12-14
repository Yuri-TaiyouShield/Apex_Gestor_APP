import { CommonModule } from '@angular/common';
import { Component, DestroyRef, HostListener, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonCheckbox,
  IonContent,
  IonIcon,
  IonInput,
  IonNote,
  IonSelect,
  IonSelectOption,
  IonTextarea
} from '@ionic/angular/standalone';
import { catchError, forkJoin, of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { roundMoney } from '../core/discount-math';
import { HardwareManagerService } from '../core/hardware/hardware-manager.service';
import {
  CaixaOperacaoConferencia,
  CaixaSessao,
  CaixaTerminal,
  CreditoCliente,
  FormaPagamento,
  ModalidadeEntrega,
  RecebimentoPagamento,
  Venda
} from '../core/models';
import { CatalogCacheService } from '../core/offline/catalog-cache.service';
import { SyncOutboxService } from '../core/offline/sync-outbox.service';
import { PdvShortcutsService } from '../core/pdv/pdv-shortcuts.service';
import { CommercialDocumentPrintService, CommercialPrintPayment } from '../core/printing/commercial-document-print.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { currency } from '../core/view-utils';
import { ApexPrintPreviewModalComponent } from '../shared/ui/apex-print-preview-modal.component';
import { PdvHardwarePanelComponent } from './pos/pdv-hardware-panel.component';
import { PdvOutboxDrawerComponent } from './pos/pdv-outbox-drawer.component';
import { PdvShortcutsBarComponent } from './pos/pdv-shortcuts-bar.component';

interface SplitPaymentLine {
  localId: number;
  formaPagamentoId: number;
  valor: number | null;
  numeroParcelas: number;
  creditoId?: number;
  taxaPercentual?: number | null;
  bandeira: string;
  codigoAutorizacao: string;
  nsu: string;
  dataVencimento: string;
  observacao: string;
}

const CASHIER_ADMIN_ROLES = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_ADMIN',
  'ROLE_GERENTE'
] as const;

const TOP_OWNER_ROLES = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE'
] as const;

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
    IonInput,
    IonTextarea,
    IonButton,
    IonSelect,
    IonSelectOption,
    IonCheckbox,
    IonNote,
    IonIcon,
    ApexPrintPreviewModalComponent,
    PdvShortcutsBarComponent,
    PdvOutboxDrawerComponent,
    PdvHardwarePanelComponent
  ],
  template: `
    <ion-content>
      <main class="page cashier-page">
        <header class="page-header">
          <div>
            <span class="page-kicker">Caixa Hierárquico · Multi-Pagamento · Hardware</span>
            <h1>Frente de Caixa e Conferência</h1>
            <p>
              Operação controlada por filial e CNPJ. Atalhos F1/F7/F8/F9/F10, gaveta ESC/POS e fila offline idempotente.
            </p>
          </div>
          <div class="header-badges">
            @if (session.activeFilialNome()) {
              <span class="branch-pill">
                <ion-icon name="business-outline" aria-hidden="true"></ion-icon>
                {{ session.activeFilialNome() }}
                @if (session.activeFilialCnpj()) {
                  · {{ session.activeFilialCnpj() }}
                }
              </span>
            }
            <ion-button fill="outline" (click)="refresh()" [disabled]="loading()">
              <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
              Atualizar
            </ion-button>
          </div>
        </header>

        <app-pdv-shortcuts-bar />
        <app-pdv-outbox-drawer />
        <app-pdv-hardware-panel />

        @if (loadError()) {
          <div class="apex-banner is-warning" role="alert">
            <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
            <span class="banner-text">{{ loadError() }}</span>
            <ion-button size="small" fill="outline" (click)="refresh()">Tentar novamente</ion-button>
          </div>
        }

        @if (feedback()) {
          <div class="apex-banner" [class.is-warning]="feedbackError()" [class.is-info]="!feedbackError()" role="status">
            <ion-icon [name]="feedbackError() ? 'warning-outline' : 'checkmark-circle-outline'" aria-hidden="true"></ion-icon>
            <span class="banner-text">{{ feedback() }}</span>
            @if (!feedbackError() && lastPaidSaleId(); as paidId) {
              <ion-button size="small" fill="outline" (click)="goToScheduleOrder(paidId)">
                Agendar / Dividir Entrega
              </ion-button>
            }
          </div>
        }

        <section class="grid-two">
          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>1. Operação Diária da Filial</ion-card-title>
              <ion-card-subtitle>
                @if (operacaoFilial(); as op) {
                  Operação #{{ op.idCaixaOperacao }} · Status: {{ op.status }} · Sessões abertas: {{ op.quantidadeCaixasAbertos }}/{{ op.quantidadeCaixasAbertos + op.quantidadeCaixasFechados }}
                } @else {
                  Nenhuma operação diária aberta para esta filial.
                }
              </ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              @if (operacaoFilial(); as op) {
                <div class="stats-grid">
                  <div><span>Gaveta Dinheiro</span><strong>{{ money(op.totalEsperadoDinheiro) }}</strong></div>
                  <div><span>PIX esperado</span><strong>{{ money(op.totalEsperadoPix) }}</strong></div>
                  <div><span>Cartão esperado</span><strong>{{ money(op.totalEsperadoCartao) }}</strong></div>
                  <div><span>Outros</span><strong>{{ money(op.totalEsperadoOutros) }}</strong></div>
                </div>

                @if (op.status === 'ABERTA' && canManageCashier()) {
                  <section class="subpanel">
                    <strong>Terminais da filial ({{ terminais().length }})</strong>
                    <div class="inline-row">
                      <ion-input
                        label="Código terminal"
                        label-placement="stacked"
                        placeholder="CX-02"
                        [(ngModel)]="newTerminalCodigo"
                      ></ion-input>
                      <ion-input
                        label="Nome do terminal"
                        label-placement="stacked"
                        placeholder="Caixa Balcão 2"
                        [(ngModel)]="newTerminalNome"
                      ></ion-input>
                      <ion-button size="small" fill="outline" (click)="criarTerminal()">Criar</ion-button>
                    </div>
                  </section>

                  <section class="subpanel">
                    <strong>Abrir sessão de caixa para operador</strong>
                    <div class="inline-row">
                      <ion-select label="Terminal" label-placement="stacked" [(ngModel)]="terminalIdForOpen">
                        @for (term of terminais(); track term.idCaixaTerminal) {
                          <ion-select-option [value]="term.idCaixaTerminal">{{ term.codigo }} · {{ term.nome }}</ion-select-option>
                        }
                      </ion-select>
                      <ion-input
                        label="Login do operador"
                        label-placement="stacked"
                        placeholder="ex.: operador_caixa"
                        [(ngModel)]="operadorLoginForOpen"
                      ></ion-input>
                      <ion-input
                        type="number"
                        min="0"
                        step="0.01"
                        label="Troco inicial (R$)"
                        label-placement="stacked"
                        [(ngModel)]="openingAmount"
                      ></ion-input>
                    </div>
                    <ion-button expand="block" (click)="openRegister()">Abrir sessão individual</ion-button>
                  </section>

                  <section class="subpanel warning-outline">
                    <strong>Fechamento consolidado da filial (Conferência manual obrigatória)</strong>
                    <small>Informe exatamente os valores contados na conferência antes de encerrar a operação do dia.</small>
                    <div class="conf-grid">
                      <ion-input type="number" min="0" step="0.01" label="Conferido Dinheiro (R$)" label-placement="stacked" [(ngModel)]="opConfDinheiro"></ion-input>
                      <ion-input type="number" min="0" step="0.01" label="Conferido PIX (R$)" label-placement="stacked" [(ngModel)]="opConfPix"></ion-input>
                      <ion-input type="number" min="0" step="0.01" label="Conferido Cartão (R$)" label-placement="stacked" [(ngModel)]="opConfCartao"></ion-input>
                      <ion-input type="number" min="0" step="0.01" label="Conferido Outros (R$)" label-placement="stacked" [(ngModel)]="opConfOutros"></ion-input>
                    </div>
                    <ion-input
                      label="Justificativa / observação do fechamento"
                      label-placement="stacked"
                      [(ngModel)]="opJustificativaFechamento"
                    ></ion-input>
                    <ion-checkbox [(ngModel)]="opConferenciaConfirmada">
                      Confirmo que contei os valores físicos e comprovantes manualmente
                    </ion-checkbox>
                    @if (op.quantidadeCaixasAbertos > 0 && isTopOwner()) {
                      <ion-checkbox [(ngModel)]="opExcecaoAdministrativa">
                        Exceção administrativa (encerrar filial mesmo com {{ op.quantidadeCaixasAbertos }} sessão(ões) aberta(s))
                      </ion-checkbox>
                    }
                    <ion-button
                      color="danger"
                      expand="block"
                      [disabled]="!opConferenciaConfirmada"
                      (click)="closeFilialOperation()"
                    >
                      Encerrar operação da filial
                    </ion-button>
                  </section>
                }
              } @else {
                @if (canManageCashier()) {
                  <ion-input
                    label="Observação de abertura"
                    label-placement="stacked"
                    placeholder="Início do turno operacional..."
                    [(ngModel)]="opOpeningObs"
                  ></ion-input>
                  <ion-button expand="block" (click)="openFilialOperation()">
                    Abrir Operação da Filial
                  </ion-button>
                } @else {
                  <ion-note color="warning">
                    Operação diária fechada. Somente Gerente ou Dono pode abrir a operação da filial e sessões de caixa.
                  </ion-note>
                }
              }
            </ion-card-content>
          </ion-card>

          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>2. Sessão Individual de Caixa</ion-card-title>
              <ion-card-subtitle>
                @if (cashier(); as active) {
                  Sessão #{{ active.idCaixaSessao }} · Operador: {{ active.operadorLogin }} · Gaveta: {{ money(active.saldoAtual) }}
                } @else {
                  Nenhuma sessão aberta para o usuário atual.
                }
              </ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              @if (cashier(); as current) {
                <div class="stats-grid">
                  <div><span>Troco inicial</span><strong>{{ money(current.saldoInicial) }}</strong></div>
                  <div><span>Dinheiro em gaveta</span><strong>{{ money(current.saldoAtual) }}</strong></div>
                  <div><span>Vendas PIX</span><strong>{{ money(current.totalVendasPix ?? 0) }}</strong></div>
                  <div><span>Vendas Cartão</span><strong>{{ money(current.totalVendasCartao ?? 0) }}</strong></div>
                  <div><span>Suprimentos</span><strong>{{ money(current.totalSuprimentos) }}</strong></div>
                  <div><span>Sangrias</span><strong>{{ money(current.totalSangrias) }}</strong></div>
                </div>

                <div class="inline-row">
                  <ion-input type="number" min="0.01" step="0.01" label="Valor movimentação" label-placement="stacked" [(ngModel)]="movementAmount"></ion-input>
                  <ion-input label="Observação" label-placement="stacked" [(ngModel)]="movementObs"></ion-input>
                  <ion-button size="small" fill="outline" (click)="supply()">Suprimento</ion-button>
                  <ion-button size="small" fill="outline" color="warning" (click)="withdraw()">Sangria</ion-button>
                </div>

                @if (canManageCashier()) {
                  <section class="subpanel">
                    <strong>Fechamento da sessão (Conferência cega / manual)</strong>
                    <div class="conf-grid">
                      <ion-input type="number" min="0" step="0.01" label="Dinheiro contado (R$)" label-placement="stacked" [(ngModel)]="sessConfDinheiro"></ion-input>
                      <ion-input type="number" min="0" step="0.01" label="PIX conferido (R$)" label-placement="stacked" [(ngModel)]="sessConfPix"></ion-input>
                      <ion-input type="number" min="0" step="0.01" label="Cartão conferido (R$)" label-placement="stacked" [(ngModel)]="sessConfCartao"></ion-input>
                      <ion-input type="number" min="0" step="0.01" label="Outros conferidos (R$)" label-placement="stacked" [(ngModel)]="sessConfOutros"></ion-input>
                    </div>
                    <ion-input label="Justificativa / quebra de caixa" label-placement="stacked" [(ngModel)]="sessJustificativa"></ion-input>
                    <ion-checkbox [(ngModel)]="sessConferenciaConfirmada">
                      Confirmo conferência manual desta sessão de caixa
                    </ion-checkbox>
                    <ion-button color="danger" expand="block" [disabled]="!sessConferenciaConfirmada" (click)="closeRegister()">
                      Fechar sessão #{{ current.idCaixaSessao }}
                    </ion-button>
                  </section>
                } @else {
                  <ion-note>
                    Sessão permanece aberta entre trocas de tela e logout. O encerramento exige Gerente ou Dono com conferência manual.
                  </ion-note>
                }
              } @else {
                @if (sessoesAbertas().length > 0 && canManageCashier()) {
                  <div class="subpanel">
                    <strong>Sessões abertas na filial ({{ sessoesAbertas().length }})</strong>
                    @for (sess of sessoesAbertas(); track sess.idCaixaSessao) {
                      <div class="row-line">
                        <span>#{{ sess.idCaixaSessao }} · {{ sess.operadorLogin }} ({{ sess.terminalNome || 'Sem terminal' }})</span>
                        <strong>Gaveta {{ money(sess.saldoAtual) }}</strong>
                      </div>
                    }
                  </div>
                } @else {
                  <ion-note>
                    @if (canManageCashier()) {
                      Abra uma sessão individual no painel ao lado para iniciar o recebimento no Caixa.
                    } @else {
                      Solicite ao Gerente ou Dono a abertura da sua sessão de caixa para esta filial.
                    }
                  </ion-note>
                }
              }
            </ion-card-content>
          </ion-card>
        </section>

        <section class="grid-two">
          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>3. Vendas aguardando recebimento</ion-card-title>
              <ion-card-subtitle>Selecione uma venda enviada pelo PDV para receber com múltiplas formas.</ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              @for (sale of pendingSales(); track sale.idVenda) {
                <div class="pending-row" [class.is-selected]="selectedSale()?.idVenda === sale.idVenda">
                  <div>
                    <strong>{{ sale.numeroVenda || ('#' + sale.idVenda) }} · {{ sale.clienteNome }}</strong>
                    <span>
                      {{ sale.status }} · {{ deliveryBadgeLabel(sale.tipoEntrega) }} · Líquido: {{ money(sale.valorTotal) }}
                      @if (sale.desconto > 0) {
                        (Desc. {{ money(sale.desconto) }})
                      }
                    </span>
                  </div>
                  <ion-button size="small" (click)="selectSale(sale)">Receber</ion-button>
                </div>
              } @empty {
                <div class="empty-state">Nenhuma venda aguardando recebimento nesta filial.</div>
              }
            </ion-card-content>
          </ion-card>

          <ion-card class="data-card">
            <ion-card-header>
              <ion-card-title>4. Recebimento com múltiplas formas (Split Payment)</ion-card-title>
              <ion-card-subtitle>
                @if (selectedSale(); as sale) {
                  {{ sale.numeroVenda || ('#' + sale.idVenda) }} · Total: {{ money(sale.valorTotal) }}
                } @else {
                  Selecione uma venda ao lado para dividir ou registrar pagamento parcial.
                }
              </ion-card-subtitle>
            </ion-card-header>
            <ion-card-content class="stack">
              @if (selectedSale(); as sale) {
                @if (sale.observacao || sale.observacaoEntrega || sale.observacaoFinanceira) {
                  <section class="sale-notes-box">
                    <strong>Observações registradas na venda</strong>
                    @if (sale.observacao) { <p><b>Geral:</b> {{ sale.observacao }}</p> }
                    @if (sale.observacaoEntrega) { <p><b>Entrega:</b> {{ sale.observacaoEntrega }}</p> }
                    @if (sale.observacaoFinanceira) { <p><b>Comercial / Financeiro:</b> {{ sale.observacaoFinanceira }}</p> }
                  </section>
                }

                @if (credits().length > 0) {
                  <ion-note color="primary">
                    Crédito de devolução disponível para o cliente: {{ money(availableCreditTotal()) }}
                  </ion-note>
                }

                <div class="payment-lines">
                  @for (line of paymentLines; track line.localId) {
                    <div class="payment-line-card">
                      <div class="payment-line-grid">
                        <ion-select
                          label="Forma"
                          label-placement="stacked"
                          [(ngModel)]="line.formaPagamentoId"
                          (ngModelChange)="onPaymentMethodChanged(line)"
                        >
                          @for (pm of paymentMethods(); track pm.idFormaPagamento) {
                            <ion-select-option [value]="pm.idFormaPagamento">{{ pm.nome }}</ion-select-option>
                          }
                        </ion-select>
                        <ion-input
                          type="number"
                          min="0.01"
                          step="0.01"
                          label="Valor (R$)"
                          label-placement="stacked"
                          [(ngModel)]="line.valor"
                        ></ion-input>
                        <ion-input
                          type="number"
                          min="1"
                          max="24"
                          label="Parcelas"
                          label-placement="stacked"
                          [(ngModel)]="line.numeroParcelas"
                        ></ion-input>
                        <ion-button
                          fill="clear"
                          color="danger"
                          size="small"
                          [disabled]="paymentLines.length <= 1"
                          (click)="removePaymentLine(line.localId)"
                        >
                          Remover
                        </ion-button>
                      </div>
                      <div class="payment-line-extra">
                        <ion-input
                          label="Bandeira / NSU / Doc"
                          label-placement="stacked"
                          placeholder="Visa / NSU 123"
                          [(ngModel)]="line.bandeira"
                        ></ion-input>
                        <ion-input
                          type="date"
                          label="Vencimento (se prazo)"
                          label-placement="stacked"
                          [(ngModel)]="line.dataVencimento"
                        ></ion-input>
                        <ion-input
                          label="Obs. da parcela"
                          label-placement="stacked"
                          [(ngModel)]="line.observacao"
                        ></ion-input>
                        @if (credits().length > 0) {
                          <ion-select
                            label="Crédito de devolução"
                            label-placement="stacked"
                            [(ngModel)]="line.creditoId"
                          >
                            <ion-select-option [value]="undefined">Sem uso de crédito</ion-select-option>
                            @for (cred of credits(); track cred.idCredito) {
                              <ion-select-option [value]="cred.idCredito">
                                Crédito #{{ cred.idCredito }} ({{ money(cred.saldo) }})
                              </ion-select-option>
                            }
                          </ion-select>
                        }
                      </div>
                    </div>
                  }
                </div>

                <div class="inline-row">
                  <ion-button size="small" fill="outline" (click)="addPaymentLine()">
                    + Adicionar forma (F7)
                  </ion-button>
                  <ion-button size="small" fill="outline" (click)="fillRemainingOnLastLine()">
                    Completar restante
                  </ion-button>
                </div>

                <section class="split-summary">
                  <div><span>Total da venda</span><strong>{{ money(sale.valorTotal) }}</strong></div>
                  <div><span>Total distribuído</span><strong>{{ money(distributedTotal()) }}</strong></div>
                  <div><span>Falta pagar</span><strong [class.warn]="remainingToPay() > 0">{{ money(remainingToPay()) }}</strong></div>
                  <div><span>Excedente / Troco</span><strong [class.warn]="hasInvalidExcess()">{{ money(excessAmount()) }}</strong></div>
                </section>

                @if (hasInvalidExcess()) {
                  <ion-note color="danger">
                    Valor distribuído excede a venda fora do pagamento em Dinheiro. Ajuste os valores antes de confirmar.
                  </ion-note>
                }

                @if (remainingToPay() > 0) {
                  <section class="subpanel">
                    <ion-checkbox [(ngModel)]="permitirSaldoPendente">
                      Registrar pagamento parcial e gerar saldo pendente ({{ money(remainingToPay()) }}) em Contas a Receber
                    </ion-checkbox>
                    @if (permitirSaldoPendente) {
                      <div class="inline-row">
                        <ion-input type="date" label="Vencimento do saldo" label-placement="stacked" [(ngModel)]="dataVencimentoSaldo"></ion-input>
                        <ion-input type="number" min="1" max="24" label="Parcelas do saldo" label-placement="stacked" [(ngModel)]="parcelasSaldoPendente"></ion-input>
                      </div>
                    }
                  </section>
                }

                <ion-textarea
                  label="Observação do recebimento"
                  label-placement="stacked"
                  rows="2"
                  [(ngModel)]="observacaoRecebimento"
                ></ion-textarea>

                <div class="inline-row">
                  <ion-button expand="block" [disabled]="!canConfirmReceipt() || submitting()" (click)="confirmPayment()" class="grow-btn">
                    {{ submitting() ? 'Processando...' : 'Confirmar recebimento (F8)' }}
                  </ion-button>
                  <ion-button fill="outline" type="button" (click)="openSalePrintPreview(sale)">
                    <ion-icon slot="start" name="eye-outline" aria-hidden="true"></ion-icon>
                    Imprimir / Preview
                  </ion-button>
                </div>

                <div class="inline-row">
                  <ion-input label="Motivo da recusa" label-placement="stacked" [(ngModel)]="rejectReason"></ion-input>
                  <ion-button color="danger" fill="outline" (click)="rejectSale()">Recusar venda</ion-button>
                </div>
              }
            </ion-card-content>
          </ion-card>
        </section>

        <ion-card class="data-card">
          <ion-card-header>
            <ion-card-title>5. Histórico de Sessões da Filial</ion-card-title>
            <ion-card-subtitle>Últimos turnos registrados nesta filial com diferenças apuradas.</ion-card-subtitle>
          </ion-card-header>
          <ion-card-content>
            <div class="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Sessão</th>
                    <th>Operador / Terminal</th>
                    <th>Status</th>
                    <th>Abertura</th>
                    <th class="num">Esperado Dinheiro</th>
                    <th class="num">PIX / Cartão</th>
                    <th class="num">Diferença</th>
                  </tr>
                </thead>
                <tbody>
                  @for (hist of history(); track hist.idCaixaSessao) {
                    <tr>
                      <td>#{{ hist.idCaixaSessao }}</td>
                      <td>{{ hist.operadorLogin }} · {{ hist.terminalNome || 'N/A' }}</td>
                      <td>{{ hist.status }}</td>
                      <td>{{ hist.abertoEm | date:'dd/MM HH:mm' }}</td>
                      <td class="num">{{ money(hist.saldoFinal ?? hist.saldoAtual) }}</td>
                      <td class="num">{{ money((hist.totalVendasPix ?? 0) + (hist.totalVendasCartao ?? 0)) }}</td>
                      <td class="num">{{ money(hist.diferencaFechamento ?? 0) }}</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="7">Nenhuma sessão registrada no histórico desta filial.</td></tr>
                  }
                </tbody>
              </table>
            </div>
          </ion-card-content>
        </ion-card>

        <apex-print-preview-modal />
      </main>
    </ion-content>
  `,
  styles: [`
    .cashier-page { max-width: 1580px; }
    .header-badges { align-items: center; display: flex; flex-wrap: wrap; gap: 10px; }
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
    .stats-grid, .conf-grid { display: grid; gap: 10px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    .stats-grid > div { border-bottom: 1px solid var(--apex-border); padding: 6px 0; }
    .stats-grid span { color: var(--apex-text-muted); display: block; font-size: 0.78rem; }
    .subpanel { border: 1px solid var(--apex-border); border-radius: 12px; display: grid; gap: 8px; padding: 12px; }
    .subpanel.warning-outline { border-color: var(--apex-status-warning-border, #d97706); }
    .inline-row { align-items: flex-end; display: flex; flex-wrap: wrap; gap: 8px; }
    .inline-row > ion-input, .inline-row > ion-select { flex: 1 1 160px; }
    .pending-row, .row-line { align-items: center; border-bottom: 1px solid var(--apex-border); display: flex; justify-content: space-between; gap: 10px; padding: 10px 6px; }
    .pending-row.is-selected { background: rgba(59, 130, 246, 0.08); border-radius: 8px; }
    .pending-row strong { display: block; }
    .pending-row span { color: var(--apex-text-muted); font-size: 0.82rem; }
    .sale-notes-box { background: var(--apex-bg-input); border: 1px solid var(--apex-border); border-radius: 10px; padding: 10px 12px; }
    .sale-notes-box p { margin: 4px 0 0; font-size: 0.86rem; }
    .payment-lines { display: grid; gap: 10px; }
    .payment-line-card { border: 1px solid var(--apex-border); border-radius: 10px; display: grid; gap: 8px; padding: 10px; }
    .payment-line-grid { align-items: center; display: grid; gap: 8px; grid-template-columns: 1.4fr 1fr 0.7fr auto; }
    .payment-line-extra { display: grid; gap: 8px; grid-template-columns: repeat(3, minmax(0, 1fr)); }
    .split-summary { border-top: 1px solid var(--apex-border); display: grid; gap: 6px; padding-top: 8px; }
    .split-summary > div { display: flex; justify-content: space-between; }
    .warn { color: var(--apex-status-danger, #dc2626); }
    .num { text-align: right; }
    .banner-text { flex: 1 1 auto; }
    .grow-btn { flex: 1 1 220px; }
    @media (max-width: 900px) {
      .stats-grid, .conf-grid, .payment-line-grid, .payment-line-extra { grid-template-columns: 1fr; }
    }
  `]
})
export class CashierPage {
  private readonly api = inject(ApexApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly dialog = inject(DialogService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly catalogCache = inject(CatalogCacheService);
  private readonly printService = inject(CommercialDocumentPrintService);
  readonly shortcuts = inject(PdvShortcutsService);
  readonly hardware = inject(HardwareManagerService);
  readonly outbox = inject(SyncOutboxService);
  readonly session = inject(SessionService);
  readonly money = currency;

  readonly canManageCashier = computed(() => this.session.hasAnyRole(CASHIER_ADMIN_ROLES));
  readonly isTopOwner = computed(() => this.session.hasAnyRole(TOP_OWNER_ROLES));

  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly feedback = signal('');
  readonly feedbackError = signal(false);
  readonly loadError = signal('');
  readonly operacaoFilial = signal<CaixaOperacaoConferencia | null>(null);
  readonly cashier = signal<CaixaSessao | null>(null);
  readonly sessoesAbertas = signal<CaixaSessao[]>([]);
  readonly terminais = signal<CaixaTerminal[]>([]);
  readonly history = signal<CaixaSessao[]>([]);
  readonly pendingSales = signal<Venda[]>([]);
  readonly paymentMethods = signal<FormaPagamento[]>([]);
  readonly selectedSale = signal<Venda | null>(null);
  readonly credits = signal<CreditoCliente[]>([]);
  readonly lastPaidSaleId = signal<number | null>(null);

  opOpeningObs = '';
  opConfDinheiro: number | null = null;
  opConfPix: number | null = null;
  opConfCartao: number | null = null;
  opConfOutros: number | null = null;
  opJustificativaFechamento = '';
  opConferenciaConfirmada = false;
  opExcecaoAdministrativa = false;

  newTerminalCodigo = '';
  newTerminalNome = '';
  terminalIdForOpen: number | null = null;
  operadorLoginForOpen = '';
  openingAmount = 0;

  movementAmount = 0;
  movementObs = '';
  sessConfDinheiro: number | null = null;
  sessConfPix: number | null = null;
  sessConfCartao: number | null = null;
  sessConfOutros: number | null = null;
  sessJustificativa = '';
  sessConferenciaConfirmada = false;

  private nextLineId = 1;
  paymentLines: SplitPaymentLine[] = [];
  permitirSaldoPendente = false;
  dataVencimentoSaldo = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);
  parcelasSaldoPendente = 1;
  observacaoRecebimento = '';
  rejectReason = '';

  private requestedVendaId: number | null = null;

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const vendaId = Number(params.get('vendaId') ?? 0);
      this.requestedVendaId = Number.isFinite(vendaId) && vendaId > 0 ? vendaId : null;
      if (this.requestedVendaId && this.pendingSales().length > 0) {
        const match = this.pendingSales().find((s) => s.idVenda === this.requestedVendaId);
        if (match) {
          this.selectSale(match);
        }
      }
    });
    this.refresh();
    const onFilialChanged = () => {
      this.selectedSale.set(null);
      this.paymentLines = [];
      this.refresh();
    };
    window.addEventListener('apex-filial-changed', onFilialChanged);
    this.destroyRef.onDestroy(() => window.removeEventListener('apex-filial-changed', onFilialChanged));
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
      case 'PAYMENT_SPLIT':
        if (this.selectedSale()) {
          this.addPaymentLine();
        }
        break;
      case 'FINALIZE_SALE':
        void this.confirmAndPay();
        break;
      case 'CASHIER_DRAWER':
        void this.hardware.openCashDrawer().then((res) => {
          this.toast.success(res.simulated ? 'Gaveta acionada (simulador ESC/POS).' : 'Gaveta de dinheiro aberta.');
        });
        break;
      case 'REPRINT_RECEIPT':
        void this.hardware.reprintLastReceipt().then((res) => {
          if (res) {
            this.toast.success(res.simulated ? 'Recibo reimpresso (simulador).' : 'Recibo reimpresso.');
          }
        });
        break;
      case 'CANCEL_SALE':
        if (this.selectedSale()) {
          void this.confirmCancelSelection();
        }
        break;
      case 'ESCAPE':
        this.shortcuts.closeHelp();
        break;
    }
  }

  refresh(): void {
    this.loading.set(true);
    this.loadError.set('');
    let hadError = false;
    forkJoin({
      operacao: this.api.operacaoCaixaAtual().pipe(catchError(() => { hadError = true; return of(null); })),
      cashier: this.api.currentCashier().pipe(catchError(() => { hadError = true; return of(null); })),
      sessoesAbertas: this.api.sessoesCaixaAbertas().pipe(catchError(() => { hadError = true; return of([] as CaixaSessao[]); })),
      terminais: this.api.listarTerminaisCaixa().pipe(catchError(() => { hadError = true; return of([] as CaixaTerminal[]); })),
      pendingSales: this.api.pendingCashierSales().pipe(catchError(() => { hadError = true; return of([] as Venda[]); })),
      paymentMethods: this.api.paymentMethods().pipe(catchError(() => of(null as FormaPagamento[] | null))),
      history: this.api.cashierHistory().pipe(catchError(() => { hadError = true; return of([] as CaixaSessao[]); }))
    }).subscribe(async ({ operacao, cashier, sessoesAbertas, terminais, pendingSales, paymentMethods, history }) => {
      this.loading.set(false);
      this.operacaoFilial.set(operacao);
      this.cashier.set(cashier);
      this.sessoesAbertas.set(sessoesAbertas);
      this.terminais.set(terminais);
      if (cashier?.terminalCodigo) {
        this.outbox.setTerminalCodigo(cashier.terminalCodigo);
      }
      if (!this.terminalIdForOpen && terminais.length > 0) {
        this.terminalIdForOpen = terminais[0].idCaixaTerminal;
      }
      this.pendingSales.set(pendingSales);

      if (paymentMethods !== null) {
        const activeMethods = paymentMethods.filter((pm) => (pm.status ?? 1) !== 0);
        this.paymentMethods.set(activeMethods);
        void this.catalogCache.cachePaymentMethods(activeMethods);
      } else {
        hadError = true;
        const cachedMethods = await this.catalogCache.listCachedPaymentMethods();
        this.paymentMethods.set(cachedMethods);
      }

      if (hadError) {
        this.loadError.set(
          this.outbox.isOnline()
            ? 'Alguns dados do Caixa falharam ao carregar. Clique em "Tentar novamente".'
            : 'Modo offline ativo: formas de pagamento carregadas do cache local.'
        );
      }

      this.history.set(history);

      if (this.requestedVendaId) {
        const match = pendingSales.find((s) => s.idVenda === this.requestedVendaId);
        if (match) {
          this.selectSale(match);
          this.requestedVendaId = null;
        }
      }
    });
  }

  openFilialOperation(): void {
    this.api.abrirOperacaoCaixaFilial(this.opOpeningObs.trim() || undefined)
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Não foi possível abrir a operação da filial.'); return of(null); }))
      .subscribe((op) => {
        if (!op) return;
        this.showSuccess(`Operação da filial #${op.idCaixaOperacao} aberta.`);
        this.refresh();
      });
  }

  criarTerminal(): void {
    if (!this.newTerminalCodigo.trim() || !this.newTerminalNome.trim()) {
      this.showError('Informe código e nome para criar o terminal.');
      return;
    }
    this.api.criarTerminalCaixa({ codigo: this.newTerminalCodigo.trim(), nome: this.newTerminalNome.trim() })
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Falha ao criar terminal.'); return of(null); }))
      .subscribe((term) => {
        if (!term) return;
        this.newTerminalCodigo = '';
        this.newTerminalNome = '';
        this.terminalIdForOpen = term.idCaixaTerminal;
        this.showSuccess(`Terminal ${term.codigo} criado.`);
        this.refresh();
      });
  }

  openRegister(): void {
    this.api.openCashier({
      valor: Number(this.openingAmount || 0),
      valorTrocoInicial: Number(this.openingAmount || 0),
      terminalId: this.terminalIdForOpen,
      operadorLogin: this.operadorLoginForOpen.trim() || undefined
    })
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Não foi possível abrir a sessão de caixa.'); return of(null); }))
      .subscribe((sessao) => {
        if (!sessao) return;
        this.showSuccess(`Sessão #${sessao.idCaixaSessao} aberta para ${sessao.operadorLogin}.`);
        this.refresh();
      });
  }

  closeFilialOperation(): void {
    const op = this.operacaoFilial();
    if (!op || !this.opConferenciaConfirmada) return;
    if (this.opConfDinheiro === null || this.opConfPix === null || this.opConfCartao === null || this.opConfOutros === null) {
      this.showError('Preencha manualmente os 4 valores conferidos (Dinheiro, PIX, Cartão e Outros) antes de fechar a filial.');
      return;
    }
    this.api.fecharOperacaoCaixaFilial(op.idCaixaOperacao, {
      totalConferidoDinheiro: Number(this.opConfDinheiro),
      totalConferidoPix: Number(this.opConfPix),
      totalConferidoCartao: Number(this.opConfCartao),
      totalConferidoOutros: Number(this.opConfOutros),
      conferenciaConfirmada: true,
      justificativaFechamento: this.opJustificativaFechamento.trim() || undefined,
      excecaoAdministrativa: this.opExcecaoAdministrativa
    })
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Não foi possível encerrar a operação da filial.'); return of(null); }))
      .subscribe((closed) => {
        if (!closed) return;
        this.opConferenciaConfirmada = false;
        this.opConfDinheiro = null;
        this.opConfPix = null;
        this.opConfCartao = null;
        this.opConfOutros = null;
        this.showSuccess('Operação diária da filial encerrada com conferência registrada.');
        this.refresh();
      });
  }

  supply(): void {
    const current = this.cashier();
    if (!current || Number(this.movementAmount) <= 0) return;
    this.api.cashierSupply(current.idCaixaSessao, Number(this.movementAmount), this.movementObs.trim() || undefined)
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Falha ao registrar suprimento.'); return of(null); }))
      .subscribe((updated) => {
        if (!updated) return;
        this.movementAmount = 0;
        this.movementObs = '';
        this.showSuccess('Suprimento registrado.');
        this.refresh();
      });
  }

  withdraw(): void {
    const current = this.cashier();
    if (!current || Number(this.movementAmount) <= 0) return;
    this.api.cashierWithdraw(current.idCaixaSessao, Number(this.movementAmount), this.movementObs.trim() || undefined)
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Falha ao registrar sangria.'); return of(null); }))
      .subscribe((updated) => {
        if (!updated) return;
        this.movementAmount = 0;
        this.movementObs = '';
        this.showSuccess('Sangria registrada.');
        this.refresh();
      });
  }

  closeRegister(): void {
    const current = this.cashier();
    if (!current || !this.sessConferenciaConfirmada) return;
    if (this.sessConfDinheiro === null || this.sessConfPix === null || this.sessConfCartao === null || this.sessConfOutros === null) {
      this.showError('Informe os valores conferidos manualmente em cada modalidade antes de fechar a sessão.');
      return;
    }
    this.api.closeCashier(current.idCaixaSessao, {
      valor: Number(this.sessConfDinheiro),
      conferidoDinheiro: Number(this.sessConfDinheiro),
      conferidoPix: Number(this.sessConfPix),
      conferidoCartao: Number(this.sessConfCartao),
      conferidoOutros: Number(this.sessConfOutros),
      conferenciaConfirmada: true,
      justificativa: this.sessJustificativa.trim() || undefined
    })
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Não foi possível fechar a sessão.'); return of(null); }))
      .subscribe((closed) => {
        if (!closed) return;
        this.sessConferenciaConfirmada = false;
        this.sessConfDinheiro = null;
        this.sessConfPix = null;
        this.sessConfCartao = null;
        this.sessConfOutros = null;
        this.showSuccess(`Sessão #${closed.idCaixaSessao} fechada. Diferença: ${this.money(closed.diferencaFechamento ?? 0)}.`);
        this.refresh();
      });
  }

  selectSale(sale: Venda): void {
    this.selectedSale.set(sale);
    const defaultPm = this.paymentMethods()[0]?.idFormaPagamento ?? 0;
    this.nextLineId = 1;
    this.paymentLines = [
      {
        localId: this.nextLineId++,
        formaPagamentoId: defaultPm,
        valor: roundMoney(sale.valorTotal),
        numeroParcelas: 1,
        bandeira: '',
        codigoAutorizacao: '',
        nsu: '',
        dataVencimento: '',
        observacao: ''
      }
    ];
    this.permitirSaldoPendente = false;
    this.observacaoRecebimento = '';
    this.api.cashierCredits(sale.clienteId)
      .pipe(catchError(() => of([] as CreditoCliente[])))
      .subscribe((rows) => this.credits.set(rows));
  }

  addPaymentLine(): void {
    const defaultPm = this.paymentMethods()[0]?.idFormaPagamento ?? 0;
    const rem = this.remainingToPay();
    this.paymentLines = [
      ...this.paymentLines,
      {
        localId: this.nextLineId++,
        formaPagamentoId: defaultPm,
        valor: rem > 0 ? rem : 0,
        numeroParcelas: 1,
        bandeira: '',
        codigoAutorizacao: '',
        nsu: '',
        dataVencimento: '',
        observacao: ''
      }
    ];
  }

  removePaymentLine(localId: number): void {
    if (this.paymentLines.length <= 1) return;
    this.paymentLines = this.paymentLines.filter((line) => line.localId !== localId);
  }

  fillRemainingOnLastLine(): void {
    if (this.paymentLines.length === 0) return;
    const last = this.paymentLines[this.paymentLines.length - 1];
    const otherSum = roundMoney(
      this.paymentLines.slice(0, -1).reduce((sum, l) => sum + Number(l.valor || 0), 0)
    );
    const total = roundMoney(this.selectedSale()?.valorTotal ?? 0);
    last.valor = Math.max(0, roundMoney(total - otherSum));
  }

  onPaymentMethodChanged(line: SplitPaymentLine): void {
    const pm = this.paymentMethods().find((m) => m.idFormaPagamento === line.formaPagamentoId);
    line.taxaPercentual = pm?.taxaPercentualPadrao ?? 0;
    const isCreditMethod = pm?.modalidadePadrao === 'CREDITO_VALE'
      || (pm?.nome ?? '').toUpperCase().includes('CRÉDITO')
      || (pm?.nome ?? '').toUpperCase().includes('CREDITO');
    if (!isCreditMethod) {
      line.creditoId = undefined;
    }
  }

  availableCreditTotal(): number {
    return roundMoney(this.credits().reduce((sum, item) => sum + Number(item.saldo || 0), 0));
  }

  distributedTotal(): number {
    return roundMoney(this.paymentLines.reduce((sum, line) => sum + Math.max(0, Number(line.valor || 0)), 0));
  }

  remainingToPay(): number {
    const saleTotal = roundMoney(this.selectedSale()?.valorTotal ?? 0);
    return Math.max(0, roundMoney(saleTotal - this.distributedTotal()));
  }

  excessAmount(): number {
    const saleTotal = roundMoney(this.selectedSale()?.valorTotal ?? 0);
    return Math.max(0, roundMoney(this.distributedTotal() - saleTotal));
  }

  hasInvalidExcess(): boolean {
    const excess = this.excessAmount();
    if (excess <= 0) {
      return false;
    }
    const methodsById = new Map(this.paymentMethods().map((pm) => [pm.idFormaPagamento, pm]));
    const cashTotal = this.paymentLines
      .filter((line) => {
        const pm = methodsById.get(line.formaPagamentoId);
        return pm?.aceitaTroco === true || pm?.modalidadePadrao === 'DINHEIRO' || (pm?.nome ?? '').toUpperCase().includes('DINHEIRO');
      })
      .reduce((sum, line) => sum + Math.max(0, Number(line.valor || 0)), 0);
    return cashTotal < excess;
  }

  canConfirmReceipt(): boolean {
    if (!this.selectedSale() || this.paymentLines.length === 0) return false;
    const validLines = this.paymentLines.every((l) => l.formaPagamentoId > 0 && Number(l.valor || 0) > 0);
    if (!validLines || this.hasInvalidExcess()) return false;
    if (this.remainingToPay() > 0 && !this.permitirSaldoPendente) return false;
    return true;
  }

  async confirmAndPay(): Promise<void> {
    if (!this.canConfirmReceipt() || this.submitting()) {
      return;
    }
    const sale = this.selectedSale();
    const ok = await this.dialog.confirm({
      title: 'Confirmar recebimento no Caixa?',
      message: `Venda ${sale?.numeroVenda || '#' + sale?.idVenda} · Total distribuído: ${this.money(this.distributedTotal())}.`,
      confirmLabel: 'Confirmar recebimento',
      cancelLabel: 'Revisar',
      tone: 'primary'
    });
    if (ok) {
      this.confirmPayment();
    }
  }

  confirmPayment(): void {
    const sale = this.selectedSale();
    if (!sale || !this.canConfirmReceipt() || this.submitting()) return;

    const pagamentos: RecebimentoPagamento[] = this.paymentLines.map((line) => ({
      formaPagamentoId: line.formaPagamentoId,
      valor: roundMoney(Number(line.valor || 0)),
      numeroParcelas: line.numeroParcelas || 1,
      creditoId: line.creditoId,
      taxaPercentual: line.taxaPercentual ?? undefined,
      bandeira: line.bandeira.trim() || undefined,
      codigoAutorizacao: line.codigoAutorizacao.trim() || undefined,
      nsu: line.nsu.trim() || undefined,
      dataVencimento: line.dataVencimento || undefined,
      observacao: line.observacao.trim() || undefined
    }));

    const payload = {
      pagamentos,
      permitirSaldoPendente: this.remainingToPay() > 0 && this.permitirSaldoPendente,
      dataVencimentoSaldo: this.remainingToPay() > 0 && this.permitirSaldoPendente ? this.dataVencimentoSaldo : undefined,
      parcelasSaldoPendente: this.remainingToPay() > 0 && this.permitirSaldoPendente ? this.parcelasSaldoPendente : undefined,
      observacaoRecebimento: this.observacaoRecebimento.trim() || undefined
    };

    const methodsById = new Map(this.paymentMethods().map((pm) => [pm.idFormaPagamento, pm]));
    const isCashOnly = pagamentos.every((p) => {
      const pm = methodsById.get(p.formaPagamentoId);
      return pm?.modalidadePadrao === 'DINHEIRO' || (pm?.nome ?? '').toUpperCase().includes('DINHEIRO');
    });

    if (!this.outbox.isOnline() && isCashOnly) {
      void this.queueOfflineCashReceipt(sale, payload, methodsById);
      return;
    }

    this.submitting.set(true);
    this.api.receiveCashierSale(sale.idVenda, payload)
      .pipe(catchError((err) => {
        this.submitting.set(false);
        this.showError(err?.error?.detail || 'Não foi possível receber a venda.');
        return of(null);
      }))
      .subscribe((updated) => {
        this.submitting.set(false);
        if (!updated) return;
        void this.printReceiptForSale(updated, isCashOnly);
        this.lastPaidSaleId.set(updated.idVenda);
        this.selectedSale.set(null);
        this.paymentLines = [];
        this.showSuccess(`Venda ${updated.numeroVenda || ('#' + updated.idVenda)} processada (${updated.status}).`);
        this.refresh();
      });
  }

  rejectSale(): void {
    const sale = this.selectedSale();
    if (!sale || !this.rejectReason.trim()) {
      this.showError('Informe o motivo da recusa da venda.');
      return;
    }
    this.api.rejectCashierSale(sale.idVenda, this.rejectReason.trim())
      .pipe(catchError((err) => { this.showError(err?.error?.detail || 'Não foi possível recusar a venda.'); return of(null); }))
      .subscribe((updated) => {
        if (!updated) return;
        this.selectedSale.set(null);
        this.rejectReason = '';
        this.showSuccess('Venda recusada e devolvida sem cobrança.');
        this.refresh();
      });
  }

  private async confirmCancelSelection(): Promise<void> {
    const ok = await this.dialog.confirm({
      title: 'Limpar seleção atual do Caixa?',
      message: 'As linhas de pagamento digitadas para esta venda serão descartadas da tela.',
      confirmLabel: 'Limpar',
      cancelLabel: 'Manter',
      tone: 'warning'
    });
    if (ok) {
      this.selectedSale.set(null);
      this.paymentLines = [];
    }
  }

  private async queueOfflineCashReceipt(
    sale: Venda,
    payload: {
      pagamentos: RecebimentoPagamento[];
      permitirSaldoPendente?: boolean;
      dataVencimentoSaldo?: string;
      parcelasSaldoPendente?: number;
      observacaoRecebimento?: string;
    },
    methodsById: Map<number | undefined, FormaPagamento>
  ): Promise<void> {
    this.submitting.set(true);
    try {
      await this.outbox.enqueueCashierReceipt({
        targetVendaId: sale.idVenda,
        expectedCashierSessionId: this.cashier()?.idCaixaSessao ?? null,
        recebimento: payload,
        cashOnly: true,
        autoFlush: false
      });
      const offlineDoc = this.printService.fromSale(sale, {
        companyName: this.session.activeFilialNome() || 'Apex Gestor Caixa',
        companyCnpj: sale.filialCnpj || this.session.activeFilialCnpj() || undefined,
        kind: 'COMPROVANTE_PAGAMENTO',
        titleOverride: `RECIBO OFFLINE ${sale.numeroVenda || '#' + sale.idVenda}`,
        offlinePending: true,
        openDrawer: true,
        customPayments: this.mapPaymentsForPrint(payload.pagamentos, methodsById),
        customChange: this.excessAmount()
      });
      await this.printService.printEscPos(offlineDoc, { openDrawer: true });
      this.selectedSale.set(null);
      this.paymentLines = [];
      this.showSuccess(`Recebimento em dinheiro da venda ${sale.numeroVenda || '#' + sale.idVenda} enfileirado offline.`);
    } catch (err) {
      this.showError(err instanceof Error ? err.message : 'Falha ao enfileirar recebimento offline.');
    } finally {
      this.submitting.set(false);
    }
  }

  openSalePrintPreview(sale: Venda): void {
    const methodsById = new Map(this.paymentMethods().map((pm) => [pm.idFormaPagamento, pm]));
    const customPayments = this.mapPaymentsForPrint(
      this.paymentLines
        .filter((l) => l.formaPagamentoId > 0 && Number(l.valor || 0) > 0)
        .map((l) => ({ formaPagamentoId: l.formaPagamentoId, valor: Number(l.valor || 0), numeroParcelas: l.numeroParcelas })),
      methodsById
    );
    const doc = this.printService.fromSale(sale, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Caixa',
      companyCnpj: sale.filialCnpj || this.session.activeFilialCnpj() || undefined,
      kind: 'COMPROVANTE_PAGAMENTO',
      customPayments: customPayments.length > 0 ? customPayments : undefined,
      customChange: this.excessAmount()
    });
    this.printService.openPreview(doc, '80MM');
  }

  private async printReceiptForSale(sale: Venda, openDrawer: boolean): Promise<void> {
    const doc = this.printService.fromSale(sale, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Caixa',
      companyCnpj: sale.filialCnpj || this.session.activeFilialCnpj() || undefined,
      kind: 'COMPROVANTE_PAGAMENTO',
      titleOverride: `RECIBO DE VENDA ${sale.numeroVenda || '#' + sale.idVenda}`,
      openDrawer
    });
    await this.printService.printEscPos(doc, { openDrawer });
  }

  private mapPaymentsForPrint(
    pagamentos: RecebimentoPagamento[],
    methodsById: Map<number | undefined, FormaPagamento>
  ): CommercialPrintPayment[] {
    return pagamentos.map((p) => ({
      method: methodsById.get(p.formaPagamentoId)?.nome ?? 'Dinheiro',
      amount: p.valor,
      installments: p.numeroParcelas
    }));
  }

  private showSuccess(msg: string): void {
    this.feedbackError.set(false);
    this.feedback.set(msg);
    this.toast.success(msg);
  }

  private showError(msg: string): void {
    this.feedbackError.set(true);
    this.feedback.set(msg);
  }

  deliveryBadgeLabel(tipo?: ModalidadeEntrega): string {
    if (tipo === 'ENTREGA_DOMICILIO') return 'Entrega Domicílio';
    if (tipo === 'RETIRADA_EXPEDICAO') return 'Retira Expedição';
    return 'No Ato';
  }

  goToScheduleOrder(vendaId: number): void {
    void this.router.navigate(['/logistics/pending-orders'], { queryParams: { vendaId } });
  }
}
