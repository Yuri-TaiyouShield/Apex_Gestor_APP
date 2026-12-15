import { CommonModule, DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  ViewChild,
  computed,
  inject,
  signal
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonContent,
  IonIcon
} from '@ionic/angular/standalone';
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  AgendamentoEntrega,
  EncaminhamentoDivergencia,
  ModalidadeEntrega,
  SeparacaoFilaResumoResponse,
  SeparacaoItemResponse,
  SeparacaoListQuery,
  SeparacaoLoteResponse,
  SeparacaoStatus,
  TipoLoteSeparacao
} from '../../core/models/logistics.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { formatDateTimeBr } from '../../core/formatters';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import { ApexPrintPreviewModalComponent } from '../../shared/ui/apex-print-preview-modal.component';
import {
  ENCAMINHAMENTO_DIVERGENCIA_OPTIONS,
  LOGISTICS_CANCEL_ROLES,
  LOGISTICS_CONFERENCE_EXECUTE_ROLES,
  LOGISTICS_COUNTER_PICKUP_ROLES,
  LOGISTICS_PICKING_EXECUTE_ROLES,
  SEPARACAO_QUEUE_ORDER,
  divergenciaStatusLabel,
  divergenciaStatusTone,
  encaminhamentoLabel,
  modalidadeLabel,
  modalidadeTone,
  separacaoItemStatusLabel,
  separacaoItemStatusTone,
  separacaoStatusLabel,
  separacaoStatusTone,
  tipoLoteLabel
} from './logistics.constants';

interface ConsolidatedPreviewItem {
  produtoId: number;
  descricaoProduto: string;
  unidadeMedida: string;
  quantidadeTotal: number;
  rateios: Array<{
    agendamentoId: number;
    codigoAgendamento: string;
    numeroVenda: string;
    clienteNome: string;
    quantidade: number;
  }>;
}

@Component({
  selector: 'app-logistics-picking',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent,
    ApexPrintPreviewModalComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './logistics-shared.css',
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 2"
          title="Controle de Separação (Picking)"
          subtitle="Acompanhe as 8 filas oficiais, destaque pedidos de Retira Expedição (Expresso), bipe por localização e entregue no balcão."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          @if (canOpenConference()) {
            <ion-button fill="outline" type="button" (click)="goToConference()">
              <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
              Conferência
            </ion-button>
          }
          @if (canExecutePicking()) {
            <ion-button type="button" (click)="toggleCreateWizard()">
              <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
              {{ showWizard() ? 'Fechar Assistente' : 'Novo Lote' }}
            </ion-button>
          }
          <ion-button fill="outline" type="button" (click)="loadAll()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <section class="log-channel-strip" aria-label="Filtro rápido por canal de atendimento">
          <button
            type="button"
            class="log-channel-btn"
            [class.is-active]="filterCanal === ''"
            (click)="selectCanal('')"
          >
            <div class="log-channel-meta">
              <strong>Todos os Canais</strong>
              <span>Retira Expedição + Entrega Domicílio</span>
            </div>
            <span class="log-count-pill">{{ totalAllQueues() }}</span>
          </button>

          <button
            type="button"
            class="log-channel-btn is-express"
            [class.is-active]="filterCanal === 'RETIRADA_EXPEDICAO'"
            (click)="selectCanal('RETIRADA_EXPEDICAO')"
          >
            <div class="log-channel-meta">
              <strong>
                <ion-icon name="flash-outline" aria-hidden="true"></ion-icon>
                Retira Expedição · Cliente Aguardando (Expresso)
              </strong>
              <span>Prioridade máxima no balcão de expedição</span>
            </div>
            <span class="log-count-pill">{{ totalExpressQueues() }}</span>
          </button>

          <button
            type="button"
            class="log-channel-btn"
            [class.is-active]="filterCanal === 'ENTREGA_DOMICILIO'"
            (click)="selectCanal('ENTREGA_DOMICILIO')"
          >
            <div class="log-channel-meta">
              <strong>
                <ion-icon name="car-outline" aria-hidden="true"></ion-icon>
                Entrega em Domicílio
              </strong>
              <span>Pedidos agendados para expedição e rota</span>
            </div>
            <span class="log-count-pill">{{ totalDeliveryQueues() }}</span>
          </button>
        </section>

        <nav class="log-tabs" role="tablist" aria-label="Filas oficiais de separação">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="filterStatus === ''"
            [attr.aria-selected]="filterStatus === ''"
            (click)="selectQueue('')"
          >
            Todas ({{ totalAllQueues() }})
          </button>
          @for (queueStatus of queueOrder; track queueStatus) {
            <button
              type="button"
              role="tab"
              class="log-tab-btn"
              [class.is-active]="filterStatus === queueStatus"
              [attr.aria-selected]="filterStatus === queueStatus"
              (click)="selectQueue(queueStatus)"
            >
              <span>{{ separacaoStatusLabel(queueStatus) }}</span>
              <span class="log-count-pill">{{ queueCount(queueStatus) }}</span>
              @if (queueExpressCount(queueStatus) > 0) {
                <span class="apex-pill apex-pill--warning" title="Retira Expedição (Expresso)">
                  ⚡ {{ queueExpressCount(queueStatus) }}
                </span>
              }
            </button>
          }
        </nav>

        @if (showWizard()) {
          <ion-card>
            <ion-card-content class="log-card-pad">
              <div class="log-row-head">
                <div>
                  <strong>Assistente · Criar Lote de Separação</strong>
                  <p class="log-muted">
                    Selecione agendamentos para gerar lote Individual, Agrupado (Onda com rateio por pedido) ou Por Localização.
                  </p>
                </div>
                <ion-button size="small" fill="outline" type="button" (click)="loadAgendamentosElegiveis()">
                  <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
                  Recarregar Agendamentos
                </ion-button>
              </div>

              <div class="log-form-grid">
                <label class="apex-field">
                  <span>Tipo de Lote</span>
                  <select [(ngModel)]="wizardTipoLote" (ngModelChange)="onWizardTipoChange()" aria-label="Tipo de lote">
                    <option value="INDIVIDUAL">Individual (1 agendamento)</option>
                    <option value="AGRUPADA">Agrupada / Onda (múltiplos agendamentos com rateio)</option>
                    <option value="POR_LOCALIZACAO">Por Localização Física</option>
                  </select>
                </label>

                <label class="apex-field">
                  <span>Prioridade (1 = Urgente, 10 = Normal)</span>
                  <input type="number" min="1" max="10" [(ngModel)]="wizardPrioridade" />
                </label>

                <label class="apex-field span-full">
                  <span>Observações do Lote</span>
                  <input
                    type="text"
                    maxlength="500"
                    placeholder="Instruções de separação, urgência de balcão, etc."
                    [(ngModel)]="wizardObservacoes"
                  />
                </label>

                <label class="log-check-row span-full">
                  <input type="checkbox" [(ngModel)]="wizardAguardarLiberacao" />
                  <span>Criar na fila "Aguardando Liberação" (exige liberação manual antes do picking)</span>
                </label>
              </div>

              @if (loadingEligible()) {
                <apex-skeleton height="96px" />
              } @else if (agendamentosElegiveis().length === 0) {
                <apex-empty-state
                  icon="clipboard-outline"
                  title="Nenhum agendamento elegível"
                  description="Não há agendamentos nos status AGENDADO ou REAGENDADO disponíveis para criar lote."
                />
              } @else {
                <div class="log-grid-2">
                  <div class="log-card-pad" style="padding: 0;">
                    <strong>Agendamentos Disponíveis ({{ selectedAgendamentoIds().length }} selecionado(s))</strong>
                    @for (ag of agendamentosElegiveis(); track ag.id) {
                      <label
                        class="log-lote-row"
                        [class.is-selected]="isAgendamentoSelected(ag.id)"
                        [class.is-express]="ag.modalidade === 'RETIRADA_EXPEDICAO'"
                      >
                        <div class="log-row-head">
                          <span class="log-check-row">
                            <input
                              type="checkbox"
                              [checked]="isAgendamentoSelected(ag.id)"
                              (change)="toggleAgendamentoSelection(ag)"
                            />
                            <strong>{{ ag.codigoAgendamento || ('AG-' + ag.id) }}</strong>
                            <span>· Pedido {{ ag.numeroVenda || ('#' + ag.vendaId) }}</span>
                          </span>
                          <apex-status-badge [tone]="modalidadeTone(ag.modalidade)">
                            {{ modalidadeLabel(ag.modalidade) }}
                          </apex-status-badge>
                        </div>
                        <span class="log-muted">
                          {{ ag.destinatarioNome || 'Cliente #' + ag.clienteId }}
                          · Data: {{ ag.dataAgendada || '-' }}
                          · Itens: {{ ag.itens.length }}
                        </span>
                      </label>
                    }
                  </div>

                  <div class="log-item-card">
                    <strong>Prévia do Rateio Consolidado por Pedido</strong>
                    @if (consolidatedPreview().length === 0) {
                      <p class="log-muted">Marque um ou mais agendamentos para visualizar os itens e o rateio.</p>
                    } @else {
                      @for (item of consolidatedPreview(); track item.produtoId) {
                        <div class="log-rateio-box">
                          <div class="log-row-head">
                            <strong>{{ item.descricaoProduto }}</strong>
                            <span class="apex-pill apex-pill--info">
                              Total: {{ item.quantidadeTotal }} {{ item.unidadeMedida }}
                            </span>
                          </div>
                          @for (r of item.rateios; track r.agendamentoId) {
                            <span class="log-muted">
                              ↳ {{ r.numeroVenda }} ({{ r.codigoAgendamento }}) · {{ r.clienteNome }}:
                              <strong>{{ r.quantidade }} {{ item.unidadeMedida }}</strong>
                            </span>
                          }
                        </div>
                      }
                    }
                  </div>
                </div>
              }

              <div class="log-actions-row">
                <ion-button fill="outline" type="button" (click)="showWizard.set(false)">Cancelar</ion-button>
                <ion-button
                  type="button"
                  [disabled]="saving() || selectedAgendamentoIds().length === 0"
                  (click)="createLote()"
                >
                  <ion-icon slot="start" name="layers-outline" aria-hidden="true"></ion-icon>
                  {{ saving() ? 'Criando Lote...' : 'Criar Lote de Separação' }}
                </ion-button>
              </div>
            </ion-card-content>
          </ion-card>
        }

        <section class="log-filter-bar" aria-label="Filtros de separação">
          <label class="apex-field">
            <span>Busca Rápida</span>
            <input
              type="text"
              placeholder="Código do lote, pedido, cliente..."
              [(ngModel)]="filterQ"
              (keyup.enter)="applyFilters()"
            />
          </label>

          <label class="apex-field">
            <span>Tipo de Lote</span>
            <select [(ngModel)]="filterTipoLote" (ngModelChange)="applyFilters()">
              <option value="">Todos</option>
              <option value="INDIVIDUAL">Individual</option>
              <option value="AGRUPADA">Agrupada (Onda)</option>
              <option value="POR_LOCALIZACAO">Por Localização</option>
            </select>
          </label>

          <label class="apex-field">
            <span>Prioridade</span>
            <input type="number" min="1" max="10" placeholder="1-10" [(ngModel)]="filterPrioridade" />
          </label>

          <label class="apex-field">
            <span>Localização</span>
            <input type="text" placeholder="Ex.: RUA-A-01" [(ngModel)]="filterLocalizacao" />
          </label>

          <div class="log-actions-row">
            <ion-button size="small" fill="outline" type="button" (click)="showAdvancedFilters.set(!showAdvancedFilters())">
              <ion-icon slot="start" name="filter-outline" aria-hidden="true"></ion-icon>
              {{ showAdvancedFilters() ? 'Menos Filtros' : 'Mais Filtros' }}
            </ion-button>
            <ion-button size="small" type="button" (click)="applyFilters()">Filtrar</ion-button>
            <ion-button size="small" fill="clear" type="button" (click)="clearFilters()">Limpar</ion-button>
          </div>
        </section>

        @if (showAdvancedFilters()) {
          <section class="log-filter-bar" aria-label="Filtros avançados de separação">
            <label class="apex-field">
              <span>Nº Pedido</span>
              <input type="text" placeholder="Ex.: V-1-000123" [(ngModel)]="filterNumeroPedido" />
            </label>
            <label class="apex-field">
              <span>Cliente</span>
              <input type="text" placeholder="Nome do cliente" [(ngModel)]="filterClienteNome" />
            </label>
            <label class="apex-field">
              <span>Código de Barras</span>
              <input type="text" placeholder="EAN / SKU / Embalagem" [(ngModel)]="filterCodigoBarras" />
            </label>
            <label class="apex-field">
              <span>ID Produto</span>
              <input type="number" min="1" [(ngModel)]="filterProdutoId" />
            </label>
            <label class="apex-field">
              <span>Venda Início</span>
              <input type="date" [(ngModel)]="filterDataVendaInicio" />
            </label>
            <label class="apex-field">
              <span>Venda Fim</span>
              <input type="date" [(ngModel)]="filterDataVendaFim" />
            </label>
            <label class="apex-field">
              <span>Entrega Início</span>
              <input type="date" [(ngModel)]="filterDataEntregaInicio" />
            </label>
            <label class="apex-field">
              <span>Entrega Fim</span>
              <input type="date" [(ngModel)]="filterDataEntregaFim" />
            </label>
          </section>
        }

        <section class="log-grid-2">
          <ion-card>
            <ion-card-content class="log-card-pad">
              <div class="log-row-head">
                <strong>Lotes na Fila ({{ totalElements() }})</strong>
                <span class="log-muted">Página {{ page() + 1 }} de {{ totalPages() }}</span>
              </div>

              @if (loading()) {
                <apex-skeleton height="140px" />
              } @else if (lotes().length === 0) {
                <apex-empty-state
                  icon="layers-outline"
                  title="Nenhum lote encontrado"
                  description="Ajuste os filtros de fila ou canal, ou crie um novo lote de separação."
                />
              } @else {
                @for (lote of lotes(); track lote.id) {
                  <button
                    type="button"
                    class="log-lote-row"
                    [class.is-selected]="selectedLote()?.id === lote.id"
                    [class.is-express]="lote.modalidadeCanal === 'RETIRADA_EXPEDICAO'"
                    (click)="selectLote(lote)"
                  >
                    <div class="log-row-head">
                      <strong>
                        @if (lote.modalidadeCanal === 'RETIRADA_EXPEDICAO') {
                          <ion-icon name="flash-outline" aria-hidden="true"></ion-icon>
                        }
                        {{ lote.codigoLote }}
                      </strong>
                      <apex-status-badge [tone]="separacaoStatusTone(lote.status)">
                        {{ separacaoStatusLabel(lote.status) }}
                      </apex-status-badge>
                    </div>

                    <div class="log-chip-list">
                      <span class="apex-pill" [class.apex-pill--warning]="lote.modalidadeCanal === 'RETIRADA_EXPEDICAO'">
                        {{ modalidadeLabel($any(lote.modalidadeCanal)) }}
                      </span>
                      <span class="apex-pill">{{ tipoLoteLabel(lote.tipoLote) }}</span>
                      <span class="apex-pill">P{{ lote.prioridade }}</span>
                      <span class="apex-pill">{{ lote.totalItens }} item(ns)</span>
                      @if (lote.totalDivergenciasAbertas > 0) {
                        <span class="apex-pill apex-pill--danger">
                          {{ lote.totalDivergenciasAbertas }} divergência(s)
                        </span>
                      }
                    </div>

                    <span class="log-muted">
                      Separador: {{ lote.separadorNome || 'Não atribuído' }}
                      @if (lote.slaLimiteEm) {
                        · SLA: {{ formatDt(lote.slaLimiteEm) }}
                      }
                    </span>
                  </button>
                }

                @if (totalPages() > 1) {
                  <div class="log-actions-row">
                    <ion-button size="small" fill="outline" type="button" [disabled]="page() <= 0" (click)="goPage(page() - 1)">
                      Anterior
                    </ion-button>
                    <ion-button size="small" fill="outline" type="button" [disabled]="page() + 1 >= totalPages()" (click)="goPage(page() + 1)">
                      Próxima
                    </ion-button>
                  </div>
                }
              }
            </ion-card-content>
          </ion-card>

          <ion-card>
            <ion-card-content class="log-card-pad">
              @if (!selectedLote()) {
                <apex-empty-state
                  icon="barcode-outline"
                  title="Selecione um lote"
                  description="Escolha um lote à esquerda para operar a separação, bipar códigos de barras, gerar PDF + QR ou entregar no balcão."
                />
              } @else {
                @let lote = selectedLote()!;
                <div class="log-row-head">
                  <div>
                    <strong>{{ lote.codigoLote }} · {{ tipoLoteLabel(lote.tipoLote) }}</strong>
                    <p class="log-muted">
                      Criado em {{ formatDt(lote.criadoEm) }}
                      @if (lote.separadorNome) { · Separador: {{ lote.separadorNome }} }
                    </p>
                  </div>
                  <apex-status-badge [tone]="separacaoStatusTone(lote.status)">
                    {{ separacaoStatusLabel(lote.status) }}
                  </apex-status-badge>
                </div>

                @if (lote.modalidadeCanal === 'RETIRADA_EXPEDICAO') {
                  <div class="log-banner-warn" role="status">
                    <ion-icon name="flash-outline" aria-hidden="true"></ion-icon>
                    <span>
                      <strong>RETIRA EXPEDIÇÃO (EXPRESSO)</strong> · Cliente aguardando no balcão de expedição
                    </span>
                  </div>
                }

                <div class="log-actions-row">
                  @if (canExecutePicking() && lote.status === 'AGUARDANDO_LIBERACAO') {
                    <ion-button size="small" type="button" [disabled]="saving()" (click)="liberarLote(lote)">
                      <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                      Liberar
                    </ion-button>
                  }
                  @if (canExecutePicking() && (lote.status === 'AGUARDANDO_SEPARACAO' || lote.status === 'SEPARACAO_PARCIAL')) {
                    <ion-button size="small" type="button" [disabled]="saving()" (click)="iniciarLote(lote)">
                      <ion-icon slot="start" name="play-outline" aria-hidden="true"></ion-icon>
                      Iniciar Separação
                    </ion-button>
                  }
                  @if (canExecutePicking() && (lote.status === 'EM_SEPARACAO' || lote.status === 'SEPARACAO_PARCIAL')) {
                    <ion-button size="small" color="success" type="button" [disabled]="saving()" (click)="finalizarLote(lote)">
                      <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                      Finalizar Separação
                    </ion-button>
                  }
                  <ion-button size="small" fill="outline" type="button" (click)="openPrintPreview(lote)">
                    <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                    Visualizar / Imprimir
                  </ion-button>
                  <ion-button size="small" fill="outline" type="button" [disabled]="downloadingPdf()" (click)="downloadPickingPdf(lote)">
                    <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                    {{ downloadingPdf() ? 'PDF...' : 'PDF + QR' }}
                  </ion-button>
                  @if (canOpenConference() && (lote.status === 'AGUARDANDO_CONFERENCIA' || lote.status === 'COM_DIVERGENCIA')) {
                    <ion-button size="small" fill="outline" type="button" (click)="goToConference(lote.id)">
                      <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                      Conferir Lote
                    </ion-button>
                  }
                  @if (canCancelSeparacao() && lote.status !== 'CANCELADA' && !lote.retiradaEntregueEm) {
                    <ion-button size="small" fill="outline" color="danger" type="button" [disabled]="saving()" (click)="toggleCancelPanel()">
                      <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                      {{ showCancelPanel() ? 'Fechar Cancelamento' : 'Cancelar Lote' }}
                    </ion-button>
                  }
                </div>

                @if (showCancelPanel() && canCancelSeparacao() && lote.status !== 'CANCELADA' && !lote.retiradaEntregueEm) {
                  <section class="log-item-card is-divergent" aria-label="Confirmar cancelamento do lote">
                    <strong>Cancelar Lote {{ lote.codigoLote }}</strong>
                    <p class="log-muted">
                      @if (cancelAlsoAgendamento) {
                        Ao confirmar, este lote e o agendamento vinculado serão cancelados, liberando as reservas e a custódia associadas.
                      } @else {
                        Ao confirmar, apenas este lote de separação será cancelado; o agendamento e as reservas/custódia permanecem ativos para nova separação.
                      }
                    </p>
                    <label class="apex-field">
                      <span>Motivo do Cancelamento *</span>
                      <input
                        type="text"
                        maxlength="255"
                        placeholder="Informe a justificativa do cancelamento"
                        [(ngModel)]="cancelMotivo"
                      />
                    </label>
                    <label class="log-check-row">
                      <input type="checkbox" [(ngModel)]="cancelAlsoAgendamento" />
                      <span>Cancelar também o agendamento e liberar reservas/custódia</span>
                    </label>
                    <div class="log-actions-row">
                      <ion-button size="small" fill="outline" type="button" (click)="showCancelPanel.set(false)">
                        Voltar
                      </ion-button>
                      <ion-button
                        size="small"
                        color="danger"
                        type="button"
                        [disabled]="saving() || !cancelMotivo.trim()"
                        (click)="confirmarCancelamentoLote(lote)"
                      >
                        <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                        Confirmar Cancelamento
                      </ion-button>
                    </div>
                  </section>
                }

                @if (lote.retiradaEntregueEm) {
                  <div class="log-banner-success" role="status">
                    <ion-icon name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                    <span>
                      <strong>Entregue no Balcão de Expedição</strong> em {{ formatDt(lote.retiradaEntregueEm) }}
                      para <strong>{{ lote.retiradaRecebedorNome }}</strong>
                      @if (lote.retiradaRecebedorDoc) { (Doc: {{ lote.retiradaRecebedorDoc }}) }.
                    </span>
                  </div>
                }

                @if (canShowCounterPickup(lote)) {
                  <section class="log-scan-box" aria-label="Entrega no Balcão de Expedição">
                    <div class="log-row-head">
                      <strong>
                        <ion-icon name="hand-right-outline" aria-hidden="true"></ion-icon>
                        Entregar no Balcão de Expedição
                      </strong>
                      <span class="apex-pill apex-pill--warning">Valida Código de Retirada</span>
                    </div>
                    <div class="log-form-grid">
                      <label class="apex-field">
                        <span>Código de Retirada *</span>
                        <input
                          type="text"
                          maxlength="40"
                          placeholder="Digite ou bipe o código fornecido pelo cliente"
                          [(ngModel)]="balcaoCodigoRetirada"
                        />
                      </label>
                      <label class="apex-field">
                        <span>Nome do Recebedor *</span>
                        <input
                          type="text"
                          maxlength="120"
                          placeholder="Nome completo de quem retira"
                          [(ngModel)]="balcaoRecebedorNome"
                        />
                      </label>
                      <label class="apex-field">
                        <span>Documento do Recebedor</span>
                        <input
                          type="text"
                          maxlength="40"
                          placeholder="RG ou CPF"
                          [(ngModel)]="balcaoRecebedorDocumento"
                        />
                      </label>
                      <label class="apex-field">
                        <span>Observações da Retirada</span>
                        <input
                          type="text"
                          maxlength="255"
                          placeholder="Placa, observações de carga..."
                          [(ngModel)]="balcaoObservacoes"
                        />
                      </label>
                    </div>
                    <div class="log-actions-row">
                      <ion-button
                        size="small"
                        color="success"
                        type="button"
                        [disabled]="saving() || !balcaoCodigoRetirada.trim() || !balcaoRecebedorNome.trim()"
                        (click)="confirmarEntregaBalcao(lote)"
                      >
                        <ion-icon slot="start" name="bag-check-outline" aria-hidden="true"></ion-icon>
                        Confirmar Entrega no Balcão
                      </ion-button>
                    </div>
                  </section>
                }

                @if (canExecutePicking() && (lote.status === 'EM_SEPARACAO' || lote.status === 'SEPARACAO_PARCIAL')) {
                  <section class="log-scan-box" aria-label="Bipagem HID de Código de Barras">
                    <div class="log-row-head">
                      <strong>
                        <ion-icon name="barcode-outline" aria-hidden="true"></ion-icon>
                        Bipagem HID (SKU ou Embalagem Alternativa)
                      </strong>
                      <span class="log-muted">Pressione Enter após bipar</span>
                    </div>
                    <div class="log-form-grid">
                      <label class="apex-field">
                        <span>Código de Barras *</span>
                        <input
                          #barcodeInput
                          type="text"
                          maxlength="64"
                          placeholder="Bipe o código de barras ou digite..."
                          [(ngModel)]="scanCodigoBarras"
                          (keyup.enter)="submitBarcodeScan(lote)"
                        />
                      </label>
                      <label class="apex-field">
                        <span>Qtd. Lida</span>
                        <input type="number" min="0.0001" step="1" [(ngModel)]="scanQuantidade" />
                      </label>
                      <label class="apex-field">
                        <span>Lote Produto (opcional)</span>
                        <input type="text" maxlength="60" [(ngModel)]="scanLoteProduto" />
                      </label>
                      <label class="apex-field">
                        <span>Validade / Série (opcional)</span>
                        <input type="text" maxlength="80" placeholder="Número de série" [(ngModel)]="scanNumeroSerie" />
                      </label>
                    </div>
                    <div class="log-actions-row">
                      <ion-button
                        size="small"
                        type="button"
                        [disabled]="saving() || !scanCodigoBarras.trim()"
                        (click)="submitBarcodeScan(lote)"
                      >
                        <ion-icon slot="start" name="barcode-outline" aria-hidden="true"></ion-icon>
                        Registrar Bipagem
                      </ion-button>
                    </div>
                  </section>
                }

                <div class="log-card-pad" style="padding: 0;">
                  <strong>Itens Ordenados por Localização Física ({{ orderedItems().length }})</strong>

                  @for (item of orderedItems(); track item.id) {
                    <article
                      class="log-item-card"
                      [class.is-fragile]="item.fragil || !!item.cuidadosEspeciais"
                      [class.is-divergent]="item.status === 'DIVERGENTE' || item.status === 'PARCIAL'"
                    >
                      <div class="log-row-head">
                        <div class="log-chip-list">
                          <span class="apex-pill">#{{ item.ordemPicking }}</span>
                          <span class="apex-pill apex-pill--info">
                            <ion-icon name="location-outline" aria-hidden="true"></ion-icon>
                            {{ item.localizacaoCodigo || 'SEM LOCALIZAÇÃO' }}
                          </span>
                          <strong>{{ item.descricaoProduto }}</strong>
                        </div>
                        <apex-status-badge [tone]="separacaoItemStatusTone(item.status)">
                          {{ separacaoItemStatusLabel(item.status) }}
                        </apex-status-badge>
                      </div>

                      <div class="log-chip-list">
                        <span class="log-muted">SKU: {{ item.codigoInterno || ('#' + item.produtoId) }}</span>
                        @if (item.codigoBarras) {
                          <span class="log-muted">· EAN: {{ item.codigoBarras }}</span>
                        }
                        <span class="apex-pill">Solicitado: {{ item.quantidadeSolicitada ?? 0 }} {{ item.unidadeMedida || 'UN' }}</span>
                        <span class="apex-pill apex-pill--success">Separado: {{ item.quantidadeSeparada ?? 0 }}</span>
                        @if ((item.quantidadeFaltante ?? 0) > 0) {
                          <span class="apex-pill apex-pill--warning">Faltante: {{ item.quantidadeFaltante }}</span>
                        }
                      </div>

                      @if (item.fragil || item.cuidadosEspeciais) {
                        <div class="log-banner-warn" role="alert">
                          <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                          <span>
                            @if (item.fragil) { <strong>FRÁGIL</strong> }
                            @if (item.cuidadosEspeciais) {
                              @if (item.fragil) { · } {{ item.cuidadosEspeciais }}
                            }
                          </span>
                        </div>
                      }

                      @if (item.loteProduto || item.validadeProduto || item.numeroSerie) {
                        <span class="log-muted">
                          @if (item.loteProduto) { Lote: {{ item.loteProduto }} · }
                          @if (item.validadeProduto) { Validade: {{ item.validadeProduto }} · }
                          @if (item.numeroSerie) { Série: {{ item.numeroSerie }} }
                        </span>
                      }

                      @if (item.rateios && item.rateios.length > 0) {
                        <div class="log-rateio-box">
                          <strong>Rateio por Pedido ({{ item.rateios.length }})</strong>
                          @for (r of item.rateios; track r.id) {
                            <span class="log-muted">
                              {{ r.numeroVenda || r.codigoAgendamento || ('AG-' + r.agendamentoId) }}
                              @if (r.clienteNome) { · {{ r.clienteNome }} }
                              — Rateado: {{ r.quantidadeRateada ?? 0 }} · Separado: {{ r.quantidadeSeparadaRateada ?? 0 }}
                              @if ((r.quantidadeFaltanteRateada ?? 0) > 0) {
                                · Faltante: {{ r.quantidadeFaltanteRateada }}
                              }
                            </span>
                          }
                        </div>
                      }

                      @if (canExecutePicking() && (lote.status === 'EM_SEPARACAO' || lote.status === 'SEPARACAO_PARCIAL')) {
                        <div class="log-actions-row">
                          <ion-button size="small" fill="outline" type="button" (click)="openItemEditor(item)">
                            <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                            {{ editingItemId() === item.id ? 'Fechar Registro' : 'Registrar / Parcial' }}
                          </ion-button>
                        </div>

                        @if (editingItemId() === item.id) {
                          <div class="log-form-grid">
                            <label class="apex-field">
                              <span>Quantidade Separada *</span>
                              <input type="number" min="0" step="0.001" [(ngModel)]="itemQtySeparada" />
                            </label>
                            <label class="apex-field">
                              <span>Código de Barras Lido</span>
                              <input type="text" maxlength="64" [(ngModel)]="itemCodigoBarrasLido" />
                            </label>
                            <label class="apex-field">
                              <span>Lote Produto</span>
                              <input type="text" maxlength="60" [(ngModel)]="itemLoteProduto" />
                            </label>
                            <label class="apex-field">
                              <span>Validade</span>
                              <input type="date" [(ngModel)]="itemValidadeProduto" />
                            </label>
                            <label class="apex-field">
                              <span>Número de Série</span>
                              <input type="text" maxlength="80" [(ngModel)]="itemNumeroSerie" />
                            </label>
                            <label class="apex-field">
                              <span>Encaminhamento (se parcial/falta)</span>
                              <select [(ngModel)]="itemEncaminhamento">
                                <option value="">Sem encaminhamento</option>
                                @for (opt of encaminhamentoOptions; track opt.value) {
                                  <option [value]="opt.value">{{ opt.label }}</option>
                                }
                              </select>
                            </label>
                            <label class="apex-field span-full">
                              <span>Motivo da Divergência / Separação Parcial</span>
                              <input
                                type="text"
                                maxlength="255"
                                placeholder="Ex.: Ruptura parcial no corredor, caixa avariada..."
                                [(ngModel)]="itemMotivoDivergencia"
                              />
                            </label>
                            <label class="apex-field span-full">
                              <span>Observações</span>
                              <input type="text" maxlength="255" [(ngModel)]="itemObservacoes" />
                            </label>
                          </div>
                          <div class="log-actions-row">
                            <ion-button size="small" type="button" [disabled]="saving()" (click)="saveItemSeparacao(lote, item)">
                              Confirmar Item
                            </ion-button>
                          </div>
                        }
                      }
                    </article>
                  }
                </div>

                @if (lote.divergencias && lote.divergencias.length > 0) {
                  <div class="log-card-pad" style="padding: 0;">
                    <strong>Divergências Registradas ({{ lote.divergencias.length }})</strong>
                    @for (div of lote.divergencias; track div.id) {
                      <div class="log-item-card is-divergent">
                        <div class="log-row-head">
                          <strong>{{ div.descricaoProduto || ('Produto #' + div.produtoId) }} · {{ div.tipoDivergencia }}</strong>
                          <apex-status-badge [tone]="divergenciaStatusTone(div.statusResolucao)">
                            {{ divergenciaStatusLabel(div.statusResolucao) }}
                          </apex-status-badge>
                        </div>
                        <span class="log-muted">
                          Esperado: {{ div.quantidadeEsperada ?? 0 }} · Encontrado: {{ div.quantidadeEncontrada ?? 0 }}
                          · Encaminhamento: {{ encaminhamentoLabel(div.encaminhamento) }}
                        </span>
                        @if (div.motivo) {
                          <span class="log-muted">Motivo: {{ div.motivo }}</span>
                        }
                      </div>
                    }
                  </div>
                }
              }
            </ion-card-content>
          </ion-card>
        </section>

        <apex-print-preview-modal />
      </main>
    </ion-content>
  `
})
export class LogisticsPickingPage {
  private readonly api = inject(LogisticsApiService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly document = inject(DOCUMENT);
  readonly session = inject(SessionService);

  @ViewChild('barcodeInput') barcodeInput?: ElementRef<HTMLInputElement>;

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Controle de Separação' }
  ];

  readonly queueOrder = SEPARACAO_QUEUE_ORDER;
  readonly encaminhamentoOptions = ENCAMINHAMENTO_DIVERGENCIA_OPTIONS;
  readonly modalidadeLabel = modalidadeLabel;
  readonly modalidadeTone = modalidadeTone;
  readonly separacaoStatusLabel = separacaoStatusLabel;
  readonly separacaoStatusTone = separacaoStatusTone;
  readonly separacaoItemStatusLabel = separacaoItemStatusLabel;
  readonly separacaoItemStatusTone = separacaoItemStatusTone;
  readonly tipoLoteLabel = tipoLoteLabel;
  readonly divergenciaStatusLabel = divergenciaStatusLabel;
  readonly divergenciaStatusTone = divergenciaStatusTone;
  readonly encaminhamentoLabel = encaminhamentoLabel;

  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly downloadingPdf = signal(false);
  readonly loadingEligible = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly filas = signal<SeparacaoFilaResumoResponse[]>([]);
  readonly lotes = signal<SeparacaoLoteResponse[]>([]);
  readonly selectedLote = signal<SeparacaoLoteResponse | null>(null);
  readonly page = signal(0);
  readonly totalPages = signal(1);
  readonly totalElements = signal(0);

  readonly showWizard = signal(false);
  readonly showAdvancedFilters = signal(false);
  readonly agendamentosElegiveis = signal<AgendamentoEntrega[]>([]);
  readonly selectedAgendamentoIds = signal<number[]>([]);

  readonly editingItemId = signal<number | null>(null);
  readonly showCancelPanel = signal(false);

  // Cancel fields
  cancelMotivo = '';
  cancelAlsoAgendamento = false;

  // Filters
  filterStatus: SeparacaoStatus | '' = '';
  filterCanal: ModalidadeEntrega | '' = '';
  filterTipoLote: TipoLoteSeparacao | '' = '';
  filterPrioridade: number | null = null;
  filterLocalizacao = '';
  filterNumeroPedido = '';
  filterClienteNome = '';
  filterCodigoBarras = '';
  filterProdutoId: number | null = null;
  filterDataVendaInicio = '';
  filterDataVendaFim = '';
  filterDataEntregaInicio = '';
  filterDataEntregaFim = '';
  filterQ = '';

  // Wizard fields
  wizardTipoLote: TipoLoteSeparacao = 'INDIVIDUAL';
  wizardPrioridade = 5;
  wizardAguardarLiberacao = false;
  wizardObservacoes = '';

  // HID scan fields
  scanCodigoBarras = '';
  scanQuantidade = 1;
  scanLoteProduto = '';
  scanNumeroSerie = '';

  // Manual/partial item fields
  itemQtySeparada = 0;
  itemCodigoBarrasLido = '';
  itemLoteProduto = '';
  itemValidadeProduto = '';
  itemNumeroSerie = '';
  itemMotivoDivergencia = '';
  itemEncaminhamento: EncaminhamentoDivergencia | '' = '';
  itemObservacoes = '';

  // Counter pickup fields
  balcaoCodigoRetirada = '';
  balcaoRecebedorNome = '';
  balcaoRecebedorDocumento = '';
  balcaoObservacoes = '';

  readonly canExecutePicking = computed(() => this.session.hasAnyRole(LOGISTICS_PICKING_EXECUTE_ROLES));
  readonly canCancelSeparacao = computed(() => this.session.hasAnyRole(LOGISTICS_CANCEL_ROLES));
  readonly canConfirmCounterPickup = computed(() => this.session.hasAnyRole(LOGISTICS_COUNTER_PICKUP_ROLES));
  readonly canOpenConference = computed(() => this.session.hasAnyRole(LOGISTICS_CONFERENCE_EXECUTE_ROLES));

  readonly totalAllQueues = computed(() => this.filas().reduce((acc, f) => acc + (f.total ?? 0), 0));
  readonly totalExpressQueues = computed(() =>
    this.filas().reduce((acc, f) => acc + (f.expressasRetirada ?? 0), 0)
  );
  readonly totalDeliveryQueues = computed(() =>
    this.filas().reduce((acc, f) => acc + (f.entregasDomicilio ?? 0), 0)
  );

  readonly orderedItems = computed<SeparacaoItemResponse[]>(() => {
    const items = this.selectedLote()?.itens ?? [];
    return [...items].sort((a, b) => a.ordemPicking - b.ordemPicking || a.id - b.id);
  });

  readonly consolidatedPreview = computed<ConsolidatedPreviewItem[]>(() => {
    const ids = new Set(this.selectedAgendamentoIds());
    const selected = this.agendamentosElegiveis().filter((ag) => ids.has(ag.id));
    const grouped = new Map<number, ConsolidatedPreviewItem>();
    for (const ag of selected) {
      for (const it of ag.itens ?? []) {
        const current = grouped.get(it.produtoId) ?? {
          produtoId: it.produtoId,
          descricaoProduto: it.descricaoProduto || `Produto #${it.produtoId}`,
          unidadeMedida: it.unidadeMedida || 'UN',
          quantidadeTotal: 0,
          rateios: []
        };
        const qty = Number(it.quantidadeSolicitada ?? 0);
        current.quantidadeTotal += qty;
        current.rateios.push({
          agendamentoId: ag.id,
          codigoAgendamento: ag.codigoAgendamento || `AG-${ag.id}`,
          numeroVenda: ag.numeroVenda || `#${ag.vendaId}`,
          clienteNome: ag.destinatarioNome || `Cliente #${ag.clienteId}`,
          quantidade: qty
        });
        grouped.set(it.produtoId, current);
      }
    }
    return Array.from(grouped.values());
  });

  constructor() {
    this.loadAll();
  }

  formatDt(value?: string | null): string {
    return value ? formatDateTimeBr(value) : '-';
  }

  queueCount(status: SeparacaoStatus): number {
    const row = this.filas().find((f) => f.status === status);
    if (!row) return 0;
    if (this.filterCanal === 'RETIRADA_EXPEDICAO') return row.expressasRetirada;
    if (this.filterCanal === 'ENTREGA_DOMICILIO') return row.entregasDomicilio;
    return row.total;
  }

  queueExpressCount(status: SeparacaoStatus): number {
    return this.filas().find((f) => f.status === status)?.expressasRetirada ?? 0;
  }

  selectCanal(canal: ModalidadeEntrega | ''): void {
    this.filterCanal = canal;
    this.page.set(0);
    this.loadLotes();
  }

  selectQueue(status: SeparacaoStatus | ''): void {
    this.filterStatus = status;
    this.page.set(0);
    this.loadLotes();
  }

  applyFilters(): void {
    this.page.set(0);
    this.loadLotes();
  }

  clearFilters(): void {
    this.filterStatus = '';
    this.filterCanal = '';
    this.filterTipoLote = '';
    this.filterPrioridade = null;
    this.filterLocalizacao = '';
    this.filterNumeroPedido = '';
    this.filterClienteNome = '';
    this.filterCodigoBarras = '';
    this.filterProdutoId = null;
    this.filterDataVendaInicio = '';
    this.filterDataVendaFim = '';
    this.filterDataEntregaInicio = '';
    this.filterDataEntregaFim = '';
    this.filterQ = '';
    this.page.set(0);
    this.loadLotes();
  }

  goPage(nextPage: number): void {
    this.page.set(Math.max(0, nextPage));
    this.loadLotes();
  }

  loadAll(): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    forkJoin({
      filas: this.api.listarFilasSeparacao().pipe(catchError(() => of([]))),
      pageRes: this.api.listarSeparacoes(this.buildQuery())
    })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao carregar filas de separação.').message]);
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        if (!res) return;
        this.filas.set(res.filas);
        this.lotes.set(res.pageRes.content);
        this.totalPages.set(Math.max(1, res.pageRes.totalPages || 1));
        this.totalElements.set(res.pageRes.totalElements ?? res.pageRes.content.length);
        const currentId = this.selectedLote()?.id;
        if (currentId) {
          const match = res.pageRes.content.find((l) => l.id === currentId);
          if (match) {
            this.selectedLote.set(match);
          }
        }
      });
  }

  loadLotes(): void {
    this.loading.set(true);
    this.api
      .listarSeparacoes(this.buildQuery())
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao listar lotes de separação.').message]);
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((pageRes) => {
        if (!pageRes) return;
        this.lotes.set(pageRes.content);
        this.totalPages.set(Math.max(1, pageRes.totalPages || 1));
        this.totalElements.set(pageRes.totalElements ?? pageRes.content.length);
      });
  }

  selectLote(lote: SeparacaoLoteResponse): void {
    this.selectedLote.set(lote);
    this.editingItemId.set(null);
    this.showCancelPanel.set(false);
    this.cancelMotivo = '';
    this.cancelAlsoAgendamento = false;
    this.balcaoCodigoRetirada = '';
    this.balcaoRecebedorNome = '';
    this.balcaoRecebedorDocumento = '';
    this.balcaoObservacoes = '';
    this.api
      .obterSeparacao(lote.id)
      .pipe(catchError(() => of(null)))
      .subscribe((detail) => {
        if (detail) {
          this.selectedLote.set(detail);
          this.focusBarcodeInput();
        }
      });
  }

  toggleCreateWizard(): void {
    const next = !this.showWizard();
    this.showWizard.set(next);
    if (next) {
      this.selectedAgendamentoIds.set([]);
      this.loadAgendamentosElegiveis();
    }
  }

  loadAgendamentosElegiveis(): void {
    this.loadingEligible.set(true);
    forkJoin({
      agendados: this.api.listarAgendamentos({ status: 'AGENDADO' }).pipe(catchError(() => of([]))),
      reagendados: this.api.listarAgendamentos({ status: 'REAGENDADO' }).pipe(catchError(() => of([])))
    })
      .pipe(finalize(() => this.loadingEligible.set(false)))
      .subscribe(({ agendados, reagendados }) => {
        const dedup = new Map<number, AgendamentoEntrega>();
        for (const ag of [...agendados, ...reagendados]) {
          dedup.set(ag.id, ag);
        }
        const merged = Array.from(dedup.values()).sort((a, b) => {
          const aExp = a.modalidade === 'RETIRADA_EXPEDICAO' ? 0 : 1;
          const bExp = b.modalidade === 'RETIRADA_EXPEDICAO' ? 0 : 1;
          return aExp - bExp || a.id - b.id;
        });
        this.agendamentosElegiveis.set(merged);
      });
  }

  onWizardTipoChange(): void {
    if (this.wizardTipoLote === 'INDIVIDUAL' && this.selectedAgendamentoIds().length > 1) {
      this.selectedAgendamentoIds.set(this.selectedAgendamentoIds().slice(0, 1));
    }
  }

  isAgendamentoSelected(id: number): boolean {
    return this.selectedAgendamentoIds().includes(id);
  }

  toggleAgendamentoSelection(ag: AgendamentoEntrega): void {
    const current = this.selectedAgendamentoIds();
    if (current.includes(ag.id)) {
      this.selectedAgendamentoIds.set(current.filter((item) => item !== ag.id));
      return;
    }
    const next = this.wizardTipoLote === 'INDIVIDUAL' ? [ag.id] : [...current, ag.id];
    this.selectedAgendamentoIds.set(next);
    if (ag.modalidade === 'RETIRADA_EXPEDICAO') {
      this.wizardPrioridade = 1;
    }
  }

  createLote(): void {
    const agendamentoIds = this.selectedAgendamentoIds();
    if (agendamentoIds.length === 0) {
      this.toast.warning('Selecione ao menos um agendamento.');
      return;
    }
    this.saving.set(true);
    this.errorMessages.set([]);
    this.api
      .criarSeparacao({
        agendamentoIds,
        tipoLote: this.wizardTipoLote,
        prioridade: Math.max(1, Number(this.wizardPrioridade) || 5),
        aguardarLiberacao: this.wizardAguardarLiberacao,
        observacoes: this.wizardObservacoes.trim() || null
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao criar lote de separação.').message]);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((created) => {
        if (!created) return;
        this.toast.success(`Lote ${created.codigoLote} criado com sucesso.`);
        this.showWizard.set(false);
        this.selectedAgendamentoIds.set([]);
        this.wizardObservacoes = '';
        this.selectedLote.set(created);
        this.loadAll();
      });
  }

  liberarLote(lote: SeparacaoLoteResponse): void {
    this.runLoteAction(
      this.api.liberarSeparacao(lote.id),
      `Lote ${lote.codigoLote} liberado para separação.`,
      'Erro ao liberar lote.'
    );
  }

  iniciarLote(lote: SeparacaoLoteResponse): void {
    this.runLoteAction(
      this.api.iniciarSeparacao(lote.id),
      `Separação do lote ${lote.codigoLote} iniciada.`,
      'Erro ao iniciar separação.',
      true
    );
  }

  finalizarLote(lote: SeparacaoLoteResponse): void {
    this.runLoteAction(
      this.api.finalizarSeparacao(lote.id, {}),
      `Separação do lote ${lote.codigoLote} finalizada.`,
      'Erro ao finalizar separação.'
    );
  }

  toggleCancelPanel(): void {
    const next = !this.showCancelPanel();
    this.showCancelPanel.set(next);
    if (next) {
      this.cancelMotivo = '';
      this.cancelAlsoAgendamento = false;
    }
  }

  confirmarCancelamentoLote(lote: SeparacaoLoteResponse): void {
    const motivo = this.cancelMotivo.trim();
    if (!motivo) {
      this.toast.warning('Informe o motivo do cancelamento.');
      return;
    }
    this.showCancelPanel.set(false);
    this.runLoteAction(
      this.api.cancelarSeparacao(lote.id, {
        motivo,
        cancelarAgendamento: this.cancelAlsoAgendamento
      }),
      this.cancelAlsoAgendamento
        ? `Lote ${lote.codigoLote} e agendamento cancelados com liberação de reservas.`
        : `Lote ${lote.codigoLote} cancelado (agendamento mantido para nova separação).`,
      'Erro ao cancelar lote.'
    );
  }

  submitBarcodeScan(lote: SeparacaoLoteResponse): void {
    const codigo = this.scanCodigoBarras.trim();
    if (!codigo || this.saving()) return;
    this.saving.set(true);
    this.errorMessages.set([]);
    this.api
      .biparSeparacao(lote.id, {
        codigoBarras: codigo,
        quantidadeLida: Number(this.scanQuantidade) > 0 ? Number(this.scanQuantidade) : 1,
        loteProduto: this.scanLoteProduto.trim() || null,
        numeroSerie: this.scanNumeroSerie.trim() || null
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Código de barras não encontrado no lote.').message]);
          return of(null);
        }),
        finalize(() => {
          this.saving.set(false);
          this.focusBarcodeInput();
        })
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.selectedLote.set(updated);
        this.scanCodigoBarras = '';
        this.scanQuantidade = 1;
        this.toast.success(`Bipagem registrada no lote ${updated.codigoLote}.`);
        this.loadAll();
      });
  }

  openItemEditor(item: SeparacaoItemResponse): void {
    if (this.editingItemId() === item.id) {
      this.editingItemId.set(null);
      return;
    }
    this.editingItemId.set(item.id);
    this.itemQtySeparada = Number(item.quantidadeSeparada ?? item.quantidadeSolicitada ?? 0);
    this.itemCodigoBarrasLido = item.codigoBarrasLido ?? item.codigoBarras ?? '';
    this.itemLoteProduto = item.loteProduto ?? '';
    this.itemValidadeProduto = item.validadeProduto ?? '';
    this.itemNumeroSerie = item.numeroSerie ?? '';
    this.itemMotivoDivergencia = item.motivoDivergencia ?? '';
    this.itemEncaminhamento = item.encaminhamento ?? '';
    this.itemObservacoes = item.observacoes ?? '';
  }

  saveItemSeparacao(lote: SeparacaoLoteResponse, item: SeparacaoItemResponse): void {
    this.saving.set(true);
    this.errorMessages.set([]);
    this.api
      .separarItem(lote.id, item.id, {
        quantidadeSeparada: Math.max(0, Number(this.itemQtySeparada) || 0),
        codigoBarrasLido: this.itemCodigoBarrasLido.trim() || null,
        loteProduto: this.itemLoteProduto.trim() || null,
        validadeProduto: this.itemValidadeProduto || null,
        numeroSerie: this.itemNumeroSerie.trim() || null,
        motivoDivergencia: this.itemMotivoDivergencia.trim() || null,
        encaminhamento: this.itemEncaminhamento || null,
        observacoes: this.itemObservacoes.trim() || null
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao registrar separação do item.').message]);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.selectedLote.set(updated);
        this.editingItemId.set(null);
        this.toast.success(`Item ${item.descricaoProduto} atualizado.`);
        this.loadAll();
      });
  }

  canShowCounterPickup(lote: SeparacaoLoteResponse): boolean {
    return (
      lote.modalidadeCanal === 'RETIRADA_EXPEDICAO'
      && this.canConfirmCounterPickup()
      && !lote.retiradaEntregueEm
      && (lote.status === 'SEPARACAO_CONCLUIDA' || lote.status === 'AGUARDANDO_ORDEM_ENTREGA')
    );
  }

  confirmarEntregaBalcao(lote: SeparacaoLoteResponse): void {
    const codigoRetirada = this.balcaoCodigoRetirada.trim();
    const recebedorNome = this.balcaoRecebedorNome.trim();
    if (!codigoRetirada || !recebedorNome) {
      this.toast.warning('Informe o código de retirada e o nome do recebedor.');
      return;
    }
    this.runLoteAction(
      this.api.entregarBalcaoSeparacao(lote.id, {
        codigoRetirada,
        recebedorNome,
        recebedorDocumento: this.balcaoRecebedorDocumento.trim() || null,
        observacoes: this.balcaoObservacoes.trim() || null
      }),
      `Retirada no balcão confirmada para ${recebedorNome}.`,
      'Não foi possível confirmar a entrega no balcão.'
    );
  }

  openPrintPreview(lote: SeparacaoLoteResponse): void {
    const doc = this.printService.fromSeparacaoLote(lote, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Logística',
      companyCnpj: this.session.activeFilialCnpj() || undefined
    });
    this.printService.openPreview(doc, 'A4');
  }

  downloadPickingPdf(lote: SeparacaoLoteResponse): void {
    this.downloadingPdf.set(true);
    this.api
      .baixarPdfSeparacao(lote.id)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao gerar PDF da lista de separação.').message]);
          return of(null);
        }),
        finalize(() => this.downloadingPdf.set(false))
      )
      .subscribe((blob) => {
        if (!blob) return;
        this.triggerBlobDownload(blob, `separacao-${lote.codigoLote}.pdf`);
        this.toast.success(`PDF ${lote.codigoLote} baixado.`);
      });
  }

  goToConference(loteId?: number): void {
    void this.router.navigate(['/logistics/conference'], {
      queryParams: loteId ? { loteId } : undefined
    });
  }

  private runLoteAction(
    obs$: ReturnType<LogisticsApiService['liberarSeparacao']>,
    successMsg: string,
    errorFallback: string,
    focusScan = false
  ): void {
    this.saving.set(true);
    this.errorMessages.set([]);
    obs$
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, errorFallback).message]);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.selectedLote.set(updated);
        this.toast.success(successMsg);
        this.loadAll();
        if (focusScan) {
          this.focusBarcodeInput();
        }
      });
  }

  private buildQuery(): SeparacaoListQuery {
    return {
      status: this.filterStatus || undefined,
      modalidadeCanal: this.filterCanal || undefined,
      tipoLote: this.filterTipoLote || undefined,
      prioridade: this.filterPrioridade != null && this.filterPrioridade > 0 ? this.filterPrioridade : undefined,
      localizacao: this.filterLocalizacao.trim() || undefined,
      numeroPedido: this.filterNumeroPedido.trim() || undefined,
      clienteNome: this.filterClienteNome.trim() || undefined,
      codigoBarras: this.filterCodigoBarras.trim() || undefined,
      produtoId: this.filterProdutoId != null && this.filterProdutoId > 0 ? this.filterProdutoId : undefined,
      dataVendaInicio: this.filterDataVendaInicio || undefined,
      dataVendaFim: this.filterDataVendaFim || undefined,
      dataEntregaInicio: this.filterDataEntregaInicio || undefined,
      dataEntregaFim: this.filterDataEntregaFim || undefined,
      q: this.filterQ.trim() || undefined,
      page: this.page(),
      size: 20
    };
  }

  private focusBarcodeInput(): void {
    queueMicrotask(() => {
      const el = this.barcodeInput?.nativeElement;
      if (el) {
        el.focus();
        el.select();
      }
    });
  }

  private triggerBlobDownload(blob: Blob, filename: string): void {
    if (typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(blob);
    const link = this.document.createElement('a');
    link.href = url;
    link.download = filename;
    link.rel = 'noopener';
    this.document.body?.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}
