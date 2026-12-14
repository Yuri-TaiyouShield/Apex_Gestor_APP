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
  AjudanteLogistica,
  CargaListQuery,
  CargaParadaResponse,
  CargaResponse,
  CargaStatus,
  MotoristaLogistica,
  OrdemEntregaResponse,
  RegiaoEntrega,
  RomaneioConsolidadoClientesResponse,
  RotaEntrega,
  VeiculoLogistica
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
  CARGA_STATUS_LABELS,
  LOGISTICS_CANCEL_ROLES,
  LOGISTICS_DISPATCH_AUTHORIZE_ROLES,
  LOGISTICS_LOAD_PLAN_ROLES,
  cargaStatusLabel,
  cargaStatusTone,
  ordemEntregaStatusLabel,
  paradaStatusLabel,
  paradaStatusTone
} from './logistics.constants';

type LoadDetailTab = 'PARADAS' | 'CONSOLIDADO_CLIENTES';

@Component({
  selector: 'app-logistics-loads',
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
          title="Cargas e Romaneios"
          subtitle="Monte cargas por rota, veículo e equipe, monitore ocupação de peso/volume em tempo real, ordene paradas FIFO com cálculo automático LIFO e emita romaneios consolidados."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="goToDispatch()">
            <ion-icon slot="start" name="send-outline" aria-hidden="true"></ion-icon>
            Carregamento e Expedição
          </ion-button>
          @if (canPlanLoad()) {
            <ion-button type="button" (click)="openCreateForm()">
              <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
              {{ showForm() && !editingCargaId() ? 'Fechar Formulário' : 'Nova Carga' }}
            </ion-button>
          }
          <ion-button fill="outline" type="button" (click)="loadCargas()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        @if (showForm()) {
          <ion-card>
            <ion-card-content class="log-card-pad">
              <div class="log-row-head">
                <div>
                  <strong>{{ editingCargaId() ? 'Editar Carga / Romaneio' : 'Nova Carga / Romaneio' }}</strong>
                  <p class="log-muted">
                    Configure veículo, motorista, ajudantes, rota e valide capacidade com alerta de sobrecarga em tempo real.
                  </p>
                </div>
              </div>

              <div class="log-form-grid">
                <label class="apex-field">
                  <span>Data Programada *</span>
                  <input type="date" [(ngModel)]="formDataProgramada" />
                </label>

                <label class="apex-field">
                  <span>Horário Previsto Saída</span>
                  <input type="time" [(ngModel)]="formHorarioSaida" />
                </label>

                <label class="apex-field">
                  <span>Veículo</span>
                  <select [(ngModel)]="formVeiculoId" (ngModelChange)="onFormVehicleChange($event)" aria-label="Veículo">
                    <option [ngValue]="null">Sem veículo definido</option>
                    @for (v of veiculos(); track v.id) {
                      <option [ngValue]="v.id">
                        {{ v.placa }} · {{ v.modelo }} ({{ v.capacidadePesoKg }} kg · {{ v.capacidadeVolumeM3 }} m³)
                      </option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Motorista</span>
                  <select [(ngModel)]="formMotoristaId" aria-label="Motorista">
                    <option [ngValue]="null">Sem motorista definido</option>
                    @for (m of motoristas(); track m.id) {
                      <option [ngValue]="m.id">{{ m.nome }} · CNH {{ m.cnh }} ({{ m.categoriaCnh }})</option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Rota</span>
                  <select [(ngModel)]="formRotaId" aria-label="Rota">
                    <option [ngValue]="null">Sem rota</option>
                    @for (rt of rotas(); track rt.id) {
                      <option [ngValue]="rt.id">{{ rt.codigo }} · {{ rt.nome }}</option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Região</span>
                  <select [(ngModel)]="formRegiaoId" aria-label="Região">
                    <option [ngValue]="null">Sem região</option>
                    @for (rg of regioes(); track rg.id) {
                      <option [ngValue]="rg.id">{{ rg.codigo }} · {{ rg.nome }}</option>
                    }
                  </select>
                </label>

                <label class="apex-field">
                  <span>Capacidade Máx. Volumes</span>
                  <input type="number" min="1" [(ngModel)]="formCapacidadeVolumesMax" placeholder="Opcional" />
                </label>

                <label class="apex-field">
                  <span>Observações</span>
                  <input type="text" maxlength="500" [(ngModel)]="formObservacoes" placeholder="Notas operacionais da carga" />
                </label>
              </div>

              @if (ajudantes().length > 0) {
                <div class="log-subpanel">
                  <strong>Ajudantes da Equipe ({{ formAjudanteIds().length }} selecionado(s))</strong>
                  <div class="log-chip-list">
                    @for (aj of ajudantes(); track aj.id) {
                      @if (aj.id) {
                        <label class="log-check-row">
                          <input
                            type="checkbox"
                            [checked]="isAjudanteSelected(aj.id)"
                            (change)="toggleAjudante(aj.id)"
                          />
                          <span>{{ aj.nome }}</span>
                        </label>
                      }
                    }
                  </div>
                </div>
              }

              @if (!editingCargaId()) {
                <div class="log-subpanel">
                  <div class="log-row-head">
                    <strong>Ordens de Entrega Elegíveis ({{ formOrdemIds().length }} selecionada(s))</strong>
                    <ion-button size="small" fill="outline" type="button" (click)="loadEligibleOrders()">
                      <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
                      Recarregar Ordens
                    </ion-button>
                  </div>

                  @if (draftCapacityPreview(); as cap) {
                    <div class="log-meter-group" aria-label="Prévia de ocupação da carga">
                      <div class="log-meter-row">
                        <div class="log-meter-head">
                          <span>Peso Estimado</span>
                          <strong>
                            {{ cap.pesoKg | number: '1.1-2' }} kg
                            @if (cap.maxPesoKg > 0) {
                              / {{ cap.maxPesoKg | number: '1.0-2' }} kg ({{ cap.pesoPct | number: '1.0-1' }}%)
                            }
                          </strong>
                        </div>
                        <div class="log-meter-track">
                          <div
                            class="log-meter-fill"
                            [class.is-warn]="cap.pesoPct >= 85 && cap.pesoPct <= 100"
                            [class.is-overload]="cap.pesoPct > 100"
                            [style.width.%]="clampPct(cap.pesoPct)"
                          ></div>
                        </div>
                      </div>
                      <div class="log-meter-row">
                        <div class="log-meter-head">
                          <span>Volume Estimado</span>
                          <strong>
                            {{ cap.volumeM3 | number: '1.2-3' }} m³
                            @if (cap.maxVolumeM3 > 0) {
                              / {{ cap.maxVolumeM3 | number: '1.2-3' }} m³ ({{ cap.volumePct | number: '1.0-1' }}%)
                            }
                          </strong>
                        </div>
                        <div class="log-meter-track">
                          <div
                            class="log-meter-fill"
                            [class.is-warn]="cap.volumePct >= 85 && cap.volumePct <= 100"
                            [class.is-overload]="cap.volumePct > 100"
                            [style.width.%]="clampPct(cap.volumePct)"
                          ></div>
                        </div>
                      </div>
                      @if (cap.maxVolumes > 0) {
                        <div class="log-meter-row">
                          <div class="log-meter-head">
                            <span>Volumes</span>
                            <strong>{{ cap.volumes }} / {{ cap.maxVolumes }} ({{ cap.volumesPct | number: '1.0-1' }}%)</strong>
                          </div>
                          <div class="log-meter-track">
                            <div
                              class="log-meter-fill"
                              [class.is-warn]="cap.volumesPct >= 85 && cap.volumesPct <= 100"
                              [class.is-overload]="cap.volumesPct > 100"
                              [style.width.%]="clampPct(cap.volumesPct)"
                            ></div>
                          </div>
                        </div>
                      }
                    </div>
                    @if (cap.sobrecarga) {
                      <div class="log-banner-danger" role="alert">
                        <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                        <span>Sobrecarga detectada! Reduza ordens ou utilize override autorizado (DISPATCH_AUTHORIZE) com justificativa.</span>
                      </div>
                    }
                  }

                  @for (ord of eligibleOrders(); track ord.id) {
                    <label class="log-lote-row" [class.is-selected]="isFormOrderSelected(ord.id)">
                      <div class="log-row-head">
                        <span class="log-check-row">
                          <input
                            type="checkbox"
                            [checked]="isFormOrderSelected(ord.id)"
                            (change)="toggleFormOrder(ord.id)"
                          />
                          <strong>{{ ord.numeroOrdem }}</strong>
                          <span>· {{ ord.clienteNome || ord.destinatarioNome || 'Cliente' }}</span>
                        </span>
                        <span class="apex-pill apex-pill--info">
                          {{ ord.pesoTotalKg | number: '1.1-2' }} kg · {{ ord.volumeTotalM3 | number: '1.2-3' }} m³ · {{ ord.quantidadeVolumes }} vol.
                        </span>
                      </div>
                      <span class="log-muted">{{ ord.enderecoEntregaResumo || '-' }} · Status: {{ ordemEntregaStatusLabel(ord.status) }}</span>
                    </label>
                  }
                </div>
              }

              @if (canAuthorizeDispatch()) {
                <div class="log-subpanel">
                  <label class="log-check-row">
                    <input type="checkbox" [(ngModel)]="formAutorizarSobrecarga" />
                    <span>Autorizar override de sobrecarga (DISPATCH_AUTHORIZE)</span>
                  </label>
                  @if (formAutorizarSobrecarga) {
                    <label class="apex-field">
                      <span>Justificativa da Sobrecarga *</span>
                      <input
                        type="text"
                        maxlength="500"
                        [(ngModel)]="formSobrecargaJustificativa"
                        placeholder="Informe o motivo operacional para aprovação de sobrecarga"
                      />
                    </label>
                  }
                </div>
              }

              <div class="log-actions-row">
                <ion-button fill="outline" type="button" (click)="closeForm()">Cancelar</ion-button>
                <ion-button
                  type="button"
                  (click)="saveCarga()"
                  [disabled]="busy() || !formDataProgramada || (formAutorizarSobrecarga && !formSobrecargaJustificativa.trim())"
                >
                  <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                  {{ editingCargaId() ? 'Salvar Alterações' : 'Criar Carga / Romaneio' }}
                </ion-button>
              </div>
            </ion-card-content>
          </ion-card>
        }

        <section class="log-filter-bar" aria-label="Filtros de cargas">
          <label class="apex-field">
            <span>Status</span>
            <select [(ngModel)]="filterStatus" aria-label="Status da carga">
              <option value="">Todos</option>
              @for (st of cargaStatusOptions; track st) {
                <option [value]="st">{{ cargaStatusLabel(st) }}</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Veículo</span>
            <select [(ngModel)]="filterVeiculoId" aria-label="Filtrar por veículo">
              <option [ngValue]="null">Todos</option>
              @for (v of veiculos(); track v.id) {
                <option [ngValue]="v.id">{{ v.placa }} · {{ v.modelo }}</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Motorista</span>
            <select [(ngModel)]="filterMotoristaId" aria-label="Filtrar por motorista">
              <option [ngValue]="null">Todos</option>
              @for (m of motoristas(); track m.id) {
                <option [ngValue]="m.id">{{ m.nome }}</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Rota</span>
            <select [(ngModel)]="filterRotaId" aria-label="Filtrar por rota">
              <option [ngValue]="null">Todas</option>
              @for (rt of rotas(); track rt.id) {
                <option [ngValue]="rt.id">{{ rt.codigo }} · {{ rt.nome }}</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Busca</span>
            <input type="text" [(ngModel)]="filterQ" (keyup.enter)="applyFilters()" placeholder="Romaneio, manifesto..." />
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
        } @else if (cargas().length === 0) {
          <apex-empty-state
            icon="list-outline"
            title="Nenhuma carga encontrada"
            description="Crie uma nova carga/romaneio para planejar entregas, ocupação e sequência FIFO/LIFO."
          />
        } @else {
          <section class="log-grid-2">
            <ion-card>
              <ion-card-content class="log-card-pad">
                <div class="log-row-head">
                  <strong>Cargas e Romaneios ({{ totalElements() }})</strong>
                  <span class="log-muted">Página {{ page() + 1 }} de {{ totalPages() || 1 }}</span>
                </div>

                @for (carga of cargas(); track carga.id) {
                  <button
                    type="button"
                    class="log-lote-row"
                    [class.is-selected]="selectedCarga()?.id === carga.id"
                    (click)="selectCarga(carga)"
                  >
                    <div class="log-row-head">
                      <strong>{{ carga.numeroRomaneio }}</strong>
                      <apex-status-badge [tone]="cargaStatusTone(carga.status)">
                        {{ cargaStatusLabel(carga.status) }}
                      </apex-status-badge>
                    </div>
                    <span class="log-muted">
                      {{ formatDateBr(carga.dataProgramada) }}
                      · {{ carga.veiculoPlaca || 'Sem veículo' }}
                      · {{ carga.motoristaNome || 'Sem motorista' }}
                    </span>
                    <div class="log-row-head">
                      <span class="log-muted">
                        {{ carga.paradas.length }} parada(s) · {{ carga.capacidade.pesoTotalKg | number: '1.1-2' }} kg
                        @if (carga.capacidade.ocupacaoPesoPct !== null && carga.capacidade.ocupacaoPesoPct !== undefined) {
                          ({{ carga.capacidade.ocupacaoPesoPct | number: '1.0-1' }}%)
                        }
                      </span>
                      <div class="log-chip-list">
                        @if (carga.capacidade.sobrecargaDetectada) {
                          <span class="apex-pill apex-pill--danger">Sobrecarga</span>
                        }
                        @if (carga.reimpressoesCount > 0) {
                          <span class="apex-pill apex-pill--warning">Reimp.: {{ carga.reimpressoesCount }}</span>
                        }
                      </div>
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

            @if (selectedCarga(); as carga) {
              <ion-card>
                <ion-card-content class="log-card-pad">
                  <div class="log-row-head">
                    <div>
                      <strong>{{ carga.numeroRomaneio }} · {{ carga.codigoManifesto }}</strong>
                      <p class="log-muted">
                        {{ formatDateBr(carga.dataProgramada) }}
                        @if (carga.horarioPrevistoSaida) { às {{ carga.horarioPrevistoSaida }} }
                        · Veículo: {{ carga.veiculoPlaca || '-' }} {{ carga.veiculoModelo || '' }}
                        · Motorista: {{ carga.motoristaNome || '-' }}
                      </p>
                      <p class="log-muted">
                        Rota: {{ carga.rotaNome || '-' }} · Região: {{ carga.regiaoNome || '-' }}
                        · Reimpressões: <strong>{{ carga.reimpressoesCount }}</strong>
                      </p>
                    </div>
                    <apex-status-badge [tone]="cargaStatusTone(carga.status)">
                      {{ cargaStatusLabel(carga.status) }}
                    </apex-status-badge>
                  </div>

                  <div class="log-actions-row">
                    @if (canPlanLoad() && carga.status === 'PLANEJADA') {
                      <ion-button size="small" fill="outline" type="button" (click)="openEditForm(carga)">
                        <ion-icon slot="start" name="create-outline" aria-hidden="true"></ion-icon>
                        Editar Carga
                      </ion-button>
                    }
                    <ion-button size="small" fill="outline" type="button" (click)="openRomaneioPreview(carga, false)">
                      <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                      Prévia Romaneio
                    </ion-button>
                    <ion-button size="small" type="button" (click)="downloadRomaneioPdf(carga, false)" [disabled]="busy()">
                      <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                      Romaneio PDF
                    </ion-button>
                    <ion-button size="small" fill="outline" type="button" (click)="downloadRomaneioPdf(carga, true)" [disabled]="busy()">
                      <ion-icon slot="start" name="people-outline" aria-hidden="true"></ion-icon>
                      PDF p/ Cliente
                    </ion-button>
                    <ion-button size="small" fill="outline" type="button" (click)="openLifoPreview(carga)">
                      <ion-icon slot="start" name="layers-outline" aria-hidden="true"></ion-icon>
                      Prévia LIFO
                    </ion-button>
                    <ion-button size="small" type="button" (click)="downloadLifoPdf(carga)" [disabled]="busy()">
                      <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                      Carregamento LIFO PDF
                    </ion-button>
                    <ion-button size="small" fill="outline" type="button" (click)="goToDispatch(carga.id)">
                      <ion-icon slot="start" name="send-outline" aria-hidden="true"></ion-icon>
                      Expedição
                    </ion-button>
                    @if (canCancelLoad() && canCancelCarga(carga)) {
                      <ion-button size="small" color="danger" fill="outline" type="button" (click)="toggleCancelCargaPanel()">
                        <ion-icon slot="start" name="ban-outline" aria-hidden="true"></ion-icon>
                        Cancelar
                      </ion-button>
                    }
                  </div>

                  @if (showCancelPanel()) {
                    <section class="log-subpanel" aria-label="Cancelar carga">
                      <strong>Cancelar Carga (Pré-Trânsito)</strong>
                      <label class="apex-field">
                        <span>Motivo do Cancelamento (mín. 5 caracteres)</span>
                        <input type="text" maxlength="300" [(ngModel)]="cancelMotivo" />
                      </label>
                      <div class="log-actions-row">
                        <ion-button size="small" fill="outline" type="button" (click)="showCancelPanel.set(false)">Voltar</ion-button>
                        <ion-button size="small" color="danger" type="button" (click)="confirmarCancelamentoCarga(carga)" [disabled]="busy() || cancelMotivo.trim().length < 5">
                          Confirmar Cancelamento
                        </ion-button>
                      </div>
                    </section>
                  }

                  <section class="log-meter-group" aria-label="Ocupação em tempo real da carga">
                    <strong>Ocupação em Tempo Real da Carga</strong>
                    <div class="log-meter-row">
                      <div class="log-meter-head">
                        <span>Peso Líquido vs Capacidade Útil</span>
                        <strong>
                          {{ carga.capacidade.pesoTotalKg | number: '1.1-2' }} kg
                          @if (carga.capacidade.capacidadePesoUtilKg) {
                            / {{ carga.capacidade.capacidadePesoUtilKg | number: '1.0-2' }} kg
                            ({{ carga.capacidade.ocupacaoPesoPct ?? 0 | number: '1.0-1' }}%)
                          }
                        </strong>
                      </div>
                      <div class="log-meter-track">
                        <div
                          class="log-meter-fill"
                          [class.is-warn]="(carga.capacidade.ocupacaoPesoPct ?? 0) >= 85 && (carga.capacidade.ocupacaoPesoPct ?? 0) <= 100"
                          [class.is-overload]="(carga.capacidade.ocupacaoPesoPct ?? 0) > 100"
                          [style.width.%]="clampPct(carga.capacidade.ocupacaoPesoPct ?? 0)"
                        ></div>
                      </div>
                    </div>

                    <div class="log-meter-row">
                      <div class="log-meter-head">
                        <span>Volume (m³)</span>
                        <strong>
                          {{ carga.capacidade.volumeTotalM3 | number: '1.2-3' }} m³
                          @if (carga.capacidade.capacidadeVolumeM3) {
                            / {{ carga.capacidade.capacidadeVolumeM3 | number: '1.2-3' }} m³
                            ({{ carga.capacidade.ocupacaoVolumePct ?? 0 | number: '1.0-1' }}%)
                          }
                        </strong>
                      </div>
                      <div class="log-meter-track">
                        <div
                          class="log-meter-fill"
                          [class.is-warn]="(carga.capacidade.ocupacaoVolumePct ?? 0) >= 85 && (carga.capacidade.ocupacaoVolumePct ?? 0) <= 100"
                          [class.is-overload]="(carga.capacidade.ocupacaoVolumePct ?? 0) > 100"
                          [style.width.%]="clampPct(carga.capacidade.ocupacaoVolumePct ?? 0)"
                        ></div>
                      </div>
                    </div>

                    <div class="log-meter-row">
                      <div class="log-meter-head">
                        <span>Volumes Totais</span>
                        <strong>
                          {{ carga.capacidade.volumesTotais }}
                          @if (carga.capacidade.capacidadeVolumesMax) {
                            / {{ carga.capacidade.capacidadeVolumesMax }} ({{ volumesPct(carga) | number: '1.0-1' }}%)
                          }
                        </strong>
                      </div>
                      <div class="log-meter-track">
                        <div
                          class="log-meter-fill"
                          [class.is-warn]="volumesPct(carga) >= 85 && volumesPct(carga) <= 100"
                          [class.is-overload]="volumesPct(carga) > 100"
                          [style.width.%]="clampPct(volumesPct(carga))"
                        ></div>
                      </div>
                    </div>

                    @if (carga.capacidade.sobrecargaDetectada) {
                      <div
                        [class.log-banner-warn]="carga.capacidade.sobrecargaAutorizada"
                        [class.log-banner-danger]="!carga.capacidade.sobrecargaAutorizada"
                        role="alert"
                      >
                        <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
                        <span>
                          @if (carga.capacidade.sobrecargaAutorizada) {
                            Sobrecarga autorizada: {{ carga.capacidade.sobrecargaJustificativa || 'Override aprovado' }}
                          } @else {
                            Sobrecarga detectada sem override! Ajuste a carga ou autorize via DISPATCH_AUTHORIZE.
                          }
                        </span>
                      </div>
                    }
                  </section>

                  <nav class="log-tabs" role="tablist" aria-label="Visões da carga">
                    <button
                      type="button"
                      role="tab"
                      class="log-tab-btn"
                      [class.is-active]="detailTab() === 'PARADAS'"
                      [attr.aria-selected]="detailTab() === 'PARADAS'"
                      (click)="setDetailTab('PARADAS')"
                    >
                      Paradas FIFO / Carregamento LIFO ({{ editableParadas().length }})
                    </button>
                    <button
                      type="button"
                      role="tab"
                      class="log-tab-btn"
                      [class.is-active]="detailTab() === 'CONSOLIDADO_CLIENTES'"
                      [attr.aria-selected]="detailTab() === 'CONSOLIDADO_CLIENTES'"
                      (click)="setDetailTab('CONSOLIDADO_CLIENTES')"
                    >
                      Romaneio Consolidado por Cliente
                    </button>
                  </nav>

                  @if (detailTab() === 'PARADAS') {
                    @if (canPlanLoad() && carga.status === 'PLANEJADA') {
                      <section class="log-subpanel" aria-label="Adicionar ordens à carga">
                        <div class="log-row-head">
                          <strong>Adicionar Ordens Pré-Despacho</strong>
                          <ion-button size="small" fill="outline" type="button" (click)="loadEligibleOrders()">
                            Recarregar Elegíveis
                          </ion-button>
                        </div>
                        <div class="log-chip-list">
                          @for (ord of availableOrdersForSelectedLoad(); track ord.id) {
                            <label class="log-check-row">
                              <input
                                type="checkbox"
                                [checked]="isAddOrderSelected(ord.id)"
                                (change)="toggleAddOrder(ord.id)"
                              />
                              <span>{{ ord.numeroOrdem }} · {{ ord.clienteNome || 'Cliente' }} ({{ ord.pesoTotalKg }} kg)</span>
                            </label>
                          }
                        </div>
                        @if (canAuthorizeDispatch()) {
                          <label class="log-check-row">
                            <input type="checkbox" [(ngModel)]="addAutorizarSobrecarga" />
                            <span>Override de sobrecarga ao adicionar (DISPATCH_AUTHORIZE)</span>
                          </label>
                          @if (addAutorizarSobrecarga) {
                            <label class="apex-field">
                              <span>Justificativa de Sobrecarga *</span>
                              <input type="text" maxlength="500" [(ngModel)]="addSobrecargaJustificativa" />
                            </label>
                          }
                        }
                        <div class="log-actions-row">
                          <ion-button
                            size="small"
                            type="button"
                            (click)="adicionarOrdensNaCarga(carga)"
                            [disabled]="busy() || addOrdemIds().length === 0 || (addAutorizarSobrecarga && !addSobrecargaJustificativa.trim())"
                          >
                            <ion-icon slot="start" name="add-outline" aria-hidden="true"></ion-icon>
                            Adicionar {{ addOrdemIds().length }} Ordem(ns)
                          </ion-button>
                        </div>
                      </section>
                    }

                    <section class="log-subpanel" aria-label="Sequência FIFO de entrega e LIFO de carregamento">
                      <div class="log-row-head">
                        <div>
                          <strong>Sequência de Paradas (FIFO Entrega ↔ LIFO Carregamento)</strong>
                          <p class="log-muted">Reordene as entregas FIFO; o sistema recalcula automaticamente a ordem LIFO (última entrega entra primeiro no baú).</p>
                        </div>
                        @if (canPlanLoad() && paradasDirty() && carga.status === 'PLANEJADA') {
                          <ion-button size="small" type="button" (click)="salvarOrdemParadas(carga)" [disabled]="busy()">
                            Salvar Sequência FIFO/LIFO
                          </ion-button>
                        }
                      </div>

                      @if (editableParadas().length === 0) {
                        <p class="log-muted">Nenhuma ordem vinculada a esta carga.</p>
                      } @else {
                        @for (p of editableParadas(); track p.ordemEntregaId; let idx = $index) {
                          <div class="log-item-card">
                            <div class="log-row-head">
                              <div class="log-seq-pair">
                                <span class="log-seq-pill is-fifo">Entrega FIFO #{{ idx + 1 }}</span>
                                <span class="log-seq-pill is-lifo">Carregar LIFO #{{ editableParadas().length - idx }}</span>
                                <strong>{{ p.numeroOrdem }} · {{ p.clienteNome || 'Cliente' }}</strong>
                              </div>
                              <div class="log-chip-list">
                                <apex-status-badge [tone]="paradaStatusTone(p.statusParada)">
                                  {{ paradaStatusLabel(p.statusParada) }}
                                </apex-status-badge>
                                @if (canPlanLoad() && carga.status === 'PLANEJADA') {
                                  <ion-button
                                    size="small"
                                    fill="outline"
                                    type="button"
                                    aria-label="Mover parada para cima"
                                    (click)="moveParada(idx, -1)"
                                    [disabled]="idx === 0"
                                  >
                                    <ion-icon slot="icon-only" name="arrow-up-outline" aria-hidden="true"></ion-icon>
                                  </ion-button>
                                  <ion-button
                                    size="small"
                                    fill="outline"
                                    type="button"
                                    aria-label="Mover parada para baixo"
                                    (click)="moveParada(idx, 1)"
                                    [disabled]="idx === editableParadas().length - 1"
                                  >
                                    <ion-icon slot="icon-only" name="arrow-down-outline" aria-hidden="true"></ion-icon>
                                  </ion-button>
                                  @if (!p.carregada) {
                                    <ion-button
                                      size="small"
                                      fill="clear"
                                      color="danger"
                                      type="button"
                                      aria-label="Remover ordem da carga"
                                      (click)="removerOrdemDaCarga(carga, p.ordemEntregaId)"
                                    >
                                      <ion-icon slot="icon-only" name="trash-outline" aria-hidden="true"></ion-icon>
                                    </ion-button>
                                  }
                                }
                              </div>
                            </div>
                            <span class="log-muted">
                              {{ p.enderecoResumo || '-' }}
                              · {{ p.quantidadeVolumes }} vol. · {{ p.pesoTotalKg | number: '1.1-2' }} kg · {{ p.volumeTotalM3 | number: '1.2-3' }} m³
                              @if (p.horarioPrevisto) { · Prev.: {{ p.horarioPrevisto }} }
                            </span>
                          </div>
                        }
                      }
                    </section>
                  } @else {
                    <section class="log-subpanel" aria-label="Romaneio consolidado por cliente">
                      <div class="log-row-head">
                        <strong>Romaneio Consolidado por Cliente</strong>
                        <div class="log-actions-row">
                          <ion-button size="small" fill="outline" type="button" (click)="openRomaneioPreview(carga, true)">
                            <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                            Prévia Consolidada
                          </ion-button>
                          <ion-button size="small" fill="outline" type="button" (click)="loadRomaneioConsolidado(carga.id)">
                            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
                            Atualizar
                          </ion-button>
                        </div>
                      </div>

                      @if (loadingConsolidado()) {
                        <apex-skeleton height="120px" />
                      } @else if (romaneioConsolidado(); as cons) {
                        <p class="log-muted">
                          {{ cons.totalClientes }} cliente(s) · {{ cons.totalOrdens }} ordem(ns) · {{ cons.totalPedidos }} pedido(s)
                          · {{ cons.volumesTotais }} vol. · {{ cons.pesoTotalKg | number: '1.1-2' }} kg · {{ cons.volumeTotalM3 | number: '1.2-3' }} m³
                        </p>
                        @for (cli of cons.clientes; track cli.clienteId ?? cli.primeiraSequenciaFifo) {
                          <div class="log-item-card">
                            <div class="log-row-head">
                              <strong>FIFO #{{ cli.primeiraSequenciaFifo }} · {{ cli.clienteNome || 'Cliente' }}</strong>
                              <span class="apex-pill apex-pill--info">
                                {{ cli.volumesTotais }} vol. · {{ cli.pesoTotalKg | number: '1.1-2' }} kg
                              </span>
                            </div>
                            <span class="log-muted">
                              {{ cli.enderecoResumo || '-' }}
                              · Ordens: {{ cli.numerosOrdem.join(', ') }}
                              @if (cli.numerosVenda.length > 0) { · Pedidos: {{ cli.numerosVenda.join(', ') }} }
                              @if (cli.documentosFiscais.length > 0) { · Docs: {{ cli.documentosFiscais.join(', ') }} }
                            </span>
                            @for (it of cli.itensConsolidados; track it.produtoId) {
                              <div class="log-rateio-box">
                                <div class="log-row-head">
                                  <strong>{{ it.descricaoProduto }}</strong>
                                  <span>
                                    {{ it.quantidadeTotal }} {{ it.unidadeMedida || 'UN' }}
                                    @if (it.fragil) { · FRÁGIL }
                                  </span>
                                </div>
                                <span class="log-muted">Rastreio por venda: {{ it.numerosVenda.join(', ') || '-' }}</span>
                              </div>
                            }
                          </div>
                        }
                      } @else {
                        <p class="log-muted">Nenhum consolidado carregado para esta carga.</p>
                      }
                    </section>
                  }
                </ion-card-content>
              </ion-card>
            } @else {
              <apex-empty-state
                icon="list-outline"
                title="Selecione uma carga"
                description="Clique em uma carga à esquerda para visualizar barras de ocupação, reordenar paradas FIFO/LIFO ou imprimir romaneios."
              />
            }
          </section>
        }
      </main>

      <apex-print-preview-modal />
    </ion-content>
  `
})
export class LogisticsLoadsPage {
  private readonly api = inject(LogisticsApiService);
  readonly session = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly router = inject(Router);
  private readonly document = inject(DOCUMENT);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Cargas e Romaneios' }
  ];

  readonly cargaStatusOptions = Object.keys(CARGA_STATUS_LABELS) as CargaStatus[];
  readonly cargaStatusLabel = cargaStatusLabel;
  readonly cargaStatusTone = cargaStatusTone;
  readonly paradaStatusLabel = paradaStatusLabel;
  readonly paradaStatusTone = paradaStatusTone;
  readonly ordemEntregaStatusLabel = ordemEntregaStatusLabel;
  readonly formatDateBr = formatDateBr;
  readonly formatDateTimeBr = formatDateTimeBr;

  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly loadingConsolidado = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly cargas = signal<CargaResponse[]>([]);
  readonly selectedCarga = signal<CargaResponse | null>(null);
  readonly detailTab = signal<LoadDetailTab>('PARADAS');
  readonly romaneioConsolidado = signal<RomaneioConsolidadoClientesResponse | null>(null);

  readonly page = signal(0);
  readonly size = signal(20);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);

  readonly veiculos = signal<VeiculoLogistica[]>([]);
  readonly motoristas = signal<MotoristaLogistica[]>([]);
  readonly ajudantes = signal<AjudanteLogistica[]>([]);
  readonly rotas = signal<RotaEntrega[]>([]);
  readonly regioes = signal<RegiaoEntrega[]>([]);
  readonly eligibleOrders = signal<OrdemEntregaResponse[]>([]);

  readonly showForm = signal(false);
  readonly editingCargaId = signal<number | null>(null);
  readonly showCancelPanel = signal(false);
  readonly formAjudanteIds = signal<number[]>([]);
  readonly formOrdemIds = signal<number[]>([]);
  readonly selectedVehicleSignal = signal<VeiculoLogistica | null>(null);

  readonly addOrdemIds = signal<number[]>([]);
  readonly editableParadas = signal<CargaParadaResponse[]>([]);
  readonly paradasDirty = signal(false);

  // Filters
  filterStatus: CargaStatus | '' = '';
  filterVeiculoId: number | null = null;
  filterMotoristaId: number | null = null;
  filterRotaId: number | null = null;
  filterQ = '';

  // Form fields
  formDataProgramada = new Date().toISOString().slice(0, 10);
  formHorarioSaida = '08:00';
  formVeiculoId: number | null = null;
  formMotoristaId: number | null = null;
  formRotaId: number | null = null;
  formRegiaoId: number | null = null;
  formCapacidadeVolumesMax: number | null = null;
  formObservacoes = '';
  formAutorizarSobrecarga = false;
  formSobrecargaJustificativa = '';

  // Add orders overload override
  addAutorizarSobrecarga = false;
  addSobrecargaJustificativa = '';

  // Cancel
  cancelMotivo = '';

  readonly canPlanLoad = computed(() => this.session.hasAnyRole(LOGISTICS_LOAD_PLAN_ROLES));
  readonly canAuthorizeDispatch = computed(() => this.session.hasAnyRole(LOGISTICS_DISPATCH_AUTHORIZE_ROLES));
  readonly canCancelLoad = computed(() => this.session.hasAnyRole(LOGISTICS_CANCEL_ROLES));

  readonly availableOrdersForSelectedLoad = computed(() => {
    const linked = new Set((this.selectedCarga()?.paradas ?? []).map((p) => p.ordemEntregaId));
    return this.eligibleOrders().filter((o) => !linked.has(o.id));
  });

  readonly draftCapacityPreview = computed(() => {
    const selectedIds = new Set(this.formOrdemIds());
    const chosen = this.eligibleOrders().filter((o) => selectedIds.has(o.id));
    const pesoKg = chosen.reduce((acc, o) => acc + Number(o.pesoTotalKg || 0), 0);
    const volumeM3 = chosen.reduce((acc, o) => acc + Number(o.volumeTotalM3 || 0), 0);
    const volumes = chosen.reduce((acc, o) => acc + Number(o.quantidadeVolumes || 0), 0);
    const veh = this.selectedVehicleSignal();
    const maxPesoKg = Number(veh?.capacidadePesoKg || 0);
    const maxVolumeM3 = Number(veh?.capacidadeVolumeM3 || 0);
    const maxVolumes = Number(this.formCapacidadeVolumesMax || 0);
    const pesoPct = maxPesoKg > 0 ? (pesoKg / maxPesoKg) * 100 : 0;
    const volumePct = maxVolumeM3 > 0 ? (volumeM3 / maxVolumeM3) * 100 : 0;
    const volumesPct = maxVolumes > 0 ? (volumes / maxVolumes) * 100 : 0;
    return {
      pesoKg,
      volumeM3,
      volumes,
      maxPesoKg,
      maxVolumeM3,
      maxVolumes,
      pesoPct,
      volumePct,
      volumesPct,
      sobrecarga: pesoPct > 100 || volumePct > 100 || (maxVolumes > 0 && volumesPct > 100)
    };
  });

  constructor() {
    this.loadCatalogs();
    this.loadCargas();
  }

  loadCatalogs(): void {
    forkJoin({
      veiculos: this.api.listVeiculos().pipe(catchError(() => of([]))),
      motoristas: this.api.listMotoristas().pipe(catchError(() => of([]))),
      ajudantes: this.api.listAjudantes().pipe(catchError(() => of([]))),
      rotas: this.api.listRotas().pipe(catchError(() => of([]))),
      regioes: this.api.listRegioes().pipe(catchError(() => of([])))
    }).subscribe(({ veiculos, motoristas, ajudantes, rotas, regioes }) => {
      this.veiculos.set(veiculos.filter((v) => v.ativo !== false));
      this.motoristas.set(motoristas.filter((m) => m.ativo !== false));
      this.ajudantes.set(ajudantes.filter((a) => a.ativo !== false));
      this.rotas.set(rotas.filter((r) => r.ativo !== false));
      this.regioes.set(regioes.filter((rg) => rg.ativo !== false));
    });
  }

  loadEligibleOrders(): void {
    this.api
      .listarOrdensEntrega({ status: 'AGUARDANDO_CARREGAMENTO', size: 100 })
      .pipe(catchError(() => of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 100 })))
      .subscribe((res) => this.eligibleOrders.set(res.content));
  }

  loadCargas(): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    const query: CargaListQuery = {
      status: this.filterStatus || undefined,
      veiculoId: this.filterVeiculoId ?? undefined,
      motoristaId: this.filterMotoristaId ?? undefined,
      rotaId: this.filterRotaId ?? undefined,
      q: this.filterQ.trim() || undefined,
      page: this.page(),
      size: this.size()
    };
    this.api
      .listarCargas(query)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar cargas/romaneios.').message]);
          return of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: this.size() });
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        this.cargas.set(res.content);
        this.totalElements.set(res.totalElements);
        this.totalPages.set(res.totalPages);
        const currentId = this.selectedCarga()?.id;
        if (currentId) {
          const found = res.content.find((c) => c.id === currentId);
          if (found) {
            this.applySelectedCarga(found);
          }
        }
      });
  }

  applyFilters(): void {
    this.page.set(0);
    this.loadCargas();
  }

  clearFilters(): void {
    this.filterStatus = '';
    this.filterVeiculoId = null;
    this.filterMotoristaId = null;
    this.filterRotaId = null;
    this.filterQ = '';
    this.page.set(0);
    this.loadCargas();
  }

  goPage(target: number): void {
    if (target < 0 || target >= this.totalPages()) return;
    this.page.set(target);
    this.loadCargas();
  }

  selectCarga(carga: CargaResponse): void {
    this.showCancelPanel.set(false);
    this.addOrdemIds.set([]);
    this.romaneioConsolidado.set(null);
    this.applySelectedCarga(carga);
    this.loadEligibleOrders();
    this.api
      .obterCarga(carga.id)
      .pipe(catchError(() => of(carga)))
      .subscribe((detail) => {
        this.applySelectedCarga(detail);
        if (this.detailTab() === 'CONSOLIDADO_CLIENTES') {
          this.loadRomaneioConsolidado(detail.id);
        }
      });
  }

  setDetailTab(tab: LoadDetailTab): void {
    this.detailTab.set(tab);
    const carga = this.selectedCarga();
    if (tab === 'CONSOLIDADO_CLIENTES' && carga) {
      this.loadRomaneioConsolidado(carga.id);
    }
  }

  loadRomaneioConsolidado(cargaId: number): void {
    this.loadingConsolidado.set(true);
    this.api
      .obterRomaneioPorCliente(cargaId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar romaneio consolidado por cliente.').message]);
          return of(null);
        }),
        finalize(() => this.loadingConsolidado.set(false))
      )
      .subscribe((res) => this.romaneioConsolidado.set(res));
  }

  openCreateForm(): void {
    if (this.showForm() && !this.editingCargaId()) {
      this.closeForm();
      return;
    }
    this.editingCargaId.set(null);
    this.formDataProgramada = new Date().toISOString().slice(0, 10);
    this.formHorarioSaida = '08:00';
    this.formVeiculoId = null;
    this.selectedVehicleSignal.set(null);
    this.formMotoristaId = null;
    this.formRotaId = null;
    this.formRegiaoId = null;
    this.formCapacidadeVolumesMax = null;
    this.formObservacoes = '';
    this.formAutorizarSobrecarga = false;
    this.formSobrecargaJustificativa = '';
    this.formAjudanteIds.set([]);
    this.formOrdemIds.set([]);
    this.showForm.set(true);
    this.loadEligibleOrders();
  }

  openEditForm(carga: CargaResponse): void {
    this.editingCargaId.set(carga.id);
    this.formDataProgramada = carga.dataProgramada ?? '';
    this.formHorarioSaida = carga.horarioPrevistoSaida ?? '';
    this.formVeiculoId = carga.veiculoId ?? null;
    this.onFormVehicleChange(this.formVeiculoId);
    this.formMotoristaId = carga.motoristaId ?? null;
    this.formRotaId = carga.rotaId ?? null;
    this.formRegiaoId = carga.regiaoId ?? null;
    this.formCapacidadeVolumesMax = carga.capacidade?.capacidadeVolumesMax ?? null;
    this.formObservacoes = carga.observacoes ?? '';
    this.formAutorizarSobrecarga = Boolean(carga.capacidade?.sobrecargaAutorizada);
    this.formSobrecargaJustificativa = carga.capacidade?.sobrecargaJustificativa ?? '';
    this.formAjudanteIds.set((carga.ajudantes ?? []).map((a) => a.ajudanteId));
    this.showForm.set(true);
  }

  closeForm(): void {
    this.showForm.set(false);
    this.editingCargaId.set(null);
  }

  onFormVehicleChange(veiculoId: number | null): void {
    const found = this.veiculos().find((v) => v.id === veiculoId) ?? null;
    this.selectedVehicleSignal.set(found);
  }

  isAjudanteSelected(id: number): boolean {
    return this.formAjudanteIds().includes(id);
  }

  toggleAjudante(id: number): void {
    const cur = this.formAjudanteIds();
    this.formAjudanteIds.set(cur.includes(id) ? cur.filter((x) => x !== id) : [...cur, id]);
  }

  isFormOrderSelected(id: number): boolean {
    return this.formOrdemIds().includes(id);
  }

  toggleFormOrder(id: number): void {
    const cur = this.formOrdemIds();
    this.formOrdemIds.set(cur.includes(id) ? cur.filter((x) => x !== id) : [...cur, id]);
  }

  saveCarga(): void {
    if (!this.formDataProgramada) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    const editId = this.editingCargaId();

    const obs$ = editId
      ? this.api.atualizarCarga(editId, {
          dataProgramada: this.formDataProgramada,
          horarioPrevistoSaida: this.formHorarioSaida || undefined,
          veiculoId: this.formVeiculoId ?? undefined,
          motoristaId: this.formMotoristaId ?? undefined,
          rotaId: this.formRotaId ?? undefined,
          regiaoId: this.formRegiaoId ?? undefined,
          ajudanteIds: this.formAjudanteIds(),
          capacidadeVolumesMax: this.formCapacidadeVolumesMax ?? undefined,
          autorizarSobrecarga: this.formAutorizarSobrecarga || undefined,
          sobrecargaJustificativa: this.formAutorizarSobrecarga ? this.formSobrecargaJustificativa.trim() : undefined,
          observacoes: this.formObservacoes.trim() || undefined
        })
      : this.api.criarCarga({
          dataProgramada: this.formDataProgramada,
          horarioPrevistoSaida: this.formHorarioSaida || undefined,
          veiculoId: this.formVeiculoId ?? undefined,
          motoristaId: this.formMotoristaId ?? undefined,
          rotaId: this.formRotaId ?? undefined,
          regiaoId: this.formRegiaoId ?? undefined,
          ajudanteIds: this.formAjudanteIds(),
          ordemEntregaIds: this.formOrdemIds(),
          capacidadeVolumesMax: this.formCapacidadeVolumesMax ?? undefined,
          autorizarSobrecarga: this.formAutorizarSobrecarga || undefined,
          sobrecargaJustificativa: this.formAutorizarSobrecarga ? this.formSobrecargaJustificativa.trim() : undefined,
          observacoes: this.formObservacoes.trim() || undefined
        });

    obs$
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao salvar carga/romaneio.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((saved) => {
        if (!saved) return;
        this.toast.success(`Carga ${saved.numeroRomaneio} salva com sucesso.`);
        this.applySelectedCarga(saved);
        this.closeForm();
        this.loadCargas();
      });
  }

  isAddOrderSelected(id: number): boolean {
    return this.addOrdemIds().includes(id);
  }

  toggleAddOrder(id: number): void {
    const cur = this.addOrdemIds();
    this.addOrdemIds.set(cur.includes(id) ? cur.filter((x) => x !== id) : [...cur, id]);
  }

  adicionarOrdensNaCarga(carga: CargaResponse): void {
    if (this.addOrdemIds().length === 0) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .adicionarOrdensCarga(carga.id, {
        ordemEntregaIds: this.addOrdemIds(),
        autorizarSobrecarga: this.addAutorizarSobrecarga || undefined,
        sobrecargaJustificativa: this.addAutorizarSobrecarga ? this.addSobrecargaJustificativa.trim() : undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao adicionar ordens à carga.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.addOrdemIds.set([]);
        this.addAutorizarSobrecarga = false;
        this.addSobrecargaJustificativa = '';
        this.loadEligibleOrders();
        this.toast.success('Ordens adicionadas à carga.');
      });
  }

  removerOrdemDaCarga(carga: CargaResponse, ordemId: number): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .removerOrdemCarga(carga.id, ordemId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao remover ordem da carga.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.loadEligibleOrders();
        this.toast.success('Ordem removida da carga.');
      });
  }

  moveParada(index: number, delta: -1 | 1): void {
    const list = [...this.editableParadas()];
    const target = index + delta;
    if (target < 0 || target >= list.length) return;
    const [moved] = list.splice(index, 1);
    list.splice(target, 0, moved);
    this.editableParadas.set(list);
    this.paradasDirty.set(true);
  }

  salvarOrdemParadas(carga: CargaResponse): void {
    const paradas = this.editableParadas().map((p) => ({
      ordemEntregaId: p.ordemEntregaId,
      horarioPrevisto: p.horarioPrevisto ?? undefined,
      prioridade: p.prioridade
    }));
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .reordenarParadasCarga(carga.id, { paradas })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao reordenar paradas FIFO/LIFO.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.toast.success('Sequência FIFO/LIFO atualizada.');
      });
  }

  toggleCancelCargaPanel(): void {
    this.showCancelPanel.set(!this.showCancelPanel());
    this.cancelMotivo = '';
  }

  confirmarCancelamentoCarga(carga: CargaResponse): void {
    if (this.cancelMotivo.trim().length < 5) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .cancelarCarga(carga.id, { motivo: this.cancelMotivo.trim() })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao cancelar carga.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.showCancelPanel.set(false);
        this.toast.success(`Carga ${updated.numeroRomaneio} cancelada.`);
      });
  }

  openRomaneioPreview(carga: CargaResponse, agruparPorCliente: boolean): void {
    const doc = this.printService.fromRomaneio(carga, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Logística',
      agruparPorCliente,
      consolidado: agruparPorCliente ? this.romaneioConsolidado() : null
    });
    this.printService.openPreview(doc, 'A4');
  }

  openLifoPreview(carga: CargaResponse): void {
    const doc = this.printService.fromRelatorioCarregamento(carga, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Logística'
    });
    this.printService.openPreview(doc, 'A4');
  }

  downloadRomaneioPdf(carga: CargaResponse, agruparPorCliente: boolean): void {
    this.busy.set(true);
    this.api
      .baixarPdfRomaneio(carga.id, agruparPorCliente)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao baixar PDF do romaneio.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((blob) => {
        if (!blob) return;
        const name = agruparPorCliente
          ? `romaneio-clientes-${carga.numeroRomaneio}.pdf`
          : `romaneio-${carga.numeroRomaneio}.pdf`;
        this.triggerBlobDownload(blob, name);
        this.toast.success('PDF do Romaneio gerado.');
        this.selectCarga(carga);
      });
  }

  downloadLifoPdf(carga: CargaResponse): void {
    this.busy.set(true);
    this.api
      .baixarPdfCarregamentoLifo(carga.id)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao baixar PDF de carregamento LIFO.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((blob) => {
        if (!blob) return;
        this.triggerBlobDownload(blob, `carregamento-lifo-${carga.numeroRomaneio}.pdf`);
        this.toast.success('PDF de Carregamento LIFO gerado.');
        this.selectCarga(carga);
      });
  }

  volumesPct(carga: CargaResponse): number {
    const max = carga.capacidade?.capacidadeVolumesMax ?? 0;
    if (!max || max <= 0) return 0;
    return ((carga.capacidade?.volumesTotais ?? 0) / max) * 100;
  }

  clampPct(val: number): number {
    return Math.max(0, Math.min(100, Number(val || 0)));
  }

  canCancelCarga(carga: CargaResponse): boolean {
    return carga.status === 'PLANEJADA' || carga.status === 'EM_CARREGAMENTO' || carga.status === 'CARREGADA';
  }

  goToDispatch(cargaId?: number): void {
    void this.router.navigate(
      ['/logistics/dispatch'],
      cargaId ? { queryParams: { cargaId } } : undefined
    );
  }

  private applySelectedCarga(carga: CargaResponse): void {
    this.selectedCarga.set(carga);
    const sorted = [...(carga.paradas ?? [])].sort((a, b) => a.sequenciaEntregaFifo - b.sequenciaEntregaFifo);
    this.editableParadas.set(sorted);
    this.paradasDirty.set(false);
  }

  private syncUpdatedCarga(updated: CargaResponse): void {
    this.applySelectedCarga(updated);
    this.cargas.set(this.cargas().map((c) => (c.id === updated.id ? updated : c)));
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
