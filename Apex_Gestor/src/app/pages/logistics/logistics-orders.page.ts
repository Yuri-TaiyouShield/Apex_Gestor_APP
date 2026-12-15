import { CommonModule, DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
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
import { formatDateBr, formatDateTimeBr } from '../../core/formatters';
import {
  AgendamentoEntrega,
  CriarOrdemEntregaRequest,
  JanelaAtendimento,
  OrdemEntregaListQuery,
  OrdemEntregaResponse,
  OrdemEntregaStatus,
  RegiaoEntrega,
  RotaEntrega,
  SeparacaoLoteResponse,
  TipoDocumentoOrdem
} from '../../core/models/logistics.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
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
  LOGISTICS_CANCEL_ROLES,
  LOGISTICS_ORDER_ISSUE_ROLES,
  ORDEM_ENTREGA_STATUS_LABELS,
  TIPO_DOCUMENTO_ORDEM_OPTIONS,
  ordemEntregaStatusLabel,
  ordemEntregaStatusTone,
  tipoDocumentoOrdemLabel
} from './logistics.constants';

type IssueOriginMode = 'AGENDAMENTOS' | 'SEPARACAO';

@Component({
  selector: 'app-logistics-orders',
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
          kicker="Logística e Entregas · Lote 3"
          title="Ordens de Entrega"
          subtitle="Emita ordens operacionais (com agrupamento multi-pedido), gerencie volumes e documentos vinculados, consulte por QR e reagende destino com controle de impacto."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="goToLoads()">
            <ion-icon slot="start" name="list-outline" aria-hidden="true"></ion-icon>
            Cargas e Romaneios
          </ion-button>
          @if (canIssueOrder()) {
            <ion-button type="button" (click)="toggleWizard()">
              <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
              {{ showWizard() ? 'Fechar Assistente' : 'Emitir Ordem' }}
            </ion-button>
          }
          <ion-button fill="outline" type="button" (click)="loadOrders()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <section class="log-kpi-strip" aria-label="Indicadores de ordens de entrega">
          <ion-card>
            <ion-card-content class="log-card-pad">
              <span class="log-muted">Total Encontrado</span>
              <strong>{{ totalElements() }}</strong>
            </ion-card-content>
          </ion-card>
          <ion-card>
            <ion-card-content class="log-card-pad">
              <span class="log-muted">Aguardando Carregamento</span>
              <strong>{{ waitingLoadCount() }}</strong>
            </ion-card-content>
          </ion-card>
          <ion-card>
            <ion-card-content class="log-card-pad">
              <span class="log-muted">Carregadas / Em Transporte</span>
              <strong>{{ inTransitOrLoadedCount() }}</strong>
            </ion-card-content>
          </ion-card>
          <ion-card>
            <ion-card-content class="log-card-pad">
              <span class="log-muted">Volumes na Página</span>
              <strong>{{ totalPageVolumes() }}</strong>
            </ion-card-content>
          </ion-card>
        </section>

        <section class="log-scan-box" aria-label="Consulta rápida por QR Code">
          <div class="log-row-head">
            <strong>
              <ion-icon name="qr-code-outline" aria-hidden="true"></ion-icon>
              Consulta Rápida por QR Token da Ordem
            </strong>
            <span class="log-muted">Escaneie o QR impresso na ordem ou digite o token opaco autenticado</span>
          </div>
          <div class="log-form-grid">
            <label class="apex-field">
              <span>QR Token</span>
              <input
                type="text"
                placeholder="Ex.: OE-TOKEN-..."
                [(ngModel)]="qrTokenInput"
                (keyup.enter)="lookupByQr()"
              />
            </label>
            <div class="log-actions-row" style="align-items: end;">
              <ion-button type="button" (click)="lookupByQr()" [disabled]="busy() || !qrTokenInput.trim()">
                <ion-icon slot="start" name="search-outline" aria-hidden="true"></ion-icon>
                Consultar QR
              </ion-button>
            </div>
          </div>
        </section>

        @if (showWizard()) {
          <ion-card>
            <ion-card-content class="log-card-pad">
              <div class="log-row-head">
                <div>
                  <strong>Assistente · Emitir Ordem de Entrega</strong>
                  <p class="log-muted">
                    Emita a partir de um ou mais agendamentos (agrupamento multi-pedido do mesmo cliente/destino) ou de uma separação concluída.
                  </p>
                </div>
                <ion-button size="small" fill="outline" type="button" (click)="loadWizardSources()" [disabled]="loadingSources()">
                  <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
                  Recarregar Origens
                </ion-button>
              </div>

              <div class="log-tabs" role="tablist" aria-label="Origem da ordem de entrega">
                <button
                  type="button"
                  role="tab"
                  class="log-tab-btn"
                  [class.is-active]="wizardMode() === 'AGENDAMENTOS'"
                  [attr.aria-selected]="wizardMode() === 'AGENDAMENTOS'"
                  (click)="setWizardMode('AGENDAMENTOS')"
                >
                  Agendamentos (Multi-Pedido)
                </button>
                <button
                  type="button"
                  role="tab"
                  class="log-tab-btn"
                  [class.is-active]="wizardMode() === 'SEPARACAO'"
                  [attr.aria-selected]="wizardMode() === 'SEPARACAO'"
                  (click)="setWizardMode('SEPARACAO')"
                >
                  Lote de Separação Concluída
                </button>
              </div>

              @if (loadingSources()) {
                <apex-skeleton height="88px" />
              } @else if (wizardMode() === 'AGENDAMENTOS') {
                @if (eligibleAgendamentos().length === 0) {
                  <apex-empty-state
                    icon="calendar-outline"
                    title="Nenhum agendamento elegível"
                    description="Não há agendamentos de entrega disponíveis para emissão de ordem."
                  />
                } @else {
                  <div class="log-subpanel">
                    <strong>Selecione um ou mais agendamentos ({{ selectedAgendamentoIds().length }} selecionado(s))</strong>
                    @if (hasDifferentClientsSelected()) {
                      <div class="log-banner-warn" role="alert">
                        <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                        <span>Atenção: os agendamentos selecionados pertencem a clientes diferentes. Agrupe apenas pedidos do mesmo cliente/destino.</span>
                      </div>
                    }
                    @for (ag of eligibleAgendamentos(); track ag.id) {
                      <label class="log-lote-row" [class.is-selected]="isAgendamentoSelected(ag.id)">
                        <div class="log-row-head">
                          <span class="log-check-row">
                            <input
                              type="checkbox"
                              [checked]="isAgendamentoSelected(ag.id)"
                              (change)="toggleAgendamento(ag)"
                            />
                            <strong>{{ ag.codigoAgendamento || ('AG-' + ag.id) }}</strong>
                            <span>· Pedido {{ ag.numeroVenda || ('#' + ag.vendaId) }}</span>
                          </span>
                          <span class="apex-pill apex-pill--info">Cliente #{{ ag.clienteId }}</span>
                        </div>
                        <span class="log-muted">
                          {{ ag.destinatarioNome || ('Cliente #' + ag.clienteId) }}
                          · {{ ag.enderecoResumo || 'Endereço cadastrado' }}
                          · Data: {{ ag.dataAgendada ? formatDateBr(ag.dataAgendada) : '-' }}
                        </span>
                      </label>
                    }
                  </div>
                }
              } @else {
                @if (eligibleSeparacoes().length === 0) {
                  <apex-empty-state
                    icon="layers-outline"
                    title="Nenhuma separação pronta para ordem"
                    description="Conclua a separação/conferência de um lote para emitir a Ordem de Entrega."
                  />
                } @else {
                  <label class="apex-field">
                    <span>Lote de Separação Concluída</span>
                    <select [(ngModel)]="wizardSeparacaoLoteId" aria-label="Lote de separação">
                      <option [ngValue]="null">Selecione um lote...</option>
                      @for (sep of eligibleSeparacoes(); track sep.id) {
                        <option [ngValue]="sep.id">
                          {{ sep.codigoLote }} · {{ sep.status }} ({{ sep.totalItens }} itens)
                        </option>
                      }
                    </select>
                  </label>
                }
              }

              <div class="log-form-grid">
                <label class="apex-field">
                  <span>Data Programada</span>
                  <input type="date" [(ngModel)]="wizardDataProgramada" />
                </label>

                <label class="apex-field">
                  <span>Janela de Atendimento</span>
                  <select [(ngModel)]="wizardJanelaId" aria-label="Janela de atendimento">
                    <option [ngValue]="null">Manter do agendamento</option>
                    @for (j of janelas(); track j.id) {
                      <option [ngValue]="j.id">{{ j.nome }} ({{ j.horaInicio }} - {{ j.horaFim }})</option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Região</span>
                  <select [(ngModel)]="wizardRegiaoId" aria-label="Região">
                    <option [ngValue]="null">Automática / Padrão</option>
                    @for (r of regioes(); track r.id) {
                      <option [ngValue]="r.id">{{ r.codigo }} · {{ r.nome }}</option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Rota</span>
                  <select [(ngModel)]="wizardRotaId" aria-label="Rota">
                    <option [ngValue]="null">Sem rota pré-definida</option>
                    @for (rt of rotas(); track rt.id) {
                      <option [ngValue]="rt.id">{{ rt.codigo }} · {{ rt.nome }}</option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Destinatário</span>
                  <input type="text" maxlength="120" [(ngModel)]="wizardDestinatarioNome" placeholder="Nome de quem recebe" />
                </label>

                <label class="apex-field">
                  <span>Telefone Destinatário</span>
                  <input type="text" maxlength="24" [(ngModel)]="wizardDestinatarioTelefone" placeholder="(11) 99999-9999" />
                </label>

                <label class="apex-field span-full">
                  <span>Endereço de Entrega</span>
                  <input type="text" maxlength="500" [(ngModel)]="wizardEnderecoResumo" placeholder="Rua, número, bairro, cidade/UF" />
                </label>

                <label class="apex-field">
                  <span>Referência</span>
                  <input type="text" maxlength="160" [(ngModel)]="wizardReferencia" placeholder="Próximo ao portão azul" />
                </label>

                <label class="apex-field">
                  <span>Qtd. Volumes Inicial</span>
                  <input type="number" min="1" max="500" [(ngModel)]="wizardQuantidadeVolumes" />
                </label>

                <label class="apex-field span-full">
                  <span>Instruções de Acesso</span>
                  <input type="text" maxlength="255" [(ngModel)]="wizardInstrucoesAcesso" placeholder="Horário de portaria, elevador de carga, etc." />
                </label>

                <label class="apex-field">
                  <span>Observação para Motorista</span>
                  <input type="text" maxlength="500" [(ngModel)]="wizardObservacaoMotorista" placeholder="Orientações de descarga" />
                </label>

                <label class="apex-field">
                  <span>Instruções de Manuseio</span>
                  <input type="text" maxlength="500" [(ngModel)]="wizardInstrucoesManuseio" placeholder="Frágil, não empilhar, manter na vertical" />
                </label>

                <label class="apex-field span-full">
                  <span>Observações Internas</span>
                  <input type="text" maxlength="500" [(ngModel)]="wizardObservacoesInternas" placeholder="Notas internas da expedição" />
                </label>
              </div>

              <div class="log-actions-row">
                <ion-button fill="outline" type="button" (click)="toggleWizard()">Cancelar</ion-button>
                <ion-button
                  type="button"
                  (click)="emitirOrdem()"
                  [disabled]="busy() || hasDifferentClientsSelected() || !canSubmitWizard()"
                >
                  <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                  Emitir Ordem de Entrega
                </ion-button>
              </div>
            </ion-card-content>
          </ion-card>
        }

        <section class="log-filter-bar" aria-label="Filtros de ordens de entrega">
          <label class="apex-field">
            <span>Status</span>
            <select [(ngModel)]="filterStatus" aria-label="Filtrar por status">
              <option value="">Todos</option>
              @for (st of statusOptions; track st) {
                <option [value]="st">{{ ordemEntregaStatusLabel(st) }}</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Data Início</span>
            <input type="date" [(ngModel)]="filterDataInicio" />
          </label>
          <label class="apex-field">
            <span>Data Fim</span>
            <input type="date" [(ngModel)]="filterDataFim" />
          </label>
          <label class="apex-field">
            <span>Busca (Nº Ordem, Cliente, Pedido)</span>
            <input type="text" [(ngModel)]="filterQ" (keyup.enter)="applyFilters()" placeholder="OE-0001, Maria..." />
          </label>
          <div class="log-actions-row">
            <ion-button size="small" type="button" (click)="applyFilters()">
              <ion-icon slot="start" name="filter-outline" aria-hidden="true"></ion-icon>
              Filtrar
            </ion-button>
            <ion-button size="small" fill="outline" type="button" (click)="clearFilters()">Limpar</ion-button>
          </div>
        </section>

        @if (loading()) {
          <apex-skeleton height="220px" />
        } @else if (orders().length === 0) {
          <apex-empty-state
            icon="document-text-outline"
            title="Nenhuma ordem de entrega encontrada"
            description="Ajuste os filtros ou emita uma nova ordem a partir de agendamentos ou separações concluídas."
          />
        } @else {
          <section class="log-grid-2">
            <ion-card>
              <ion-card-content class="log-card-pad">
                <div class="log-row-head">
                  <strong>Ordens de Entrega ({{ totalElements() }})</strong>
                  <span class="log-muted">Página {{ page() + 1 }} de {{ totalPages() || 1 }}</span>
                </div>

                @for (ordem of orders(); track ordem.id) {
                  <button
                    type="button"
                    class="log-lote-row"
                    [class.is-selected]="selectedOrder()?.id === ordem.id"
                    (click)="selectOrder(ordem)"
                  >
                    <div class="log-row-head">
                      <strong>{{ ordem.numeroOrdem }}</strong>
                      <apex-status-badge [tone]="ordemEntregaStatusTone(ordem.status)">
                        {{ ordemEntregaStatusLabel(ordem.status) }}
                      </apex-status-badge>
                    </div>
                    <span class="log-muted">
                      {{ ordem.clienteNome || ordem.destinatarioNome || 'Cliente' }}
                      @if (ordem.vendaIds.length > 1) {
                        · Multi-pedido ({{ ordem.vendaIds.length }} vendas)
                      }
                    </span>
                    <div class="log-row-head">
                      <span class="log-muted">
                        Data: {{ ordem.dataProgramada ? formatDateBr(ordem.dataProgramada) : '-' }}
                        · {{ ordem.quantidadeVolumes }} vol. · {{ ordem.pesoTotalKg | number: '1.1-2' }} kg
                      </span>
                      @if (ordem.reimpressoesCount > 0) {
                        <span class="apex-pill apex-pill--warning">Reimp.: {{ ordem.reimpressoesCount }}</span>
                      }
                    </div>
                  </button>
                }

                @if (totalPages() > 1) {
                  <div class="log-pager">
                    <ion-button size="small" fill="outline" type="button" (click)="goPage(page() - 1)" [disabled]="page() <= 0">
                      Anterior
                    </ion-button>
                    <span class="log-muted">{{ page() + 1 }} / {{ totalPages() }}</span>
                    <ion-button size="small" fill="outline" type="button" (click)="goPage(page() + 1)" [disabled]="page() + 1 >= totalPages()">
                      Próxima
                    </ion-button>
                  </div>
                }
              </ion-card-content>
            </ion-card>

            @if (selectedOrder(); as ordem) {
              <ion-card>
                <ion-card-content class="log-card-pad">
                  <div class="log-row-head">
                    <div>
                      <strong>{{ ordem.numeroOrdem }}</strong>
                      <p class="log-muted">
                        QR: {{ ordem.qrToken }} · Emitida: {{ ordem.emitidaEm ? formatDateTimeBr(ordem.emitidaEm) : '-' }}
                        · Reimpressões: {{ ordem.reimpressoesCount }}
                      </p>
                    </div>
                    <apex-status-badge [tone]="ordemEntregaStatusTone(ordem.status)">
                      {{ ordemEntregaStatusLabel(ordem.status) }}
                    </apex-status-badge>
                  </div>

                  <div class="log-actions-row">
                    <ion-button size="small" fill="outline" type="button" (click)="openPrintPreview(ordem)">
                      <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                      Pré-visualizar (Sem Valores)
                    </ion-button>
                    <ion-button size="small" type="button" (click)="downloadOrderPdf(ordem)" [disabled]="busy()">
                      <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                      PDF c/ QR Code
                    </ion-button>
                    @if (canRescheduleDestination() && canModifyOrder(ordem)) {
                      <ion-button size="small" fill="outline" type="button" (click)="toggleReschedulePanel(ordem)">
                        <ion-icon slot="start" name="calendar-outline" aria-hidden="true"></ion-icon>
                        Alterar Data / Endereço
                      </ion-button>
                    }
                    @if (canCancelOrder() && canCancelStatus(ordem)) {
                      <ion-button size="small" color="danger" fill="outline" type="button" (click)="toggleCancelPanel()">
                        <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                        Cancelar
                      </ion-button>
                    }
                  </div>

                  @if (ordem.impactoAlteracao; as impacto) {
                    <div
                      [class.log-banner-danger]="impacto.emTransito || impacto.requerReplanejamentoCarga"
                      [class.log-banner-warn]="!impacto.emTransito && !impacto.requerReplanejamentoCarga"
                      role="alert"
                    >
                      <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                      <div>
                        <strong>Impacto Operacional Detectado</strong>
                        <p class="log-muted">
                          {{ impacto.mensagemImpacto || 'Alteração registrada pós-emissão.' }}
                          @if (impacto.numeroRomaneio) {
                            · Carga vinculada: {{ impacto.numeroRomaneio }}
                          }
                          @if (impacto.requerReplanejamentoCarga) {
                            · Requer replanejamento da carga!
                          }
                        </p>
                      </div>
                    </div>
                  }

                  @if (showReschedulePanel()) {
                    <section class="log-subpanel" aria-label="Alteração pós-ordem de data, janela ou endereço">
                      <strong>Alteração Pós-Ordem · Data, Janela ou Endereço</strong>
                      <p class="log-muted">
                        Alterações após emissão são auditadas e verificam impacto caso a ordem já esteja em carga ativa.
                      </p>
                      <div class="log-form-grid">
                        <label class="apex-field">
                          <span>Nova Data Programada</span>
                          <input type="date" [(ngModel)]="reagDataProgramada" />
                        </label>
                        <label class="apex-field">
                          <span>Nova Janela</span>
                          <select [(ngModel)]="reagJanelaId" aria-label="Nova janela">
                            <option [ngValue]="null">Manter atual</option>
                            @for (j of janelas(); track j.id) {
                              <option [ngValue]="j.id">{{ j.nome }} ({{ j.horaInicio }} - {{ j.horaFim }})</option>
                            }
                          </select>
                        </label>
                        <label class="apex-field span-full">
                          <span>Novo Endereço</span>
                          <input type="text" maxlength="500" [(ngModel)]="reagEnderecoResumo" />
                        </label>
                        <label class="apex-field">
                          <span>Nova Referência</span>
                          <input type="text" maxlength="160" [(ngModel)]="reagReferencia" />
                        </label>
                        <label class="apex-field">
                          <span>Novas Instruções de Acesso</span>
                          <input type="text" maxlength="255" [(ngModel)]="reagInstrucoesAcesso" />
                        </label>
                        <label class="apex-field">
                          <span>Novo Destinatário</span>
                          <input type="text" maxlength="120" [(ngModel)]="reagDestinatarioNome" />
                        </label>
                        <label class="apex-field">
                          <span>Novo Telefone</span>
                          <input type="text" maxlength="24" [(ngModel)]="reagDestinatarioTelefone" />
                        </label>
                        <label class="apex-field span-full">
                          <span>Motivo da Alteração (obrigatório, mín. 5 caracteres)</span>
                          <input type="text" maxlength="300" [(ngModel)]="reagMotivo" placeholder="Ex.: Cliente solicitou mudança de obra" />
                        </label>
                      </div>
                      <div class="log-actions-row">
                        <ion-button size="small" fill="outline" type="button" (click)="showReschedulePanel.set(false)">Fechar</ion-button>
                        <ion-button size="small" type="button" (click)="confirmarReagendamentoDestino(ordem)" [disabled]="busy() || reagMotivo.trim().length < 5">
                          Salvar Alteração
                        </ion-button>
                      </div>
                    </section>
                  }

                  @if (showCancelPanel()) {
                    <section class="log-subpanel" aria-label="Cancelar ordem de entrega">
                      <strong>Cancelar Ordem de Entrega (Pré-Transporte)</strong>
                      <label class="apex-field">
                        <span>Motivo do Cancelamento (mín. 5 caracteres)</span>
                        <input type="text" maxlength="300" [(ngModel)]="cancelMotivo" placeholder="Justificativa do cancelamento" />
                      </label>
                      <div class="log-actions-row">
                        <ion-button size="small" fill="outline" type="button" (click)="showCancelPanel.set(false)">Voltar</ion-button>
                        <ion-button size="small" color="danger" type="button" (click)="confirmarCancelamento(ordem)" [disabled]="busy() || cancelMotivo.trim().length < 5">
                          Confirmar Cancelamento
                        </ion-button>
                      </div>
                    </section>
                  }

                  <section class="log-subpanel" aria-label="Dados operacionais sem valores financeiros">
                    <div class="log-row-head">
                      <strong>{{ ordem.clienteNome || 'Cliente' }}</strong>
                      <span class="apex-pill apex-pill--info">
                        {{ ordem.quantidadeVolumes }} vol. · {{ ordem.pesoTotalKg | number: '1.1-2' }} kg · {{ ordem.volumeTotalM3 | number: '1.2-3' }} m³
                      </span>
                    </div>
                    <p class="log-muted">
                      Destinatário: {{ ordem.destinatarioNome || '-' }}
                      @if (ordem.destinatarioTelefone) { · {{ ordem.destinatarioTelefone }} }
                    </p>
                    <p class="log-muted">
                      Endereço: {{ ordem.enderecoEntregaResumo || '-' }}
                      @if (ordem.enderecoReferencia) { · Ref.: {{ ordem.enderecoReferencia }} }
                    </p>
                    <p class="log-muted">
                      Data: {{ ordem.dataProgramada ? formatDateBr(ordem.dataProgramada) : '-' }}
                      · Janela: {{ ordem.janelaNome || '-' }}
                      @if (ordem.vendaIds.length > 0) {
                        · Vendas: {{ ordem.vendaIds.join(', ') }}
                      }
                    </p>
                    @if (ordem.instrucoesManuseio || ordem.observacaoMotorista) {
                      <p class="log-muted">
                        @if (ordem.instrucoesManuseio) { Manuseio: {{ ordem.instrucoesManuseio }} }
                        @if (ordem.observacaoMotorista) { · Motorista: {{ ordem.observacaoMotorista }} }
                      </p>
                    }
                  </section>

                  <section class="log-subpanel" aria-label="Itens da ordem">
                    <strong>Itens da Ordem ({{ ordem.itens.length }})</strong>
                    @for (it of ordem.itens; track it.id) {
                      <div class="log-item-card" [class.is-fragile]="it.fragil">
                        <div class="log-row-head">
                          <strong>{{ it.descricaoProduto }}</strong>
                          <div class="log-chip-list">
                            @if (it.fragil) {
                              <span class="apex-pill apex-pill--warning">FRÁGIL</span>
                            }
                            <span class="apex-pill apex-pill--info">
                              {{ it.quantidadeProgramada }} {{ it.unidadeMedida || 'UN' }}
                            </span>
                          </div>
                        </div>
                        <span class="log-muted">
                          @if (it.numeroVenda) { Pedido {{ it.numeroVenda }} · }
                          @if (it.codigoBarras) { EAN {{ it.codigoBarras }} · }
                          Carregado: {{ it.quantidadeCarregada }} · Entregue: {{ it.quantidadeEntregue }}
                          @if (it.loteProduto) { · Lote {{ it.loteProduto }} }
                          @if (it.numeroSerie) { · NS {{ it.numeroSerie }} }
                        </span>
                      </div>
                    }
                  </section>

                  <section class="log-subpanel" aria-label="Gestão de volumes">
                    <div class="log-row-head">
                      <strong>Volumes Etiquetados ({{ ordem.volumes.length }})</strong>
                    </div>
                    @if (canIssueOrder() && canModifyOrder(ordem)) {
                      <div class="log-form-grid">
                        <label class="apex-field">
                          <span>Gerar N Volumes Automaticamente</span>
                          <input type="number" min="1" max="500" [(ngModel)]="genVolumesQty" />
                        </label>
                        <label class="apex-field">
                          <span>Descrição Padrão</span>
                          <input type="text" maxlength="200" [(ngModel)]="genVolumesDesc" placeholder="Caixa padrão" />
                        </label>
                        <div class="log-actions-row span-full">
                          <ion-button size="small" fill="outline" type="button" (click)="gerarVolumes(ordem)" [disabled]="busy() || genVolumesQty < 1">
                            Gerar {{ genVolumesQty }} Volume(s)
                          </ion-button>
                        </div>

                        <label class="apex-field">
                          <span>Volume Avulso · Peso (kg)</span>
                          <input type="number" min="0" step="0.1" [(ngModel)]="newVolPesoKg" />
                        </label>
                        <label class="apex-field">
                          <span>Volume Avulso · Volume (m³)</span>
                          <input type="number" min="0" step="0.001" [(ngModel)]="newVolVolumeM3" />
                        </label>
                        <label class="apex-field span-full">
                          <span>Descrição do Volume Avulso</span>
                          <input type="text" maxlength="200" [(ngModel)]="newVolDescricao" placeholder="Ex.: Palete cerâmica" />
                        </label>
                        <div class="log-actions-row span-full">
                          <ion-button size="small" type="button" (click)="adicionarVolume(ordem)" [disabled]="busy()">
                            <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                            Adicionar Volume
                          </ion-button>
                        </div>
                      </div>
                    }

                    @for (vol of ordem.volumes; track vol.id) {
                      <div class="log-item-card">
                        <div class="log-row-head">
                          <strong>{{ vol.etiquetaCodigo || vol.codigoVolume }} ({{ vol.numeroSequencia }}/{{ vol.totalVolumes }})</strong>
                          <div class="log-chip-list">
                            <apex-status-badge [tone]="vol.carregado ? 'success' : 'neutral'">
                              {{ vol.carregado ? 'Carregado' : 'Pendente' }}
                            </apex-status-badge>
                            @if (canIssueOrder() && !vol.carregado && canModifyOrder(ordem)) {
                              <ion-button size="small" fill="clear" color="danger" type="button" aria-label="Remover volume" (click)="removerVolume(ordem, vol.id)">
                                <ion-icon slot="icon-only" name="trash-outline" aria-hidden="true"></ion-icon>
                              </ion-button>
                            }
                          </div>
                        </div>
                        <span class="log-muted">
                          {{ vol.descricao || 'Volume operacional' }}
                          · Peso: {{ vol.pesoKg ?? 0 }} kg · Vol.: {{ vol.volumeM3 ?? 0 }} m³
                        </span>
                      </div>
                    }
                  </section>

                  <section class="log-subpanel" aria-label="Documentos vinculados">
                    <strong>Documentos Vinculados ({{ ordem.documentos.length }})</strong>
                    @if (canIssueOrder() && canModifyOrder(ordem)) {
                      <div class="log-form-grid">
                        <label class="apex-field">
                          <span>Tipo Documento</span>
                          <select [(ngModel)]="docTipo" aria-label="Tipo de documento">
                            @for (opt of docTypeOptions; track opt.value) {
                              <option [value]="opt.value">{{ opt.label }}</option>
                            }
                          </select>
                        </label>
                        <label class="apex-field">
                          <span>Número Documento</span>
                          <input type="text" maxlength="64" [(ngModel)]="docNumero" placeholder="NF-123456" />
                        </label>
                        <label class="apex-field span-full">
                          <span>Chave de Acesso (opcional)</span>
                          <input type="text" maxlength="64" [(ngModel)]="docChaveAcesso" placeholder="44 dígitos NF-e/DANFE" />
                        </label>
                        <label class="apex-field span-full">
                          <span>Observação</span>
                          <input type="text" maxlength="255" [(ngModel)]="docObservacao" />
                        </label>
                        <div class="log-actions-row span-full">
                          <ion-button size="small" type="button" (click)="vincularDocumento(ordem)" [disabled]="busy() || !docNumero.trim()">
                            <ion-icon slot="start" name="attach-outline" aria-hidden="true"></ion-icon>
                            Vincular Documento
                          </ion-button>
                        </div>
                      </div>
                    }

                    @for (doc of ordem.documentos; track doc.id) {
                      <div class="log-item-card">
                        <div class="log-row-head">
                          <strong>{{ tipoDocumentoOrdemLabel(doc.tipoDocumento) }} · {{ doc.numeroDocumento }}</strong>
                          @if (canIssueOrder() && canModifyOrder(ordem)) {
                            <ion-button size="small" fill="clear" color="danger" type="button" aria-label="Remover documento" (click)="removerDocumento(ordem, doc.id)">
                              <ion-icon slot="icon-only" name="trash-outline" aria-hidden="true"></ion-icon>
                            </ion-button>
                          }
                        </div>
                        @if (doc.chaveAcesso || doc.observacao) {
                          <span class="log-muted">
                            @if (doc.chaveAcesso) { Chave: {{ doc.chaveAcesso }} }
                            @if (doc.observacao) { · {{ doc.observacao }} }
                          </span>
                        }
                      </div>
                    }
                  </section>
                </ion-card-content>
              </ion-card>
            } @else {
              <apex-empty-state
                icon="document-text-outline"
                title="Selecione uma ordem"
                description="Clique em uma ordem à esquerda ou escaneie um QR token para gerenciar volumes, documentos e impressão."
              />
            }
          </section>
        }
      </main>

      <apex-print-preview-modal />
    </ion-content>
  `
})
export class LogisticsOrdersPage {
  private readonly api = inject(LogisticsApiService);
  readonly session = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Ordens de Entrega' }
  ];

  readonly statusOptions = Object.keys(ORDEM_ENTREGA_STATUS_LABELS) as OrdemEntregaStatus[];
  readonly docTypeOptions = TIPO_DOCUMENTO_ORDEM_OPTIONS;
  readonly ordemEntregaStatusLabel = ordemEntregaStatusLabel;
  readonly ordemEntregaStatusTone = ordemEntregaStatusTone;
  readonly tipoDocumentoOrdemLabel = tipoDocumentoOrdemLabel;
  readonly formatDateBr = formatDateBr;
  readonly formatDateTimeBr = formatDateTimeBr;

  readonly loading = signal(false);
  readonly loadingSources = signal(false);
  readonly busy = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly orders = signal<OrdemEntregaResponse[]>([]);
  readonly selectedOrder = signal<OrdemEntregaResponse | null>(null);
  readonly page = signal(0);
  readonly size = signal(20);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);

  readonly showWizard = signal(false);
  readonly wizardMode = signal<IssueOriginMode>('AGENDAMENTOS');
  readonly eligibleAgendamentos = signal<AgendamentoEntrega[]>([]);
  readonly eligibleSeparacoes = signal<SeparacaoLoteResponse[]>([]);
  readonly selectedAgendamentoIds = signal<number[]>([]);
  readonly janelas = signal<JanelaAtendimento[]>([]);
  readonly regioes = signal<RegiaoEntrega[]>([]);
  readonly rotas = signal<RotaEntrega[]>([]);

  readonly showReschedulePanel = signal(false);
  readonly showCancelPanel = signal(false);

  // Filters & QR
  filterStatus: OrdemEntregaStatus | '' = '';
  filterDataInicio = '';
  filterDataFim = '';
  filterQ = '';
  qrTokenInput = '';

  // Wizard fields
  wizardSeparacaoLoteId: number | null = null;
  wizardDataProgramada = '';
  wizardJanelaId: number | null = null;
  wizardRegiaoId: number | null = null;
  wizardRotaId: number | null = null;
  wizardDestinatarioNome = '';
  wizardDestinatarioTelefone = '';
  wizardEnderecoResumo = '';
  wizardReferencia = '';
  wizardInstrucoesAcesso = '';
  wizardQuantidadeVolumes: number | null = 1;
  wizardObservacaoMotorista = '';
  wizardInstrucoesManuseio = '';
  wizardObservacoesInternas = '';

  // Volume fields
  genVolumesQty = 2;
  genVolumesDesc = '';
  newVolPesoKg: number | null = null;
  newVolVolumeM3: number | null = null;
  newVolDescricao = '';

  // Document fields
  docTipo: TipoDocumentoOrdem = 'NFE';
  docNumero = '';
  docChaveAcesso = '';
  docObservacao = '';

  // Reschedule destination fields
  reagDataProgramada = '';
  reagJanelaId: number | null = null;
  reagEnderecoResumo = '';
  reagReferencia = '';
  reagInstrucoesAcesso = '';
  reagDestinatarioNome = '';
  reagDestinatarioTelefone = '';
  reagMotivo = '';

  // Cancel field
  cancelMotivo = '';

  readonly canIssueOrder = computed(() => this.session.hasAnyRole(LOGISTICS_ORDER_ISSUE_ROLES));
  readonly canRescheduleDestination = computed(() => this.session.hasAnyRole(LOGISTICS_ORDER_ISSUE_ROLES));
  readonly canCancelOrder = computed(() => this.session.hasAnyRole(LOGISTICS_CANCEL_ROLES));

  readonly waitingLoadCount = computed(
    () => this.orders().filter((o) => o.status === 'AGUARDANDO_CARREGAMENTO' || o.status === 'SEPARADA').length
  );
  readonly inTransitOrLoadedCount = computed(
    () => this.orders().filter((o) => o.status === 'CARREGADA' || o.status === 'EM_TRANSPORTE').length
  );
  readonly totalPageVolumes = computed(() => this.orders().reduce((acc, o) => acc + (o.quantidadeVolumes || 0), 0));

  readonly hasDifferentClientsSelected = computed(() => {
    const ids = new Set(this.selectedAgendamentoIds());
    if (ids.size < 2) return false;
    const clientIds = new Set(
      this.eligibleAgendamentos()
        .filter((ag) => ids.has(ag.id))
        .map((ag) => ag.clienteId)
    );
    return clientIds.size > 1;
  });

  readonly canSubmitWizard = computed(() => {
    if (this.wizardMode() === 'AGENDAMENTOS') {
      return this.selectedAgendamentoIds().length > 0;
    }
    return this.wizardSeparacaoLoteId != null;
  });

  constructor() {
    this.loadOrders();
    this.loadReferenceCatalogs();
  }

  loadReferenceCatalogs(): void {
    forkJoin({
      janelas: this.api.listJanelas().pipe(catchError(() => of([]))),
      regioes: this.api.listRegioes().pipe(catchError(() => of([]))),
      rotas: this.api.listRotas().pipe(catchError(() => of([])))
    }).subscribe(({ janelas, regioes, rotas }) => {
      this.janelas.set(janelas.filter((j) => j.ativo !== false));
      this.regioes.set(regioes.filter((r) => r.ativo !== false));
      this.rotas.set(rotas.filter((rt) => rt.ativo !== false));
    });
  }

  loadOrders(): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    const query: OrdemEntregaListQuery = {
      status: this.filterStatus || undefined,
      dataInicio: this.filterDataInicio || undefined,
      dataFim: this.filterDataFim || undefined,
      q: this.filterQ.trim() || undefined,
      page: this.page(),
      size: this.size()
    };
    this.api
      .listarOrdensEntrega(query)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar ordens de entrega.').message]);
          return of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: this.size() });
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        this.orders.set(res.content);
        this.totalElements.set(res.totalElements);
        this.totalPages.set(res.totalPages);
        const currentId = this.selectedOrder()?.id;
        if (currentId) {
          const updated = res.content.find((o) => o.id === currentId);
          if (updated) {
            this.selectedOrder.set(updated);
          }
        }
      });
  }

  applyFilters(): void {
    this.page.set(0);
    this.loadOrders();
  }

  clearFilters(): void {
    this.filterStatus = '';
    this.filterDataInicio = '';
    this.filterDataFim = '';
    this.filterQ = '';
    this.page.set(0);
    this.loadOrders();
  }

  goPage(target: number): void {
    if (target < 0 || target >= this.totalPages()) return;
    this.page.set(target);
    this.loadOrders();
  }

  selectOrder(ordem: OrdemEntregaResponse): void {
    this.showReschedulePanel.set(false);
    this.showCancelPanel.set(false);
    this.selectedOrder.set(ordem);
    this.api
      .obterOrdemEntrega(ordem.id)
      .pipe(catchError(() => of(ordem)))
      .subscribe((detail) => this.selectedOrder.set(detail));
  }

  lookupByQr(): void {
    const token = this.qrTokenInput.trim();
    if (!token) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .obterOrdemEntregaPorQr(token)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'QR token não encontrado ou sem permissão.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((ordem) => {
        if (!ordem) return;
        this.selectedOrder.set(ordem);
        this.toast.success(`Ordem ${ordem.numeroOrdem} localizada via QR Code.`);
      });
  }

  toggleWizard(): void {
    const next = !this.showWizard();
    this.showWizard.set(next);
    if (next) {
      this.loadWizardSources();
    }
  }

  setWizardMode(mode: IssueOriginMode): void {
    this.wizardMode.set(mode);
  }

  loadWizardSources(): void {
    this.loadingSources.set(true);
    forkJoin({
      agendamentos: this.api
        .listarAgendamentos({ modalidade: 'ENTREGA_DOMICILIO' })
        .pipe(catchError(() => of([]))),
      separacoesConcluidas: this.api
        .listarSeparacoes({ status: 'SEPARACAO_CONCLUIDA', size: 50 })
        .pipe(catchError(() => of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 50 }))),
      separacoesAguardandoOrdem: this.api
        .listarSeparacoes({ status: 'AGUARDANDO_ORDEM_ENTREGA', size: 50 })
        .pipe(catchError(() => of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 50 })))
    })
      .pipe(finalize(() => this.loadingSources.set(false)))
      .subscribe(({ agendamentos, separacoesConcluidas, separacoesAguardandoOrdem }) => {
        this.eligibleAgendamentos.set(
          agendamentos.filter((ag) => ag.status !== 'CANCELADO' && ag.status !== 'CONCLUIDO')
        );
        const merged = [...separacoesAguardandoOrdem.content, ...separacoesConcluidas.content];
        const unique = Array.from(new Map(merged.map((s) => [s.id, s])).values());
        this.eligibleSeparacoes.set(unique);
      });
  }

  isAgendamentoSelected(id: number): boolean {
    return this.selectedAgendamentoIds().includes(id);
  }

  toggleAgendamento(ag: AgendamentoEntrega): void {
    const current = this.selectedAgendamentoIds();
    const exists = current.includes(ag.id);
    const next = exists ? current.filter((id) => id !== ag.id) : [...current, ag.id];
    this.selectedAgendamentoIds.set(next);
    if (!exists && next.length === 1) {
      this.wizardDataProgramada = ag.dataAgendada ?? '';
      this.wizardJanelaId = ag.janelaId ?? null;
      this.wizardRegiaoId = ag.regiaoId ?? null;
      this.wizardRotaId = ag.rotaId ?? null;
      this.wizardDestinatarioNome = ag.destinatarioNome ?? '';
      this.wizardDestinatarioTelefone = ag.destinatarioTelefone ?? '';
      this.wizardEnderecoResumo = ag.enderecoResumo ?? '';
    }
  }

  emitirOrdem(): void {
    if (!this.canSubmitWizard() || this.hasDifferentClientsSelected()) return;
    this.busy.set(true);
    this.errorMessages.set([]);

    const payload: CriarOrdemEntregaRequest = {
      agendamentoIds: this.wizardMode() === 'AGENDAMENTOS' ? this.selectedAgendamentoIds() : undefined,
      separacaoLoteId: this.wizardMode() === 'SEPARACAO' ? this.wizardSeparacaoLoteId : undefined,
      dataProgramada: this.wizardDataProgramada || undefined,
      janelaId: this.wizardJanelaId ?? undefined,
      regiaoId: this.wizardRegiaoId ?? undefined,
      rotaId: this.wizardRotaId ?? undefined,
      destinatarioNome: this.wizardDestinatarioNome.trim() || undefined,
      destinatarioTelefone: this.wizardDestinatarioTelefone.trim() || undefined,
      enderecoEntregaResumo: this.wizardEnderecoResumo.trim() || undefined,
      enderecoReferencia: this.wizardReferencia.trim() || undefined,
      enderecoInstrucoesAcesso: this.wizardInstrucoesAcesso.trim() || undefined,
      quantidadeVolumes: this.wizardQuantidadeVolumes ?? undefined,
      observacaoMotorista: this.wizardObservacaoMotorista.trim() || undefined,
      instrucoesManuseio: this.wizardInstrucoesManuseio.trim() || undefined,
      observacoesInternas: this.wizardObservacoesInternas.trim() || undefined
    };

    this.api
      .gerarOrdemEntrega(payload)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível emitir a ordem de entrega.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((created) => {
        if (!created) return;
        this.toast.success(`Ordem ${created.numeroOrdem} emitida com sucesso.`);
        this.selectedOrder.set(created);
        this.showWizard.set(false);
        this.selectedAgendamentoIds.set([]);
        this.wizardSeparacaoLoteId = null;
        this.loadOrders();
      });
  }

  gerarVolumes(ordem: OrdemEntregaResponse): void {
    if (this.genVolumesQty < 1) return;
    this.busy.set(true);
    this.api
      .gerarVolumesOrdem(ordem.id, {
        quantidadeVolumes: this.genVolumesQty,
        descricaoPadrao: this.genVolumesDesc.trim() || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao gerar volumes.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.genVolumesDesc = '';
        this.toast.success(`Volumes gerados para ${updated.numeroOrdem}.`);
      });
  }

  adicionarVolume(ordem: OrdemEntregaResponse): void {
    this.busy.set(true);
    this.api
      .adicionarVolumeOrdem(ordem.id, {
        pesoKg: this.newVolPesoKg ?? undefined,
        volumeM3: this.newVolVolumeM3 ?? undefined,
        descricao: this.newVolDescricao.trim() || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao adicionar volume.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.newVolPesoKg = null;
        this.newVolVolumeM3 = null;
        this.newVolDescricao = '';
        this.toast.success('Volume adicionado.');
      });
  }

  removerVolume(ordem: OrdemEntregaResponse, volumeId: number): void {
    this.busy.set(true);
    this.api
      .removerVolumeOrdem(ordem.id, volumeId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao remover volume.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.toast.success('Volume removido.');
      });
  }

  vincularDocumento(ordem: OrdemEntregaResponse): void {
    if (!this.docNumero.trim()) return;
    this.busy.set(true);
    this.api
      .vincularDocumentoOrdem(ordem.id, {
        tipoDocumento: this.docTipo,
        numeroDocumento: this.docNumero.trim(),
        chaveAcesso: this.docChaveAcesso.trim() || undefined,
        observacao: this.docObservacao.trim() || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao vincular documento.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.docNumero = '';
        this.docChaveAcesso = '';
        this.docObservacao = '';
        this.toast.success('Documento vinculado à ordem.');
      });
  }

  removerDocumento(ordem: OrdemEntregaResponse, docId: number): void {
    this.busy.set(true);
    this.api
      .removerDocumentoOrdem(ordem.id, docId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao remover documento.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.toast.success('Documento desvinculado.');
      });
  }

  toggleReschedulePanel(ordem: OrdemEntregaResponse): void {
    const next = !this.showReschedulePanel();
    this.showReschedulePanel.set(next);
    if (next) {
      this.showCancelPanel.set(false);
      this.reagDataProgramada = ordem.dataProgramada ?? '';
      this.reagJanelaId = ordem.janelaId ?? null;
      this.reagEnderecoResumo = ordem.enderecoEntregaResumo ?? '';
      this.reagReferencia = ordem.enderecoReferencia ?? '';
      this.reagInstrucoesAcesso = ordem.enderecoInstrucoesAcesso ?? '';
      this.reagDestinatarioNome = ordem.destinatarioNome ?? '';
      this.reagDestinatarioTelefone = ordem.destinatarioTelefone ?? '';
      this.reagMotivo = '';
    }
  }

  confirmarReagendamentoDestino(ordem: OrdemEntregaResponse): void {
    if (this.reagMotivo.trim().length < 5) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .reagendarDestinoOrdem(ordem.id, {
        novaDataProgramada: this.reagDataProgramada || undefined,
        novaJanelaId: this.reagJanelaId ?? undefined,
        novoEnderecoResumo: this.reagEnderecoResumo.trim() || undefined,
        novaReferencia: this.reagReferencia.trim() || undefined,
        novasInstrucoesAcesso: this.reagInstrucoesAcesso.trim() || undefined,
        novoDestinatarioNome: this.reagDestinatarioNome.trim() || undefined,
        novoDestinatarioTelefone: this.reagDestinatarioTelefone.trim() || undefined,
        motivo: this.reagMotivo.trim()
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao alterar data/endereço da ordem.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.showReschedulePanel.set(false);
        if (updated.impactoAlteracao?.requerReplanejamentoCarga) {
          this.toast.warning('Alteração salva. Atenção: a carga ativa requer replanejamento.');
        } else {
          this.toast.success('Data/endereço da ordem atualizados.');
        }
      });
  }

  toggleCancelPanel(): void {
    this.showCancelPanel.set(!this.showCancelPanel());
    this.showReschedulePanel.set(false);
    this.cancelMotivo = '';
  }

  confirmarCancelamento(ordem: OrdemEntregaResponse): void {
    if (this.cancelMotivo.trim().length < 5) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .cancelarOrdemEntrega(ordem.id, { motivo: this.cancelMotivo.trim() })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao cancelar ordem de entrega.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedOrder(updated);
        this.showCancelPanel.set(false);
        this.toast.success(`Ordem ${updated.numeroOrdem} cancelada.`);
      });
  }

  openPrintPreview(ordem: OrdemEntregaResponse): void {
    const doc = this.printService.fromOrdemEntrega(ordem, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Logística'
    });
    this.printService.openPreview(doc, 'A4');
  }

  downloadOrderPdf(ordem: OrdemEntregaResponse): void {
    this.busy.set(true);
    this.api
      .baixarPdfOrdemEntrega(ordem.id)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao gerar PDF da ordem de entrega.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((blob) => {
        if (!blob) return;
        this.triggerBlobDownload(blob, `ordem-entrega-${ordem.numeroOrdem}.pdf`);
        this.toast.success('PDF da Ordem de Entrega gerado.');
        this.selectOrder(ordem);
      });
  }

  canModifyOrder(ordem: OrdemEntregaResponse): boolean {
    return ordem.status !== 'ENTREGUE' && ordem.status !== 'CANCELADA';
  }

  canCancelStatus(ordem: OrdemEntregaResponse): boolean {
    return (
      ordem.status !== 'EM_TRANSPORTE' &&
      ordem.status !== 'CHEGADA_DESTINO' &&
      ordem.status !== 'ENTREGUE' &&
      ordem.status !== 'CANCELADA'
    );
  }

  goToLoads(): void {
    void this.router.navigate(['/logistics/loads']);
  }

  private syncUpdatedOrder(updated: OrdemEntregaResponse): void {
    this.selectedOrder.set(updated);
    this.orders.set(this.orders().map((o) => (o.id === updated.id ? updated : o)));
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
