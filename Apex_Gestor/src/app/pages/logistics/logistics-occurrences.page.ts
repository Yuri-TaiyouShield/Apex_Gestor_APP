import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonContent,
  IonIcon
} from '@ionic/angular/standalone';
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { formatDateBr, formatDateTimeBr, formatQuantity } from '../../core/formatters';
import {
  AbrirRetornoRequest,
  AcaoDestinoRetorno,
  CargaResponse,
  CondicaoFisicaRetorno,
  ConferirRetornoItemInput,
  CriarOcorrenciaRequest,
  EncaminhamentoOcorrencia,
  JanelaAtendimento,
  MotivoOcorrencia,
  OcorrenciaItemInput,
  OcorrenciaResponse,
  OrdemEntregaResponse,
  RetornoItemInput,
  RetornoMercadoriaResponse,
  StatusOcorrenciaLogistica,
  StatusRetornoMercadoria,
  toLocalDateTimeIso
} from '../../core/models/logistics.models';
import { PageResponse } from '../../core/models/pagination.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexPaginationComponent,
  ApexPhotoCaptureComponent,
  ApexPhotoCaptureResult,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import {
  ACAO_DESTINO_RETORNO_OPTIONS,
  CONDICAO_FISICA_RETORNO_OPTIONS,
  ENCAMINHAMENTO_OCORRENCIA_OPTIONS,
  LOGISTICS_CANCEL_ROLES,
  LOGISTICS_CONFERENCE_RETURN_ROLES,
  LOGISTICS_OCCURRENCE_MANAGE_ROLES,
  LOGISTICS_RETURN_STOCK_AUTH_ROLES,
  TIPO_OCORRENCIA_OPTIONS,
  acaoDestinoRetornoLabel,
  cargaStatusLabel,
  cargaStatusTone,
  condicaoFisicaRetornoLabel,
  encaminhamentoOcorrenciaLabel,
  statusOcorrenciaLabel,
  statusOcorrenciaTone,
  statusRetornoLabel,
  statusRetornoTone,
  tipoOcorrenciaLabel
} from './logistics.constants';

type OccurrencesTab = 'OCCURRENCES' | 'RETURNS';

interface TriageItemDraft {
  retornoItemId: number;
  descricaoProduto: string;
  quantidadeRetornada: number;
  condicaoFisica: CondicaoFisicaRetorno;
  acaoDestino: AcaoDestinoRetorno;
  observacao: string;
}

interface OrdemItemSelectionDraft {
  ordemEntregaItemId: number;
  produtoId: number;
  descricaoProduto: string;
  maxQty: number;
  selected: boolean;
  quantidade: number;
  observacao: string;
}

@Component({
  selector: 'app-logistics-occurrences',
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
    ApexPaginationComponent,
    ApexPhotoCaptureComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./logistics-shared.css', './logistics-lote5.css'],
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 5"
          title="Ocorrências e Conferência de Retornos"
          subtitle="Registre ocorrências operacionais, execute encaminhamentos com reagendamento integrado e realize a triagem física item a item dos retornos de manifesto."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="goTo('/logistics/dashboard')">
            <ion-icon slot="start" name="speedometer-outline" aria-hidden="true"></ion-icon>
            Dashboard
          </ion-button>
          <ion-button fill="outline" type="button" (click)="refreshActiveTab()" [disabled]="busy()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <nav class="log-tabs" role="tablist" aria-label="Abas de ocorrências e retornos">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="activeTab() === 'OCCURRENCES'"
            [attr.aria-selected]="activeTab() === 'OCCURRENCES'"
            (click)="selectTab('OCCURRENCES')"
          >
            <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
            Ocorrências ({{ occurrencesPage().totalElements }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="activeTab() === 'RETURNS'"
            [attr.aria-selected]="activeTab() === 'RETURNS'"
            (click)="selectTab('RETURNS')"
          >
            <ion-icon name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Conferência de Retornos ({{ returnsPage().totalElements }})
          </button>
        </nav>

        @if (activeTab() === 'OCCURRENCES') {
          <section class="log-filter-bar" aria-label="Filtros de ocorrências">
            <label class="apex-field">
              <span>Status</span>
              <select [(ngModel)]="occFilterStatus" name="occFilterStatus">
                <option value="">Todos</option>
                <option value="ABERTA">Aberta</option>
                <option value="EM_TRATAMENTO">Em Tratamento</option>
                <option value="RESOLVIDA">Resolvida</option>
                <option value="CANCELADA">Cancelada</option>
              </select>
            </label>
            <label class="apex-field">
              <span>Encaminhamento</span>
              <select [(ngModel)]="occFilterEncaminhamento" name="occFilterEncaminhamento">
                <option value="">Todos</option>
                @for (opt of encaminhamentoOptions; track opt.value) {
                  <option [value]="opt.value">{{ opt.label }}</option>
                }
              </select>
            </label>
            <label class="apex-field">
              <span>Tipo / Código</span>
              <select [(ngModel)]="occFilterTipoCodigo" name="occFilterTipoCodigo">
                <option value="">Todos</option>
                @for (opt of tipoOcorrenciaOptions; track opt.value) {
                  <option [value]="opt.value">{{ opt.label }}</option>
                }
              </select>
            </label>
            <label class="apex-field">
              <span>Data Início</span>
              <input type="date" [(ngModel)]="occFilterDataInicio" name="occFilterDataInicio" />
            </label>
            <label class="apex-field">
              <span>Data Fim</span>
              <input type="date" [(ngModel)]="occFilterDataFim" name="occFilterDataFim" />
            </label>
            <label class="apex-field">
              <span>Busca</span>
              <input
                type="text"
                [(ngModel)]="occFilterQ"
                name="occFilterQ"
                placeholder="Descrição ou código..."
                (keyup.enter)="searchOccurrences()"
              />
            </label>
            <div class="log-actions-row">
              <ion-button size="small" fill="outline" type="button" (click)="clearOccurrenceFilters()">Limpar</ion-button>
              <ion-button size="small" class="apex-btn-gradient" type="button" (click)="searchOccurrences()">
                <ion-icon slot="start" name="search-outline" aria-hidden="true"></ion-icon>
                Filtrar
              </ion-button>
              @if (canManageOccurrence()) {
                <ion-button size="small" fill="outline" type="button" (click)="toggleCreateOccurrence()">
                  <ion-icon slot="start" [name]="showCreateOccurrence() ? 'close-outline' : 'add-outline'" aria-hidden="true"></ion-icon>
                  {{ showCreateOccurrence() ? 'Fechar Formulário' : 'Registrar Ocorrência' }}
                </ion-button>
              }
            </div>
          </section>

          @if (showCreateOccurrence() && canManageOccurrence()) {
            <ion-card>
              <ion-card-content class="log-card-pad">
                <div class="l5-chart-head">
                  <h2 class="l5-section-title">Registrar Nova Ocorrência Logística</h2>
                  <span class="log-muted">Informe ao menos Ordem de Entrega, Carga ou Venda</span>
                </div>

                <div class="log-form-grid">
                  <label class="apex-field">
                    <span>Ordem de Entrega</span>
                    <select [ngModel]="newOccOrdemId()" (ngModelChange)="onSelectOrdemForOccurrence($event)" name="newOccOrdemId">
                      <option [ngValue]="null">Selecione ou informe Carga/Venda...</option>
                      @for (ord of ordens(); track ord.id) {
                        <option [ngValue]="ord.id">{{ ord.numeroOrdem }} · {{ ord.clienteNome || ord.destinatarioNome || 'Sem cliente' }}</option>
                      }
                    </select>
                  </label>

                  <label class="apex-field">
                    <span>Carga / Romaneio</span>
                    <select [(ngModel)]="newOccCargaId" name="newOccCargaId">
                      <option [ngValue]="null">Opcional...</option>
                      @for (carga of cargas(); track carga.id) {
                        <option [ngValue]="carga.id">{{ carga.numeroRomaneio }} · {{ cargaStatusLabel(carga.status) }}</option>
                      }
                    </select>
                  </label>

                  <label class="apex-field">
                    <span>Venda ID (Opcional)</span>
                    <input type="number" [(ngModel)]="newOccVendaId" name="newOccVendaId" placeholder="ID da venda" />
                  </label>

                  <label class="apex-field">
                    <span>Motivo Cadastrado</span>
                    <select [ngModel]="newOccMotivoId()" (ngModelChange)="onSelectMotivo($event)" name="newOccMotivoId">
                      <option [ngValue]="null">Informar tipo manualmente</option>
                      @for (m of motivos(); track m.id) {
                        <option [ngValue]="m.id">{{ m.codigo }} · {{ m.descricao }}{{ m.exigeFoto ? ' (Exige Foto)' : '' }}</option>
                      }
                    </select>
                  </label>

                  <label class="apex-field">
                    <span>Tipo da Ocorrência</span>
                    <select [(ngModel)]="newOccTipoCodigo" name="newOccTipoCodigo">
                      @for (opt of tipoOcorrenciaOptions; track opt.value) {
                        <option [value]="opt.value">{{ opt.label }}</option>
                      }
                    </select>
                  </label>

                  <label class="apex-field">
                    <span>Encaminhamento Operacional</span>
                    <select [(ngModel)]="newOccEncaminhamento" name="newOccEncaminhamento">
                      @for (opt of encaminhamentoOptions; track opt.value) {
                        <option
                          [value]="opt.value"
                          [disabled]="opt.value === 'CANCELAR_ORDEM' && !canCancelOrder()"
                        >
                          {{ opt.label }}{{ opt.value === 'CANCELAR_ORDEM' && !canCancelOrder() ? ' (Sem permissão)' : '' }}
                        </option>
                      }
                    </select>
                  </label>

                  @if (newOccEncaminhamento === 'REAGENDAR') {
                    <label class="apex-field">
                      <span>Nova Data de Reagendamento</span>
                      <input type="date" [(ngModel)]="newOccNovaData" name="newOccNovaData" />
                    </label>
                    <label class="apex-field">
                      <span>Nova Janela de Atendimento</span>
                      <select [(ngModel)]="newOccNovaJanelaId" name="newOccNovaJanelaId">
                        <option [ngValue]="null">Manter janela atual</option>
                        @for (j of janelas(); track j.id) {
                          <option [ngValue]="j.id">{{ j.nome }} ({{ j.horaInicio }} - {{ j.horaFim }})</option>
                        }
                      </select>
                    </label>
                  }

                  <label class="apex-field span-full">
                    <span>Descrição Detalhada *</span>
                    <textarea
                      rows="2"
                      [(ngModel)]="newOccDescricao"
                      name="newOccDescricao"
                      placeholder="Descreva o ocorrido em rota ou na entrega..."
                    ></textarea>
                  </label>
                </div>

                @if (selectedMotivoExigeFoto()) {
                  <div class="log-banner-warn" role="alert">
                    <ion-icon name="camera-outline" aria-hidden="true"></ion-icon>
                    <span>O motivo selecionado exige evidência fotográfica obrigatória antes do envio.</span>
                  </div>
                }

                <div class="log-subpanel">
                  <div class="l5-chart-head">
                    <strong>Evidência Fotográfica (Opcional / Obrigatória por Motivo)</strong>
                    @if (newOccEvidenciaId()) {
                      <apex-status-badge tone="success">Evidência #{{ newOccEvidenciaId() }} anexada</apex-status-badge>
                    }
                  </div>
                  <apex-photo-capture
                    label="Foto da Ocorrência"
                    [disabled]="uploadingEvidence()"
                    (photoCaptured)="uploadOccurrenceEvidence($event)"
                    (photoCleared)="newOccEvidenciaId.set(null)"
                  />
                </div>

                @if (newOccOrdemItens().length > 0) {
                  <div class="log-subpanel">
                    <strong>Produtos / Quantidades Afetadas da Ordem</strong>
                    @for (item of newOccOrdemItens(); track item.ordemEntregaItemId) {
                      <div class="log-item-card">
                        <div class="log-row-head">
                          <label class="log-check-row">
                            <input
                              type="checkbox"
                              [(ngModel)]="item.selected"
                              [name]="'occItemSel_' + item.ordemEntregaItemId"
                            />
                            <span>{{ item.descricaoProduto }} (Prog: {{ formatQty(item.maxQty) }})</span>
                          </label>
                        </div>
                        @if (item.selected) {
                          <div class="log-form-grid">
                            <label class="apex-field">
                              <span>Quantidade Afetada</span>
                              <input
                                type="number"
                                min="0.0001"
                                step="0.01"
                                [(ngModel)]="item.quantidade"
                                [name]="'occItemQty_' + item.ordemEntregaItemId"
                              />
                            </label>
                            <label class="apex-field">
                              <span>Observação do Item</span>
                              <input
                                type="text"
                                [(ngModel)]="item.observacao"
                                [name]="'occItemObs_' + item.ordemEntregaItemId"
                                placeholder="Ex.: embalagem avariada"
                              />
                            </label>
                          </div>
                        }
                      </div>
                    }
                  </div>
                }

                <div class="log-actions-row">
                  <ion-button fill="outline" type="button" (click)="showCreateOccurrence.set(false)">Cancelar</ion-button>
                  <ion-button class="apex-btn-gradient" type="button" (click)="submitCreateOccurrence()" [disabled]="busy()">
                    <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                    Salvar Ocorrência
                  </ion-button>
                </div>
              </ion-card-content>
            </ion-card>
          }

          <div class="log-grid-2">
            <ion-card>
              <ion-card-content class="log-card-pad">
                <h2 class="l5-section-title">Lista de Ocorrências</h2>

                @if (loadingOccurrences()) {
                  <apex-skeleton height="240px" radius="var(--apex-radius-md)" />
                } @else if (occurrencesPage().content.length === 0) {
                  <apex-empty-state
                    icon="warning-outline"
                    title="Nenhuma ocorrência encontrada"
                    description="Ajuste os filtros ou registre uma nova ocorrência operacional."
                  />
                } @else {
                  @for (oc of occurrencesPage().content; track oc.id) {
                    <button
                      type="button"
                      class="log-lote-row"
                      [class.is-selected]="selectedOccurrence()?.id === oc.id"
                      (click)="selectOccurrence(oc)"
                    >
                      <div class="log-row-head">
                        <strong>#{{ oc.id }} · {{ tipoOcorrenciaLabel(oc.tipoCodigo) }}</strong>
                        <apex-status-badge [tone]="statusOcorrenciaTone(oc.status)">
                          {{ statusOcorrenciaLabel(oc.status) }}
                        </apex-status-badge>
                      </div>
                      <span class="log-muted">{{ oc.descricao }}</span>
                      <div class="log-chip-list">
                        <span class="apex-pill apex-pill--info">{{ encaminhamentoOcorrenciaLabel(oc.encaminhamento) }}</span>
                        @if (oc.numeroOrdem) {
                          <span class="apex-pill">Ordem {{ oc.numeroOrdem }}</span>
                        }
                        @if (oc.numeroRomaneio) {
                          <span class="apex-pill">Carga {{ oc.numeroRomaneio }}</span>
                        }
                        <span class="log-muted">{{ formatDateTimeBr(oc.ocorridoEm) }}</span>
                      </div>
                    </button>
                  }

                  <apex-pagination
                    [page]="occurrencesPage().number + 1"
                    [totalItems]="occurrencesPage().totalElements"
                    [pageSize]="occurrencesPage().size"
                    (pageChange)="onOccurrencePageChange($event - 1)"
                  />
                }
              </ion-card-content>
            </ion-card>

            <ion-card>
              <ion-card-content class="log-card-pad">
                @if (selectedOccurrence(); as oc) {
                  <div class="log-row-head">
                    <h2 class="l5-section-title">Ocorrência #{{ oc.id }}</h2>
                    <apex-status-badge [tone]="statusOcorrenciaTone(oc.status)">
                      {{ statusOcorrenciaLabel(oc.status) }}
                    </apex-status-badge>
                  </div>

                  <div class="log-subpanel">
                    <div><strong>Tipo:</strong> {{ tipoOcorrenciaLabel(oc.tipoCodigo) }} @if (oc.motivoDescricao) { ({{ oc.motivoDescricao }}) }</div>
                    <div><strong>Encaminhamento Atual:</strong> {{ encaminhamentoOcorrenciaLabel(oc.encaminhamento) }}</div>
                    <div><strong>Descrição:</strong> {{ oc.descricao }}</div>
                    <div><strong>Ocorrido em:</strong> {{ formatDateTimeBr(oc.ocorridoEm) }}</div>
                    @if (oc.resolvidoEm) {
                      <div><strong>Resolvido em:</strong> {{ formatDateTimeBr(oc.resolvidoEm) }}</div>
                    }
                    @if (oc.resolucaoObservacao) {
                      <div><strong>Resolução:</strong> {{ oc.resolucaoObservacao }}</div>
                    }
                    <div class="log-actions-row">
                      @if (oc.ordemEntregaId) {
                        <ion-button size="small" fill="outline" type="button" (click)="openTracking(oc.ordemEntregaId)">
                          <ion-icon slot="start" name="time-outline" aria-hidden="true"></ion-icon>
                          Timeline Ordem
                        </ion-button>
                      }
                      @if (oc.retornoGeradoId) {
                        <ion-button size="small" fill="outline" type="button" (click)="jumpToReturn(oc.retornoGeradoId)">
                          <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
                          Abrir Retorno #{{ oc.retornoGeradoId }}
                        </ion-button>
                      }
                      @if (oc.evidenciaId) {
                        <ion-button size="small" fill="outline" type="button" (click)="loadEvidencePreview(oc.evidenciaId)">
                          <ion-icon slot="start" name="image-outline" aria-hidden="true"></ion-icon>
                          Ver Evidência
                        </ion-button>
                      }
                    </div>
                  </div>

                  @if (evidencePreviewUrl(); as imgUrl) {
                    <div class="l5-evidence-card">
                      <img class="l5-evidence-img" [src]="imgUrl" alt="Evidência fotográfica da ocorrência" />
                      <ion-button size="small" fill="clear" type="button" (click)="clearEvidencePreview()">Fechar Imagem</ion-button>
                    </div>
                  }

                  @if (oc.itens && oc.itens.length > 0) {
                    <div class="log-subpanel">
                      <strong>Itens Relacionados ({{ oc.itens.length }})</strong>
                      @for (it of oc.itens; track $index) {
                        <div class="log-row-head">
                          <span>Produto #{{ it.produtoId }}</span>
                          <strong>Qtd: {{ formatQty(it.quantidade) }}</strong>
                        </div>
                      }
                    </div>
                  }

                  @if (canManageOccurrence() && oc.status !== 'CANCELADA') {
                    <div class="log-subpanel">
                      <strong>Tratativa e Encaminhamento</strong>
                      <div class="log-form-grid">
                        <label class="apex-field">
                          <span>Novo Status</span>
                          <select [(ngModel)]="treatStatus" name="treatStatus">
                            <option value="EM_TRATAMENTO">Em Tratamento</option>
                            <option value="RESOLVIDA">Resolvida</option>
                            <option value="CANCELADA">Cancelada</option>
                          </select>
                        </label>
                        <label class="apex-field">
                          <span>Encaminhamento</span>
                          <select [(ngModel)]="treatEncaminhamento" name="treatEncaminhamento">
                            <option value="">Manter ({{ encaminhamentoOcorrenciaLabel(oc.encaminhamento) }})</option>
                            @for (opt of encaminhamentoOptions; track opt.value) {
                              <option
                                [value]="opt.value"
                                [disabled]="opt.value === 'CANCELAR_ORDEM' && !canCancelOrder()"
                              >
                                {{ opt.label }}
                              </option>
                            }
                          </select>
                        </label>

                        @if ((treatEncaminhamento || oc.encaminhamento) === 'REAGENDAR') {
                          <label class="apex-field">
                            <span>Nova Data Reagendamento</span>
                            <input type="date" [(ngModel)]="treatNovaData" name="treatNovaData" />
                          </label>
                          <label class="apex-field">
                            <span>Nova Janela</span>
                            <select [(ngModel)]="treatNovaJanelaId" name="treatNovaJanelaId">
                              <option [ngValue]="null">Manter janela</option>
                              @for (j of janelas(); track j.id) {
                                <option [ngValue]="j.id">{{ j.nome }}</option>
                              }
                            </select>
                          </label>
                        }

                        <label class="apex-field span-full">
                          <span>Observação da Resolução *</span>
                          <textarea
                            rows="2"
                            [(ngModel)]="treatObservacao"
                            name="treatObservacao"
                            placeholder="Descreva a ação executada ou tratativa..."
                          ></textarea>
                        </label>

                        <label class="log-check-row span-full">
                          <input type="checkbox" [(ngModel)]="treatAbrirRetornoAuto" name="treatAbrirRetornoAuto" />
                          <span>Abrir retorno de mercadoria automaticamente ao concluir tratativa</span>
                        </label>
                      </div>

                      <div class="log-actions-row">
                        <ion-button class="apex-btn-gradient" size="small" type="button" (click)="submitTreatOccurrence(oc)" [disabled]="busy()">
                          <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                          Aplicar Tratativa
                        </ion-button>
                      </div>
                    </div>
                  }
                } @else {
                  <apex-empty-state
                    icon="alert-circle-outline"
                    title="Selecione uma ocorrência"
                    description="Escolha uma ocorrência na lista ao lado para visualizar detalhes e aplicar tratativa."
                  />
                }
              </ion-card-content>
            </ion-card>
          </div>
        }

        @if (activeTab() === 'RETURNS') {
          <section class="log-filter-bar" aria-label="Filtros de conferência de retornos">
            <label class="apex-field">
              <span>Status do Retorno</span>
              <select [(ngModel)]="retFilterStatus" name="retFilterStatus">
                <option value="">Todos</option>
                <option value="AGUARDANDO_CONFERENCIA">Aguardando Conferência</option>
                <option value="EM_CONFERENCIA">Em Conferência</option>
                <option value="CONCLUIDO">Concluído</option>
                <option value="CANCELADO">Cancelado</option>
              </select>
            </label>
            <label class="apex-field">
              <span>Carga ID</span>
              <input type="number" [(ngModel)]="retFilterCargaId" name="retFilterCargaId" placeholder="Todas" />
            </label>
            <label class="apex-field">
              <span>Ordem ID</span>
              <input type="number" [(ngModel)]="retFilterOrdemId" name="retFilterOrdemId" placeholder="Todas" />
            </label>
            <label class="apex-field">
              <span>Data Início</span>
              <input type="date" [(ngModel)]="retFilterDataInicio" name="retFilterDataInicio" />
            </label>
            <label class="apex-field">
              <span>Data Fim</span>
              <input type="date" [(ngModel)]="retFilterDataFim" name="retFilterDataFim" />
            </label>
            <div class="log-actions-row">
              <ion-button size="small" fill="outline" type="button" (click)="filterPendingReturns()">Pendentes</ion-button>
              <ion-button size="small" class="apex-btn-gradient" type="button" (click)="searchReturns()">
                <ion-icon slot="start" name="search-outline" aria-hidden="true"></ion-icon>
                Filtrar
              </ion-button>
              @if (canConferenceReturn()) {
                <ion-button size="small" fill="outline" type="button" (click)="toggleOpenReturn()">
                  <ion-icon slot="start" [name]="showOpenReturn() ? 'close-outline' : 'add-outline'" aria-hidden="true"></ion-icon>
                  {{ showOpenReturn() ? 'Fechar' : 'Abrir Retorno' }}
                </ion-button>
              }
            </div>
          </section>

          @if (showOpenReturn() && canConferenceReturn()) {
            <ion-card>
              <ion-card-content class="log-card-pad">
                <h2 class="l5-section-title">Abrir Retorno de Mercadoria</h2>
                <div class="log-form-grid">
                  <label class="apex-field">
                    <span>Carga / Romaneio *</span>
                    <select [(ngModel)]="openRetCargaId" name="openRetCargaId">
                      <option [ngValue]="null">Selecione a carga...</option>
                      @for (c of cargas(); track c.id) {
                        <option [ngValue]="c.id">{{ c.numeroRomaneio }} · {{ cargaStatusLabel(c.status) }}</option>
                      }
                    </select>
                  </label>
                  <label class="apex-field">
                    <span>Ordem de Entrega (Opcional)</span>
                    <select [(ngModel)]="openRetOrdemId" name="openRetOrdemId">
                      <option [ngValue]="null">Sem ordem específica (informar itens)</option>
                      @for (ord of ordens(); track ord.id) {
                        <option [ngValue]="ord.id">{{ ord.numeroOrdem }} · {{ ord.clienteNome || ord.destinatarioNome || '' }}</option>
                      }
                    </select>
                  </label>
                  <label class="apex-field">
                    <span>Ocorrência Vinculada (Opcional)</span>
                    <input type="number" [(ngModel)]="openRetOcorrenciaId" name="openRetOcorrenciaId" placeholder="ID da ocorrência" />
                  </label>
                  <label class="apex-field">
                    <span>Observações</span>
                    <input type="text" [(ngModel)]="openRetObservacoes" name="openRetObservacoes" placeholder="Motivo do retorno ao CD" />
                  </label>
                </div>

                @if (!openRetOrdemId) {
                  <div class="log-subpanel">
                    <div class="log-row-head">
                      <strong>Itens Retornados Manualmente (obrigatório sem Ordem vinculada)</strong>
                      <ion-button size="small" fill="outline" type="button" (click)="addManualReturnItem()">
                        <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                        Adicionar Item
                      </ion-button>
                    </div>
                    @for (it of openRetManualItens(); track $index; let idx = $index) {
                      <div class="log-form-grid">
                        <label class="apex-field">
                          <span>Produto ID *</span>
                          <input type="number" [(ngModel)]="it.produtoId" [name]="'manRetProd_' + idx" />
                        </label>
                        <label class="apex-field">
                          <span>Qtd Retornada *</span>
                          <input type="number" min="0.0001" step="0.01" [(ngModel)]="it.quantidadeRetornada" [name]="'manRetQty_' + idx" />
                        </label>
                      </div>
                    }
                  </div>
                }

                <div class="log-actions-row">
                  <ion-button fill="outline" type="button" (click)="showOpenReturn.set(false)">Cancelar</ion-button>
                  <ion-button class="apex-btn-gradient" type="button" (click)="submitOpenReturn()" [disabled]="busy()">
                    <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
                    Abrir Retorno
                  </ion-button>
                </div>
              </ion-card-content>
            </ion-card>
          }

          <div class="log-grid-2">
            <ion-card>
              <ion-card-content class="log-card-pad">
                <h2 class="l5-section-title">Retornos para Triagem Física</h2>

                @if (loadingReturns()) {
                  <apex-skeleton height="240px" radius="var(--apex-radius-md)" />
                } @else if (returnsPage().content.length === 0) {
                  <apex-empty-state
                    icon="return-down-back-outline"
                    title="Nenhum retorno localizado"
                    description="Nenhum retorno pendente ou concluído corresponde aos filtros."
                  />
                } @else {
                  @for (ret of returnsPage().content; track ret.id ?? ret.cargaId) {
                    <button
                      type="button"
                      class="log-lote-row"
                      [class.is-selected]="selectedReturn()?.id === ret.id"
                      (click)="selectReturn(ret)"
                    >
                      <div class="log-row-head">
                        <strong>Retorno #{{ ret.id }} · {{ ret.numeroRomaneio || ('Carga #' + ret.cargaId) }}</strong>
                        <apex-status-badge [tone]="statusRetornoTone(ret.status)">
                          {{ statusRetornoLabel(ret.status) }}
                        </apex-status-badge>
                      </div>
                      <div class="log-chip-list">
                        @if (ret.statusCarga) {
                          <apex-status-badge [tone]="cargaStatusTone(ret.statusCarga)">
                            Carga: {{ cargaStatusLabel(ret.statusCarga) }}
                          </apex-status-badge>
                        }
                        @if (ret.numeroOrdem) {
                          <span class="apex-pill">Ordem {{ ret.numeroOrdem }}</span>
                        }
                        <span class="apex-pill">{{ ret.itens.length }} item(ns)</span>
                        @if (ret.pendenciaFinanceiraIndicada) {
                          <span class="apex-pill apex-pill--warning">Pendência Financeira</span>
                        }
                      </div>
                    </button>
                  }

                  <apex-pagination
                    [page]="returnsPage().number + 1"
                    [totalItems]="returnsPage().totalElements"
                    [pageSize]="returnsPage().size"
                    (pageChange)="onReturnPageChange($event - 1)"
                  />
                }
              </ion-card-content>
            </ion-card>

            <ion-card>
              <ion-card-content class="log-card-pad">
                @if (selectedReturn(); as ret) {
                  <div class="log-row-head">
                    <h2 class="l5-section-title">Triagem do Retorno #{{ ret.id }}</h2>
                    <div class="log-chip-list">
                      <apex-status-badge [tone]="statusRetornoTone(ret.status)">
                        {{ statusRetornoLabel(ret.status) }}
                      </apex-status-badge>
                      @if (ret.statusCarga) {
                        <apex-status-badge [tone]="cargaStatusTone(ret.statusCarga)">
                          {{ cargaStatusLabel(ret.statusCarga) }}
                        </apex-status-badge>
                      }
                    </div>
                  </div>

                  <div class="log-subpanel">
                    <div><strong>Carga:</strong> {{ ret.numeroRomaneio || ('#' + ret.cargaId) }} @if (ret.cargaEncerrada) { (Encerrada) }</div>
                    @if (ret.numeroOrdem) {
                      <div><strong>Ordem:</strong> {{ ret.numeroOrdem }}</div>
                    }
                    @if (ret.conferidoEm) {
                      <div><strong>Conferido em:</strong> {{ formatDateTimeBr(ret.conferidoEm) }}</div>
                    }
                    @if (ret.observacoes) {
                      <div><strong>Observações:</strong> {{ ret.observacoes }}</div>
                    }
                  </div>

                  @if (hasFinancialPendingWarning()) {
                    <div class="log-banner-warn" role="alert">
                      <ion-icon name="cash-outline" aria-hidden="true"></ion-icon>
                      <span>
                        <strong>Pendência financeira sem estorno automático:</strong>
                        Devolução ao estoque vendável (DEVOLVER_ESTOQUE) registra apenas reentrada física controlada; créditos ou estornos devem ser tratados no módulo financeiro autorizado.
                      </span>
                    </div>
                  }

                  @if (ret.status === 'CONCLUIDO' || ret.status === 'CANCELADO') {
                    <div class="log-subpanel">
                      <strong>Itens Triados ({{ ret.itens.length }})</strong>
                      @for (item of ret.itens; track item.id) {
                        <div class="log-item-card">
                          <div class="log-row-head">
                            <strong>{{ item.descricaoProduto }}</strong>
                            <span>Qtd: {{ formatQty(item.quantidadeRetornada) }}</span>
                          </div>
                          <div class="log-chip-list">
                            <span class="apex-pill">{{ condicaoFisicaRetornoLabel(item.condicaoFisica) }}</span>
                            <span class="apex-pill apex-pill--info">{{ acaoDestinoRetornoLabel(item.acaoDestino) }}</span>
                            @if (item.pendenciaFinanceiraIndicada) {
                              <apex-status-badge tone="warning">Sem Estorno Automático</apex-status-badge>
                            }
                          </div>
                          @if (item.observacao) {
                            <small class="log-muted">{{ item.observacao }}</small>
                          }
                        </div>
                      }
                    </div>
                  } @else if (canConferenceReturn()) {
                    <div class="log-subpanel">
                      <strong>Classificação Física Item a Item</strong>
                      @for (draft of triageDrafts(); track draft.retornoItemId) {
                        <div class="log-item-card">
                          <div class="log-row-head">
                            <strong>{{ draft.descricaoProduto }}</strong>
                            <span>Qtd Retornada: <strong>{{ formatQty(draft.quantidadeRetornada) }}</strong></span>
                          </div>
                          <div class="l5-triage-grid">
                            <label class="apex-field">
                              <span>Condição Física *</span>
                              <select
                                [ngModel]="draft.condicaoFisica"
                                (ngModelChange)="onDraftCondicaoChange(draft, $event)"
                                [name]="'cond_' + draft.retornoItemId"
                              >
                                @for (opt of condicaoFisicaOptions; track opt.value) {
                                  <option [value]="opt.value">{{ opt.label }}</option>
                                }
                              </select>
                            </label>
                            <label class="apex-field">
                              <span>Ação de Destino *</span>
                              <select
                                [ngModel]="draft.acaoDestino"
                                (ngModelChange)="onDraftAcaoChange(draft, $event)"
                                [name]="'acao_' + draft.retornoItemId"
                              >
                                @for (opt of acaoDestinoOptions; track opt.value) {
                                  <option
                                    [value]="opt.value"
                                    [disabled]="opt.value === 'DEVOLVER_ESTOQUE' && (draft.condicaoFisica !== 'INTEGRO_COMERCIALIZAVEL' || !canAuthorizeReturnStock())"
                                  >
                                    {{ opt.label }}
                                  </option>
                                }
                              </select>
                            </label>
                          </div>
                          <label class="apex-field">
                            <span>Observação do Item</span>
                            <input
                              type="text"
                              [(ngModel)]="draft.observacao"
                              [name]="'obs_' + draft.retornoItemId"
                              placeholder="Detalhes da triagem física..."
                            />
                          </label>
                        </div>
                      }

                      @if (triageHasReagendar()) {
                        <label class="apex-field">
                          <span>Nova Data para Itens Reagendados</span>
                          <input type="date" [(ngModel)]="triageNovaDataReagendamento" name="triageNovaDataReagendamento" />
                        </label>
                      }

                      <label class="apex-field">
                        <span>Observações Gerais da Conferência</span>
                        <input type="text" [(ngModel)]="triageObservacoes" name="triageObservacoes" placeholder="Observações do conferente" />
                      </label>

                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="triageEncerrarCargaAuto" name="triageEncerrarCargaAuto" />
                        <span>Encerrar carga automaticamente se não houver outros retornos pendentes</span>
                      </label>

                      <div class="log-actions-row">
                        <ion-button class="apex-btn-gradient" type="button" (click)="submitConferirRetorno(ret)" [disabled]="busy()">
                          <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                          Concluir Conferência Física
                        </ion-button>
                      </div>
                    </div>
                  }

                  @if (canCloseLoad(ret)) {
                    <div class="log-actions-row">
                      <ion-button fill="outline" color="success" type="button" (click)="submitEncerrarCargaRetorno(ret.cargaId)" [disabled]="busy()">
                        <ion-icon slot="start" name="archive-outline" aria-hidden="true"></ion-icon>
                        Encerrar Carga
                      </ion-button>
                    </div>
                  }
                } @else {
                  <apex-empty-state
                    icon="archive-outline"
                    title="Selecione um retorno"
                    description="Escolha um retorno na lista para realizar a triagem física item a item ou encerrar a carga."
                  />
                }
              </ion-card-content>
            </ion-card>
          </div>
        }
      </main>
    </ion-content>
  `
})
export class LogisticsOccurrencesPage {
  private readonly api = inject(LogisticsApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  readonly session = inject(SessionService);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Ocorrências e Retornos' }
  ];

  readonly encaminhamentoOptions = ENCAMINHAMENTO_OCORRENCIA_OPTIONS;
  readonly tipoOcorrenciaOptions = TIPO_OCORRENCIA_OPTIONS;
  readonly condicaoFisicaOptions = CONDICAO_FISICA_RETORNO_OPTIONS;
  readonly acaoDestinoOptions = ACAO_DESTINO_RETORNO_OPTIONS;

  readonly activeTab = signal<OccurrencesTab>('OCCURRENCES');
  readonly busy = signal(false);
  readonly errorMessages = signal<string[]>([]);

  readonly loadingOccurrences = signal(false);
  readonly occurrencesPage = signal<PageResponse<OcorrenciaResponse>>({
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: 0,
    size: 20
  });
  readonly selectedOccurrence = signal<OcorrenciaResponse | null>(null);
  readonly showCreateOccurrence = signal(false);
  readonly uploadingEvidence = signal(false);
  readonly evidencePreviewUrl = signal<string | null>(null);

  readonly loadingReturns = signal(false);
  readonly returnsPage = signal<PageResponse<RetornoMercadoriaResponse>>({
    content: [],
    totalElements: 0,
    totalPages: 0,
    number: 0,
    size: 20
  });
  readonly selectedReturn = signal<RetornoMercadoriaResponse | null>(null);
  readonly showOpenReturn = signal(false);
  readonly triageDrafts = signal<TriageItemDraft[]>([]);

  readonly ordens = signal<OrdemEntregaResponse[]>([]);
  readonly cargas = signal<CargaResponse[]>([]);
  readonly motivos = signal<MotivoOcorrencia[]>([]);
  readonly janelas = signal<JanelaAtendimento[]>([]);

  // Filtros Ocorrencias
  occFilterStatus: StatusOcorrenciaLogistica | '' = '';
  occFilterEncaminhamento: EncaminhamentoOcorrencia | '' = '';
  occFilterTipoCodigo = '';
  occFilterDataInicio = '';
  occFilterDataFim = '';
  occFilterQ = '';

  // Form Criar Ocorrencia
  readonly newOccOrdemId = signal<number | null>(null);
  newOccCargaId: number | null = null;
  newOccVendaId: number | null = null;
  readonly newOccMotivoId = signal<number | null>(null);
  newOccTipoCodigo = 'CLIENTE_AUSENTE';
  newOccEncaminhamento: EncaminhamentoOcorrencia = 'REAGENDAR';
  newOccNovaData = '';
  newOccNovaJanelaId: number | null = null;
  newOccDescricao = '';
  readonly newOccEvidenciaId = signal<number | null>(null);
  readonly newOccOrdemItens = signal<OrdemItemSelectionDraft[]>([]);

  // Form Tratar Ocorrencia
  treatStatus: StatusOcorrenciaLogistica = 'RESOLVIDA';
  treatEncaminhamento: EncaminhamentoOcorrencia | '' = '';
  treatNovaData = '';
  treatNovaJanelaId: number | null = null;
  treatObservacao = '';
  treatAbrirRetornoAuto = false;

  // Filtros Retornos
  retFilterStatus: StatusRetornoMercadoria | '' = '';
  retFilterCargaId: number | null = null;
  retFilterOrdemId: number | null = null;
  retFilterDataInicio = '';
  retFilterDataFim = '';

  // Form Abrir Retorno
  openRetCargaId: number | null = null;
  openRetOrdemId: number | null = null;
  openRetOcorrenciaId: number | null = null;
  openRetObservacoes = '';
  readonly openRetManualItens = signal<RetornoItemInput[]>([{ produtoId: 0, quantidadeRetornada: 1, observacao: '' }]);

  // Form Conferencia Retorno
  triageNovaDataReagendamento = '';
  triageObservacoes = '';
  triageEncerrarCargaAuto = true;

  readonly canManageOccurrence = computed(() => this.session.hasAnyRole(LOGISTICS_OCCURRENCE_MANAGE_ROLES));
  readonly canCancelOrder = computed(() => this.session.hasAnyRole(LOGISTICS_CANCEL_ROLES));
  readonly canConferenceReturn = computed(() => this.session.hasAnyRole(LOGISTICS_CONFERENCE_RETURN_ROLES));
  readonly canAuthorizeReturnStock = computed(() => this.session.hasAnyRole(LOGISTICS_RETURN_STOCK_AUTH_ROLES));
  readonly canCloseLoadReturn = computed(() => this.session.hasAnyRole(LOGISTICS_OCCURRENCE_MANAGE_ROLES));

  readonly selectedMotivoExigeFoto = computed(() => {
    const id = this.newOccMotivoId();
    if (!id) return false;
    return Boolean(this.motivos().find((m) => m.id === id)?.exigeFoto);
  });

  readonly triageHasReagendar = computed(() =>
    this.triageDrafts().some((d) => d.acaoDestino === 'REAGENDAR')
  );

  readonly hasFinancialPendingWarning = computed(() => {
    const ret = this.selectedReturn();
    if (ret?.pendenciaFinanceiraIndicada) return true;
    return this.triageDrafts().some((d) => d.acaoDestino === 'DEVOLVER_ESTOQUE');
  });

  constructor() {
    this.destroyRef.onDestroy(() => this.clearEvidencePreview());

    const tabParam = this.route.snapshot.queryParamMap.get('tab');
    if (tabParam === 'RETURNS') {
      this.activeTab.set('RETURNS');
    }

    this.loadCatalogs();
    this.loadOccurrences(0);
    this.loadReturns(0);
  }

  selectTab(tab: OccurrencesTab): void {
    this.activeTab.set(tab);
    this.errorMessages.set([]);
  }

  refreshActiveTab(): void {
    if (this.activeTab() === 'OCCURRENCES') {
      this.loadOccurrences(this.occurrencesPage().number);
    } else {
      this.loadReturns(this.returnsPage().number);
    }
  }

  loadCatalogs(): void {
    this.api.listarOrdensEntrega({ size: 100 }).pipe(catchError(() => of(null))).subscribe((res) => {
      if (res) this.ordens.set(res.content);
    });
    this.api.listarCargas({ size: 100 }).pipe(catchError(() => of(null))).subscribe((res) => {
      if (res) this.cargas.set(res.content);
    });
    this.api.listMotivosOcorrencia().pipe(catchError(() => of([]))).subscribe((res) => this.motivos.set(res));
    this.api.listJanelas().pipe(catchError(() => of([]))).subscribe((res) => this.janelas.set(res));
  }

  searchOccurrences(): void {
    this.loadOccurrences(0);
  }

  clearOccurrenceFilters(): void {
    this.occFilterStatus = '';
    this.occFilterEncaminhamento = '';
    this.occFilterTipoCodigo = '';
    this.occFilterDataInicio = '';
    this.occFilterDataFim = '';
    this.occFilterQ = '';
    this.loadOccurrences(0);
  }

  onOccurrencePageChange(page: number): void {
    this.loadOccurrences(page);
  }

  loadOccurrences(page = 0): void {
    this.loadingOccurrences.set(true);
    this.api
      .listarOcorrencias({
        status: this.occFilterStatus,
        encaminhamento: this.occFilterEncaminhamento,
        tipoCodigo: this.occFilterTipoCodigo || undefined,
        dataInicio: this.occFilterDataInicio || undefined,
        dataFim: this.occFilterDataFim || undefined,
        q: this.occFilterQ || undefined,
        page,
        size: 20
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível carregar as ocorrências logísticas.').message]);
          return of(null);
        }),
        finalize(() => this.loadingOccurrences.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.occurrencesPage.set(res);
          const currentId = this.selectedOccurrence()?.id;
          if (currentId) {
            const refreshed = res.content.find((item) => item.id === currentId);
            if (refreshed) this.selectedOccurrence.set(refreshed);
          }
        }
      });
  }

  selectOccurrence(oc: OcorrenciaResponse): void {
    this.selectedOccurrence.set(oc);
    this.clearEvidencePreview();
    this.treatStatus = oc.status === 'ABERTA' ? 'EM_TRATAMENTO' : 'RESOLVIDA';
    this.treatEncaminhamento = '';
    this.treatNovaData = '';
    this.treatNovaJanelaId = null;
    this.treatObservacao = '';
    this.treatAbrirRetornoAuto = false;
  }

  toggleCreateOccurrence(): void {
    this.showCreateOccurrence.set(!this.showCreateOccurrence());
    this.errorMessages.set([]);
  }

  onSelectOrdemForOccurrence(ordemId: number | null): void {
    this.newOccOrdemId.set(ordemId);
    const ordem = this.ordens().find((o) => o.id === ordemId);
    if (!ordem) {
      this.newOccOrdemItens.set([]);
      return;
    }
    if (!this.newOccVendaId && ordem.vendaId) {
      this.newOccVendaId = ordem.vendaId;
    }
    this.newOccOrdemItens.set(
      (ordem.itens ?? []).map((it) => ({
        ordemEntregaItemId: it.id,
        produtoId: it.produtoId,
        descricaoProduto: it.descricaoProduto,
        maxQty: it.quantidadeProgramada,
        selected: false,
        quantidade: it.quantidadeProgramada,
        observacao: ''
      }))
    );
  }

  onSelectMotivo(motivoId: number | null): void {
    this.newOccMotivoId.set(motivoId);
    const motivo = this.motivos().find((m) => m.id === motivoId);
    if (motivo?.codigo) {
      this.newOccTipoCodigo = motivo.codigo;
    }
  }

  uploadOccurrenceEvidence(result: ApexPhotoCaptureResult): void {
    this.uploadingEvidence.set(true);
    this.errorMessages.set([]);
    this.api
      .uploadEvidenciaMultipart(
        result.blob,
        {
          tipoEvidencia: 'FOTO_OCORRENCIA',
          referenciaTipo: 'LogisticaOcorrencia',
          referenciaId: this.newOccOrdemId() ?? this.newOccCargaId ?? undefined
        },
        result.file?.name
      )
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha no upload da evidência fotográfica.').message]);
          return of(null);
        }),
        finalize(() => this.uploadingEvidence.set(false))
      )
      .subscribe((ev) => {
        if (ev) {
          this.newOccEvidenciaId.set(ev.id);
          this.toast.success(`Evidência #${ev.id} enviada.`);
        }
      });
  }

  loadEvidencePreview(evidenciaId: number): void {
    this.clearEvidencePreview();
    this.api
      .baixarEvidenciaConteudo(evidenciaId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível carregar a evidência.').message]);
          return of(null);
        })
      )
      .subscribe((blob) => {
        if (blob && typeof URL.createObjectURL === 'function') {
          this.evidencePreviewUrl.set(URL.createObjectURL(blob));
        }
      });
  }

  clearEvidencePreview(): void {
    const current = this.evidencePreviewUrl();
    if (current && typeof URL.revokeObjectURL === 'function') {
      URL.revokeObjectURL(current);
    }
    this.evidencePreviewUrl.set(null);
  }

  submitCreateOccurrence(): void {
    const errors: string[] = [];
    if (!this.newOccOrdemId() && !this.newOccCargaId && !this.newOccVendaId) {
      errors.push('Informe ao menos uma Ordem de Entrega, Carga ou Venda ID.');
    }
    if (!this.newOccDescricao.trim()) {
      errors.push('Informe a descrição detalhada da ocorrência.');
    }
    if (this.selectedMotivoExigeFoto() && !this.newOccEvidenciaId()) {
      errors.push('O motivo selecionado exige evidência fotográfica obrigatória.');
    }
    if (this.newOccEncaminhamento === 'CANCELAR_ORDEM' && !this.canCancelOrder()) {
      errors.push('Seu perfil não possui permissão LOGISTICS_CANCEL_AUTHORIZE para cancelar ordem.');
    }
    if (errors.length > 0) {
      this.errorMessages.set(errors);
      return;
    }

    const itens: OcorrenciaItemInput[] = this.newOccOrdemItens()
      .filter((it) => it.selected && it.quantidade > 0)
      .map((it) => ({
        ordemEntregaItemId: it.ordemEntregaItemId,
        produtoId: it.produtoId,
        quantidade: it.quantidade,
        observacao: it.observacao.trim() || null
      }));

    const payload: CriarOcorrenciaRequest = {
      ordemEntregaId: this.newOccOrdemId(),
      cargaId: this.newOccCargaId,
      vendaId: this.newOccVendaId,
      motivoId: this.newOccMotivoId(),
      tipoCodigo: this.newOccTipoCodigo,
      descricao: this.newOccDescricao.trim(),
      encaminhamento: this.newOccEncaminhamento,
      evidenciaId: this.newOccEvidenciaId(),
      ocorridoEm: toLocalDateTimeIso(),
      novaDataReagendamento: this.newOccEncaminhamento === 'REAGENDAR' ? (this.newOccNovaData || null) : null,
      novaJanelaId: this.newOccEncaminhamento === 'REAGENDAR' ? this.newOccNovaJanelaId : null,
      itens: itens.length > 0 ? itens : null
    };

    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .criarOcorrencia(payload)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao registrar ocorrência logística.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((created) => {
        if (created) {
          this.toast.success(`Ocorrência #${created.id} registrada com sucesso.`);
          this.showCreateOccurrence.set(false);
          this.resetCreateOccurrenceForm();
          this.selectedOccurrence.set(created);
          this.loadOccurrences(0);
          if (created.retornoGeradoId) {
            this.loadReturns(0);
          }
        }
      });
  }

  submitTreatOccurrence(oc: OcorrenciaResponse): void {
    if (!this.treatObservacao.trim()) {
      this.errorMessages.set(['Informe a observação da resolução para tratar a ocorrência.']);
      return;
    }
    const encAlvo = this.treatEncaminhamento || oc.encaminhamento;
    if (encAlvo === 'CANCELAR_ORDEM' && !this.canCancelOrder()) {
      this.errorMessages.set(['Seu perfil não possui permissão para cancelar ordem de entrega.']);
      return;
    }

    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .tratarOcorrencia(oc.id, {
        novoStatus: this.treatStatus,
        encaminhamento: this.treatEncaminhamento || null,
        resolucaoObservacao: this.treatObservacao.trim(),
        novaDataReagendamento: encAlvo === 'REAGENDAR' ? (this.treatNovaData || null) : null,
        novaJanelaId: encAlvo === 'REAGENDAR' ? this.treatNovaJanelaId : null,
        abrirRetornoAutomatico: this.treatAbrirRetornoAuto
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao tratar ocorrência logística.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (updated) {
          this.toast.success(`Ocorrência #${updated.id} atualizada para ${statusOcorrenciaLabel(updated.status)}.`);
          this.selectedOccurrence.set(updated);
          this.loadOccurrences(this.occurrencesPage().number);
          if (updated.retornoGeradoId) {
            this.loadReturns(0);
          }
        }
      });
  }

  jumpToReturn(retornoId: number): void {
    this.activeTab.set('RETURNS');
    this.api
      .obterRetorno(retornoId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível carregar o retorno gerado.').message]);
          return of(null);
        })
      )
      .subscribe((ret) => {
        if (ret) {
          this.selectReturn(ret);
        }
      });
  }

  // --- Retornos & Triagem Fisica ---

  searchReturns(): void {
    this.loadReturns(0);
  }

  filterPendingReturns(): void {
    this.retFilterStatus = 'AGUARDANDO_CONFERENCIA';
    this.loadReturns(0);
  }

  onReturnPageChange(page: number): void {
    this.loadReturns(page);
  }

  loadReturns(page = 0): void {
    this.loadingReturns.set(true);
    this.api
      .listarRetornos({
        status: this.retFilterStatus,
        cargaId: this.retFilterCargaId,
        ordemEntregaId: this.retFilterOrdemId,
        dataInicio: this.retFilterDataInicio || undefined,
        dataFim: this.retFilterDataFim || undefined,
        page,
        size: 20
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível carregar os retornos de mercadoria.').message]);
          return of(null);
        }),
        finalize(() => this.loadingReturns.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.returnsPage.set(res);
          const currentId = this.selectedReturn()?.id;
          if (currentId) {
            const refreshed = res.content.find((r) => r.id === currentId);
            if (refreshed) this.selectReturn(refreshed);
          }
        }
      });
  }

  selectReturn(ret: RetornoMercadoriaResponse): void {
    this.selectedReturn.set(ret);
    this.triageNovaDataReagendamento = '';
    this.triageObservacoes = '';
    this.triageEncerrarCargaAuto = true;
    this.triageDrafts.set(
      (ret.itens ?? []).map((item) => ({
        retornoItemId: item.id,
        descricaoProduto: item.descricaoProduto,
        quantidadeRetornada: item.quantidadeRetornada,
        condicaoFisica: item.condicaoFisica ?? 'AGUARDANDO_AVALIACAO',
        acaoDestino: item.acaoDestino ?? 'AGUARDANDO_AVALIACAO',
        observacao: item.observacao ?? ''
      }))
    );
  }

  toggleOpenReturn(): void {
    this.showOpenReturn.set(!this.showOpenReturn());
    this.errorMessages.set([]);
  }

  addManualReturnItem(): void {
    this.openRetManualItens.update((list) => [
      ...list,
      { produtoId: 0, quantidadeRetornada: 1, observacao: '' }
    ]);
  }

  submitOpenReturn(): void {
    if (!this.openRetCargaId) {
      this.errorMessages.set(['Selecione a Carga / Romaneio para abrir o retorno.']);
      return;
    }
    const validManual = this.openRetManualItens().filter((it) => it.produtoId > 0 && it.quantidadeRetornada > 0);
    if (!this.openRetOrdemId && validManual.length === 0) {
      this.errorMessages.set(['Vincule uma Ordem de Entrega ou informe ao menos um item retornado válido.']);
      return;
    }

    const payload: AbrirRetornoRequest = {
      cargaId: this.openRetCargaId,
      ordemEntregaId: this.openRetOrdemId,
      ocorrenciaId: this.openRetOcorrenciaId,
      observacoes: this.openRetObservacoes.trim() || null,
      itens: !this.openRetOrdemId ? validManual : null
    };

    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .abrirRetorno(payload)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao abrir retorno de mercadoria.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((created) => {
        if (created) {
          this.toast.success(`Retorno #${created.id} aberto para conferência.`);
          this.showOpenReturn.set(false);
          this.openRetOrdemId = null;
          this.openRetOcorrenciaId = null;
          this.openRetObservacoes = '';
          this.selectReturn(created);
          this.loadReturns(0);
        }
      });
  }

  onDraftCondicaoChange(draft: TriageItemDraft, condicao: CondicaoFisicaRetorno): void {
    this.triageDrafts.update((list) =>
      list.map((row) => {
        if (row.retornoItemId !== draft.retornoItemId) return row;
        const resetDevolver =
          row.acaoDestino === 'DEVOLVER_ESTOQUE' && condicao !== 'INTEGRO_COMERCIALIZAVEL';
        return {
          ...row,
          condicaoFisica: condicao,
          acaoDestino: resetDevolver ? 'AGUARDANDO_AVALIACAO' : row.acaoDestino
        };
      })
    );
  }

  onDraftAcaoChange(draft: TriageItemDraft, acao: AcaoDestinoRetorno): void {
    this.triageDrafts.update((list) =>
      list.map((row) => (row.retornoItemId === draft.retornoItemId ? { ...row, acaoDestino: acao } : row))
    );
  }

  submitConferirRetorno(ret: RetornoMercadoriaResponse): void {
    if (!ret.id) return;
    const drafts = this.triageDrafts();
    const errors: string[] = [];

    for (const d of drafts) {
      if (d.acaoDestino === 'DEVOLVER_ESTOQUE' && d.condicaoFisica !== 'INTEGRO_COMERCIALIZAVEL') {
        errors.push(`Item "${d.descricaoProduto}": somente itens íntegros comercializáveis podem ser devolvidos ao estoque.`);
      }
      if (d.acaoDestino === 'DEVOLVER_ESTOQUE' && !this.canAuthorizeReturnStock()) {
        errors.push('Seu perfil não possui permissão para autorizar devolução ao estoque vendável.');
      }
    }
    if (errors.length > 0) {
      this.errorMessages.set(errors);
      return;
    }

    const itens: ConferirRetornoItemInput[] = drafts.map((d) => ({
      retornoItemId: d.retornoItemId,
      condicaoFisica: d.condicaoFisica,
      acaoDestino: d.acaoDestino,
      observacao: d.observacao.trim() || null
    }));

    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .conferirRetorno(ret.id, {
        itens,
        novaDataReagendamento: this.triageHasReagendar() ? (this.triageNovaDataReagendamento || null) : null,
        observacoes: this.triageObservacoes.trim() || null,
        encerrarCargaSeConcluido: this.triageEncerrarCargaAuto
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao concluir conferência física do retorno.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (updated) {
          this.toast.success(
            updated.cargaEncerrada
              ? `Triagem do retorno #${updated.id} concluída e carga encerrada.`
              : `Triagem física do retorno #${updated.id} concluída.`
          );
          this.selectReturn(updated);
          this.loadReturns(this.returnsPage().number);
        }
      });
  }

  canCloseLoad(ret: RetornoMercadoriaResponse): boolean {
    return (
      this.canCloseLoadReturn() &&
      !ret.cargaEncerrada &&
      ret.statusCarga === 'EM_CONFERENCIA_RETORNO'
    );
  }

  submitEncerrarCargaRetorno(cargaId: number): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .encerrarCargaRetorno(cargaId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível encerrar a carga.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.toast.success(`Carga #${cargaId} encerrada após conferência de retorno.`);
          this.selectReturn(res);
          this.loadReturns(this.returnsPage().number);
        }
      });
  }

  openTracking(ordemId: number): void {
    void this.router.navigate(['/logistics/tracking'], { queryParams: { ordemId } });
  }

  goTo(path: string): void {
    void this.router.navigate([path]);
  }

  formatDateBr(val?: string | null): string {
    return formatDateBr(val);
  }

  formatDateTimeBr(val?: string | null): string {
    return formatDateTimeBr(val);
  }

  formatQty(val?: number | null): string {
    return formatQuantity(val);
  }

  statusOcorrenciaLabel = statusOcorrenciaLabel;
  statusOcorrenciaTone = statusOcorrenciaTone;
  encaminhamentoOcorrenciaLabel = encaminhamentoOcorrenciaLabel;
  tipoOcorrenciaLabel = tipoOcorrenciaLabel;
  statusRetornoLabel = statusRetornoLabel;
  statusRetornoTone = statusRetornoTone;
  condicaoFisicaRetornoLabel = condicaoFisicaRetornoLabel;
  acaoDestinoRetornoLabel = acaoDestinoRetornoLabel;
  cargaStatusLabel = cargaStatusLabel;
  cargaStatusTone = cargaStatusTone;

  private resetCreateOccurrenceForm(): void {
    this.newOccOrdemId.set(null);
    this.newOccCargaId = null;
    this.newOccVendaId = null;
    this.newOccMotivoId.set(null);
    this.newOccTipoCodigo = 'CLIENTE_AUSENTE';
    this.newOccEncaminhamento = 'REAGENDAR';
    this.newOccNovaData = '';
    this.newOccNovaJanelaId = null;
    this.newOccDescricao = '';
    this.newOccEvidenciaId.set(null);
    this.newOccOrdemItens.set([]);
  }
}
