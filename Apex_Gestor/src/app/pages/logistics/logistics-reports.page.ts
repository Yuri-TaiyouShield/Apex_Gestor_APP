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
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import {
  formatCurrencyBrl,
  formatDateBr,
  formatDateTimeBr,
  formatDecimalBr,
  formatPercentBr
} from '../../core/formatters';
import {
  CatalogoRelatorioItemDto,
  FiltroRelatorioLogistico,
  FormatoExportacaoRelatorio,
  IndicadoresLogisticaResponse,
  MotoristaLogistica,
  ProdutividadeFuncionarioDto,
  RegiaoEntrega,
  RelatorioLogisticoResponse,
  TipoRelatorioLogistico,
  VeiculoLogistica
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import {
  ApexBreadcrumb,
  ApexChartPoint,
  ApexDataTableComponent,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexTableColumn,
  ApexTrendChartComponent
} from '../../shared/ui';
import { TIPO_RELATORIO_LOGISTICO_FALLBACK } from './logistics.constants';

type ReportsTab = 'INDICATORS' | 'REPORTS';

const MOTORISTA_FILTER_REPORTS: ReadonlySet<TipoRelatorioLogistico> = new Set([
  'ENTREGAS_POR_MOTORISTA',
  'CARGAS_ROMANEIOS',
  'CUSTO_FRETE_LOGISTICO',
  'COMPROVANTES_POD'
]);

const VEICULO_FILTER_REPORTS: ReadonlySet<TipoRelatorioLogistico> = new Set([
  'ENTREGAS_POR_VEICULO',
  'CARGAS_ROMANEIOS',
  'CUSTO_FRETE_LOGISTICO'
]);

const REGIAO_FILTER_REPORTS: ReadonlySet<TipoRelatorioLogistico> = new Set([
  'ENTREGAS_PERIODO',
  'ENTREGAS_ATRASADAS',
  'ENTREGAS_PARCIAIS',
  'ENTREGAS_CANCELADAS',
  'ENTREGAS_POR_REGIAO',
  'AGENDAMENTOS_CAPACIDADE',
  'CARGAS_ROMANEIOS'
]);

const CLIENTE_FILTER_REPORTS: ReadonlySet<TipoRelatorioLogistico> = new Set([
  'ENTREGAS_PERIODO',
  'ENTREGAS_ATRASADAS',
  'ENTREGAS_PARCIAIS',
  'ENTREGAS_CANCELADAS',
  'ENTREGAS_POR_CLIENTE',
  'PEDIDOS_SEM_AGENDAMENTO',
  'AGENDAMENTOS_CAPACIDADE',
  'RETORNOS_DEVOLUCOES',
  'AVARIAS_PERDAS_TRANSPORTE',
  'COMPROVANTES_POD'
]);

@Component({
  selector: 'app-logistics-reports',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexDataTableComponent,
    ApexEmptyStateComponent,
    ApexErrorSummaryComponent,
    ApexKpiCardComponent,
    ApexPageHeaderComponent,
    ApexSkeletonComponent,
    ApexTrendChartComponent
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['./logistics-shared.css', './logistics-lote5.css'],
  template: `
    <ion-content>
      <main class="page log-page">
        <apex-page-header
          kicker="Logística e Entregas · Lote 5"
          title="Indicadores OTIF e Relatórios Logísticos"
          subtitle="Painel gerencial de OTIF, Fill Rate, Lead Time P50/P90, ocupação da frota, produtividade e catálogo completo com 20 relatórios exportáveis em CSV/PDF."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="goTo('/logistics/dashboard')">
            <ion-icon slot="start" name="speedometer-outline" aria-hidden="true"></ion-icon>
            Dashboard
          </ion-button>
          <ion-button fill="outline" type="button" (click)="refreshCurrentTab()" [disabled]="loadingIndicators() || loadingReport()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <nav class="log-tabs" role="tablist" aria-label="Abas de indicadores e relatórios logísticos">
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="activeTab() === 'INDICATORS'"
            [attr.aria-selected]="activeTab() === 'INDICATORS'"
            (click)="selectTab('INDICATORS')"
          >
            <ion-icon name="stats-chart-outline" aria-hidden="true"></ion-icon>
            Indicadores OTIF &amp; KPIs
          </button>
          <button
            type="button"
            role="tab"
            class="log-tab-btn"
            [class.is-active]="activeTab() === 'REPORTS'"
            [attr.aria-selected]="activeTab() === 'REPORTS'"
            (click)="selectTab('REPORTS')"
          >
            <ion-icon name="document-text-outline" aria-hidden="true"></ion-icon>
            20 Relatórios Logísticos (CSV/PDF)
          </button>
        </nav>

        @if (activeTab() === 'INDICATORS') {
          <section class="log-filter-bar" aria-label="Período dos indicadores logísticos">
            <label class="apex-field">
              <span>Data Início</span>
              <input type="date" [(ngModel)]="indDataInicio" name="indDataInicio" />
            </label>
            <label class="apex-field">
              <span>Data Fim</span>
              <input type="date" [(ngModel)]="indDataFim" name="indDataFim" />
            </label>
            <div class="log-actions-row">
              <ion-button class="apex-btn-gradient" size="small" type="button" (click)="loadIndicators()" [disabled]="loadingIndicators()">
                <ion-icon slot="start" name="filter-outline" aria-hidden="true"></ion-icon>
                Calcular Indicadores
              </ion-button>
            </div>
          </section>

          @if (loadingIndicators() && !indicators()) {
            <apex-skeleton height="240px" radius="var(--apex-radius-md)" />
          } @else if (indicators(); as ind) {
            <div class="l5-banner-info" role="note">
              <ion-icon name="analytics-outline" aria-hidden="true"></ion-icon>
              <span>
                <strong>Base metodológica ({{ formatDateBr(ind.dataInicio) }} a {{ formatDateBr(ind.dataFim) }}):</strong>
                {{ ind.totalEntregasConsideradas }} entrega(s) considerada(s) no denominador;
                <strong>{{ ind.totalCanceladasExcluidasDenominador }} cancelamento(s) excluído(s) do denominador</strong> conforme regra gerencial.
              </span>
            </div>

            <section class="log-kpi-strip" aria-label="Indicadores OTIF e Fill Rate">
              <apex-kpi-card
                label="OTIF (On-Time In-Full)"
                [value]="formatPercent(ind.otifPercent)"
                [hint]="'On-Time: ' + formatPercent(ind.onTimePercent) + ' · In-Full: ' + formatPercent(ind.inFullPercent)"
                icon="shield-checkmark-outline"
                tone="emerald"
                hintTone="positive"
              />
              <apex-kpi-card
                label="Order Fill Rate"
                [value]="formatPercent(ind.orderFillRatePercent)"
                [hint]="'Line: ' + formatPercent(ind.lineFillRatePercent) + ' · Unit: ' + formatPercent(ind.unitFillRatePercent)"
                icon="checkmark-done-outline"
                tone="blue"
              />
              <apex-kpi-card
                label="Lead Time Médio / P50 / P90"
                [value]="formatHours(ind.leadTimeMediaHoras)"
                [hint]="'P50: ' + formatHours(ind.leadTimeP50Horas) + ' · P90: ' + formatHours(ind.leadTimeP90Horas)"
                icon="time-outline"
                tone="violet"
              />
              <apex-kpi-card
                label="Parciais / Insucesso / Custo"
                [value]="formatMoney(ind.custoLogisticoMedioPorEntrega)"
                [hint]="'Parciais: ' + formatPercent(ind.taxaParciaisPercent) + ' · Insucesso: ' + formatPercent(ind.taxaInsucessoPercent)"
                icon="cash-outline"
                tone="amber"
              />
            </section>

            <section class="l5-charts-grid" aria-label="Decomposição de lead time e ocupação">
              <ion-card>
                <ion-card-content class="l5-chart-card">
                  <div class="l5-chart-head">
                    <h2>Decomposição de Tempos por Etapa (min)</h2>
                  </div>
                  <apex-trend-chart
                    [points]="stageDecompositionPoints()"
                    mode="bar"
                    tone="cyan"
                    ariaTitle="Decomposição de tempo médio por etapa logística em minutos"
                    emptyTitle="Sem tempos apurados"
                  />
                  <div class="l5-resumo-strip">
                    <div class="l5-resumo-pill">
                      <span>Fila Liberação</span>
                      <strong>{{ formatDecimal(ind.tempoFilaLiberacaoMin) }} min</strong>
                    </div>
                    <div class="l5-resumo-pill">
                      <span>Picking &amp; Packing</span>
                      <strong>{{ formatDecimal(ind.tempoPickingPackingMin) }} min</strong>
                    </div>
                    <div class="l5-resumo-pill">
                      <span>Espera em Doca</span>
                      <strong>{{ formatDecimal(ind.tempoDocaEsperaMin) }} min</strong>
                    </div>
                    <div class="l5-resumo-pill">
                      <span>Trânsito</span>
                      <strong>{{ formatDecimal(ind.tempoTransitoMin) }} min</strong>
                    </div>
                  </div>
                </ion-card-content>
              </ion-card>

              <ion-card>
                <ion-card-content class="l5-chart-card">
                  <div class="l5-chart-head">
                    <h2>Ocupação Média da Frota</h2>
                  </div>
                  <div class="log-meter-group">
                    <div class="log-meter-row">
                      <div class="log-meter-head">
                        <span>Ocupação Peso Média</span>
                        <strong>{{ formatPercent(ind.ocupacaoPesoMediaPercent) }}</strong>
                      </div>
                      <div class="log-meter-track">
                        <div class="log-meter-fill" [style.width.%]="clampPercent(ind.ocupacaoPesoMediaPercent)"></div>
                      </div>
                    </div>
                    <div class="log-meter-row">
                      <div class="log-meter-head">
                        <span>Ocupação Volume (Cubagem) Média</span>
                        <strong>{{ formatPercent(ind.ocupacaoVolumeMediaPercent) }}</strong>
                      </div>
                      <div class="log-meter-track">
                        <div class="log-meter-fill" [style.width.%]="clampPercent(ind.ocupacaoVolumeMediaPercent)"></div>
                      </div>
                    </div>
                    <div class="log-meter-row">
                      <div class="log-meter-head">
                        <span>Ocupação Efetiva Média</span>
                        <strong>{{ formatPercent(ind.ocupacaoEfetivaMediaPercent) }}</strong>
                      </div>
                      <div class="log-meter-track">
                        <div class="log-meter-fill is-warn" [style.width.%]="clampPercent(ind.ocupacaoEfetivaMediaPercent)"></div>
                      </div>
                    </div>
                  </div>

                  <div class="l5-resumo-strip">
                    <div class="l5-resumo-pill">
                      <span>On-Time (%)</span>
                      <strong>{{ formatPercent(ind.onTimePercent) }}</strong>
                    </div>
                    <div class="l5-resumo-pill">
                      <span>In-Full (%)</span>
                      <strong>{{ formatPercent(ind.inFullPercent) }}</strong>
                    </div>
                    <div class="l5-resumo-pill">
                      <span>Taxa de Parciais</span>
                      <strong>{{ formatPercent(ind.taxaParciaisPercent) }}</strong>
                    </div>
                    <div class="l5-resumo-pill">
                      <span>Taxa de Insucesso</span>
                      <strong>{{ formatPercent(ind.taxaInsucessoPercent) }}</strong>
                    </div>
                  </div>
                </ion-card-content>
              </ion-card>
            </section>

            <ion-card>
              <ion-card-content class="log-card-pad">
                <h2 class="l5-section-title">Produtividade por Funcionário (Separação &amp; Conferência)</h2>
                <apex-data-table
                  [columns]="productivityColumns"
                  [rows]="productivityRows()"
                  [rowKey]="productivityRowKey"
                  caption="Produtividade logística por funcionário"
                  emptyTitle="Sem lotes de separação concluídos no período"
                  emptyDescription="Os indicadores de linhas/hora, UPH e acuracidade aparecem conforme lotes são separados."
                />
              </ion-card-content>
            </ion-card>
          } @else {
            <apex-empty-state
              icon="stats-chart-outline"
              title="Indicadores não carregados"
              description="Selecione o período e clique em Calcular Indicadores."
            />
          }
        }

        @if (activeTab() === 'REPORTS') {
          <ion-card>
            <ion-card-content class="log-card-pad">
              <div class="l5-chart-head">
                <h2 class="l5-section-title">Catálogo dos 20 Relatórios Obrigatórios</h2>
                <span class="log-muted">{{ catalog().length }} relatório(s) disponível(is)</span>
              </div>

              <div class="l5-catalog-grid" role="radiogroup" aria-label="Seleção de relatório logístico">
                @for (item of catalog(); track item.tipo) {
                  <button
                    type="button"
                    role="radio"
                    class="l5-catalog-btn"
                    [class.is-active]="selectedReportType() === item.tipo"
                    [attr.aria-checked]="selectedReportType() === item.tipo"
                    (click)="selectReportType(item.tipo)"
                  >
                    <strong>{{ item.titulo }}</strong>
                    <span>{{ item.descricao }}</span>
                  </button>
                }
              </div>
            </ion-card-content>
          </ion-card>

          <section class="log-filter-bar" aria-label="Filtros dinâmicos do relatório selecionado">
            <label class="apex-field">
              <span>Relatório Selecionado</span>
              <select [ngModel]="selectedReportType()" (ngModelChange)="selectReportType($event)" name="repTipoSelect">
                @for (item of catalog(); track item.tipo) {
                  <option [value]="item.tipo">{{ item.titulo }}</option>
                }
              </select>
            </label>

            <label class="apex-field">
              <span>Data Início</span>
              <input type="date" [(ngModel)]="repDataInicio" name="repDataInicio" />
            </label>

            <label class="apex-field">
              <span>Data Fim</span>
              <input type="date" [(ngModel)]="repDataFim" name="repDataFim" />
            </label>

            @if (showMotoristaFilter()) {
              <label class="apex-field">
                <span>Motorista</span>
                <select [(ngModel)]="repMotoristaId" name="repMotoristaId">
                  <option [ngValue]="null">Todos</option>
                  @for (m of motoristas(); track m.id) {
                    <option [ngValue]="m.id">{{ m.nome }}</option>
                  }
                </select>
              </label>
            }

            @if (showVeiculoFilter()) {
              <label class="apex-field">
                <span>Veículo</span>
                <select [(ngModel)]="repVeiculoId" name="repVeiculoId">
                  <option [ngValue]="null">Todos</option>
                  @for (v of veiculos(); track v.id) {
                    <option [ngValue]="v.id">{{ v.placa }} · {{ v.modelo }}</option>
                  }
                </select>
              </label>
            }

            @if (showRegiaoFilter()) {
              <label class="apex-field">
                <span>Região</span>
                <select [(ngModel)]="repRegiaoId" name="repRegiaoId">
                  <option [ngValue]="null">Todas</option>
                  @for (r of regioes(); track r.id) {
                    <option [ngValue]="r.id">{{ r.nome }}</option>
                  }
                </select>
              </label>
            }

            @if (showClienteFilter()) {
              <label class="apex-field">
                <span>Cliente ID</span>
                <input type="number" [(ngModel)]="repClienteId" name="repClienteId" placeholder="Todos" />
              </label>
            }

            <label class="apex-field">
              <span>Status (Opcional)</span>
              <input type="text" [(ngModel)]="repStatus" name="repStatus" placeholder="Ex.: ENTREGUE, ABERTA..." />
            </label>

            <div class="log-actions-row">
              <ion-button size="small" class="apex-btn-gradient" type="button" (click)="runReport()" [disabled]="loadingReport()">
                <ion-icon slot="start" name="play-outline" aria-hidden="true"></ion-icon>
                Gerar Preview
              </ion-button>
              <ion-button size="small" fill="outline" type="button" (click)="exportReport('CSV')" [disabled]="exporting()">
                <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                Exportar CSV
              </ion-button>
              <ion-button size="small" fill="outline" type="button" (click)="exportReport('PDF')" [disabled]="exporting()">
                <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                Exportar PDF
              </ion-button>
            </div>
          </section>

          <ion-card>
            <ion-card-content class="log-card-pad">
              @if (loadingReport()) {
                <apex-skeleton height="240px" radius="var(--apex-radius-md)" />
              } @else if (reportData(); as rel) {
                <div class="log-row-head">
                  <div>
                    <h2 class="l5-section-title">{{ rel.titulo }}</h2>
                    <p class="log-muted">
                      {{ rel.descricao }} · Período {{ formatDateBr(rel.dataInicio) }} a {{ formatDateBr(rel.dataFim) }}
                      · Gerado em {{ formatDateTimeBr(rel.geradoEm) }} · {{ rel.totalRegistros }} registro(s)
                    </p>
                  </div>
                </div>

                @if (resumoEntries().length > 0) {
                  <div class="l5-resumo-strip">
                    @for (entry of resumoEntries(); track entry.key) {
                      <div class="l5-resumo-pill">
                        <span>{{ entry.label }}</span>
                        <strong>{{ entry.value }}</strong>
                      </div>
                    }
                  </div>
                }

                <apex-data-table
                  [columns]="reportColumns()"
                  [rows]="rel.linhas"
                  [rowKey]="reportRowKey"
                  [caption]="'Preview do relatório ' + rel.titulo"
                  emptyTitle="Nenhum registro para os filtros informados"
                  emptyDescription="Ajuste o período ou os filtros opcionais e clique em Gerar Preview."
                />
              } @else {
                <apex-empty-state
                  icon="document-text-outline"
                  title="Selecione um relatório e gere o preview"
                  description="Escolha qualquer um dos 20 relatórios obrigatórios acima para visualizar em tabela ou exportar em CSV/PDF."
                />
              }
            </ion-card-content>
          </ion-card>
        }
      </main>
    </ion-content>
  `
})
export class LogisticsReportsPage {
  private readonly api = inject(LogisticsApiService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly document = inject(DOCUMENT);
  readonly session = inject(SessionService);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Relatórios Logísticos' }
  ];

  readonly activeTab = signal<ReportsTab>('INDICATORS');
  readonly errorMessages = signal<string[]>([]);

  readonly loadingIndicators = signal(false);
  readonly indicators = signal<IndicadoresLogisticaResponse | null>(null);

  readonly catalog = signal<CatalogoRelatorioItemDto[]>([...TIPO_RELATORIO_LOGISTICO_FALLBACK]);
  readonly selectedReportType = signal<TipoRelatorioLogistico>('ENTREGAS_PERIODO');
  readonly loadingReport = signal(false);
  readonly exporting = signal(false);
  readonly reportData = signal<RelatorioLogisticoResponse | null>(null);

  readonly motoristas = signal<MotoristaLogistica[]>([]);
  readonly veiculos = signal<VeiculoLogistica[]>([]);
  readonly regioes = signal<RegiaoEntrega[]>([]);

  indDataInicio = this.isoOffsetDays(-30);
  indDataFim = this.isoOffsetDays(0);

  repDataInicio = this.isoOffsetDays(-30);
  repDataFim = this.isoOffsetDays(7);
  repClienteId: number | null = null;
  repMotoristaId: number | null = null;
  repVeiculoId: number | null = null;
  repRegiaoId: number | null = null;
  repStatus = '';

  readonly productivityColumns: ApexTableColumn[] = [
    { key: 'nome', label: 'Funcionário' },
    { key: 'lotesConcluidos', label: 'Lotes', align: 'right' },
    { key: 'linhasSeparadas', label: 'Linhas', align: 'right' },
    { key: 'unidadesSeparadas', label: 'Unidades', align: 'right' },
    { key: 'horasTrabalhadas', label: 'Horas', align: 'right' },
    { key: 'linhasPorHora', label: 'Linhas/h', align: 'right' },
    { key: 'unidadesPorHora', label: 'UPH', align: 'right' },
    { key: 'acuracidadePercent', label: 'Acuracidade (%)', align: 'right' }
  ];

  readonly productivityRowKey = (row: ProdutividadeFuncionarioDto, index: number) =>
    row.usuarioId ?? `${row.nome}-${index}`;

  readonly reportRowKey = (_row: Record<string, unknown>, index: number) => index;

  readonly stageDecompositionPoints = computed<ApexChartPoint[]>(() => {
    const ind = this.indicators();
    if (!ind) return [];
    return [
      { label: 'Fila Liberação', value: Number(ind.tempoFilaLiberacaoMin ?? 0) },
      { label: 'Picking/Packing', value: Number(ind.tempoPickingPackingMin ?? 0) },
      { label: 'Espera Doca', value: Number(ind.tempoDocaEsperaMin ?? 0) },
      { label: 'Trânsito', value: Number(ind.tempoTransitoMin ?? 0) }
    ];
  });

  readonly productivityRows = computed<ProdutividadeFuncionarioDto[]>(() =>
    this.indicators()?.produtividadePorFuncionario ?? []
  );

  readonly showMotoristaFilter = computed(() => MOTORISTA_FILTER_REPORTS.has(this.selectedReportType()));
  readonly showVeiculoFilter = computed(() => VEICULO_FILTER_REPORTS.has(this.selectedReportType()));
  readonly showRegiaoFilter = computed(() => REGIAO_FILTER_REPORTS.has(this.selectedReportType()));
  readonly showClienteFilter = computed(() => CLIENTE_FILTER_REPORTS.has(this.selectedReportType()));

  readonly reportColumns = computed<ApexTableColumn[]>(() => {
    const cols = this.reportData()?.colunas ?? [];
    return cols.map((c) => ({ key: c.chave, label: c.titulo }));
  });

  readonly resumoEntries = computed(() => {
    const resumo = this.reportData()?.resumo;
    if (!resumo) return [];
    return Object.entries(resumo).map(([key, value]) => ({
      key,
      label: key.replace(/([A-Z])/g, ' $1').trim(),
      value: value === null || value === undefined ? '-' : String(value)
    }));
  });

  constructor() {
    this.loadIndicators();
    this.loadCatalogAndLookups();
  }

  selectTab(tab: ReportsTab): void {
    this.activeTab.set(tab);
    this.errorMessages.set([]);
    if (tab === 'REPORTS' && !this.reportData()) {
      this.runReport();
    }
  }

  refreshCurrentTab(): void {
    if (this.activeTab() === 'INDICATORS') {
      this.loadIndicators();
    } else {
      this.runReport();
    }
  }

  loadIndicators(): void {
    this.loadingIndicators.set(true);
    this.errorMessages.set([]);
    this.api
      .obterIndicadoresLogistica({
        dataInicio: this.indDataInicio || undefined,
        dataFim: this.indDataFim || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível carregar os indicadores logísticos.').message]);
          return of(null);
        }),
        finalize(() => this.loadingIndicators.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.indicators.set(res);
        }
      });
  }

  loadCatalogAndLookups(): void {
    this.api.listarCatalogoRelatoriosLogistica().pipe(catchError(() => of([]))).subscribe((list) => {
      if (list.length > 0) {
        this.catalog.set(list);
      }
    });
    this.api.listMotoristas().pipe(catchError(() => of([]))).subscribe((list) => this.motoristas.set(list));
    this.api.listVeiculos().pipe(catchError(() => of([]))).subscribe((list) => this.veiculos.set(list));
    this.api.listRegioes().pipe(catchError(() => of([]))).subscribe((list) => this.regioes.set(list));
  }

  selectReportType(tipo: TipoRelatorioLogistico): void {
    this.selectedReportType.set(tipo);
    this.runReport();
  }

  runReport(): void {
    const tipo = this.selectedReportType();
    this.loadingReport.set(true);
    this.errorMessages.set([]);
    this.api
      .executarRelatorioLogistico(tipo, this.buildFiltro())
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Erro ao executar o relatório logístico.').message]);
          return of(null);
        }),
        finalize(() => this.loadingReport.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.reportData.set(res);
        }
      });
  }

  exportReport(formato: FormatoExportacaoRelatorio): void {
    const tipo = this.selectedReportType();
    this.exporting.set(true);
    this.errorMessages.set([]);
    this.api
      .exportarRelatorioLogistico(tipo, formato, this.buildFiltro())
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, `Falha ao exportar relatório em ${formato}.`).message]);
          return of(null);
        }),
        finalize(() => this.exporting.set(false))
      )
      .subscribe((blob) => {
        if (blob) {
          const ext = formato.toLowerCase();
          this.triggerBlobDownload(blob, `logistica-${tipo.toLowerCase()}.${ext}`);
          this.toast.success(`Exportação ${formato} iniciada.`);
        }
      });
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

  formatDecimal(val?: number | null): string {
    return formatDecimalBr(val ?? 0, 1, 1);
  }

  formatHours(val?: number | null): string {
    return `${formatDecimalBr(val ?? 0, 1, 1)} h`;
  }

  formatPercent(val?: number | null): string {
    return formatPercentBr(val ?? 0, { minDecimals: 1, maxDecimals: 1 });
  }

  formatMoney(val?: number | null): string {
    return formatCurrencyBrl(val ?? 0);
  }

  clampPercent(val?: number | null): number {
    const num = Number(val ?? 0);
    if (!Number.isFinite(num)) return 0;
    return Math.max(0, Math.min(100, num));
  }

  private buildFiltro(): FiltroRelatorioLogistico {
    return {
      dataInicio: this.repDataInicio || undefined,
      dataFim: this.repDataFim || undefined,
      clienteId: this.showClienteFilter() ? this.repClienteId : null,
      motoristaId: this.showMotoristaFilter() ? this.repMotoristaId : null,
      veiculoId: this.showVeiculoFilter() ? this.repVeiculoId : null,
      regiaoId: this.showRegiaoFilter() ? this.repRegiaoId : null,
      status: this.repStatus.trim() || undefined
    };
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

  private isoOffsetDays(offset: number): string {
    const d = new Date();
    d.setDate(d.getDate() + offset);
    const pad = (v: number) => String(v).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  }
}
