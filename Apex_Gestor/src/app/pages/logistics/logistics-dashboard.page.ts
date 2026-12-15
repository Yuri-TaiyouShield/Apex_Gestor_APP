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
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { formatDateBr, formatDecimalBr, formatPercentBr } from '../../core/formatters';
import {
  ContadoresDashboardDto,
  DashboardLogisticaResponse,
  SeriePontoDto
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import {
  ApexBreadcrumb,
  ApexChartPoint,
  ApexChartSlice,
  ApexComparisonBarItem,
  ApexComparisonBarsChartComponent,
  ApexDonutChartComponent,
  ApexEmptyStateComponent,
  ApexErrorSummaryComponent,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexTrendChartComponent,
  ApexTrendChartMode
} from '../../shared/ui';
import { LOGISTICS_REPORTS_VIEW_ROLES } from './logistics.constants';

interface CounterCardDef {
  key: keyof ContadoresDashboardDto;
  label: string;
  icon: string;
  tone: 'danger' | 'warning' | 'success' | 'info' | 'neutral';
  route?: string;
}

const COUNTER_DEFS: ReadonlyArray<CounterCardDef> = [
  { key: 'hoje', label: 'Entregas Hoje', icon: 'today-outline', tone: 'info', route: '/logistics/schedules' },
  { key: 'proximosDias', label: 'Próximos Dias', icon: 'calendar-outline', tone: 'info', route: '/logistics/schedules' },
  { key: 'atrasadas', label: 'Atrasadas', icon: 'warning-outline', tone: 'danger', route: '/logistics/tracking' },
  { key: 'aguardandoSeparacao', label: 'Aguard. Separação', icon: 'hourglass-outline', tone: 'neutral', route: '/logistics/picking' },
  { key: 'emSeparacao', label: 'Em Separação', icon: 'layers-outline', tone: 'warning', route: '/logistics/picking' },
  { key: 'aguardandoConferencia', label: 'Aguard. Conferência', icon: 'checkbox-outline', tone: 'info', route: '/logistics/conference' },
  { key: 'aguardandoCarregamento', label: 'Aguard. Carregamento', icon: 'cube-outline', tone: 'warning', route: '/logistics/dispatch' },
  { key: 'prontasExpedicao', label: 'Prontas Expedição', icon: 'checkmark-done-outline', tone: 'success', route: '/logistics/dispatch' },
  { key: 'emTransito', label: 'Em Trânsito', icon: 'car-outline', tone: 'info', route: '/logistics/tracking' },
  { key: 'concluidas', label: 'Concluídas', icon: 'checkmark-circle-outline', tone: 'success', route: '/logistics/tracking' },
  { key: 'parciais', label: 'Entregas Parciais', icon: 'alert-circle-outline', tone: 'warning', route: '/logistics/tracking' },
  { key: 'comOcorrencia', label: 'Com Ocorrência', icon: 'flag-outline', tone: 'danger', route: '/logistics/occurrences' },
  { key: 'canceladas', label: 'Canceladas', icon: 'ban-outline', tone: 'neutral', route: '/logistics/orders' },
  { key: 'pedidosSemAgendamento', label: 'Sem Agendamento', icon: 'clipboard-outline', tone: 'warning', route: '/logistics/pending-orders' },
  { key: 'prioritarias', label: 'Prioritárias', icon: 'flash-outline', tone: 'danger', route: '/logistics/picking' }
];

@Component({
  selector: 'app-logistics-dashboard',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    IonButton,
    IonCard,
    IonCardContent,
    IonContent,
    IonIcon,
    ApexComparisonBarsChartComponent,
    ApexDonutChartComponent,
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
          title="Dashboard Operacional de Entregas"
          subtitle="Acompanhamento em tempo real dos 15 contadores operacionais, distribuição por dia, janela, filial, motorista, veículo e região."
          [breadcrumbs]="breadcrumbs"
        >
          @if (session.activeFilialNome()) {
            <span class="apex-pill apex-pill--info">{{ session.activeFilialNome() }}</span>
          }
          <ion-button fill="outline" type="button" (click)="navigateTo('/logistics/occurrences')">
            <ion-icon slot="start" name="return-down-back-outline" aria-hidden="true"></ion-icon>
            Ocorrências e Retornos
          </ion-button>
          @if (canViewReports()) {
            <ion-button fill="outline" type="button" (click)="navigateTo('/logistics/reports')">
              <ion-icon slot="start" name="analytics-outline" aria-hidden="true"></ion-icon>
              OTIF &amp; Relatórios
            </ion-button>
          }
          <ion-button class="apex-btn-gradient" type="button" (click)="loadDashboard()" [disabled]="loading()">
            <ion-icon slot="start" name="sync-outline" aria-hidden="true"></ion-icon>
            Atualizar
          </ion-button>
        </apex-page-header>

        @if (errorMessages().length > 0) {
          <apex-error-summary [errors]="errorMessages()" />
        }

        <section class="log-filter-bar" aria-label="Filtros do dashboard logístico">
          <label class="apex-field">
            <span>Data Início</span>
            <input type="date" [(ngModel)]="dataInicio" name="dashDataInicio" />
          </label>
          <label class="apex-field">
            <span>Data Fim</span>
            <input type="date" [(ngModel)]="dataFim" name="dashDataFim" />
          </label>
          <label class="apex-field">
            <span>Foco Filial</span>
            <select [ngModel]="filtroFilial()" (ngModelChange)="filtroFilial.set($event)" name="dashFiltroFilial">
              <option value="">Todas as filiais</option>
              @for (item of filialOptions(); track item.chave) {
                <option [value]="item.chave">{{ item.label }} ({{ item.valor }})</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Foco Motorista</span>
            <select [ngModel]="filtroMotorista()" (ngModelChange)="filtroMotorista.set($event)" name="dashFiltroMotorista">
              <option value="">Todos os motoristas</option>
              @for (item of motoristaOptions(); track item.chave) {
                <option [value]="item.chave">{{ item.label }} ({{ item.valor }})</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Foco Veículo</span>
            <select [ngModel]="filtroVeiculo()" (ngModelChange)="filtroVeiculo.set($event)" name="dashFiltroVeiculo">
              <option value="">Todos os veículos</option>
              @for (item of veiculoOptions(); track item.chave) {
                <option [value]="item.chave">{{ item.label }} ({{ item.valor }})</option>
              }
            </select>
          </label>
          <label class="apex-field">
            <span>Foco Região</span>
            <select [ngModel]="filtroRegiao()" (ngModelChange)="filtroRegiao.set($event)" name="dashFiltroRegiao">
              <option value="">Todas as regiões</option>
              @for (item of regiaoOptions(); track item.chave) {
                <option [value]="item.chave">{{ item.label }} ({{ item.valor }})</option>
              }
            </select>
          </label>
          <div class="log-actions-row">
            <ion-button size="small" fill="outline" type="button" (click)="applyPresetToday()">Hoje</ion-button>
            <ion-button size="small" fill="outline" type="button" (click)="resetPeriod()">Padrão 30d</ion-button>
            <ion-button size="small" class="apex-btn-gradient" type="button" (click)="loadDashboard()" [disabled]="loading()">
              <ion-icon slot="start" name="filter-outline" aria-hidden="true"></ion-icon>
              Aplicar
            </ion-button>
          </div>
        </section>

        @if (loading() && !dashboard()) {
          <section class="l5-counter-grid" aria-busy="true">
            @for (idx of skeletonSlots; track idx) {
              <apex-skeleton height="88px" radius="var(--apex-radius-md)" />
            }
          </section>
        } @else if (dashboard(); as dash) {
          <section aria-labelledby="dash-counters-title">
            <div class="l5-chart-head">
              <h2 id="dash-counters-title" class="l5-section-title">
                15 Contadores Operacionais ({{ formatDateBr(dash.dataInicio) }} a {{ formatDateBr(dash.dataFim) }})
              </h2>
              <span class="log-muted">Clique em um contador para abrir a fila operacional correspondente</span>
            </div>

            <div class="l5-counter-grid" style="margin-top: 10px;">
              @for (card of counterCards(); track card.key) {
                <button
                  type="button"
                  [class]="'l5-counter-card is-clickable tone-' + card.tone"
                  (click)="navigateTo(card.route || '/logistics/orders')"
                >
                  <span class="l5-counter-head">
                    <span>{{ card.label }}</span>
                    <ion-icon [name]="card.icon" aria-hidden="true"></ion-icon>
                  </span>
                  <strong class="l5-counter-value">{{ card.value }}</strong>
                </button>
              }
            </div>
          </section>

          <section class="log-kpi-strip" aria-label="Percentuais e tempos médios operacionais">
            <apex-kpi-card
              label="Taxa de Conclusão"
              [value]="formatPercent(dash.percentuais.concluidas)"
              [hint]="'Integrais: ' + formatPercent(dash.percentuais.integrais)"
              icon="checkmark-circle-outline"
              tone="emerald"
              hintTone="positive"
            />
            <apex-kpi-card
              label="Entregas Atrasadas"
              [value]="formatPercent(dash.percentuais.atrasadas)"
              [hint]="'Parciais: ' + formatPercent(dash.percentuais.parciais)"
              icon="warning-outline"
              tone="rose"
              hintTone="danger"
            />
            <apex-kpi-card
              label="Tempo Médio Venda → Entrega"
              [value]="formatMinutes(dash.temposMedios.vendaEntregaMin)"
              hint="Ciclo total até baixa/POD"
              icon="time-outline"
              tone="blue"
            />
            <apex-kpi-card
              label="Tempo Médio Separação / Carga"
              [value]="formatMinutes(dash.temposMedios.separacaoMin)"
              [hint]="'Carregamento: ' + formatMinutes(dash.temposMedios.carregamentoMin)"
              icon="layers-outline"
              tone="amber"
            />
          </section>

          <section class="l5-charts-grid" aria-label="Gráficos operacionais em SVG">
            <ion-card>
              <ion-card-content class="l5-chart-card">
                <div class="l5-chart-head">
                  <h2>Entregas por Dia</h2>
                  <div class="l5-mode-switch" role="group" aria-label="Modo do gráfico diário">
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="dailyMode() === 'area'"
                      [attr.aria-pressed]="dailyMode() === 'area'"
                      (click)="dailyMode.set('area')"
                    >
                      Área
                    </button>
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="dailyMode() === 'bar'"
                      [attr.aria-pressed]="dailyMode() === 'bar'"
                      (click)="dailyMode.set('bar')"
                    >
                      Barras
                    </button>
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="dailyMode() === 'line'"
                      [attr.aria-pressed]="dailyMode() === 'line'"
                      (click)="dailyMode.set('line')"
                    >
                      Linha
                    </button>
                  </div>
                </div>
                <apex-trend-chart
                  [points]="dailyChartPoints()"
                  [mode]="dailyMode()"
                  tone="blue"
                  ariaTitle="Volume de entregas programadas por dia"
                  emptyTitle="Sem entregas diárias no período"
                />
              </ion-card-content>
            </ion-card>

            <ion-card>
              <ion-card-content class="l5-chart-card">
                <div class="l5-chart-head">
                  <h2>Distribuição por Janela / Período</h2>
                </div>
                <apex-donut-chart
                  [slices]="periodoDonutSlices()"
                  ariaTitle="Entregas por período de janela"
                  centerLabel="Ordens"
                  emptyTitle="Sem entregas por período"
                />
              </ion-card-content>
            </ion-card>

            <ion-card>
              <ion-card-content class="l5-chart-card">
                <div class="l5-chart-head">
                  <h2>Entregas por Filial e Região</h2>
                  <div class="l5-mode-switch" role="group" aria-label="Alternar visão Filial ou Região">
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="geoChartView() === 'FILIAL'"
                      [attr.aria-pressed]="geoChartView() === 'FILIAL'"
                      (click)="geoChartView.set('FILIAL')"
                    >
                      Por Filial
                    </button>
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="geoChartView() === 'REGIAO'"
                      [attr.aria-pressed]="geoChartView() === 'REGIAO'"
                      (click)="geoChartView.set('REGIAO')"
                    >
                      Por Região
                    </button>
                  </div>
                </div>
                <apex-trend-chart
                  [points]="geoChartPoints()"
                  mode="bar"
                  tone="emerald"
                  [ariaTitle]="geoChartView() === 'FILIAL' ? 'Entregas por filial' : 'Entregas por região'"
                  emptyTitle="Sem registros na dimensão selecionada"
                />
              </ion-card-content>
            </ion-card>

            <ion-card>
              <ion-card-content class="l5-chart-card">
                <div class="l5-chart-head">
                  <h2>Entregas por Motorista e Veículo</h2>
                  <div class="l5-mode-switch" role="group" aria-label="Alternar visão Motorista ou Veículo">
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="fleetChartView() === 'MOTORISTA'"
                      [attr.aria-pressed]="fleetChartView() === 'MOTORISTA'"
                      (click)="fleetChartView.set('MOTORISTA')"
                    >
                      Motoristas
                    </button>
                    <button
                      type="button"
                      class="l5-mode-btn"
                      [class.is-active]="fleetChartView() === 'VEICULO'"
                      [attr.aria-pressed]="fleetChartView() === 'VEICULO'"
                      (click)="fleetChartView.set('VEICULO')"
                    >
                      Veículos
                    </button>
                  </div>
                </div>
                <apex-trend-chart
                  [points]="fleetChartPoints()"
                  mode="bar"
                  tone="violet"
                  [ariaTitle]="fleetChartView() === 'MOTORISTA' ? 'Entregas por motorista' : 'Entregas por veículo'"
                  emptyTitle="Sem viagens alocadas no período"
                />
              </ion-card-content>
            </ion-card>

            <ion-card style="grid-column: 1 / -1;">
              <ion-card-content class="l5-chart-card">
                <div class="l5-chart-head">
                  <h2>Funil de Execução vs Conclusão (Comparativo Operacional)</h2>
                </div>
                <apex-comparison-bars-chart
                  [items]="funnelComparisonItems()"
                  [showProjected]="false"
                  orcadoLabel="Programado / Em Fluxo"
                  realizadoLabel="Concluído / Ocorrência"
                  ariaTitle="Comparativo operacional do funil logístico"
                />
              </ion-card-content>
            </ion-card>
          </section>
        } @else {
          <apex-empty-state
            icon="speedometer-outline"
            title="Dashboard logístico indisponível"
            description="Ajuste o período e tente atualizar novamente."
          />
        }
      </main>
    </ion-content>
  `
})
export class LogisticsDashboardPage {
  private readonly api = inject(LogisticsApiService);
  private readonly router = inject(Router);
  readonly session = inject(SessionService);

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Logística', link: '/logistics/schedules' },
    { label: 'Dashboard de Entregas' }
  ];

  readonly skeletonSlots = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15];

  readonly loading = signal(false);
  readonly errorMessages = signal<string[]>([]);
  readonly dashboard = signal<DashboardLogisticaResponse | null>(null);

  readonly dailyMode = signal<ApexTrendChartMode>('area');
  readonly geoChartView = signal<'FILIAL' | 'REGIAO'>('FILIAL');
  readonly fleetChartView = signal<'MOTORISTA' | 'VEICULO'>('MOTORISTA');

  dataInicio = this.isoOffsetDays(-30);
  dataFim = this.isoOffsetDays(7);
  readonly filtroFilial = signal('');
  readonly filtroMotorista = signal('');
  readonly filtroVeiculo = signal('');
  readonly filtroRegiao = signal('');

  readonly canViewReports = computed(() => this.session.hasAnyRole(LOGISTICS_REPORTS_VIEW_ROLES));

  readonly filialOptions = computed<SeriePontoDto[]>(() => this.dashboard()?.series.porFilial ?? []);
  readonly motoristaOptions = computed<SeriePontoDto[]>(() => this.dashboard()?.series.porMotorista ?? []);
  readonly veiculoOptions = computed<SeriePontoDto[]>(() => this.dashboard()?.series.porVeiculo ?? []);
  readonly regiaoOptions = computed<SeriePontoDto[]>(() => this.dashboard()?.series.porRegiao ?? []);

  readonly counterCards = computed(() => {
    const cnt = this.dashboard()?.contadores;
    if (!cnt) return [];
    return COUNTER_DEFS.map((def) => ({
      ...def,
      value: cnt[def.key] ?? 0
    }));
  });

  readonly dailyChartPoints = computed<ApexChartPoint[]>(() => {
    const raw = this.dashboard()?.series.porDia ?? [];
    return raw.map((pt) => ({
      label: pt.chave && pt.chave !== 'SEM_DATA' ? formatDateBr(pt.chave) : pt.label,
      value: pt.valor
    }));
  });

  readonly periodoDonutSlices = computed<ApexChartSlice[]>(() => {
    const raw = this.dashboard()?.series.porPeriodo ?? [];
    return raw.map((pt) => ({
      label: pt.label || pt.chave,
      value: pt.valor
    }));
  });

  readonly geoChartPoints = computed<ApexChartPoint[]>(() => {
    const series = this.dashboard()?.series;
    if (!series) return [];
    const list = this.geoChartView() === 'FILIAL'
      ? this.filterSerie(series.porFilial, this.filtroFilial())
      : this.filterSerie(series.porRegiao, this.filtroRegiao());
    return list.map((pt) => ({ label: pt.label, value: pt.valor }));
  });

  readonly fleetChartPoints = computed<ApexChartPoint[]>(() => {
    const series = this.dashboard()?.series;
    if (!series) return [];
    const list = this.fleetChartView() === 'MOTORISTA'
      ? this.filterSerie(series.porMotorista, this.filtroMotorista())
      : this.filterSerie(series.porVeiculo, this.filtroVeiculo());
    return list.map((pt) => ({ label: pt.label, value: pt.valor }));
  });

  readonly funnelComparisonItems = computed<ApexComparisonBarItem[]>(() => {
    const cnt = this.dashboard()?.contadores;
    if (!cnt) return [];
    return [
      { label: 'Agenda / Fila', orcado: cnt.hoje + cnt.proximosDias, realizado: cnt.pedidosSemAgendamento },
      { label: 'Separação', orcado: cnt.aguardandoSeparacao + cnt.emSeparacao, realizado: cnt.aguardandoConferencia },
      { label: 'Expedição', orcado: cnt.aguardandoCarregamento + cnt.prontasExpedicao, realizado: cnt.emTransito },
      { label: 'Entrega', orcado: cnt.concluidas + cnt.parciais, realizado: cnt.atrasadas + cnt.comOcorrencia }
    ];
  });

  constructor() {
    this.loadDashboard();
  }

  loadDashboard(): void {
    this.loading.set(true);
    this.errorMessages.set([]);
    this.api
      .obterDashboardLogistica({
        dataInicio: this.dataInicio || undefined,
        dataFim: this.dataFim || undefined
      })
      .pipe(
        catchError((err) => {
          this.errorMessages.set([parseApiError(err, 'Não foi possível carregar o dashboard logístico.').message]);
          return of(null);
        }),
        finalize(() => this.loading.set(false))
      )
      .subscribe((res) => {
        if (res) {
          this.dashboard.set(res);
        }
      });
  }

  applyPresetToday(): void {
    const today = this.isoOffsetDays(0);
    this.dataInicio = today;
    this.dataFim = today;
    this.loadDashboard();
  }

  resetPeriod(): void {
    this.dataInicio = this.isoOffsetDays(-30);
    this.dataFim = this.isoOffsetDays(7);
    this.filtroFilial.set('');
    this.filtroMotorista.set('');
    this.filtroVeiculo.set('');
    this.filtroRegiao.set('');
    this.loadDashboard();
  }

  navigateTo(route: string): void {
    void this.router.navigate([route]);
  }

  formatDateBr(value?: string | null): string {
    return formatDateBr(value);
  }

  formatPercent(value?: number | null): string {
    return formatPercentBr(value ?? 0, { minDecimals: 1, maxDecimals: 1 });
  }

  formatMinutes(minutes?: number | null): string {
    const val = Number(minutes ?? 0);
    if (!Number.isFinite(val) || val <= 0) {
      return '0 min';
    }
    if (val >= 60) {
      return `${formatDecimalBr(val / 60, 1, 1)} h (${Math.round(val)} min)`;
    }
    return `${Math.round(val)} min`;
  }

  private filterSerie(list: SeriePontoDto[], chave: string): SeriePontoDto[] {
    if (!chave) return list;
    return list.filter((item) => item.chave === chave);
  }

  private isoOffsetDays(offset: number): string {
    const d = new Date();
    d.setDate(d.getDate() + offset);
    const pad = (v: number) => String(v).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  }
}
