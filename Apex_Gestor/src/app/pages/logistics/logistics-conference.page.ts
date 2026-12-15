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
import { catchError, finalize, forkJoin, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  ConferenciaResponse,
  DivergenciaSeparacaoResponse,
  EncaminhamentoDivergencia,
  RegistrarConferenciaItemRequest,
  SeparacaoLoteResponse,
  SeparacaoStatus
} from '../../core/models/logistics.models';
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
import {
  ENCAMINHAMENTO_DIVERGENCIA_OPTIONS,
  LOGISTICS_CONFERENCE_EXECUTE_ROLES,
  LOGISTICS_DIVERGENCE_APPROVE_ROLES,
  LOGISTICS_PICKING_VIEW_ROLES,
  conferenciaStatusLabel,
  conferenciaStatusTone,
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

type ConferenceQueueFilter = 'ALL' | 'AGUARDANDO_CONFERENCIA' | 'COM_DIVERGENCIA';

interface ConferenceItemDraft {
  separacaoItemId: number;
  quantidadeConferida: number;
  codigoBarrasLido: string;
  danificado: boolean;
  motivoDivergencia: string;
  encaminhamento: EncaminhamentoDivergencia | '';
}

interface ExtraBarcodeEntry {
  codigoBarrasLido: string;
  quantidadeConferida: number;
}

interface DivergenceApprovalDraft {
  encaminhamento: EncaminhamentoDivergencia | '';
  justificativa: string;
}

@Component({
  selector: 'app-logistics-conference',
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
    ApexStatusBadgeComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './logistics-shared.css',
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 2"
          title="Conferência de Mercadorias"
          subtitle="Execute conferência cega ou assistida com validação SoD, bipagem HID, controle de volumes e aprovação gerencial de divergências."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          @if (canOpenPicking()) {
            <ion-button fill="outline" type="button" (click)="goToPicking()">
              <ion-icon slot="start" name="layers-outline" aria-hidden="true"></ion-icon>
              Voltar ao Picking
            </ion-button>
          }
          <ion-button fill="outline" type="button" (click)="loadQueue()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (sodViolationMessage()) {
          <div class="log-banner-danger" role="alert">
            <ion-icon name="lock-closed-outline" aria-hidden="true"></ion-icon>
            <div>
              <strong>Bloqueio de Segregação de Funções (SoD · 403):</strong>
              <span> {{ sodViolationMessage() }}</span>
            </div>
          </div>
        }

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <nav class="log-tabs" role="tablist" aria-label="Filas de conferência">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="queueFilter() === 'ALL'"
            [attr.aria-selected]="queueFilter() === 'ALL'"
            (click)="queueFilter.set('ALL')"
          >
            Todos ({{ lotes().length }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="queueFilter() === 'AGUARDANDO_CONFERENCIA'"
            [attr.aria-selected]="queueFilter() === 'AGUARDANDO_CONFERENCIA'"
            (click)="queueFilter.set('AGUARDANDO_CONFERENCIA')"
          >
            Aguardando Conferência ({{ countByStatus('AGUARDANDO_CONFERENCIA') }})
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="queueFilter() === 'COM_DIVERGENCIA'"
            [attr.aria-selected]="queueFilter() === 'COM_DIVERGENCIA'"
            (click)="queueFilter.set('COM_DIVERGENCIA')"
          >
            Com Divergência ({{ countByStatus('COM_DIVERGENCIA') }})
          </button>
        </nav>

        <section class="log-grid-2">
          <ion-card>
            <ion-card-content class="log-card-pad">
              <div class="log-row-head">
                <strong>Fila de Conferência ({{ filteredLotes().length }})</strong>
                <input
                  type="text"
                  placeholder="Filtrar lote ou separador..."
                  aria-label="Filtrar lotes na fila de conferência"
                  [ngModel]="searchTerm()"
                  (ngModelChange)="searchTerm.set($event)"
                />
              </div>

              @if (loading()) {
                <apex-skeleton height="140px" />
              } @else if (filteredLotes().length === 0) {
                <apex-empty-state
                  icon="checkmark-done-outline"
                  title="Fila de conferência vazia"
                  description="Não há lotes aguardando conferência ou com divergência pendente."
                />
              } @else {
                @for (lote of filteredLotes(); track lote.id) {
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
                      <span class="apex-pill">{{ lote.totalItens }} item(ns)</span>
                      @if (lote.totalDivergenciasAbertas > 0) {
                        <span class="apex-pill apex-pill--danger">
                          {{ lote.totalDivergenciasAbertas }} divergência(s)
                        </span>
                      }
                    </div>
                    <span class="log-muted">
                      Separador: {{ lote.separadorNome || 'Não informado' }}
                      @if (lote.conferenciaAtual) {
                        · Conf.: {{ conferenciaStatusLabel(lote.conferenciaAtual.status) }}
                      }
                    </span>
                  </button>
                }
              }
            </ion-card-content>
          </ion-card>

          <ion-card>
            <ion-card-content class="log-card-pad">
              @if (!selectedLote()) {
                <apex-empty-state
                  icon="shield-checkmark-outline"
                  title="Selecione um lote para conferir"
                  description="Escolha um lote à esquerda para iniciar a conferência (com verificação SoD) ou aprovar divergências."
                />
              } @else {
                @let lote = selectedLote()!;
                @let conf = activeConferencia();
                <div class="log-row-head">
                  <div>
                    <strong>{{ lote.codigoLote }} · {{ modalidadeLabel($any(lote.modalidadeCanal)) }}</strong>
                    <p class="log-muted">
                      Separador: {{ lote.separadorNome || 'Não informado' }} · Criado em {{ formatDt(lote.criadoEm) }}
                    </p>
                  </div>
                  <apex-status-badge [tone]="separacaoStatusTone(lote.status)">
                    {{ separacaoStatusLabel(lote.status) }}
                  </apex-status-badge>
                </div>

                @if (!conf) {
                  <section class="log-scan-box" aria-label="Iniciar Conferência">
                    <strong>Iniciar Conferência do Lote</strong>
                    <p class="log-muted">
                      O servidor valida Segregação de Funções (SoD): o separador não pode conferir o próprio lote.
                    </p>
                    <div class="log-form-grid">
                      <label class="apex-field">
                        <span>Volumes Esperados (opcional)</span>
                        <input type="number" min="0" [(ngModel)]="initVolumesEsperados" />
                      </label>
                      <label class="apex-field">
                        <span>Observações Iniciais</span>
                        <input type="text" maxlength="500" [(ngModel)]="initObservacoes" />
                      </label>
                    </div>
                    <div class="log-actions-row">
                      <ion-button
                        type="button"
                        [disabled]="saving() || !canExecuteConference()"
                        (click)="iniciarConferencia(lote)"
                      >
                        <ion-icon slot="start" name="play-outline" aria-hidden="true"></ion-icon>
                        {{ saving() ? 'Iniciando...' : 'Iniciar Conferência' }}
                      </ion-button>
                    </div>
                  </section>
                } @else {
                  <div class="log-row-head">
                    <div class="log-chip-list">
                      <strong>Conferência #{{ conf.id }}</strong>
                      <apex-status-badge [tone]="conferenciaStatusTone(conf.status)">
                        {{ conferenciaStatusLabel(conf.status) }}
                      </apex-status-badge>
                      @if (conf.conferenciaCega) {
                        <span class="apex-pill apex-pill--warning">
                          <ion-icon name="eye-off-outline" aria-hidden="true"></ion-icon>
                          Conferência Cega
                        </span>
                      }
                    </div>
                    <span class="log-muted">
                      Conferente: {{ conf.conferenteNome || conf.criadoPor || '-' }}
                    </span>
                  </div>

                  @if (isBlindActive()) {
                    <div class="log-banner-warn" role="status">
                      <ion-icon name="eye-off-outline" aria-hidden="true"></ion-icon>
                      <span>
                        <strong>Modo Conferência Cega Ativo:</strong> as quantidades esperadas estão ocultas.
                        Bipe ou conte fisicamente cada item e informe os volumes conferidos.
                      </span>
                    </div>
                  }

                  @if (conf.status === 'CONCLUIDA') {
                    <div class="log-banner-success" role="status">
                      <ion-icon name="checkmark-circle-outline" aria-hidden="true"></ion-icon>
                      <span>
                        <strong>Conferência concluída</strong> em {{ formatDt(conf.concluidoEm) }}.
                        @if (lote.modalidadeCanal === 'RETIRADA_EXPEDICAO') {
                          Pedido liberado para retirada no balcão de expedição!
                        } @else {
                          Lote pronto para emissão de Ordem de Entrega / Manifesto.
                        }
                      </span>
                    </div>
                  }

                  @if (canRegisterCurrentConference()) {
                    <section class="log-scan-box" aria-label="Bipagem HID na Conferência">
                      <div class="log-row-head">
                        <strong>
                          <ion-icon name="barcode-outline" aria-hidden="true"></ion-icon>
                          Bipagem HID na Conferência
                        </strong>
                        <span class="log-muted">Bipe SKU ou embalagem alternativa e pressione Enter</span>
                      </div>
                      <div class="log-form-grid">
                        <label class="apex-field">
                          <span>Código de Barras</span>
                          <input
                            #confBarcodeInput
                            type="text"
                            maxlength="64"
                            placeholder="Bipe o código de barras..."
                            [(ngModel)]="scanBarcode"
                            (keyup.enter)="applyBarcodeScan()"
                          />
                        </label>
                        <label class="apex-field">
                          <span>Qtd. por Bipagem</span>
                          <input type="number" min="0.0001" step="1" [(ngModel)]="scanQty" />
                        </label>
                      </div>
                      <div class="log-actions-row">
                        <ion-button
                          size="small"
                          type="button"
                          [disabled]="!scanBarcode.trim()"
                          (click)="applyBarcodeScan()"
                        >
                          <ion-icon slot="start" name="barcode-outline" aria-hidden="true"></ion-icon>
                          Somar Leitura
                        </ion-button>
                      </div>
                    </section>

                    @if (extraBarcodes().length > 0) {
                      <div class="log-item-card is-divergent">
                        <strong>Leituras de Embalagem / Códigos Avulsos ({{ extraBarcodes().length }})</strong>
                        <p class="log-muted">
                          Serão validados pelo backend no registro (incluindo fator de embalagem alternativa ou detecção de produto incorreto).
                        </p>
                        @for (extra of extraBarcodes(); track $index) {
                          <div class="log-row-head">
                            <span>EAN/Código: <strong>{{ extra.codigoBarrasLido }}</strong> · Qtd: {{ extra.quantidadeConferida }}</span>
                            <ion-button size="small" fill="clear" color="danger" type="button" (click)="removeExtraBarcode($index)">
                              Remover
                            </ion-button>
                          </div>
                        }
                      </div>
                    }

                    <div class="log-card-pad" style="padding: 0;">
                      <strong>Contagem por Item ({{ conf.itens.length }})</strong>
                      @for (item of conf.itens; track item.id) {
                        @let draft = getDraft(item.id);
                        <article
                          class="log-item-card"
                          [class.is-fragile]="item.fragil || !!item.cuidadosEspeciais"
                          [class.is-divergent]="draft.danificado || item.status === 'DIVERGENTE'"
                        >
                          <div class="log-row-head">
                            <div class="log-chip-list">
                              <span class="apex-pill">{{ item.localizacaoCodigo || ('#' + item.ordemPicking) }}</span>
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
                            @if (!isBlindActive()) {
                              <span class="apex-pill apex-pill--info">
                                Esperado: {{ item.quantidadeSeparada ?? item.quantidadeSolicitada ?? 0 }} {{ item.unidadeMedida || 'UN' }}
                              </span>
                            } @else {
                              <span class="apex-pill">Esperado: Oculto (Cega)</span>
                            }
                          </div>

                          @if (item.fragil || item.cuidadosEspeciais) {
                            <span class="log-muted">
                              ⚠ {{ item.fragil ? 'FRÁGIL' : '' }} {{ item.cuidadosEspeciais || '' }}
                            </span>
                          }

                          <div class="log-form-grid">
                            <label class="apex-field">
                              <span>Quantidade Conferida *</span>
                              <input
                                type="number"
                                min="0"
                                step="0.001"
                                [(ngModel)]="draft.quantidadeConferida"
                              />
                            </label>
                            <label class="apex-field">
                              <span>Código de Barras Lido</span>
                              <input
                                type="text"
                                maxlength="64"
                                placeholder="EAN ou embalagem"
                                [(ngModel)]="draft.codigoBarrasLido"
                              />
                            </label>
                            <label class="log-check-row span-full">
                              <input type="checkbox" [(ngModel)]="draft.danificado" />
                              <span>Marcar item como danificado / avariado</span>
                            </label>
                            <label class="apex-field">
                              <span>Motivo de Divergência (se houver)</span>
                              <input
                                type="text"
                                maxlength="255"
                                placeholder="Ex.: Embalagem violada, sobra/falta..."
                                [(ngModel)]="draft.motivoDivergencia"
                              />
                            </label>
                            <label class="apex-field">
                              <span>Encaminhamento Sugerido</span>
                              <select [(ngModel)]="draft.encaminhamento">
                                <option value="">Automático / Padrão</option>
                                @for (opt of encaminhamentoOptions; track opt.value) {
                                  <option [value]="opt.value">{{ opt.label }}</option>
                                }
                              </select>
                            </label>
                          </div>
                        </article>
                      }
                    </div>

                    <div class="log-form-grid">
                      <label class="apex-field">
                        <span>
                          Volumes Conferidos
                          @if (!isBlindActive() && conf.volumesEsperados !== null && conf.volumesEsperados !== undefined) {
                            (Esperado: {{ conf.volumesEsperados }})
                          }
                        </span>
                        <input type="number" min="0" [(ngModel)]="volumesConferidos" />
                      </label>
                      <label class="apex-field">
                        <span>Observações da Conferência</span>
                        <input type="text" maxlength="500" [(ngModel)]="conferenciaObservacoes" />
                      </label>
                    </div>

                    <div class="log-actions-row">
                      <ion-button
                        color="success"
                        type="button"
                        [disabled]="saving()"
                        (click)="registrarConferencia(conf)"
                      >
                        <ion-icon slot="start" name="checkmark-done-outline" aria-hidden="true"></ion-icon>
                        {{ saving() ? 'Registrando...' : 'Registrar Conferência' }}
                      </ion-button>
                    </div>
                  }
                }

                @if (divergenciasAtuais().length > 0) {
                  <section class="log-card-pad" style="padding: 0;" aria-label="Painel de Divergências">
                    <strong>Painel de Divergências ({{ divergenciasAtuais().length }})</strong>
                    @for (div of divergenciasAtuais(); track div.id) {
                      @let approveDraft = getApprovalDraft(div);
                      <article class="log-item-card is-divergent">
                        <div class="log-row-head">
                          <strong>{{ div.descricaoProduto || ('Produto #' + div.produtoId) }} · {{ div.tipoDivergencia }}</strong>
                          <apex-status-badge [tone]="divergenciaStatusTone(div.statusResolucao)">
                            {{ divergenciaStatusLabel(div.statusResolucao) }}
                          </apex-status-badge>
                        </div>
                        <div class="log-chip-list">
                          <span class="apex-pill">Esperado: {{ div.quantidadeEsperada ?? 0 }}</span>
                          <span class="apex-pill">Encontrado: {{ div.quantidadeEncontrada ?? 0 }}</span>
                          <span class="apex-pill apex-pill--danger">Diferença: {{ div.quantidadeDiferenca ?? 0 }}</span>
                          @if (div.encaminhamento) {
                            <span class="apex-pill apex-pill--info">{{ encaminhamentoLabel(div.encaminhamento) }}</span>
                          }
                        </div>
                        @if (div.motivo) {
                          <span class="log-muted">Motivo: {{ div.motivo }}</span>
                        }
                        @if (div.justificativaResolucao) {
                          <span class="log-muted">
                            Resolução ({{ div.resolvidoPor || '-' }} em {{ formatDt(div.resolvidoEm) }}):
                            {{ div.justificativaResolucao }}
                          </span>
                        }

                        @if (div.statusResolucao === 'PENDENTE' && canApproveDivergence()) {
                          <div class="log-form-grid">
                            <label class="apex-field">
                              <span>Encaminhamento de Resolução</span>
                              <select [(ngModel)]="approveDraft.encaminhamento">
                                @for (opt of encaminhamentoOptions; track opt.value) {
                                  <option [value]="opt.value">{{ opt.label }}</option>
                                }
                              </select>
                            </label>
                            <label class="apex-field">
                              <span>Justificativa do Gestor *</span>
                              <input
                                type="text"
                                maxlength="255"
                                placeholder="Ex.: Aprovado envio parcial com saldo reagendado"
                                [(ngModel)]="approveDraft.justificativa"
                              />
                            </label>
                          </div>
                          <div class="log-actions-row">
                            <ion-button
                              size="small"
                              color="warning"
                              type="button"
                              [disabled]="saving() || !approveDraft.justificativa.trim()"
                              (click)="aprovarDivergencia(div)"
                            >
                              <ion-icon slot="start" name="shield-checkmark-outline" aria-hidden="true"></ion-icon>
                              Aprovar Divergência
                            </ion-button>
                          </div>
                        }
                      </article>
                    }
                  </section>
                }
              }
            </ion-card-content>
          </ion-card>
        </section>
      </main>
    </ion-content>
  `
})
export class LogisticsConferencePage {
  private readonly api = inject(LogisticsApiService);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly session = inject(SessionService);

  @ViewChild('confBarcodeInput') confBarcodeInput?: ElementRef<HTMLInputElement>;

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Conferência de Mercadorias' }
  ];

  readonly encaminhamentoOptions = ENCAMINHAMENTO_DIVERGENCIA_OPTIONS;
  readonly modalidadeLabel = modalidadeLabel;
  readonly modalidadeTone = modalidadeTone;
  readonly separacaoStatusLabel = separacaoStatusLabel;
  readonly separacaoStatusTone = separacaoStatusTone;
  readonly separacaoItemStatusLabel = separacaoItemStatusLabel;
  readonly separacaoItemStatusTone = separacaoItemStatusTone;
  readonly tipoLoteLabel = tipoLoteLabel;
  readonly conferenciaStatusLabel = conferenciaStatusLabel;
  readonly conferenciaStatusTone = conferenciaStatusTone;
  readonly divergenciaStatusLabel = divergenciaStatusLabel;
  readonly divergenciaStatusTone = divergenciaStatusTone;
  readonly encaminhamentoLabel = encaminhamentoLabel;

  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly sodViolationMessage = signal<string | null>(null);
  readonly queueFilter = signal<ConferenceQueueFilter>('ALL');
  readonly searchTerm = signal('');
  readonly lotes = signal<SeparacaoLoteResponse[]>([]);
  readonly selectedLote = signal<SeparacaoLoteResponse | null>(null);
  readonly activeConferencia = signal<ConferenciaResponse | null>(null);
  readonly extraBarcodes = signal<ExtraBarcodeEntry[]>([]);

  private readonly itemDrafts = new Map<number, ConferenceItemDraft>();
  private readonly approvalDrafts = new Map<number, DivergenceApprovalDraft>();

  initVolumesEsperados: number | null = null;
  initObservacoes = '';
  scanBarcode = '';
  scanQty = 1;
  volumesConferidos: number | null = null;
  conferenciaObservacoes = '';

  readonly canExecuteConference = computed(() =>
    this.session.hasAnyRole(LOGISTICS_CONFERENCE_EXECUTE_ROLES)
  );
  readonly canApproveDivergence = computed(() =>
    this.session.hasAnyRole(LOGISTICS_DIVERGENCE_APPROVE_ROLES)
  );
  readonly canOpenPicking = computed(() => this.session.hasAnyRole(LOGISTICS_PICKING_VIEW_ROLES));

  readonly filteredLotes = computed(() => {
    const filter = this.queueFilter();
    const q = this.searchTerm().trim().toLowerCase();
    return this.lotes().filter((lote) => {
      if (filter !== 'ALL' && lote.status !== filter) return false;
      if (!q) return true;
      return (
        lote.codigoLote.toLowerCase().includes(q)
        || (lote.separadorNome ?? '').toLowerCase().includes(q)
      );
    });
  });

  readonly isBlindActive = computed(() => {
    const conf = this.activeConferencia();
    return Boolean(conf && conf.conferenciaCega && conf.status === 'EM_CONFERENCIA');
  });

  readonly canRegisterCurrentConference = computed(() => {
    const conf = this.activeConferencia();
    return Boolean(
      conf
      && this.canExecuteConference()
      && (conf.status === 'EM_CONFERENCIA' || conf.status === 'COM_DIVERGENCIA')
    );
  });

  readonly divergenciasAtuais = computed<DivergenciaSeparacaoResponse[]>(() => {
    const confDivs = this.activeConferencia()?.divergencias ?? [];
    if (confDivs.length > 0) return confDivs;
    return this.selectedLote()?.divergencias ?? [];
  });

  constructor() {
    const initialLoteId = Number(this.route.snapshot.queryParamMap.get('loteId') ?? 0);
    this.loadQueue(initialLoteId > 0 ? initialLoteId : undefined);
  }

  formatDt(value?: string | null): string {
    return value ? formatDateTimeBr(value) : '-';
  }

  countByStatus(status: SeparacaoStatus): number {
    return this.lotes().filter((l) => l.status === status).length;
  }

  loadQueue(preselectLoteId?: number, keepCurrentSelection = false): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    forkJoin({
      aguardando: this.api
        .listarSeparacoes({ status: 'AGUARDANDO_CONFERENCIA', size: 50 })
        .pipe(catchError(() => of({ content: [] as SeparacaoLoteResponse[] }))),
      divergentes: this.api
        .listarSeparacoes({ status: 'COM_DIVERGENCIA', size: 50 })
        .pipe(catchError(() => of({ content: [] as SeparacaoLoteResponse[] })))
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(({ aguardando, divergentes }) => {
        const mergedMap = new Map<number, SeparacaoLoteResponse>();
        for (const l of [...aguardando.content, ...divergentes.content]) {
          mergedMap.set(l.id, l);
        }
        const merged = Array.from(mergedMap.values()).sort((a, b) => {
          const aExp = a.modalidadeCanal === 'RETIRADA_EXPEDICAO' ? 0 : 1;
          const bExp = b.modalidadeCanal === 'RETIRADA_EXPEDICAO' ? 0 : 1;
          return aExp - bExp || a.prioridade - b.prioridade || a.id - b.id;
        });
        this.lotes.set(merged);

        if (keepCurrentSelection) {
          return;
        }
        const targetId = preselectLoteId ?? this.selectedLote()?.id;
        if (targetId) {
          const match = merged.find((l) => l.id === targetId);
          if (match) {
            this.selectLote(match);
          } else if (preselectLoteId) {
            this.api
              .obterSeparacao(preselectLoteId)
              .pipe(catchError(() => of(null)))
              .subscribe((detail) => {
                if (detail) this.selectLote(detail);
              });
          }
        }
      });
  }

  selectLote(lote: SeparacaoLoteResponse): void {
    this.selectedLote.set(lote);
    this.sodViolationMessage.set(null);
    this.errorMessages.set([]);
    this.extraBarcodes.set([]);
    this.itemDrafts.clear();
    this.approvalDrafts.clear();
    this.initVolumesEsperados = null;
    this.initObservacoes = '';

    this.api
      .obterConferenciaDoLote(lote.id)
      .pipe(catchError(() => of(null)))
      .subscribe((conf) => {
        this.setConferenciaState(conf);
      });
  }

  iniciarConferencia(lote: SeparacaoLoteResponse): void {
    this.saving.set(true);
    this.sodViolationMessage.set(null);
    this.errorMessages.set([]);
    this.api
      .iniciarConferencia(lote.id, {
        volumesEsperados: this.initVolumesEsperados != null ? Math.max(0, Number(this.initVolumesEsperados)) : null,
        observacoes: this.initObservacoes.trim() || null
      })
      .pipe(
        catchError((err) => {
          this.handleConferenceError(err, 'Erro ao iniciar conferência.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((conf) => {
        if (!conf) return;
        this.setConferenciaState(conf);
        this.toast.success(
          conf.conferenciaCega
            ? `Conferência cega #${conf.id} iniciada.`
            : `Conferência #${conf.id} iniciada.`
        );
        this.focusBarcodeInput();
      });
  }

  applyBarcodeScan(): void {
    const code = this.scanBarcode.trim();
    const conf = this.activeConferencia();
    if (!code || !conf) return;
    const qty = Number(this.scanQty) > 0 ? Number(this.scanQty) : 1;

    const match = (conf.itens ?? []).find(
      (it) =>
        (it.codigoBarras && it.codigoBarras.toLowerCase() === code.toLowerCase())
        || (it.codigoInterno && it.codigoInterno.toLowerCase() === code.toLowerCase())
    );

    if (match) {
      const draft = this.getDraft(match.id);
      draft.quantidadeConferida = Number((Number(draft.quantidadeConferida || 0) + qty).toFixed(4));
      draft.codigoBarrasLido = code;
      this.toast.success(`Bipado: ${match.descricaoProduto} (total conferido: ${draft.quantidadeConferida}).`);
    } else {
      const current = this.extraBarcodes();
      const idx = current.findIndex((e) => e.codigoBarrasLido.toLowerCase() === code.toLowerCase());
      if (idx >= 0) {
        const updated = current.map((e, i) =>
          i === idx ? { ...e, quantidadeConferida: Number((e.quantidadeConferida + qty).toFixed(4)) } : e
        );
        this.extraBarcodes.set(updated);
      } else {
        this.extraBarcodes.set([...current, { codigoBarrasLido: code, quantidadeConferida: qty }]);
      }
      this.toast.warning(
        `Código ${code} adicionado para resolução no servidor (embalagem alternativa ou divergência de SKU).`
      );
    }

    this.scanBarcode = '';
    this.scanQty = 1;
    this.focusBarcodeInput();
  }

  removeExtraBarcode(index: number): void {
    this.extraBarcodes.set(this.extraBarcodes().filter((_, i) => i !== index));
  }

  registrarConferencia(conf: ConferenciaResponse): void {
    const itemRequests: RegistrarConferenciaItemRequest[] = (conf.itens ?? []).map((it) => {
      const draft = this.getDraft(it.id);
      return {
        separacaoItemId: it.id,
        codigoBarrasLido: draft.codigoBarrasLido.trim() || null,
        quantidadeConferida: Math.max(0, Number(draft.quantidadeConferida) || 0),
        motivoDivergencia: draft.motivoDivergencia.trim() || null,
        encaminhamento: draft.encaminhamento || null,
        danificado: draft.danificado
      };
    });

    for (const extra of this.extraBarcodes()) {
      itemRequests.push({
        separacaoItemId: null,
        codigoBarrasLido: extra.codigoBarrasLido,
        quantidadeConferida: extra.quantidadeConferida,
        danificado: false
      });
    }

    if (itemRequests.length === 0) {
      this.toast.warning('Informe ao menos um item conferido.');
      return;
    }

    this.saving.set(true);
    this.sodViolationMessage.set(null);
    this.errorMessages.set([]);
    this.api
      .registrarConferencia(conf.id, {
        volumesConferidos:
          this.volumesConferidos != null ? Math.max(0, Number(this.volumesConferidos)) : null,
        observacoes: this.conferenciaObservacoes.trim() || null,
        itens: itemRequests
      })
      .pipe(
        catchError((err) => {
          this.handleConferenceError(err, 'Erro ao registrar conferência.');
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((updated) => {
        if (!updated) return;
        this.extraBarcodes.set([]);
        this.setConferenciaState(updated);
        if (updated.status === 'CONCLUIDA') {
          this.toast.success(`Conferência #${updated.id} concluída sem divergências.`);
        } else {
          this.toast.warning(
            `Conferência #${updated.id} registrada com ${updated.divergencias.length} divergência(s).`
          );
        }
        this.refreshSelectedAndQueue(updated.loteId);
      });
  }

  aprovarDivergencia(div: DivergenciaSeparacaoResponse): void {
    const draft = this.getApprovalDraft(div);
    const justificativa = draft.justificativa.trim();
    if (!justificativa) {
      this.toast.warning('Informe a justificativa do gestor para aprovar a divergência.');
      return;
    }
    this.saving.set(true);
    this.errorMessages.set([]);
    this.api
      .aprovarDivergenciaSeparacao(div.id, {
        encaminhamento: draft.encaminhamento || div.encaminhamento || 'ANALISE_GESTOR',
        justificativa
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao aprovar divergência.').message]);
          return of(null);
        }),
        finalize(() => this.saving.set(false))
      )
      .subscribe((resolved) => {
        if (!resolved) return;
        this.toast.success(`Divergência #${resolved.id} aprovada e resolvida.`);
        this.refreshSelectedAndQueue(resolved.loteId);
      });
  }

  getDraft(itemId: number): ConferenceItemDraft {
    let draft = this.itemDrafts.get(itemId);
    if (!draft) {
      draft = {
        separacaoItemId: itemId,
        quantidadeConferida: 0,
        codigoBarrasLido: '',
        danificado: false,
        motivoDivergencia: '',
        encaminhamento: ''
      };
      this.itemDrafts.set(itemId, draft);
    }
    return draft;
  }

  getApprovalDraft(div: DivergenciaSeparacaoResponse): DivergenceApprovalDraft {
    let draft = this.approvalDrafts.get(div.id);
    if (!draft) {
      draft = {
        encaminhamento: div.encaminhamento ?? 'ENTREGA_PARCIAL',
        justificativa: ''
      };
      this.approvalDrafts.set(div.id, draft);
    }
    return draft;
  }

  goToPicking(): void {
    void this.router.navigate(['/logistics/picking']);
  }

  private setConferenciaState(conf: ConferenciaResponse | null): void {
    this.activeConferencia.set(conf);
    this.itemDrafts.clear();
    if (!conf) {
      this.volumesConferidos = null;
      this.conferenciaObservacoes = '';
      return;
    }
    this.volumesConferidos = conf.volumesConferidos ?? null;
    this.conferenciaObservacoes = conf.observacoes ?? '';
    for (const item of conf.itens ?? []) {
      this.itemDrafts.set(item.id, {
        separacaoItemId: item.id,
        quantidadeConferida: Number(item.quantidadeConferida ?? 0),
        codigoBarrasLido: item.codigoBarrasLido ?? '',
        danificado: item.status === 'DIVERGENTE',
        motivoDivergencia: item.motivoDivergencia ?? '',
        encaminhamento: item.encaminhamento ?? ''
      });
    }
  }

  private refreshSelectedAndQueue(loteId: number): void {
    this.api
      .obterSeparacao(loteId)
      .pipe(catchError(() => of(null)))
      .subscribe((detail) => {
        if (detail) {
          this.selectedLote.set(detail);
          if (detail.conferenciaAtual) {
            this.setConferenciaState(detail.conferenciaAtual);
          }
        }
      });
    this.loadQueue(undefined, true);
  }

  private handleConferenceError(err: unknown, fallback: string): void {
    const parsed = parseApiError(err, fallback);
    const isSod =
      parsed.status === 403
      && (parsed.code === 'SOD_VIOLATION'
        || /segrega[cç][aã]o|mesmo usu[aá]rio|sod/i.test(parsed.message));
    if (isSod) {
      this.sodViolationMessage.set(
        'O operador que realizou a separação deste lote não pode executar a conferência. Solicite a outro conferente habilitado.'
      );
      this.toast.danger('Bloqueado por Segregação de Funções (SoD).');
      return;
    }
    this.errorMessages.set([parsed.message]);
  }

  private focusBarcodeInput(): void {
    queueMicrotask(() => {
      const el = this.confBarcodeInput?.nativeElement;
      if (el) {
        el.focus();
        el.select();
      }
    });
  }
}
