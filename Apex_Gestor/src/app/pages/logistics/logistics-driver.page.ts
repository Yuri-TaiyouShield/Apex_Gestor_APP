import { CommonModule } from '@angular/common';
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
import { catchError, finalize, firstValueFrom, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { formatDateBr, formatDateTimeBr } from '../../core/formatters';
import {
  MotoristaCargaResponse,
  MotoristaParadaResponse,
  PodItemRequest,
  RegistrarPodRequest,
  TipoEntregaPod,
  toLocalDateTimeIso
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexPhotoCaptureComponent,
  ApexPhotoCaptureResult,
  ApexSignaturePadComponent,
  ApexSignatureResult,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../../shared/ui';
import {
  LOGISTICS_LOAD_PLAN_ROLES,
  LOGISTICS_POD_REGISTER_ROLES,
  cargaStatusLabel,
  cargaStatusTone,
  ordemEntregaStatusLabel,
  ordemEntregaStatusTone,
  paradaStatusLabel,
  paradaStatusTone,
  tipoEntregaPodLabel,
  tipoEntregaPodTone
} from './logistics.constants';

interface GeoSample {
  latitude: number;
  longitude: number;
  precisaoM?: number;
}

interface PodItemDraft {
  ordemEntregaItemId: number;
  descricaoProduto: string;
  unidadeMedida: string;
  saldoPendente: number;
  quantidadeEntregue: number;
  motivoNaoEntrega: string;
}

interface StopPodDraft {
  ordemEntregaId: number;
  mode: TipoEntregaPod;
  recebedorNome: string;
  recebedorDocumento: string;
  observacoes: string;
  itens: PodItemDraft[];
  signature: ApexSignatureResult | null;
  uploadedSignatureId: number | null;
  photo: ApexPhotoCaptureResult | null;
  uploadedPhotoId: number | null;
  geo: GeoSample | null;
  geoStatus: string;
  includeQuality: boolean;
  notaGeral: number;
  pontualidadeOk: boolean;
  integridadeOk: boolean;
  atendimentoOk: boolean;
  comentarioQualidade: string;
  respondidoPor: string;
  clientEventId: string;
  idempotencyKey: string;
}

@Component({
  selector: 'app-logistics-driver',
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
    ApexKpiCardComponent,
    ApexPageHeaderComponent,
    ApexPhotoCaptureComponent,
    ApexSignaturePadComponent,
    ApexSkeletonComponent,
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./logistics-shared.css', './logistics-lote4.css'],
  template: `
    <ion-content>
      <main class="page l4-mobile-shell">
        <apex-page-header
          kicker="Logística e Entregas · Mobile Motorista"
          title="Painel do Motorista"
          subtitle="Execute sua rota em ordem FIFO, registre chegada ao destino, comprovante de entrega (POD) com assinatura e foto e qualidade pós-entrega."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" class="l4-touch-btn" (click)="goToTracking()">
            <ion-icon slot="start" name="time-outline" aria-hidden="true"></ion-icon>
            Acompanhamento
          </ion-button>
          <ion-button fill="outline" type="button" class="l4-touch-btn" (click)="loadMyCargas()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        @if (loading()) {
          <apex-skeleton height="220px" />
        } @else if (cargas().length === 0) {
          <apex-empty-state
            icon="navigate-outline"
            title="Nenhuma carga ativa atribuída"
            description="Cargas nos status Carregada, Em Trânsito ou Conferência de Retorno aparecerão aqui automaticamente."
          />
        } @else {
          @if (cargas().length > 1) {
            <section class="l4-load-strip" aria-label="Selecionar carga ativa">
              @for (c of cargas(); track c.cargaId) {
                <button
                  type="button"
                  class="log-lote-row"
                  [class.is-selected]="selectedCargaId() === c.cargaId"
                  (click)="selectCarga(c.cargaId)"
                >
                  <div class="log-row-head">
                    <strong>{{ c.numeroRomaneio }}</strong>
                    <apex-status-badge [tone]="cargaStatusTone(c.status)">
                      {{ cargaStatusLabel(c.status) }}
                    </apex-status-badge>
                  </div>
                  <span class="log-muted">
                    {{ c.veiculoPlaca || 'Sem placa' }} · {{ c.motoristaNome || 'Motorista' }}
                  </span>
                  <span class="log-muted">
                    Paradas: {{ c.paradasConcluidas }}/{{ c.totalParadas }}
                    @if (c.requerConferenciaRetorno) { · Conf. retorno }
                  </span>
                </button>
              }
            </section>
          }

          @if (selectedCarga(); as carga) {
            <section class="log-kpi-strip" aria-label="Indicadores da carga selecionada">
              <apex-kpi-card
                label="Romaneio"
                [value]="carga.numeroRomaneio"
                [hint]="(carga.veiculoPlaca || '-') + ' · ' + (carga.veiculoModelo || 'Veículo')"
                icon="car-outline"
              />
              <apex-kpi-card
                label="Paradas Concluídas"
                [value]="carga.paradasConcluidas + ' / ' + carga.totalParadas"
                [hint]="carga.paradasPendentes + ' pendente(s)'"
                icon="checkmark-done-outline"
              />
              <apex-kpi-card
                label="Status da Carga"
                [value]="cargaStatusLabel(carga.status)"
                [hint]="carga.dataProgramada ? formatDateBr(carga.dataProgramada) : 'Em operação'"
                icon="navigate-outline"
              />
            </section>

            @if (carga.requerConferenciaRetorno) {
              <div class="log-banner-warn" role="status">
                <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                <strong>
                  Carga em Conferência de Retorno: há entrega parcial ou mercadoria pendente de conferência física antes do encerramento.
                </strong>
              </div>
            }

            <section class="log-page" aria-label="Paradas da rota em ordem FIFO">
              @for (stop of sortedParadas(); track stop.ordemEntregaId) {
                <article
                  class="l4-stop-card"
                  [class.is-delivered]="stop.statusParada === 'ENTREGUE'"
                  [class.is-partial]="stop.statusParada === 'PARCIAL'"
                  [class.is-arrived]="stop.statusParada === 'CHEGADA'"
                >
                  <div class="log-row-head">
                    <div class="log-seq-pair">
                      <span class="log-seq-pill is-fifo">Parada #{{ stop.sequenciaEntregaFifo }}</span>
                      <strong>{{ stop.numeroOrdem }}</strong>
                    </div>
                    <div class="log-chip-list">
                      <apex-status-badge [tone]="paradaStatusTone(stop.statusParada)">
                        {{ paradaStatusLabel(stop.statusParada) }}
                      </apex-status-badge>
                      <apex-status-badge [tone]="ordemEntregaStatusTone(stop.statusOrdem)">
                        {{ ordemEntregaStatusLabel(stop.statusOrdem) }}
                      </apex-status-badge>
                      @if (stop.ultimoTipoEntrega) {
                        <apex-status-badge [tone]="tipoEntregaPodTone(stop.ultimoTipoEntrega)">
                          {{ tipoEntregaPodLabel(stop.ultimoTipoEntrega) }}
                        </apex-status-badge>
                      }
                    </div>
                  </div>

                  <div>
                    <strong>{{ stop.clienteNome || 'Cliente' }}</strong>
                    @if (stop.destinatarioNome) {
                      <p class="log-muted">Recebedor previsto: {{ stop.destinatarioNome }}</p>
                    }
                    <p class="log-muted">
                      <ion-icon name="location-outline" aria-hidden="true"></ion-icon>
                      {{ stop.enderecoResumo || 'Endereço não informado' }}
                    </p>
                    @if (stop.enderecoReferencia) {
                      <p class="log-muted">Referência: {{ stop.enderecoReferencia }}</p>
                    }
                    @if (stop.instrucoesAcesso) {
                      <p class="log-muted">Acesso: {{ stop.instrucoesAcesso }}</p>
                    }
                    @if (stop.destinatarioTelefone) {
                      <a class="l4-phone-link" [href]="'tel:' + sanitizeTel(stop.destinatarioTelefone)">
                        <ion-icon name="call-outline" aria-hidden="true"></ion-icon>
                        {{ stop.destinatarioTelefone }}
                      </a>
                    }
                  </div>

                  @if (stop.observacaoMotorista) {
                    <div class="log-banner-warn">
                      <ion-icon name="alert-circle-outline" aria-hidden="true"></ion-icon>
                      <span>{{ stop.observacaoMotorista }}</span>
                    </div>
                  }

                  <div class="log-chip-list">
                    <span class="apex-pill apex-pill--info">{{ stop.quantidadeVolumes }} volume(s)</span>
                    <span class="apex-pill apex-pill--info">{{ stop.pesoTotalKg | number: '1.1-2' }} kg</span>
                    @if (stop.horarioPrevisto) {
                      <span class="apex-pill apex-pill--info">Previsto: {{ stop.horarioPrevisto }}</span>
                    }
                    @if (stop.chegadaEm) {
                      <span class="apex-pill apex-pill--success">Chegada: {{ formatDateTimeBr(stop.chegadaEm) }}</span>
                    }
                    @if (stop.concluidaEm) {
                      <span class="apex-pill apex-pill--success">Concluída: {{ formatDateTimeBr(stop.concluidaEm) }}</span>
                    }
                  </div>

                  @if (stop.itens.length > 0) {
                    <div class="log-rateio-box">
                      <strong>Itens da Parada ({{ stop.itens.length }})</strong>
                      @for (it of stop.itens; track it.ordemEntregaItemId) {
                        <div class="log-row-head">
                          <span>
                            {{ it.descricaoProduto }}
                            @if (it.fragil) {
                              <span class="apex-pill apex-pill--warning">Frágil</span>
                            }
                          </span>
                          <span class="log-muted">
                            Carreg.: {{ it.quantidadeCarregada }} {{ it.unidadeMedida || '' }}
                            · Pendente: <strong>{{ it.saldoPendente }}</strong>
                          </span>
                        </div>
                      }
                    </div>
                  }

                  <div class="l4-stop-actions">
                    @if (canRegisterPod() && canMarkArrival(stop)) {
                      <ion-button
                        type="button"
                        color="secondary"
                        class="l4-touch-btn"
                        [disabled]="busy()"
                        (click)="registerArrival(stop)"
                      >
                        <ion-icon slot="start" name="location-outline" aria-hidden="true"></ion-icon>
                        Chegada ao Destino
                      </ion-button>
                    }

                    @if (canRegisterPod() && canRegisterPodForStop(stop)) {
                      <ion-button
                        type="button"
                        color="primary"
                        class="l4-touch-btn"
                        [disabled]="busy()"
                        (click)="togglePodForm(stop)"
                      >
                        <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                        {{ activePodDraft()?.ordemEntregaId === stop.ordemEntregaId ? 'Fechar POD' : 'Registrar Entrega (POD)' }}
                      </ion-button>
                    }

                    @if (canRegisterPod() && stop.possuiPod) {
                      <ion-button
                        type="button"
                        fill="outline"
                        color="warning"
                        class="l4-touch-btn"
                        [disabled]="busy()"
                        (click)="toggleQuickQuality(stop.ordemEntregaId)"
                      >
                        <ion-icon slot="start" name="star-outline" aria-hidden="true"></ion-icon>
                        Avaliar Qualidade
                      </ion-button>
                    }

                    <ion-button
                      type="button"
                      fill="outline"
                      class="l4-touch-btn"
                      (click)="goToOrderTimeline(stop.ordemEntregaId)"
                    >
                      <ion-icon slot="start" name="time-outline" aria-hidden="true"></ion-icon>
                      Timeline
                    </ion-button>
                  </div>

                  @if (activePodDraft(); as draft) {
                    @if (draft.ordemEntregaId === stop.ordemEntregaId) {
                      <section class="l4-pod-panel" aria-label="Formulário de Comprovante de Entrega POD">
                        <div class="log-row-head">
                          <strong>Comprovante de Entrega (POD) · {{ stop.numeroOrdem }}</strong>
                          <span class="apex-pill apex-pill--info">Idempotente</span>
                        </div>

                        <div class="l4-mode-grid" role="radiogroup" aria-label="Tipo de entrega POD">
                          <button
                            type="button"
                            role="radio"
                            class="l4-mode-btn"
                            [class.is-active]="draft.mode === 'INTEGRAL'"
                            [attr.aria-checked]="draft.mode === 'INTEGRAL'"
                            (click)="setPodMode('INTEGRAL')"
                          >
                            <ion-icon name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                            Entrega Integral
                          </button>
                          <button
                            type="button"
                            role="radio"
                            class="l4-mode-btn"
                            [class.is-active]="draft.mode === 'PARCIAL'"
                            [attr.aria-checked]="draft.mode === 'PARCIAL'"
                            (click)="setPodMode('PARCIAL')"
                          >
                            <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                            Entrega Parcial
                          </button>
                        </div>

                        <div class="log-form-grid">
                          <label class="apex-field">
                            <span>Nome do Recebedor *</span>
                            <input
                              type="text"
                              maxlength="160"
                              [(ngModel)]="draft.recebedorNome"
                              placeholder="Quem recebeu a mercadoria"
                            />
                          </label>
                          <label class="apex-field">
                            <span>Documento do Recebedor (RG / CPF)</span>
                            <input
                              type="text"
                              maxlength="40"
                              [(ngModel)]="draft.recebedorDocumento"
                              placeholder="Opcional"
                            />
                          </label>
                          <label class="apex-field span-full">
                            <span>Observações da Entrega</span>
                            <input
                              type="text"
                              maxlength="500"
                              [(ngModel)]="draft.observacoes"
                              placeholder="Ex.: Entregue na portaria principal"
                            />
                          </label>
                        </div>

                        @if (draft.mode === 'PARCIAL') {
                          <div class="log-subpanel" aria-label="Quantidades entregues por item">
                            <strong>Quantidades Item a Item (Entrega Parcial)</strong>
                            @for (item of draft.itens; track item.ordemEntregaItemId) {
                              <div class="log-item-card">
                                <div class="log-row-head">
                                  <strong>{{ item.descricaoProduto }}</strong>
                                  <span class="log-muted">Saldo pendente: {{ item.saldoPendente }} {{ item.unidadeMedida }}</span>
                                </div>
                                <div class="log-form-grid">
                                  <label class="apex-field">
                                    <span>Qtd. Entregue</span>
                                    <input
                                      type="number"
                                      min="0"
                                      [max]="item.saldoPendente"
                                      step="1"
                                      [(ngModel)]="item.quantidadeEntregue"
                                    />
                                  </label>
                                  <label class="apex-field">
                                    <span>Motivo Não Entrega (saldo {{ nonDeliveredQty(item) }})</span>
                                    <input
                                      type="text"
                                      maxlength="255"
                                      [(ngModel)]="item.motivoNaoEntrega"
                                      placeholder="Avaria, recusa parcial..."
                                    />
                                  </label>
                                </div>
                              </div>
                            }
                          </div>
                        }

                        <div class="log-row-head">
                          <span class="log-muted">
                            <ion-icon name="compass-outline" aria-hidden="true"></ion-icon>
                            {{ draft.geoStatus }}
                          </span>
                          <ion-button
                            size="small"
                            fill="outline"
                            type="button"
                            class="l4-touch-btn"
                            (click)="refreshDraftGeo()"
                          >
                            <ion-icon slot="start" name="location-outline" aria-hidden="true"></ion-icon>
                            Capturar GPS
                          </ion-button>
                        </div>

                        <apex-signature-pad
                          label="Assinatura Digital do Recebedor"
                          [disabled]="busy()"
                          (signatureConfirmed)="onSignatureConfirmed($event)"
                          (signatureCleared)="onSignatureCleared()"
                        />

                        <apex-photo-capture
                          label="Foto Comprovante (POD)"
                          [disabled]="busy()"
                          (photoCaptured)="onPhotoCaptured($event)"
                          (photoCleared)="onPhotoCleared()"
                          (captureError)="onPhotoError($event)"
                        />

                        <div class="log-rateio-box">
                          <label class="log-check-row">
                            <input type="checkbox" [(ngModel)]="draft.includeQuality" />
                            <span>Incluir questionário rápido de qualidade pós-entrega</span>
                          </label>

                          @if (draft.includeQuality) {
                            <div class="l4-rating-row" role="radiogroup" aria-label="Nota do cliente de 1 a 5">
                              @for (star of starOptions; track star) {
                                <button
                                  type="button"
                                  role="radio"
                                  class="l4-star-btn"
                                  [class.is-active]="draft.notaGeral >= star"
                                  [attr.aria-checked]="draft.notaGeral === star"
                                  (click)="draft.notaGeral = star"
                                >
                                  <ion-icon [name]="draft.notaGeral >= star ? 'star' : 'star-outline'" aria-hidden="true"></ion-icon>
                                  {{ star }}
                                </button>
                              }
                            </div>
                            <div class="log-chip-list">
                              <label class="log-check-row">
                                <input type="checkbox" [(ngModel)]="draft.pontualidadeOk" />
                                <span>Pontualidade OK</span>
                              </label>
                              <label class="log-check-row">
                                <input type="checkbox" [(ngModel)]="draft.integridadeOk" />
                                <span>Integridade OK</span>
                              </label>
                              <label class="log-check-row">
                                <input type="checkbox" [(ngModel)]="draft.atendimentoOk" />
                                <span>Atendimento OK</span>
                              </label>
                            </div>
                            <label class="apex-field">
                              <span>Comentário do Cliente</span>
                              <input type="text" maxlength="500" [(ngModel)]="draft.comentarioQualidade" placeholder="Opcional" />
                            </label>
                          }
                        </div>

                        <div class="l4-stop-actions">
                          <ion-button
                            type="button"
                            fill="outline"
                            color="medium"
                            class="l4-touch-btn"
                            [disabled]="busy()"
                            (click)="cancelPodForm()"
                          >
                            Cancelar
                          </ion-button>
                          <ion-button
                            type="button"
                            color="success"
                            class="l4-touch-btn-primary"
                            [disabled]="busy() || !canSubmitPod(draft)"
                            (click)="submitPod(stop, draft)"
                          >
                            <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                            {{ busy() ? 'Enviando POD...' : 'Confirmar Entrega (POD)' }}
                          </ion-button>
                        </div>
                      </section>
                    }
                  }

                  @if (quickQualityOrdemId() === stop.ordemEntregaId) {
                    <section class="log-subpanel" aria-label="Questionário rápido de qualidade">
                      <strong>Questionário Rápido de Qualidade · {{ stop.numeroOrdem }}</strong>
                      <div class="l4-rating-row" role="radiogroup" aria-label="Nota rápida de 1 a 5">
                        @for (star of starOptions; track star) {
                          <button
                            type="button"
                            role="radio"
                            class="l4-star-btn"
                            [class.is-active]="quickQualityNota >= star"
                            [attr.aria-checked]="quickQualityNota === star"
                            (click)="quickQualityNota = star"
                          >
                            <ion-icon [name]="quickQualityNota >= star ? 'star' : 'star-outline'" aria-hidden="true"></ion-icon>
                            {{ star }}
                          </button>
                        }
                      </div>
                      <div class="log-chip-list">
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="quickQualityPontualidade" />
                          <span>Pontualidade OK</span>
                        </label>
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="quickQualityIntegridade" />
                          <span>Integridade OK</span>
                        </label>
                        <label class="log-check-row">
                          <input type="checkbox" [(ngModel)]="quickQualityAtendimento" />
                          <span>Atendimento OK</span>
                        </label>
                      </div>
                      <label class="apex-field">
                        <span>Comentário</span>
                        <input type="text" maxlength="500" [(ngModel)]="quickQualityComentario" placeholder="Opcional" />
                      </label>
                      <div class="l4-stop-actions">
                        <ion-button type="button" fill="outline" color="medium" class="l4-touch-btn" (click)="quickQualityOrdemId.set(null)">
                          Fechar
                        </ion-button>
                        <ion-button type="button" color="primary" class="l4-touch-btn" [disabled]="busy()" (click)="submitQuickQuality(stop)">
                          Salvar Avaliação
                        </ion-button>
                      </div>
                    </section>
                  }
                </article>
              }
            </section>

            @if (canCloseLoad() && carga.status !== 'ENCERRADA' && carga.status !== 'CANCELADA') {
              <ion-card>
                <ion-card-content class="log-card-pad">
                  <strong>
                    <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
                    Encerrar Carga (MANIFEST_MANAGE)
                  </strong>
                  @if (carga.paradasPendentes > 0 || carga.requerConferenciaRetorno) {
                    <p class="log-muted">
                      O encerramento exige 100% das paradas integralmente entregues e nenhuma conferência de retorno pendente.
                    </p>
                  } @else {
                    <div class="log-banner-success" role="status">
                      <ion-icon name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                      <strong>Todas as paradas foram entregues integralmente · Carga pronta para encerramento.</strong>
                    </div>
                  }
                  <label class="apex-field">
                    <span>Observação de Encerramento</span>
                    <input type="text" maxlength="500" [(ngModel)]="closeLoadObservacao" placeholder="Rota finalizada sem pendências" />
                  </label>
                  <div class="log-actions-row">
                    <ion-button
                      type="button"
                      color="success"
                      class="l4-touch-btn-primary"
                      [disabled]="busy() || carga.paradasPendentes > 0 || carga.requerConferenciaRetorno"
                      (click)="encerrarCarga(carga)"
                    >
                      <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                      Encerrar Carga
                    </ion-button>
                  </div>
                </ion-card-content>
              </ion-card>
            }
          }
        }
      </main>
    </ion-content>
  `
})
export class LogisticsDriverPage {
  private readonly api = inject(LogisticsApiService);
  readonly session = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Painel do Motorista' }
  ];

  readonly starOptions = [1, 2, 3, 4, 5] as const;

  readonly formatDateBr = formatDateBr;
  readonly formatDateTimeBr = formatDateTimeBr;
  readonly cargaStatusLabel = cargaStatusLabel;
  readonly cargaStatusTone = cargaStatusTone;
  readonly paradaStatusLabel = paradaStatusLabel;
  readonly paradaStatusTone = paradaStatusTone;
  readonly ordemEntregaStatusLabel = ordemEntregaStatusLabel;
  readonly ordemEntregaStatusTone = ordemEntregaStatusTone;
  readonly tipoEntregaPodLabel = tipoEntregaPodLabel;
  readonly tipoEntregaPodTone = tipoEntregaPodTone;

  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly cargas = signal<MotoristaCargaResponse[]>([]);
  readonly selectedCargaId = signal<number | null>(null);
  readonly activePodDraft = signal<StopPodDraft | null>(null);
  readonly quickQualityOrdemId = signal<number | null>(null);

  closeLoadObservacao = '';
  quickQualityNota = 5;
  quickQualityPontualidade = true;
  quickQualityIntegridade = true;
  quickQualityAtendimento = true;
  quickQualityComentario = '';

  private readonly arrivalKeys = new Map<number, { clientEventId: string; idempotencyKey: string }>();

  readonly canRegisterPod = computed(() => this.session.hasAnyRole(LOGISTICS_POD_REGISTER_ROLES));
  readonly canCloseLoad = computed(() => this.session.hasAnyRole(LOGISTICS_LOAD_PLAN_ROLES));

  readonly selectedCarga = computed(() => {
    const list = this.cargas();
    const id = this.selectedCargaId();
    return list.find((c) => c.cargaId === id) ?? list[0] ?? null;
  });

  readonly sortedParadas = computed(() =>
    [...(this.selectedCarga()?.paradas ?? [])].sort((a, b) => a.sequenciaEntregaFifo - b.sequenciaEntregaFifo)
  );

  constructor() {
    this.loadMyCargas();
  }

  loadMyCargas(): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    this.api
      .listarMinhasCargasMotorista()
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar cargas do motorista.').message]);
          return of([]);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((list) => {
        this.cargas.set(list);
        const currentId = this.selectedCargaId();
        if (!currentId || !list.some((c) => c.cargaId === currentId)) {
          this.selectedCargaId.set(list[0]?.cargaId ?? null);
        }
      });
  }

  selectCarga(cargaId: number): void {
    this.selectedCargaId.set(cargaId);
    this.activePodDraft.set(null);
    this.quickQualityOrdemId.set(null);
  }

  canMarkArrival(stop: MotoristaParadaResponse): boolean {
    return (
      !stop.chegadaEm &&
      stop.statusParada !== 'ENTREGUE' &&
      stop.statusParada !== 'CANCELADA' &&
      stop.statusParada !== 'CHEGADA'
    );
  }

  canRegisterPodForStop(stop: MotoristaParadaResponse): boolean {
    return stop.statusParada !== 'ENTREGUE' && stop.statusParada !== 'CANCELADA';
  }

  sanitizeTel(phone: string): string {
    return phone.replace(/[^+\d]/g, '');
  }

  async registerArrival(stop: MotoristaParadaResponse): Promise<void> {
    this.busy.set(true);
    this.errorMessages.set([]);
    try {
      const geo = await this.captureGeoSafe();
      const keys = this.getOrCreateArrivalKeys(stop.ordemEntregaId);
      const res = await firstValueFrom(
        this.api.registrarChegadaOrdem(
          stop.ordemEntregaId,
          {
            origem: 'MOBILE_MOTORISTA',
            latitude: geo?.latitude ?? null,
            longitude: geo?.longitude ?? null,
            precisaoM: geo?.precisaoM ?? null,
            capturedAtClient: toLocalDateTimeIso(),
            clientEventId: keys.clientEventId
          },
          keys.idempotencyKey
        )
      );
      this.arrivalKeys.delete(stop.ordemEntregaId);
      this.toast.success(
        res.replayIdempotente
          ? `Chegada já registrada para ${stop.numeroOrdem}.`
          : `Chegada registrada para ${stop.numeroOrdem}.`
      );
      this.loadMyCargas();
    } catch (err) {
      this.errorMessages.set([parseApiError(err, 'Falha ao registrar chegada ao destino.').message]);
    } finally {
      this.busy.set(false);
    }
  }

  togglePodForm(stop: MotoristaParadaResponse): void {
    if (this.activePodDraft()?.ordemEntregaId === stop.ordemEntregaId) {
      this.activePodDraft.set(null);
      return;
    }
    this.quickQualityOrdemId.set(null);
    const eventUuid = generateClientUuid();
    const draft: StopPodDraft = {
      ordemEntregaId: stop.ordemEntregaId,
      mode: 'INTEGRAL',
      recebedorNome: stop.destinatarioNome || stop.clienteNome || '',
      recebedorDocumento: '',
      observacoes: '',
      itens: stop.itens.map((it) => ({
        ordemEntregaItemId: it.ordemEntregaItemId,
        descricaoProduto: it.descricaoProduto,
        unidadeMedida: it.unidadeMedida || 'UN',
        saldoPendente: it.saldoPendente,
        quantidadeEntregue: it.saldoPendente,
        motivoNaoEntrega: ''
      })),
      signature: null,
      uploadedSignatureId: null,
      photo: null,
      uploadedPhotoId: null,
      geo: null,
      geoStatus: 'GPS opcional não capturado',
      includeQuality: false,
      notaGeral: 5,
      pontualidadeOk: true,
      integridadeOk: true,
      atendimentoOk: true,
      comentarioQualidade: '',
      respondidoPor: stop.destinatarioNome || '',
      clientEventId: eventUuid,
      idempotencyKey: `pod-${stop.ordemEntregaId}-${eventUuid}`
    };
    this.activePodDraft.set(draft);
    void this.refreshDraftGeo();
  }

  cancelPodForm(): void {
    this.activePodDraft.set(null);
  }

  setPodMode(mode: TipoEntregaPod): void {
    const draft = this.activePodDraft();
    if (!draft) return;
    const itens = draft.itens.map((it) => ({
      ...it,
      quantidadeEntregue: mode === 'INTEGRAL' ? it.saldoPendente : it.quantidadeEntregue,
      motivoNaoEntrega: mode === 'INTEGRAL' ? '' : it.motivoNaoEntrega
    }));
    this.activePodDraft.set({ ...draft, mode, itens });
  }

  nonDeliveredQty(item: PodItemDraft): number {
    const delivered = Math.max(0, Math.min(item.saldoPendente, Number(item.quantidadeEntregue) || 0));
    return Math.max(0, Number((item.saldoPendente - delivered).toFixed(4)));
  }

  async refreshDraftGeo(): Promise<void> {
    const draft = this.activePodDraft();
    if (!draft) return;
    const geo = await this.captureGeoSafe();
    const latest = this.activePodDraft();
    if (!latest || latest.ordemEntregaId !== draft.ordemEntregaId) return;
    if (geo) {
      const acc = geo.precisaoM != null ? ` (±${Math.round(geo.precisaoM)} m)` : '';
      this.activePodDraft.set({
        ...latest,
        geo,
        geoStatus: `GPS: ${geo.latitude.toFixed(5)}, ${geo.longitude.toFixed(5)}${acc}`
      });
    } else {
      this.activePodDraft.set({
        ...latest,
        geo: null,
        geoStatus: 'GPS indisponível no dispositivo (opcional)'
      });
    }
  }

  onSignatureConfirmed(result: ApexSignatureResult): void {
    const draft = this.activePodDraft();
    if (!draft) return;
    this.activePodDraft.set({
      ...draft,
      signature: result,
      uploadedSignatureId: null
    });
    this.toast.success('Assinatura capturada.');
  }

  onSignatureCleared(): void {
    const draft = this.activePodDraft();
    if (!draft) return;
    this.activePodDraft.set({
      ...draft,
      signature: null,
      uploadedSignatureId: null
    });
  }

  onPhotoCaptured(result: ApexPhotoCaptureResult): void {
    const draft = this.activePodDraft();
    if (!draft) return;
    this.activePodDraft.set({
      ...draft,
      photo: result,
      uploadedPhotoId: null
    });
    this.toast.success('Foto capturada e comprimida.');
  }

  onPhotoCleared(): void {
    const draft = this.activePodDraft();
    if (!draft) return;
    this.activePodDraft.set({
      ...draft,
      photo: null,
      uploadedPhotoId: null
    });
  }

  onPhotoError(message: string): void {
    this.toast.warning(message);
  }

  canSubmitPod(draft: StopPodDraft): boolean {
    if (!draft.recebedorNome.trim()) return false;
    if (draft.mode === 'PARCIAL') {
      return draft.itens.every((it) => {
        const val = Number(it.quantidadeEntregue);
        return Number.isFinite(val) && val >= 0 && val <= it.saldoPendente;
      });
    }
    return true;
  }

  async submitPod(stop: MotoristaParadaResponse, draft: StopPodDraft): Promise<void> {
    if (!this.canSubmitPod(draft)) return;
    this.busy.set(true);
    this.errorMessages.set([]);

    try {
      let assinaturaId = draft.uploadedSignatureId;
      if (draft.signature && assinaturaId == null) {
        const sigUpload = await firstValueFrom(
          this.api.uploadEvidenciaMultipart(
            draft.signature.blob,
            {
              tipoEvidencia: 'ASSINATURA_POD',
              referenciaTipo: 'ORDEM_ENTREGA',
              referenciaId: stop.ordemEntregaId
            },
            draft.signature.fileName
          )
        );
        assinaturaId = sigUpload.id;
        draft.uploadedSignatureId = assinaturaId;
      }

      let fotoId = draft.uploadedPhotoId;
      if (draft.photo && fotoId == null) {
        const photoUpload = await firstValueFrom(
          this.api.uploadEvidenciaMultipart(
            draft.photo.file,
            {
              tipoEvidencia: 'FOTO_POD',
              referenciaTipo: 'ORDEM_ENTREGA',
              referenciaId: stop.ordemEntregaId
            },
            draft.photo.file.name
          )
        );
        fotoId = photoUpload.id;
        draft.uploadedPhotoId = fotoId;
      }

      const itensPayload: PodItemRequest[] = draft.itens.map((it) => {
        const delivered =
          draft.mode === 'INTEGRAL'
            ? it.saldoPendente
            : Math.max(0, Math.min(it.saldoPendente, Number(it.quantidadeEntregue) || 0));
        const nonDelivered =
          draft.mode === 'INTEGRAL'
            ? 0
            : Math.max(0, Number((it.saldoPendente - delivered).toFixed(4)));
        return {
          ordemEntregaItemId: it.ordemEntregaItemId,
          quantidadeEntregue: delivered,
          quantidadeNaoEntregue: nonDelivered,
          motivoNaoEntrega: nonDelivered > 0 ? (it.motivoNaoEntrega.trim() || 'Entrega parcial') : undefined
        };
      });

      const nowIso = toLocalDateTimeIso();
      const payload: RegistrarPodRequest = {
        recebedorNome: draft.recebedorNome.trim(),
        recebedorDocumento: draft.recebedorDocumento.trim() || undefined,
        entregueEm: nowIso,
        observacoes: draft.observacoes.trim() || undefined,
        assinaturaEvidenciaId: assinaturaId ?? undefined,
        fotoEvidenciaId: fotoId ?? undefined,
        latitude: draft.geo?.latitude ?? undefined,
        longitude: draft.geo?.longitude ?? undefined,
        precisaoM: draft.geo?.precisaoM ?? undefined,
        capturedAtClient: nowIso,
        clientEventId: draft.clientEventId,
        origem: 'MOBILE_MOTORISTA',
        itens: itensPayload,
        questionario: draft.includeQuality
          ? {
              notaGeral: draft.notaGeral,
              pontualidadeOk: draft.pontualidadeOk,
              integridadeOk: draft.integridadeOk,
              atendimentoOk: draft.atendimentoOk,
              comentario: draft.comentarioQualidade.trim() || undefined,
              respondidoPor: draft.respondidoPor.trim() || draft.recebedorNome.trim()
            }
          : undefined
      };

      const res = await firstValueFrom(
        this.api.registrarPodOrdem(stop.ordemEntregaId, payload, draft.idempotencyKey)
      );

      this.activePodDraft.set(null);
      if (res.tipoEntrega === 'PARCIAL') {
        this.toast.warning(
          `POD parcial registrado para ${stop.numeroOrdem}. Carga encaminhada para Conferência de Retorno.`
        );
      } else {
        this.toast.success(`Entrega integral confirmada para ${stop.numeroOrdem}.`);
      }
      this.loadMyCargas();
    } catch (err) {
      this.errorMessages.set([parseApiError(err, 'Falha ao registrar comprovante de entrega (POD).').message]);
    } finally {
      this.busy.set(false);
    }
  }

  toggleQuickQuality(ordemEntregaId: number): void {
    this.activePodDraft.set(null);
    this.quickQualityOrdemId.update((cur) => (cur === ordemEntregaId ? null : ordemEntregaId));
  }

  submitQuickQuality(stop: MotoristaParadaResponse): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .registrarQualidadeOrdem(stop.ordemEntregaId, {
        notaGeral: this.quickQualityNota,
        pontualidadeOk: this.quickQualityPontualidade,
        integridadeOk: this.quickQualityIntegridade,
        atendimentoOk: this.quickQualityAtendimento,
        comentario: this.quickQualityComentario.trim() || undefined,
        respondidoPor: stop.destinatarioNome || stop.clienteNome || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao enviar questionário de qualidade.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.quickQualityComentario = '';
        this.quickQualityOrdemId.set(null);
        this.toast.success(`Avaliação de qualidade salva para ${stop.numeroOrdem}.`);
      });
  }

  encerrarCarga(carga: MotoristaCargaResponse): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .encerrarCargaTransporte(carga.cargaId, {
        observacao: this.closeLoadObservacao.trim() || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível encerrar a carga.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((res) => {
        if (!res) return;
        this.closeLoadObservacao = '';
        this.toast.success(`Carga ${res.numeroRomaneio} encerrada com sucesso.`);
        this.loadMyCargas();
      });
  }

  goToTracking(): void {
    void this.router.navigate(['/logistics/tracking']);
  }

  goToOrderTimeline(ordemEntregaId: number): void {
    void this.router.navigate(['/logistics/tracking'], { queryParams: { ordemId: ordemEntregaId } });
  }

  captureGeoSafe(): Promise<GeoSample | null> {
    const geo = globalThis.navigator?.geolocation;
    if (!geo || typeof geo.getCurrentPosition !== 'function') {
      return Promise.resolve(null);
    }
    return new Promise((resolve) => {
      try {
        geo.getCurrentPosition(
          (pos) =>
            resolve({
              latitude: Number(pos.coords.latitude.toFixed(6)),
              longitude: Number(pos.coords.longitude.toFixed(6)),
              precisaoM: Number.isFinite(pos.coords.accuracy) ? Number(pos.coords.accuracy.toFixed(1)) : undefined
            }),
          () => resolve(null),
          { enableHighAccuracy: true, timeout: 4500, maximumAge: 30000 }
        );
      } catch {
        resolve(null);
      }
    });
  }

  private getOrCreateArrivalKeys(ordemId: number): { clientEventId: string; idempotencyKey: string } {
    const existing = this.arrivalKeys.get(ordemId);
    if (existing) return existing;
    const uuid = generateClientUuid();
    const created = {
      clientEventId: uuid,
      idempotencyKey: `chegada-${ordemId}-${uuid}`
    };
    this.arrivalKeys.set(ordemId, created);
    return created;
  }
}

function generateClientUuid(): string {
  const browserCrypto = globalThis.crypto as Crypto & { randomUUID?: () => string };
  if (typeof browserCrypto?.randomUUID === 'function') {
    return browserCrypto.randomUUID();
  }
  return `evt-${Date.now()}-${Math.floor(Math.random() * 1e9)}`;
}
