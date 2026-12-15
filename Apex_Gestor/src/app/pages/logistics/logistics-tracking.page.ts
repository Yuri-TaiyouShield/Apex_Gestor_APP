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
import { formatDateBr, formatDateTimeBr } from '../../core/formatters';
import {
  NotificacaoLogisticaCanal,
  NotificacaoLogisticaEventoTipo,
  NotificacaoOutboxResponse,
  NotificacaoOutboxStatus,
  OrdemEntregaResponse,
  OrdemEntregaStatus,
  TimelineOrdemResponse
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexDeliveryTimelineComponent,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import {
  LOGISTICS_DRIVER_ROLES,
  LOGISTICS_POD_REGISTER_ROLES,
  notificacaoCanalLabel,
  notificacaoEventoLabel,
  notificacaoStatusLabel,
  notificacaoStatusTone,
  ordemEntregaStatusLabel,
  ordemEntregaStatusTone,
  tipoEntregaPodLabel,
  tipoEntregaPodTone
} from './logistics.constants';

type TrackingTab = 'TRACKING' | 'NOTIFICATIONS';

interface EvidencePreviewState {
  url: string | null;
  loading: boolean;
  error: string | null;
}

@Component({
  selector: 'app-logistics-tracking',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexDeliveryTimelineComponent,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./logistics-shared.css', './logistics-lote4.css'],
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 4"
          title="Acompanhamento de Entregas"
          subtitle="Consulte a linha do tempo cronológica, comprovantes de entrega (POD) com evidências seguras LGPD, avaliações de qualidade e a trilha de notificações outbox."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          @if (canOpenDriverPanel()) {
            <ion-button fill="outline" type="button" (click)="goToDriverPanel()">
              <ion-icon slot="start" name="navigate-outline" aria-hidden="true"></ion-icon>
              Painel do Motorista
            </ion-button>
          }
          <ion-button fill="outline" type="button" (click)="refreshActiveTab()" [disabled]="loadingOrders() || loadingNotifications()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <nav class="log-tabs" role="tablist" aria-label="Abas de acompanhamento logístico">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="activeTab() === 'TRACKING'"
            [attr.aria-selected]="activeTab() === 'TRACKING'"
            (click)="selectTab('TRACKING')"
          >
            <ion-icon name="time-outline" aria-hidden="true"></ion-icon>
            Timeline &amp; POD
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="activeTab() === 'NOTIFICATIONS'"
            [attr.aria-selected]="activeTab() === 'NOTIFICATIONS'"
            (click)="selectTab('NOTIFICATIONS')"
          >
            <ion-icon name="notifications-outline" aria-hidden="true"></ion-icon>
            Notificações Outbox
          </button>
        </nav>

        @if (activeTab() === 'TRACKING') {
          <nav class="log-tabs" role="tablist" aria-label="Filtro rápido por status da ordem">
            @for (tab of statusTabs; track tab.value) {
              <button
                type="button"
                role="tab"
                class="log-tab-btn"
                [class.is-active]="filterStatus === tab.value"
                [attr.aria-selected]="filterStatus === tab.value"
                (click)="selectStatusFilter(tab.value)"
              >
                {{ tab.label }}
              </button>
            }
          </nav>

          <section class="log-filter-bar" aria-label="Busca de ordens de entrega">
            <label class="apex-field">
              <span>Buscar Ordem / Cliente / Destinatário</span>
              <input
                type="text"
                [(ngModel)]="filterQ"
                (keyup.enter)="loadOrders()"
                placeholder="OE-0001, cliente, endereço..."
              />
            </label>
            <div class="log-actions-row">
              <ion-button size="small" type="button" (click)="loadOrders()">
                <ion-icon slot="start" name="search-outline" aria-hidden="true"></ion-icon>
                Buscar
              </ion-button>
            </div>
          </section>

          @if (loadingOrders()) {
            <apex-skeleton height="220px" />
          } @else if (orders().length === 0) {
            <apex-empty-state
              icon="time-outline"
              title="Nenhuma ordem encontrada"
              description="Ajuste o status ou o termo de busca para acompanhar as entregas da filial."
            />
          } @else {
            <section class="log-grid-2">
              <ion-card>
                <ion-card-content class="log-card-pad">
                  <div class="log-row-head">
                    <strong>Ordens de Entrega ({{ orders().length }})</strong>
                  </div>

                  @for (ordem of orders(); track ordem.id) {
                    <button
                      type="button"
                      class="log-lote-row"
                      [class.is-selected]="selectedOrdemId() === ordem.id"
                      (click)="selectOrder(ordem.id)"
                    >
                      <div class="log-row-head">
                        <strong>{{ ordem.numeroOrdem }}</strong>
                        <apex-status-badge [tone]="ordemEntregaStatusTone(ordem.status)">
                          {{ ordemEntregaStatusLabel(ordem.status) }}
                        </apex-status-badge>
                      </div>
                      <span class="log-muted">
                        {{ ordem.clienteNome || 'Cliente' }}
                        @if (ordem.destinatarioNome) { · Rec.: {{ ordem.destinatarioNome }} }
                      </span>
                      <span class="log-muted">
                        {{ ordem.enderecoEntregaResumo || 'Endereço não informado' }}
                        @if (ordem.dataProgramada) { · {{ formatDateBr(ordem.dataProgramada) }} }
                      </span>
                    </button>
                  }
                </ion-card-content>
              </ion-card>

              @if (loadingTimeline()) {
                <apex-skeleton height="320px" />
              } @else if (timeline(); as tl) {
                <ion-card>
                  <ion-card-content class="log-card-pad">
                    <div class="log-row-head">
                      <div>
                        <strong>{{ tl.numeroOrdem }} · {{ tl.clienteNome || 'Cliente' }}</strong>
                        <p class="log-muted">
                          Destinatário: {{ tl.destinatarioNome || '-' }}
                          @if (tl.destinatarioTelefone) { · Tel.: {{ tl.destinatarioTelefone }} }
                        </p>
                        <p class="log-muted">
                          {{ tl.enderecoEntregaResumo || 'Endereço não informado' }}
                          @if (tl.dataProgramada) { · Programada: {{ formatDateBr(tl.dataProgramada) }} }
                        </p>
                      </div>
                      <apex-status-badge [tone]="ordemEntregaStatusTone(tl.statusAtual)">
                        {{ ordemEntregaStatusLabel(tl.statusAtual) }}
                      </apex-status-badge>
                    </div>

                    <div class="log-actions-row">
                      @if (tl.numeroRomaneio) {
                        <span class="apex-pill apex-pill--info">Romaneio {{ tl.numeroRomaneio }}</span>
                      }
                      <ion-button
                        size="small"
                        fill="outline"
                        type="button"
                        (click)="toggleReverseTimeline()"
                      >
                        <ion-icon slot="start" name="swap-vertical-outline" aria-hidden="true"></ion-icon>
                        {{ reverseTimeline() ? 'Mais antigos primeiro' : 'Mais recentes primeiro' }}
                      </ion-button>
                      <ion-button
                        size="small"
                        fill="outline"
                        type="button"
                        (click)="loadTimeline(tl.ordemEntregaId)"
                      >
                        <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
                        Recarregar
                      </ion-button>
                    </div>

                    <section class="log-subpanel" aria-label="Linha do tempo cronológica da entrega">
                      <strong>Linha do Tempo Cronológica ({{ tl.eventos.length }})</strong>
                      <apex-delivery-timeline
                        [events]="tl.eventos"
                        [reverseOrder]="reverseTimeline()"
                      />
                    </section>

                    <section class="log-subpanel" aria-label="Comprovantes de Entrega (POD) e Evidências">
                      <strong>Comprovantes de Entrega — POD ({{ tl.comprovantes.length }})</strong>
                      @if (tl.comprovantes.length === 0) {
                        <p class="log-muted">Nenhum comprovante de entrega registrado até o momento.</p>
                      } @else {
                        @for (pod of tl.comprovantes; track pod.id) {
                          <div class="log-item-card" [class.is-divergent]="pod.tipoEntrega === 'PARCIAL'">
                            <div class="log-row-head">
                              <div>
                                <strong>Recebedor: {{ pod.recebedorNome }}</strong>
                                @if (pod.recebedorDocumento) {
                                  <span class="log-muted"> · Doc.: {{ pod.recebedorDocumento }}</span>
                                }
                              </div>
                              <apex-status-badge [tone]="tipoEntregaPodTone(pod.tipoEntrega)">
                                {{ tipoEntregaPodLabel(pod.tipoEntrega) }}
                              </apex-status-badge>
                            </div>

                            <p class="log-muted">
                              Entregue em {{ formatDateTimeBr(pod.entregueEm) }}
                              @if (pod.latitude !== null && pod.latitude !== undefined && pod.longitude !== null && pod.longitude !== undefined) {
                                · GPS: {{ pod.latitude | number: '1.5-5' }}, {{ pod.longitude | number: '1.5-5' }}
                              }
                            </p>

                            @if (pod.observacoes) {
                              <p class="log-muted">Observações: {{ pod.observacoes }}</p>
                            }

                            @if (pod.requerConferenciaRetorno) {
                              <div class="log-banner-warn" role="status">
                                <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                                <span>Entrega parcial · Carga sinalizada para Conferência de Retorno.</span>
                              </div>
                            }

                            @if (pod.anonimizadoEm) {
                              <div class="log-banner-warn" role="status">
                                <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
                                <span>Dados pessoais anonimizados por retenção LGPD em {{ formatDateTimeBr(pod.anonimizadoEm) }}.</span>
                              </div>
                            }

                            @if (pod.itens.length > 0) {
                              <div class="log-rateio-box">
                                <strong>Itens Entregues ({{ pod.itens.length }})</strong>
                                @for (it of pod.itens; track it.id) {
                                  <div class="log-row-head">
                                    <span>{{ it.descricaoProduto }}</span>
                                    <span class="log-muted">
                                      Entregue: <strong>{{ it.quantidadeEntregue }}</strong> / {{ it.quantidadeProgramada }}
                                      @if (it.quantidadeNaoEntregue > 0) {
                                        · Não entregue: {{ it.quantidadeNaoEntregue }}
                                        @if (it.motivoNaoEntrega) { ({{ it.motivoNaoEntrega }}) }
                                      }
                                    </span>
                                  </div>
                                }
                              </div>
                            }

                            @if (pod.assinaturaEvidenciaId || pod.fotoEvidenciaId) {
                              <div class="l4-evidence-grid">
                                @if (pod.assinaturaEvidenciaId; as sigId) {
                                  <div class="l4-evidence-card">
                                    <div class="log-row-head">
                                      <strong>
                                        <ion-icon name="pencil-outline" aria-hidden="true"></ion-icon>
                                        Assinatura (#{{ sigId }})
                                      </strong>
                                      @if (!evidenceState(sigId)?.url) {
                                        <ion-button
                                          size="small"
                                          fill="outline"
                                          type="button"
                                          [disabled]="evidenceState(sigId)?.loading"
                                          (click)="loadEvidence(sigId)"
                                        >
                                          <ion-icon slot="start" name="eye-outline" aria-hidden="true"></ion-icon>
                                          {{ evidenceState(sigId)?.loading ? 'Carregando...' : 'Visualizar' }}
                                        </ion-button>
                                      } @else {
                                        <ion-button size="small" fill="clear" type="button" (click)="closeEvidence(sigId)">
                                          Ocultar
                                        </ion-button>
                                      }
                                    </div>
                                    @if (evidenceState(sigId)?.error; as err) {
                                      <p class="log-muted" role="alert">{{ err }}</p>
                                    }
                                    @if (evidenceState(sigId)?.url; as imgUrl) {
                                      <img
                                        [src]="imgUrl"
                                        [alt]="'Assinatura do recebedor da ordem ' + tl.numeroOrdem"
                                        class="l4-evidence-img"
                                      />
                                    }
                                  </div>
                                }

                                @if (pod.fotoEvidenciaId; as photoId) {
                                  <div class="l4-evidence-card">
                                    <div class="log-row-head">
                                      <strong>
                                        <ion-icon name="image-outline" aria-hidden="true"></ion-icon>
                                        Foto POD (#{{ photoId }})
                                      </strong>
                                      @if (!evidenceState(photoId)?.url) {
                                        <ion-button
                                          size="small"
                                          fill="outline"
                                          type="button"
                                          [disabled]="evidenceState(photoId)?.loading"
                                          (click)="loadEvidence(photoId)"
                                        >
                                          <ion-icon slot="start" name="eye-outline" aria-hidden="true"></ion-icon>
                                          {{ evidenceState(photoId)?.loading ? 'Carregando...' : 'Visualizar' }}
                                        </ion-button>
                                      } @else {
                                        <ion-button size="small" fill="clear" type="button" (click)="closeEvidence(photoId)">
                                          Ocultar
                                        </ion-button>
                                      }
                                    </div>
                                    @if (evidenceState(photoId)?.error; as err) {
                                      <p class="log-muted" role="alert">{{ err }}</p>
                                    }
                                    @if (evidenceState(photoId)?.url; as imgUrl) {
                                      <img
                                        [src]="imgUrl"
                                        [alt]="'Foto comprovante da ordem ' + tl.numeroOrdem"
                                        class="l4-evidence-img"
                                      />
                                    }
                                  </div>
                                }
                              </div>
                            }
                          </div>
                        }
                      }
                    </section>

                    <section class="log-subpanel" aria-label="Questionário de Qualidade Pós-Entrega">
                      <strong>Avaliações de Qualidade ({{ tl.questionarios.length }})</strong>
                      @if (tl.questionarios.length === 0) {
                        <p class="log-muted">Nenhum questionário de qualidade registrado para esta ordem.</p>
                      } @else {
                        @for (q of tl.questionarios; track q.id) {
                          <div class="log-item-card">
                            <div class="log-row-head">
                              <strong>Nota {{ q.notaGeral }}/5 · {{ q.respondidoPor || 'Cliente' }}</strong>
                              <span class="log-muted">{{ formatDateTimeBr(q.respondidoEm) }}</span>
                            </div>
                            <div class="log-chip-list">
                              <span class="apex-pill" [class.apex-pill--success]="q.pontualidadeOk" [class.apex-pill--danger]="!q.pontualidadeOk">
                                Pontualidade: {{ q.pontualidadeOk ? 'OK' : 'Não OK' }}
                              </span>
                              <span class="apex-pill" [class.apex-pill--success]="q.integridadeOk" [class.apex-pill--danger]="!q.integridadeOk">
                                Integridade: {{ q.integridadeOk ? 'OK' : 'Não OK' }}
                              </span>
                              <span class="apex-pill" [class.apex-pill--success]="q.atendimentoOk" [class.apex-pill--danger]="!q.atendimentoOk">
                                Atendimento: {{ q.atendimentoOk ? 'OK' : 'Não OK' }}
                              </span>
                            </div>
                            @if (q.comentario) {
                              <p class="log-muted">{{ q.comentario }}</p>
                            }
                          </div>
                        }
                      }

                      @if (canRegisterPod()) {
                        <div class="log-rateio-box">
                          <strong>Registrar Avaliação Pós-Entrega</strong>
                          <div class="l4-rating-row" role="radiogroup" aria-label="Nota geral de 1 a 5">
                            @for (star of starOptions; track star) {
                              <button
                                type="button"
                                role="radio"
                                class="l4-star-btn"
                                [class.is-active]="qualityNota >= star"
                                [attr.aria-checked]="qualityNota === star"
                                (click)="qualityNota = star"
                              >
                                <ion-icon [name]="qualityNota >= star ? 'star' : 'star-outline'" aria-hidden="true"></ion-icon>
                                {{ star }}
                              </button>
                            }
                          </div>

                          <div class="log-chip-list">
                            <label class="log-check-row">
                              <input type="checkbox" [(ngModel)]="qualityPontualidade" />
                              <span>Pontualidade OK</span>
                            </label>
                            <label class="log-check-row">
                              <input type="checkbox" [(ngModel)]="qualityIntegridade" />
                              <span>Integridade OK</span>
                            </label>
                            <label class="log-check-row">
                              <input type="checkbox" [(ngModel)]="qualityAtendimento" />
                              <span>Atendimento OK</span>
                            </label>
                          </div>

                          <div class="log-form-grid">
                            <label class="apex-field">
                              <span>Respondido por</span>
                              <input type="text" maxlength="120" [(ngModel)]="qualityRespondidoPor" placeholder="Nome do cliente / recebedor" />
                            </label>
                            <label class="apex-field">
                              <span>Comentário</span>
                              <input type="text" maxlength="500" [(ngModel)]="qualityComentario" placeholder="Opcional" />
                            </label>
                          </div>

                          <div class="log-actions-row">
                            <ion-button
                              size="small"
                              type="button"
                              [disabled]="submittingQuality()"
                              (click)="submitQuality(tl)"
                            >
                              <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                              Salvar Avaliação
                            </ion-button>
                          </div>
                        </div>
                      }
                    </section>
                  </ion-card-content>
                </ion-card>
              } @else {
                <apex-empty-state
                  icon="time-outline"
                  title="Selecione uma ordem"
                  description="Escolha uma ordem à esquerda para inspecionar a linha do tempo, comprovantes POD e avaliações."
                />
              }
            </section>
          }
        } @else {
          <section class="log-filter-bar" aria-label="Filtros do Outbox de Notificações">
            <label class="apex-field">
              <span>Evento</span>
              <select [(ngModel)]="notifEventoTipo" aria-label="Tipo de evento de notificação">
                <option value="">Todos</option>
                @for (opt of notifEventoOptions; track opt) {
                  <option [value]="opt">{{ notificacaoEventoLabel(opt) }}</option>
                }
              </select>
            </label>

            <label class="apex-field">
              <span>Canal</span>
              <select [(ngModel)]="notifCanal" aria-label="Canal de notificação">
                <option value="">Todos</option>
                @for (opt of notifCanalOptions; track opt) {
                  <option [value]="opt">{{ notificacaoCanalLabel(opt) }}</option>
                }
              </select>
            </label>

            <label class="apex-field">
              <span>Status</span>
              <select [(ngModel)]="notifStatus" aria-label="Status da notificação">
                <option value="">Todos</option>
                @for (opt of notifStatusOptions; track opt) {
                  <option [value]="opt">{{ notificacaoStatusLabel(opt) }}</option>
                }
              </select>
            </label>

            <label class="apex-field">
              <span>Referência ID</span>
              <input type="number" min="1" [(ngModel)]="notifReferenciaId" placeholder="Ex.: 101" />
            </label>

            <div class="log-actions-row">
              <ion-button size="small" type="button" (click)="loadNotifications(0)">
                <ion-icon slot="start" name="filter-outline" aria-hidden="true"></ion-icon>
                Filtrar
              </ion-button>
            </div>
          </section>

          @if (loadingNotifications()) {
            <apex-skeleton height="220px" />
          } @else if (notifications().length === 0) {
            <apex-empty-state
              icon="notifications-outline"
              title="Nenhuma notificação encontrada"
              description="As notificações disparadas pelo Transactional Outbox aparecerão aqui."
            />
          } @else {
            <ion-card>
              <ion-card-content class="log-card-pad">
                <div class="log-row-head">
                  <strong>Outbox de Notificações ({{ notifTotalElements() }})</strong>
                  <span class="log-muted">Página {{ notifPage() + 1 }} de {{ notifTotalPages() }}</span>
                </div>

                @for (n of notifications(); track n.id) {
                  <div class="l4-notif-card">
                    <div class="log-row-head">
                      <div class="log-chip-list">
                        <strong>{{ notificacaoEventoLabel(n.eventoTipo) }}</strong>
                        <span class="apex-pill apex-pill--info">{{ notificacaoCanalLabel(n.canal) }}</span>
                      </div>
                      <apex-status-badge [tone]="notificacaoStatusTone(n.status)">
                        {{ notificacaoStatusLabel(n.status) }}
                      </apex-status-badge>
                    </div>
                    <p class="log-muted">
                      {{ n.assunto || 'Notificação logística' }}
                      · Ref.: {{ n.referenciaTipo }} #{{ n.referenciaId }}
                      @if (n.destinatario) { · Dest.: {{ n.destinatario }} }
                    </p>
                    <p class="log-muted">
                      Criada: {{ formatDateTimeBr(n.criadoEm) }}
                      @if (n.enviadaEm) { · Enviada: {{ formatDateTimeBr(n.enviadaEm) }} }
                      · Tentativas: {{ n.tentativas }}
                    </p>
                    @if (n.ultimoErro) {
                      <p class="log-muted">Último erro: {{ n.ultimoErro }}</p>
                    }
                  </div>
                }

                @if (notifTotalPages() > 1) {
                  <div class="log-pager">
                    <ion-button
                      size="small"
                      fill="outline"
                      type="button"
                      [disabled]="notifPage() <= 0"
                      (click)="loadNotifications(notifPage() - 1)"
                    >
                      Anterior
                    </ion-button>
                    <span class="log-muted">Página {{ notifPage() + 1 }} / {{ notifTotalPages() }}</span>
                    <ion-button
                      size="small"
                      fill="outline"
                      type="button"
                      [disabled]="notifPage() + 1 >= notifTotalPages()"
                      (click)="loadNotifications(notifPage() + 1)"
                    >
                      Próxima
                    </ion-button>
                  </div>
                }
              </ion-card-content>
            </ion-card>
          }
        }
      </main>
    </ion-content>
  `
})
export class LogisticsTrackingPage {
  private readonly api = inject(LogisticsApiService);
  readonly session = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Acompanhamento de Entregas' }
  ];

  readonly statusTabs: ReadonlyArray<{ value: OrdemEntregaStatus | ''; label: string }> = [
    { value: '', label: 'Todas' },
    { value: 'EM_TRANSPORTE', label: 'Em Transporte' },
    { value: 'CHEGADA_DESTINO', label: 'Chegada Destino' },
    { value: 'ENTREGUE', label: 'Entregues' },
    { value: 'PARCIALMENTE_ENTREGUE', label: 'Parciais' },
    { value: 'EM_RETORNO', label: 'Em Retorno' },
    { value: 'CARREGADA', label: 'Carregadas' }
  ];

  readonly notifEventoOptions: readonly NotificacaoLogisticaEventoTipo[] = [
    'ENTREGA_AGENDADA',
    'AGENDAMENTO_ALTERADO',
    'ENTREGA_CONFIRMADA',
    'ENTREGA_EM_TRANSPORTE',
    'ENTREGA_CONCLUIDA',
    'ENTREGA_NAO_REALIZADA',
    'REAGENDAMENTO'
  ];

  readonly notifCanalOptions: readonly NotificacaoLogisticaCanal[] = ['IN_APP', 'EMAIL', 'WHATSAPP'];

  readonly notifStatusOptions: readonly NotificacaoOutboxStatus[] = [
    'PENDENTE',
    'ENVIADA',
    'FALHA',
    'DEAD_LETTER',
    'IGNORADA_SEM_INTEGRACAO'
  ];

  readonly starOptions = [1, 2, 3, 4, 5] as const;

  readonly formatDateBr = formatDateBr;
  readonly formatDateTimeBr = formatDateTimeBr;
  readonly ordemEntregaStatusLabel = ordemEntregaStatusLabel;
  readonly ordemEntregaStatusTone = ordemEntregaStatusTone;
  readonly tipoEntregaPodLabel = tipoEntregaPodLabel;
  readonly tipoEntregaPodTone = tipoEntregaPodTone;
  readonly notificacaoEventoLabel = notificacaoEventoLabel;
  readonly notificacaoCanalLabel = notificacaoCanalLabel;
  readonly notificacaoStatusLabel = notificacaoStatusLabel;
  readonly notificacaoStatusTone = notificacaoStatusTone;

  readonly activeTab = signal<TrackingTab>('TRACKING');
  readonly loadingOrders = signal(false);
  readonly loadingTimeline = signal(false);
  readonly loadingNotifications = signal(false);
  readonly submittingQuality = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly reverseTimeline = signal(false);

  readonly orders = signal<OrdemEntregaResponse[]>([]);
  readonly selectedOrdemId = signal<number | null>(null);
  readonly timeline = signal<TimelineOrdemResponse | null>(null);
  readonly evidencePreviews = signal<Record<number, EvidencePreviewState>>({});

  readonly notifications = signal<NotificacaoOutboxResponse[]>([]);
  readonly notifPage = signal(0);
  readonly notifTotalPages = signal(1);
  readonly notifTotalElements = signal(0);

  filterStatus: OrdemEntregaStatus | '' = '';
  filterQ = '';

  notifEventoTipo: NotificacaoLogisticaEventoTipo | '' = '';
  notifCanal: NotificacaoLogisticaCanal | '' = '';
  notifStatus: NotificacaoOutboxStatus | '' = '';
  notifReferenciaId: number | null = null;

  qualityNota = 5;
  qualityPontualidade = true;
  qualityIntegridade = true;
  qualityAtendimento = true;
  qualityRespondidoPor = '';
  qualityComentario = '';

  readonly canRegisterPod = computed(() => this.session.hasAnyRole(LOGISTICS_POD_REGISTER_ROLES));
  readonly canOpenDriverPanel = computed(() => this.session.hasAnyRole(LOGISTICS_DRIVER_ROLES));

  constructor() {
    this.destroyRef.onDestroy(() => this.revokeAllEvidenceUrls());

    const queryOrdemId = Number(this.route.snapshot.queryParamMap.get('ordemId'));
    const tabParam = this.route.snapshot.queryParamMap.get('tab');
    if (tabParam === 'notifications') {
      this.activeTab.set('NOTIFICATIONS');
      this.loadNotifications(0);
    } else {
      this.loadOrders(Number.isFinite(queryOrdemId) && queryOrdemId > 0 ? queryOrdemId : undefined);
    }
  }

  selectTab(tab: TrackingTab): void {
    this.activeTab.set(tab);
    this.errorMessages.set([]);
    if (tab === 'NOTIFICATIONS') {
      this.loadNotifications(0);
    } else if (this.orders().length === 0) {
      this.loadOrders();
    }
  }

  refreshActiveTab(): void {
    if (this.activeTab() === 'NOTIFICATIONS') {
      this.loadNotifications(this.notifPage());
    } else {
      this.loadOrders(this.selectedOrdemId() ?? undefined);
    }
  }

  selectStatusFilter(status: OrdemEntregaStatus | ''): void {
    this.filterStatus = status;
    this.loadOrders();
  }

  toggleReverseTimeline(): void {
    this.reverseTimeline.update((v) => !v);
  }

  loadOrders(autoSelectOrdemId?: number): void {
    this.loadingOrders.set(true);
    this.errorMessages.set([]);
    this.api
      .listarOrdensEntrega({
        status: this.filterStatus || undefined,
        q: this.filterQ.trim() || undefined,
        page: 0,
        size: 30
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar ordens de entrega.').message]);
          return of({ content: [], totalElements: 0, totalPages: 1, number: 0, size: 30 });
        }),
        finalize(() => this.loadingOrders.set(false))
      )
      .subscribe((res) => {
        this.orders.set(res.content);
        const targetId = autoSelectOrdemId ?? this.selectedOrdemId() ?? res.content[0]?.id ?? null;
        if (targetId != null) {
          this.selectOrder(targetId);
        } else {
          this.revokeAllEvidenceUrls();
          this.selectedOrdemId.set(null);
          this.timeline.set(null);
        }
      });
  }

  selectOrder(ordemId: number): void {
    if (this.selectedOrdemId() !== ordemId) {
      this.revokeAllEvidenceUrls();
    }
    this.selectedOrdemId.set(ordemId);
    this.loadTimeline(ordemId);
  }

  loadTimeline(ordemId: number): void {
    this.loadingTimeline.set(true);
    this.errorMessages.set([]);
    this.api
      .obterTimelineOrdem(ordemId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar timeline da ordem.').message]);
          return of(null);
        }),
        finalize(() => this.loadingTimeline.set(false))
      )
      .subscribe((tl) => {
        this.timeline.set(tl);
      });
  }

  evidenceState(evidenciaId: number): EvidencePreviewState | undefined {
    return this.evidencePreviews()[evidenciaId];
  }

  loadEvidence(evidenciaId: number): void {
    const current = this.evidencePreviews()[evidenciaId];
    if (current?.loading || current?.url) return;

    this.evidencePreviews.update((map) => ({
      ...map,
      [evidenciaId]: { url: null, loading: true, error: null }
    }));

    this.api
      .baixarEvidenciaConteudo(evidenciaId)
      .pipe(
        catchError((err: { status?: number }) => {
          const msg =
            err?.status === 410
              ? 'Evidência expurgada conforme política de retenção LGPD.'
              : parseApiError(err, 'Não foi possível carregar a evidência.').message;
          this.evidencePreviews.update((map) => ({
            ...map,
            [evidenciaId]: { url: null, loading: false, error: msg }
          }));
          return of(null);
        })
      )
      .subscribe((blob) => {
        if (!blob) return;
        const objectUrl = URL.createObjectURL(blob);
        this.evidencePreviews.update((map) => ({
          ...map,
          [evidenciaId]: { url: objectUrl, loading: false, error: null }
        }));
      });
  }

  closeEvidence(evidenciaId: number): void {
    const entry = this.evidencePreviews()[evidenciaId];
    if (entry?.url) {
      URL.revokeObjectURL(entry.url);
    }
    this.evidencePreviews.update((map) => {
      const next = { ...map };
      delete next[evidenciaId];
      return next;
    });
  }

  submitQuality(tl: TimelineOrdemResponse): void {
    this.submittingQuality.set(true);
    this.errorMessages.set([]);
    const latestPodId = tl.comprovantes[tl.comprovantes.length - 1]?.id ?? null;

    this.api
      .registrarQualidadeOrdem(tl.ordemEntregaId, {
        comprovanteId: latestPodId,
        notaGeral: this.qualityNota,
        pontualidadeOk: this.qualityPontualidade,
        integridadeOk: this.qualityIntegridade,
        atendimentoOk: this.qualityAtendimento,
        respondidoPor: this.qualityRespondidoPor.trim() || undefined,
        comentario: this.qualityComentario.trim() || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao registrar avaliação de qualidade.').message]);
          return of(null);
        }),
        finalize(() => this.submittingQuality.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.qualityComentario = '';
        this.qualityRespondidoPor = '';
        this.toast.success('Avaliação de qualidade registrada.');
        this.loadTimeline(tl.ordemEntregaId);
      });
  }

  loadNotifications(page = 0): void {
    this.loadingNotifications.set(true);
    this.errorMessages.set([]);
    this.api
      .listarNotificacoesLogistica({
        eventoTipo: this.notifEventoTipo || undefined,
        canal: this.notifCanal || undefined,
        status: this.notifStatus || undefined,
        referenciaId: this.notifReferenciaId ?? undefined,
        page,
        size: 20
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao consultar notificações outbox.').message]);
          return of({ content: [], totalElements: 0, totalPages: 1, number: 0, size: 20 });
        }),
        finalize(() => this.loadingNotifications.set(false))
      )
      .subscribe((res) => {
        this.notifications.set(res.content);
        this.notifPage.set(res.number ?? page);
        this.notifTotalPages.set(Math.max(1, res.totalPages ?? 1));
        this.notifTotalElements.set(res.totalElements ?? res.content.length);
      });
  }

  goToDriverPanel(): void {
    void this.router.navigate(['/logistics/driver']);
  }

  private revokeAllEvidenceUrls(): void {
    const previews = this.evidencePreviews();
    for (const entry of Object.values(previews)) {
      if (entry?.url) {
        URL.revokeObjectURL(entry.url);
      }
    }
    this.evidencePreviews.set({});
  }
}
