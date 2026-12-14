import { CommonModule } from '@angular/common';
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
  CargaParadaResponse,
  CargaResponse,
  CargaStatus,
  ChecklistSaidaResponse,
  RegistrarCarregamentoRequest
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
  LOGISTICS_DISPATCH_AUTHORIZE_ROLES,
  LOGISTICS_LOADING_CONFIRM_ROLES,
  cargaStatusLabel,
  cargaStatusTone,
  paradaStatusLabel,
  paradaStatusTone
} from './logistics.constants';

type LoadingInputMode = 'HID' | 'ORDEM' | 'VOLUME' | 'ITEM';

@Component({
  selector: 'app-logistics-dispatch',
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
          title="Carregamento e Expedição"
          subtitle="Execute o carregamento em ordem LIFO via leitor HID (por ordem, volume ou item), valide o Checklist Pré-Saída (9 itens) e autorize a saída."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="goToLoads()">
            <ion-icon slot="start" name="list-outline" aria-hidden="true"></ion-icon>
            Cargas e Romaneios
          </ion-button>
          <ion-button fill="outline" type="button" (click)="loadQueue()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <nav class="log-tabs" role="tablist" aria-label="Fila operacional de expedição">
          @for (tab of statusTabs; track tab.value) {
            <button
              type="button"
              role="tab"
              class="log-tab-btn"
              [class.is-active]="filterStatus === tab.value"
              [attr.aria-selected]="filterStatus === tab.value"
              (click)="selectStatusTab(tab.value)"
            >
              {{ tab.label }}
            </button>
          }
        </nav>

        <section class="log-filter-bar" aria-label="Busca na fila de expedição">
          <label class="apex-field">
            <span>Buscar Romaneio / Placa / Motorista</span>
            <input type="text" [(ngModel)]="filterQ" (keyup.enter)="loadQueue()" placeholder="ROM-0001, ABC1D23..." />
          </label>
          <div class="log-actions-row">
            <ion-button size="small" type="button" (click)="loadQueue()">
              <ion-icon slot="start" name="search-outline" aria-hidden="true"></ion-icon>
              Buscar
            </ion-button>
          </div>
        </section>

        @if (loading()) {
          <apex-skeleton height="220px" />
        } @else if (cargas().length === 0) {
          <apex-empty-state
            icon="send-outline"
            title="Nenhuma carga na fila de expedição"
            description="Planeje cargas em Cargas e Romaneios ou altere o filtro de status acima."
          />
        } @else {
          <section class="log-grid-2">
            <ion-card>
              <ion-card-content class="log-card-pad">
                <div class="log-row-head">
                  <strong>Fila de Expedição ({{ cargas().length }})</strong>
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
                      {{ carga.veiculoPlaca || 'Sem veículo' }} · {{ carga.motoristaNome || 'Sem motorista' }}
                      · {{ formatDateBr(carga.dataProgramada) }}
                    </span>
                    <div class="log-row-head">
                      <span class="log-muted">
                        Carregadas: {{ countLoadedStops(carga) }}/{{ carga.paradas.length }}
                        · {{ carga.capacidade.pesoTotalKg | number: '1.1-2' }} kg
                      </span>
                      @if (carga.capacidade.sobrecargaDetectada) {
                        <span class="apex-pill apex-pill--danger">Sobrecarga</span>
                      }
                    </div>
                  </button>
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
                        Veículo: {{ carga.veiculoPlaca || '-' }} {{ carga.veiculoModelo || '' }}
                        · Motorista: {{ carga.motoristaNome || '-' }}
                        @if (carga.motoristaCnh) { (CNH {{ carga.motoristaCnh }}) }
                      </p>
                      <p class="log-muted">
                        Rota: {{ carga.rotaNome || '-' }} · Ajudantes: {{ ajudantesSummary(carga) }}
                      </p>
                    </div>
                    <apex-status-badge [tone]="cargaStatusTone(carga.status)">
                      {{ cargaStatusLabel(carga.status) }}
                    </apex-status-badge>
                  </div>

                  <div class="log-actions-row">
                    <ion-button size="small" fill="outline" type="button" (click)="openLifoPreview(carga)">
                      <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                      Plano LIFO
                    </ion-button>
                    <ion-button size="small" fill="outline" type="button" (click)="openRomaneioPreview(carga)">
                      <ion-icon slot="start" name="document-text-outline" aria-hidden="true"></ion-icon>
                      Romaneio
                    </ion-button>
                    @if (canConfirmLoading() && carga.status === 'PLANEJADA') {
                      <ion-button size="small" type="button" (click)="iniciarCarregamento(carga)" [disabled]="busy()">
                        <ion-icon slot="start" name="play-outline" aria-hidden="true"></ion-icon>
                        Iniciar Carregamento
                      </ion-button>
                    }
                  </div>

                  <section class="log-subpanel" aria-label="Resumo consolidado da carga antes da saída">
                    <strong>Resumo Consolidado Pré-Saída</strong>
                    <div class="log-chip-list">
                      <span class="apex-pill apex-pill--info">Paradas: {{ countLoadedStops(carga) }}/{{ carga.paradas.length }} carregadas</span>
                      <span class="apex-pill apex-pill--info">Volumes: {{ carga.capacidade.volumesTotais }}</span>
                      <span class="apex-pill apex-pill--info">Peso: {{ carga.capacidade.pesoTotalKg | number: '1.1-2' }} kg</span>
                      <span class="apex-pill apex-pill--info">Volume: {{ carga.capacidade.volumeTotalM3 | number: '1.2-3' }} m³</span>
                      <span class="apex-pill apex-pill--info">Checklist: {{ checklistApprovedCount() }}/{{ checklistTotalCount() }}</span>
                    </div>
                  </section>

                  <section class="log-subpanel" aria-label="Checklist Pré-Saída com 9 validações">
                    <div class="log-row-head">
                      <strong>Checklist Pré-Saída (9 Validações Obrigatórias)</strong>
                      <ion-button size="small" fill="outline" type="button" (click)="loadChecklist(carga.id)" [disabled]="loadingChecklist()">
                        <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
                        Reavaliar
                      </ion-button>
                    </div>

                    @if (loadingChecklist()) {
                      <apex-skeleton height="100px" />
                    } @else if (checklist(); as chk) {
                      <div
                        [class.log-banner-success]="chk.aptoParaSaida"
                        [class.log-banner-danger]="!chk.aptoParaSaida"
                        role="status"
                      >
                        <ion-icon
                          [name]="chk.aptoParaSaida ? 'checkmark-circle-outline' : 'close-circle-outline'"
                          aria-hidden="true"
                        ></ion-icon>
                        <strong>
                          {{ chk.aptoParaSaida ? 'Checklist 100% Aprovado · Carga Apta para Saída' : 'Pendências no Checklist · Resolva os itens em vermelho antes da saída' }}
                        </strong>
                      </div>

                      <div class="log-checklist-grid">
                        @for (item of chk.itens; track item.codigo) {
                          <div
                            class="log-checklist-item"
                            [class.is-pass]="item.aprovado"
                            [class.is-fail]="!item.aprovado"
                          >
                            <ion-icon
                              class="log-checklist-icon"
                              [name]="item.aprovado ? 'checkmark-circle-outline' : 'close-circle-outline'"
                              aria-hidden="true"
                            ></ion-icon>
                            <div>
                              <strong>#{{ item.codigo }} · {{ item.descricao }}</strong>
                              <p class="log-muted">{{ item.detalhe || (item.aprovado ? 'Aprovado' : 'Pendente') }}</p>
                            </div>
                          </div>
                        }
                      </div>
                    }
                  </section>

                  @if (canConfirmLoading() && carga.status === 'EM_CARREGAMENTO') {
                    <section class="log-scan-box" aria-label="Controle de carregamento com leitor HID">
                      <div class="log-row-head">
                        <strong>
                          <ion-icon name="barcode-outline" aria-hidden="true"></ion-icon>
                          Registro de Carregamento (Leitor HID / Ordem / Volume / Item)
                        </strong>
                      </div>

                      <div class="log-tabs" role="tablist" aria-label="Modo de registro de carregamento">
                        <button
                          type="button"
                          role="tab"
                          class="log-tab-btn"
                          [class.is-active]="inputMode() === 'HID'"
                          [attr.aria-selected]="inputMode() === 'HID'"
                          (click)="setInputMode('HID')"
                        >
                          Bipagem HID (Etiqueta / EAN)
                        </button>
                        <button
                          type="button"
                          role="tab"
                          class="log-tab-btn"
                          [class.is-active]="inputMode() === 'ORDEM'"
                          [attr.aria-selected]="inputMode() === 'ORDEM'"
                          (click)="setInputMode('ORDEM')"
                        >
                          Por Ordem Completa
                        </button>
                        <button
                          type="button"
                          role="tab"
                          class="log-tab-btn"
                          [class.is-active]="inputMode() === 'VOLUME'"
                          [attr.aria-selected]="inputMode() === 'VOLUME'"
                          (click)="setInputMode('VOLUME')"
                        >
                          Por Volume
                        </button>
                        <button
                          type="button"
                          role="tab"
                          class="log-tab-btn"
                          [class.is-active]="inputMode() === 'ITEM'"
                          [attr.aria-selected]="inputMode() === 'ITEM'"
                          (click)="setInputMode('ITEM')"
                        >
                          Por Item / Produto
                        </button>
                      </div>

                      <div class="log-form-grid">
                        @if (inputMode() === 'HID') {
                          <label class="apex-field">
                            <span>Código de Barras / Etiqueta (HID)</span>
                            <input
                              #hidInput
                              type="text"
                              maxlength="80"
                              [(ngModel)]="scanBarcode"
                              (keyup.enter)="submitLoadingRecord(carga)"
                              placeholder="Bipe a etiqueta do volume ou EAN do produto"
                            />
                          </label>
                          <label class="apex-field">
                            <span>Ordem (opcional)</span>
                            <select [(ngModel)]="scanOrdemId" aria-label="Ordem opcional">
                              <option [ngValue]="null">Identificar automaticamente</option>
                              @for (p of stopsLifo(); track p.ordemEntregaId) {
                                <option [ngValue]="p.ordemEntregaId">LIFO #{{ p.ordemCarregamentoLifo }} · {{ p.numeroOrdem }}</option>
                              }
                            </select>
                          </label>
                        } @else if (inputMode() === 'ORDEM') {
                          <label class="apex-field span-full">
                            <span>Selecionar Ordem da Carga</span>
                            <select [(ngModel)]="scanOrdemId" aria-label="Selecionar ordem">
                              <option [ngValue]="null">Selecione a ordem...</option>
                              @for (p of stopsLifo(); track p.ordemEntregaId) {
                                <option [ngValue]="p.ordemEntregaId">
                                  LIFO #{{ p.ordemCarregamentoLifo }} · {{ p.numeroOrdem }} · {{ p.clienteNome || 'Cliente' }}
                                </option>
                              }
                            </select>
                          </label>
                        } @else if (inputMode() === 'VOLUME') {
                          <label class="apex-field">
                            <span>Ordem</span>
                            <select [(ngModel)]="scanOrdemId" aria-label="Ordem do volume">
                              <option [ngValue]="null">Selecione a ordem...</option>
                              @for (p of stopsLifo(); track p.ordemEntregaId) {
                                <option [ngValue]="p.ordemEntregaId">LIFO #{{ p.ordemCarregamentoLifo }} · {{ p.numeroOrdem }}</option>
                              }
                            </select>
                          </label>
                          <label class="apex-field">
                            <span>ID do Volume</span>
                            <input type="number" min="1" [(ngModel)]="scanVolumeId" placeholder="Ex.: 101" />
                          </label>
                        } @else {
                          <label class="apex-field">
                            <span>Ordem</span>
                            <select [(ngModel)]="scanOrdemId" aria-label="Ordem do item">
                              <option [ngValue]="null">Selecione a ordem...</option>
                              @for (p of stopsLifo(); track p.ordemEntregaId) {
                                <option [ngValue]="p.ordemEntregaId">LIFO #{{ p.ordemCarregamentoLifo }} · {{ p.numeroOrdem }}</option>
                              }
                            </select>
                          </label>
                          <label class="apex-field">
                            <span>ID do Produto</span>
                            <input type="number" min="1" [(ngModel)]="scanProdutoId" placeholder="Ex.: 25" />
                          </label>
                          <label class="apex-field">
                            <span>Quantidade Carregada</span>
                            <input type="number" min="0.001" step="1" [(ngModel)]="scanQuantidade" />
                          </label>
                        }

                        <label class="apex-field">
                          <span>Divergência (se houver)</span>
                          <input type="text" maxlength="255" [(ngModel)]="scanDivergencia" placeholder="Opcional" />
                        </label>

                        <label class="apex-field">
                          <span>Observação</span>
                          <input type="text" maxlength="255" [(ngModel)]="scanObservacao" placeholder="Opcional" />
                        </label>
                      </div>

                      <div class="log-actions-row">
                        <ion-button type="button" (click)="submitLoadingRecord(carga)" [disabled]="busy() || !canSubmitLoadingRecord()">
                          <ion-icon slot="start" name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                          Registrar Carregamento
                        </ion-button>
                      </div>
                    </section>

                    <section class="log-subpanel" aria-label="Finalizar carregamento">
                      <strong>Finalizar Carregamento</strong>
                      <label class="log-check-row">
                        <input type="checkbox" [(ngModel)]="finishConfirmarPendentes" />
                        <span>Confirmar automaticamente paradas/volumes pendentes ao finalizar</span>
                      </label>
                      <label class="apex-field">
                        <span>Observação de Finalização</span>
                        <input type="text" maxlength="255" [(ngModel)]="finishObservacao" placeholder="Baú lacrado, conferido na doca 2" />
                      </label>
                      <div class="log-actions-row">
                        <ion-button type="button" (click)="finalizarCarregamento(carga)" [disabled]="busy()">
                          <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                          Finalizar Carregamento
                        </ion-button>
                      </div>
                    </section>
                  }

                  <section class="log-subpanel" aria-label="Paradas em ordem LIFO de carregamento">
                    <strong>Paradas em Ordem de Carregamento LIFO ({{ stopsLifo().length }})</strong>
                    @for (p of stopsLifo(); track p.ordemEntregaId) {
                      <div class="log-item-card">
                        <div class="log-row-head">
                          <div class="log-seq-pair">
                            <span class="log-seq-pill is-lifo">Carregar LIFO #{{ p.ordemCarregamentoLifo }}</span>
                            <span class="log-seq-pill is-fifo">Entrega FIFO #{{ p.sequenciaEntregaFifo }}</span>
                            <strong>{{ p.numeroOrdem }} · {{ p.clienteNome || 'Cliente' }}</strong>
                          </div>
                          <div class="log-chip-list">
                            <apex-status-badge [tone]="paradaStatusTone(p.statusParada)">
                              {{ paradaStatusLabel(p.statusParada) }}
                            </apex-status-badge>
                            @if (canConfirmLoading() && carga.status === 'EM_CARREGAMENTO' && !p.carregada) {
                              <ion-button size="small" type="button" (click)="quickLoadOrder(carga, p)" [disabled]="busy()">
                                Carregar Ordem
                              </ion-button>
                            }
                          </div>
                        </div>
                        <span class="log-muted">
                          {{ p.enderecoResumo || '-' }}
                          · {{ p.quantidadeVolumes }} vol. · {{ p.pesoTotalKg | number: '1.1-2' }} kg
                        </span>
                      </div>
                    }
                  </section>

                  @if (carga.registrosCarregamento.length > 0) {
                    <section class="log-subpanel" aria-label="Registros de carregamento">
                      <strong>Registros de Carregamento ({{ carga.registrosCarregamento.length }})</strong>
                      @for (reg of carga.registrosCarregamento; track reg.id) {
                        <div class="log-rateio-box">
                          <div class="log-row-head">
                            <strong>
                              @if (reg.codigoBarrasLido) { Bip: {{ reg.codigoBarrasLido }} }
                              @else if (reg.volumeId) { Volume #{{ reg.volumeId }} }
                              @else if (reg.produtoId) { Produto #{{ reg.produtoId }} }
                              @else { Ordem #{{ reg.ordemEntregaId }} }
                            </strong>
                            <span class="log-muted">{{ reg.concluidoEm ? formatDateTimeBr(reg.concluidoEm) : '-' }}</span>
                          </div>
                          <span class="log-muted">
                            @if (reg.quantidadeCarregada !== null && reg.quantidadeCarregada !== undefined) { Qtd: {{ reg.quantidadeCarregada }} · }
                            @if (reg.divergencia) { Divergência: {{ reg.divergencia }} · }
                            {{ reg.observacao || 'Registrado com idempotência' }}
                          </span>
                        </div>
                      }
                    </section>
                  }

                  @if (carga.status === 'EM_TRANSITO') {
                    <div class="log-banner-success" role="status">
                      <ion-icon name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                      <strong>
                        Saída Autorizada · Despachada em {{ carga.saidaEm ? formatDateTimeBr(carga.saidaEm) : '-' }}
                      </strong>
                    </div>
                  } @else if (canAuthorizeDispatch()) {
                    <section class="log-subpanel" aria-label="Autorização de saída da carga">
                      <strong>
                        <ion-icon name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
                        Autorizar Saída da Carga (DISPATCH_AUTHORIZE)
                      </strong>
                      <p class="log-muted">
                        A saída exige carga no status CARREGADA e aprovação de 100% dos 9 itens do Checklist Pré-Saída. Operação protegida por idempotência forte.
                      </p>
                      <label class="apex-field">
                        <span>Observação da Autorização de Saída</span>
                        <input type="text" maxlength="255" [(ngModel)]="dispatchObservacao" placeholder="Lacre verificado, motorista liberado" />
                      </label>
                      <div class="log-actions-row">
                        <ion-button
                          color="success"
                          type="button"
                          (click)="autorizarSaida(carga)"
                          [disabled]="busy() || !canExecuteDispatchNow(carga)"
                        >
                          <ion-icon slot="start" name="send-outline" aria-hidden="true"></ion-icon>
                          Autorizar Saída
                        </ion-button>
                      </div>
                    </section>
                  }
                </ion-card-content>
              </ion-card>
            } @else {
              <apex-empty-state
                icon="send-outline"
                title="Selecione uma carga"
                description="Escolha uma carga à esquerda para avaliar o checklist de 9 itens, registrar carregamento LIFO e autorizar a saída."
              />
            }
          </section>
        }
      </main>

      <apex-print-preview-modal />
    </ion-content>
  `
})
export class LogisticsDispatchPage {
  @ViewChild('hidInput') hidInput?: ElementRef<HTMLInputElement>;

  private readonly api = inject(LogisticsApiService);
  readonly session = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly printService = inject(CommercialDocumentPrintService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Carregamento e Expedição' }
  ];

  readonly statusTabs: ReadonlyArray<{ value: CargaStatus | ''; label: string }> = [
    { value: '', label: 'Todas' },
    { value: 'PLANEJADA', label: 'Planejadas' },
    { value: 'EM_CARREGAMENTO', label: 'Em Carregamento' },
    { value: 'CARREGADA', label: 'Carregadas' },
    { value: 'EM_TRANSITO', label: 'Em Trânsito' }
  ];

  readonly cargaStatusLabel = cargaStatusLabel;
  readonly cargaStatusTone = cargaStatusTone;
  readonly paradaStatusLabel = paradaStatusLabel;
  readonly paradaStatusTone = paradaStatusTone;
  readonly formatDateBr = formatDateBr;
  readonly formatDateTimeBr = formatDateTimeBr;

  readonly loading = signal(false);
  readonly loadingChecklist = signal(false);
  readonly busy = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly cargas = signal<CargaResponse[]>([]);
  readonly selectedCarga = signal<CargaResponse | null>(null);
  readonly checklist = signal<ChecklistSaidaResponse | null>(null);
  readonly inputMode = signal<LoadingInputMode>('HID');

  filterStatus: CargaStatus | '' = '';
  filterQ = '';

  // Loading form
  scanBarcode = '';
  scanOrdemId: number | null = null;
  scanVolumeId: number | null = null;
  scanProdutoId: number | null = null;
  scanQuantidade: number | null = 1;
  scanDivergencia = '';
  scanObservacao = '';

  // Finish loading
  finishConfirmarPendentes = false;
  finishObservacao = '';

  // Dispatch authorize
  dispatchObservacao = '';

  readonly canConfirmLoading = computed(() => this.session.hasAnyRole(LOGISTICS_LOADING_CONFIRM_ROLES));
  readonly canAuthorizeDispatch = computed(() => this.session.hasAnyRole(LOGISTICS_DISPATCH_AUTHORIZE_ROLES));

  readonly stopsLifo = computed(() =>
    [...(this.selectedCarga()?.paradas ?? [])].sort((a, b) => a.ordemCarregamentoLifo - b.ordemCarregamentoLifo)
  );

  readonly checklistTotalCount = computed(() => this.checklist()?.itens.length ?? 9);
  readonly checklistApprovedCount = computed(
    () => (this.checklist()?.itens ?? []).filter((it) => it.aprovado).length
  );

  constructor() {
    const queryCargaId = Number(this.route.snapshot.queryParamMap.get('cargaId'));
    this.loadQueue(Number.isFinite(queryCargaId) && queryCargaId > 0 ? queryCargaId : undefined);
  }

  selectStatusTab(status: CargaStatus | ''): void {
    this.filterStatus = status;
    this.loadQueue();
  }

  loadQueue(autoSelectCargaId?: number): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    this.api
      .listarCargas({
        status: this.filterStatus || undefined,
        q: this.filterQ.trim() || undefined,
        page: 0,
        size: 50
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar fila de expedição.').message]);
          return of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 50 });
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        this.cargas.set(res.content);
        const targetId = autoSelectCargaId ?? this.selectedCarga()?.id;
        if (targetId) {
          const found = res.content.find((c) => c.id === targetId);
          if (found) {
            this.selectCarga(found);
            return;
          }
          if (autoSelectCargaId) {
            this.api
              .obterCarga(autoSelectCargaId)
              .pipe(catchError(() => of(null)))
              .subscribe((detail) => {
                if (detail) {
                  this.selectedCarga.set(detail);
                  this.loadChecklist(detail.id);
                }
              });
          }
        }
      });
  }

  selectCarga(carga: CargaResponse): void {
    this.selectedCarga.set(carga);
    this.api
      .obterCarga(carga.id)
      .pipe(catchError(() => of(carga)))
      .subscribe((detail) => {
        this.selectedCarga.set(detail);
        this.loadChecklist(detail.id);
      });
  }

  loadChecklist(cargaId: number): void {
    this.loadingChecklist.set(true);
    this.api
      .avaliarChecklistSaida(cargaId)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao avaliar checklist pré-saída.').message]);
          return of(null);
        }),
        finalize(() => this.loadingChecklist.set(false))
      )
      .subscribe((chk) => this.checklist.set(chk));
  }

  setInputMode(mode: LoadingInputMode): void {
    this.inputMode.set(mode);
    if (mode === 'HID') {
      setTimeout(() => this.hidInput?.nativeElement?.focus(), 0);
    }
  }

  canSubmitLoadingRecord(): boolean {
    switch (this.inputMode()) {
      case 'HID':
        return this.scanBarcode.trim().length > 0;
      case 'ORDEM':
        return this.scanOrdemId != null;
      case 'VOLUME':
        return this.scanVolumeId != null && this.scanVolumeId > 0;
      case 'ITEM':
        return this.scanOrdemId != null && this.scanProdutoId != null && (this.scanQuantidade ?? 0) > 0;
    }
  }

  iniciarCarregamento(carga: CargaResponse): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .iniciarCarregamentoCarga(carga.id)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível iniciar o carregamento.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.toast.success(`Carregamento iniciado para ${updated.numeroRomaneio}.`);
        setTimeout(() => this.hidInput?.nativeElement?.focus(), 0);
      });
  }

  submitLoadingRecord(carga: CargaResponse): void {
    if (!this.canSubmitLoadingRecord()) return;
    const mode = this.inputMode();
    const payload: RegistrarCarregamentoRequest = {
      ordemEntregaId: this.scanOrdemId ?? undefined,
      volumeId: mode === 'VOLUME' ? (this.scanVolumeId ?? undefined) : undefined,
      produtoId: mode === 'ITEM' ? (this.scanProdutoId ?? undefined) : undefined,
      codigoBarrasLido: mode === 'HID' ? this.scanBarcode.trim() : undefined,
      quantidadeCarregada: mode === 'ITEM' ? (this.scanQuantidade ?? undefined) : undefined,
      carregarOrdemCompleta: mode === 'ORDEM' ? true : undefined,
      divergencia: this.scanDivergencia.trim() || undefined,
      observacao: this.scanObservacao.trim() || undefined
    };

    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .registrarCarregamentoCarga(carga.id, payload)
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao registrar carregamento.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.scanBarcode = '';
        this.scanVolumeId = null;
        this.scanProdutoId = null;
        this.scanDivergencia = '';
        this.scanObservacao = '';
        this.toast.success('Carregamento registrado.');
        if (mode === 'HID') {
          setTimeout(() => this.hidInput?.nativeElement?.focus(), 0);
        }
      });
  }

  quickLoadOrder(carga: CargaResponse, parada: CargaParadaResponse): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .registrarCarregamentoCarga(carga.id, {
        ordemEntregaId: parada.ordemEntregaId,
        carregarOrdemCompleta: true
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao carregar ordem completa.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.toast.success(`Ordem ${parada.numeroOrdem} marcada como carregada.`);
      });
  }

  finalizarCarregamento(carga: CargaResponse): void {
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .finalizarCarregamentoCarga(carga.id, {
        confirmarPendentes: this.finishConfirmarPendentes,
        observacao: this.finishObservacao.trim() || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Falha ao finalizar carregamento.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.finishConfirmarPendentes = false;
        this.finishObservacao = '';
        this.toast.success(`Carregamento finalizado. ${updated.numeroRomaneio} pronta para validação de saída.`);
      });
  }

  canExecuteDispatchNow(carga: CargaResponse): boolean {
    return (
      this.canAuthorizeDispatch() &&
      carga.status === 'CARREGADA' &&
      Boolean(this.checklist()?.aptoParaSaida)
    );
  }

  autorizarSaida(carga: CargaResponse): void {
    if (!this.canExecuteDispatchNow(carga)) return;
    this.busy.set(true);
    this.errorMessages.set([]);
    this.api
      .autorizarSaidaCarga(carga.id, { observacao: this.dispatchObservacao.trim() || undefined })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível autorizar a saída da carga.').message]);
          return of(null);
        }),
        finalize(() => this.busy.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.syncUpdatedCarga(updated);
        this.dispatchObservacao = '';
        this.toast.success(`Saída da carga ${updated.numeroRomaneio} autorizada com sucesso!`);
      });
  }

  openLifoPreview(carga: CargaResponse): void {
    const doc = this.printService.fromRelatorioCarregamento(carga, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Logística'
    });
    this.printService.openPreview(doc, 'A4');
  }

  openRomaneioPreview(carga: CargaResponse): void {
    const doc = this.printService.fromRomaneio(carga, {
      companyName: this.session.activeFilialNome() || 'Apex Gestor Logística'
    });
    this.printService.openPreview(doc, 'A4');
  }

  countLoadedStops(carga: CargaResponse): number {
    return (carga.paradas ?? []).filter((p) => p.carregada).length;
  }

  ajudantesSummary(carga: CargaResponse): string {
    const names = (carga.ajudantes ?? []).map((a) => a.nome);
    return names.length > 0 ? names.join(', ') : 'Nenhum';
  }

  goToLoads(): void {
    void this.router.navigate(['/logistics/loads']);
  }

  private syncUpdatedCarga(updated: CargaResponse): void {
    this.selectedCarga.set(updated);
    this.cargas.set(this.cargas().map((c) => (c.id === updated.id ? updated : c)));
    this.loadChecklist(updated.id);
  }
}
