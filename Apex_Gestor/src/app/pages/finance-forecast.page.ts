import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { IonContent } from '@ionic/angular/standalone';
import { Subject, catchError, forkJoin, of, switchMap } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import {
  ApexRole,
  CriarForecastRequest,
  ForecastAcuraciaResponse,
  ForecastComparativoCenariosResponse,
  ForecastComparativoExercicioResponse,
  ForecastDetalheResponse,
  ForecastDreLinha,
  ForecastOpcoesResponse,
  ForecastPremissasCenarioInput,
  ForecastRegraLinhaInput,
  ForecastResumo,
  MetodoForecast,
  StatusConfiabilidadeIndicador,
  TipoCenarioForecast
} from '../core/models';
import { SessionService } from '../core/session.service';
import { ToastService } from '../core/ui/toast.service';
import {
  ApexBadgeTone,
  ApexBreadcrumb,
  ApexComparisonBarItem,
  ApexComparisonBarsChartComponent,
  ApexEmptyStateComponent,
  ApexForecastRangeChartComponent,
  ApexForecastRangePoint,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../shared/ui';

type ForecastTab =
  | 'visao_geral'
  | 'categorias'
  | 'dre_17'
  | 'orcamento_vs_forecast'
  | 'acuracia'
  | 'caixa_ncg'
  | 'premissas_versoes';

const FORECAST_MANAGE_ROLES: readonly ApexRole[] = [
  'ROLE_SYSADMIN',
  'ROLE_DONO',
  'ROLE_DONO_GERENTE',
  'ROLE_GERENTE',
  'ROLE_GESTOR',
  'ROLE_ADMIN',
  'ROLE_ADMINISTRACAO',
  'ROLE_FINANCEIRO',
  'ROLE_FINANCAS'
];

const FORECAST_EXPORT_ROLES: readonly ApexRole[] = [...FORECAST_MANAGE_ROLES, 'ROLE_CONTADOR'];

const METODO_LABELS: Record<MetodoForecast, string> = {
  MEDIA_HISTORICA: 'Média Histórica',
  MEDIA_MOVEL: 'Média Móvel',
  TENDENCIA_LINEAR: 'Tendência Linear',
  SAZONALIDADE: 'Sazonalidade',
  CRESCIMENTO_PARAMETRIZADO: 'Crescimento Parametrizado',
  ORCAMENTO_APROVADO: 'Orçamento Aprovado',
  AJUSTE_MANUAL: 'Ajuste Manual'
};

@Component({
  selector: 'app-finance-forecast',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    IonContent,
    ApexPageHeaderComponent,
    ApexKpiCardComponent,
    ApexStatusBadgeComponent,
    ApexEmptyStateComponent,
    ApexSkeletonComponent,
    ApexForecastRangeChartComponent,
    ApexComparisonBarsChartComponent
  ],
  template: `
    <ion-content class="ion-padding apex-page-wrap">
      <apex-page-header
        kicker="Controladoria & Inteligência Financeira · Sublote 5.2"
        title="Planejamento Financeiro & Forecast"
        subtitle="Projeção econômica das 17 linhas da DRE, evolução de fluxo de caixa e NCG sem distorção de competência."
        [breadcrumbs]="breadcrumbs"
      >
        <div class="header-actions">
          @if (canExport() && detalhe()) {
            <button type="button" class="btn-outline" (click)="exportar('CSV')">Exportar CSV</button>
            <button type="button" class="btn-outline" (click)="exportar('JSON')">Exportar JSON</button>
          }
          @if (canManage()) {
            <button type="button" class="btn-primary" (click)="toggleCriarModal()">
              {{ showCriarForm() ? 'Fechar Cadastro' : '+ Novo Forecast' }}
            </button>
          }
        </div>
      </apex-page-header>

      @if (!canManage()) {
        <section class="banner banner--info" role="status">
          <strong>Modo somente leitura:</strong> seu perfil permite auditar projeções, premissas, versões e acurácia, sem alterações de planejamento.
        </section>
      }

      @if (erro()) {
        <section class="banner banner--danger" role="alert">
          <span>{{ erro() }}</span>
          <button type="button" class="btn-link" (click)="erro.set(null)">Dispensar</button>
        </section>
      }

      <!-- Barra de seleção e filtros -->
      <section class="card filter-card" aria-label="Filtros do planejamento de forecast">
        <div class="filter-grid">
          <label class="field">
            <span>Planejamento de Forecast</span>
            <select [ngModel]="selectedForecastId()" (ngModelChange)="selecionarForecast($event)">
              @if (!forecasts().length) {
                <option [ngValue]="null">Nenhum forecast cadastrado</option>
              }
              @for (f of forecasts(); track f.idForecastPlanejamento) {
                <option [ngValue]="f.idForecastPlanejamento">
                  {{ f.codigo }} — {{ f.nome }} ({{ f.versaoVigente?.status ?? 'RASCUNHO' }})
                </option>
              }
            </select>
          </label>

          <label class="field">
            <span>Filial</span>
            <select
              [(ngModel)]="filtroFilialId"
              [disabled]="filtroConsolidarFiliais || !detalhe()?.planejamento?.escopoMultifilial"
              (change)="recarregarAnalises()"
            >
              <option [ngValue]="null">Filial do Planejamento</option>
              @for (fil of opcoes()?.filiais ?? []; track fil.idFilial) {
                <option [ngValue]="fil.idFilial">{{ fil.codigo }} — {{ fil.nome }}</option>
              }
            </select>
          </label>

          <label class="field">
            <span>Centro de Custo</span>
            <select [(ngModel)]="filtroCentroCustoId" (change)="recarregarAnalises()">
              <option [ngValue]="null">Todos os Centros</option>
              @for (cc of opcoes()?.centrosCusto ?? []; track cc.idCentroCusto) {
                <option [ngValue]="cc.idCentroCusto">{{ cc.codigo }} — {{ cc.nome }}</option>
              }
            </select>
          </label>

          <label class="field field--checkbox">
            <input
              type="checkbox"
              [(ngModel)]="filtroConsolidarFiliais"
              [disabled]="!detalhe()?.planejamento?.escopoMultifilial"
              (change)="onToggleConsolidarFiliais()"
            />
            <span>Consolidar Filiais</span>
          </label>
        </div>

        @if (detalhe(); as det) {
          <div class="meta-strip">
            <apex-status-badge [tone]="statusVersaoTone(det.versaoSelecionada.status)">
              {{ det.versaoSelecionada.rotuloVersao }} · {{ det.versaoSelecionada.status }}
            </apex-status-badge>
            <apex-status-badge [tone]="confiabilidadeTone(det.projecao.confiabilidadeGeral)">
              {{ rotuloConfiabilidade(det.projecao.confiabilidadeGeral) }}
            </apex-status-badge>
            <span class="meta-pill">Método: {{ rotuloMetodo(det.versaoSelecionada.metodoPrincipal) }}</span>
            <span class="meta-pill">Cenário: {{ det.versaoSelecionada.cenario }}</span>
            <span class="meta-pill">Horizonte: {{ det.projecao.competenciaInicio }} a {{ det.projecao.competenciaFim }}</span>
            <span class="meta-pill">Corte Histórico: {{ det.projecao.dataBaseCorte }} ({{ det.projecao.mesesHistoricoEfetivos }} meses úteis)</span>

            @if (canManage() && det.versaoSelecionada.status === 'RASCUNHO') {
              <div class="meta-actions">
                <button type="button" class="btn-outline btn-sm" (click)="recalcularVersaoAtual()" [disabled]="loading()">
                  Recalcular
                </button>
                <button type="button" class="btn-primary btn-sm" (click)="publicarVersaoAtual()" [disabled]="loading()">
                  Publicar Versão
                </button>
                <button type="button" class="btn-outline btn-sm" (click)="arquivarVersaoAtual()" [disabled]="loading()">
                  Arquivar Versão
                </button>
              </div>
            }
            @if (canManage() && det.versaoSelecionada.status === 'PUBLICADO') {
              <div class="meta-actions">
                <button type="button" class="btn-outline btn-sm" (click)="criarNovaVersaoRascunho()" [disabled]="loading()">
                  Criar Nova Versão
                </button>
                <button type="button" class="btn-outline btn-sm" (click)="arquivarVersaoAtual()" [disabled]="loading()">
                  Arquivar Versão
                </button>
              </div>
            }
          </div>
        }
      </section>

      <!-- Formulário colapsável de novo forecast -->
      @if (showCriarForm() && canManage()) {
        <section class="card create-card" aria-label="Cadastro de novo planejamento de forecast">
          <h3>Novo Planejamento de Forecast</h3>
          <div class="form-grid">
            <label class="field">
              <span>Código</span>
              <input type="text" [(ngModel)]="novoForm.codigo" maxlength="40" placeholder="FC-2026-BASE" />
            </label>
            <label class="field">
              <span>Nome</span>
              <input type="text" [(ngModel)]="novoForm.nome" maxlength="140" placeholder="Forecast Estratégico 12M" />
            </label>
            <label class="field">
              <span>Ano de Referência</span>
              <input type="number" [(ngModel)]="novoForm.anoReferencia" min="2000" max="2100" />
            </label>
            <label class="field">
              <span>Início (YYYY-MM)</span>
              <input type="text" [(ngModel)]="novoForm.competenciaInicio" maxlength="7" placeholder="2026-11" />
            </label>
            <label class="field">
              <span>Horizonte (meses)</span>
              <input type="number" [(ngModel)]="novoForm.horizonteMeses" min="1" max="24" />
            </label>
            <label class="field">
              <span>Janela Histórica (meses)</span>
              <input type="number" [(ngModel)]="novoForm.janelaHistoricaMeses" min="3" max="36" />
            </label>
            <label class="field">
              <span>Método Principal</span>
              <select [(ngModel)]="novoForm.metodoPrincipal">
                @for (m of opcoes()?.metodos ?? []; track m.codigo) {
                  <option [value]="m.codigo">{{ m.nome }} (mín. {{ m.minimoMesesHistorico }}m)</option>
                }
              </select>
            </label>
            <label class="field">
              <span>Cenário Inicial</span>
              <select [(ngModel)]="novoForm.tipoCenario">
                @for (c of opcoes()?.cenarios ?? []; track c.codigo) {
                  <option [value]="c.codigo">{{ c.nome }}</option>
                }
              </select>
            </label>
            <label class="field">
              <span>Orçamento Aprovado (Somente Leitura)</span>
              <select [(ngModel)]="novoForm.orcamentoReferenciaId">
                <option [ngValue]="null">Automático / Nenhum</option>
                @for (o of opcoes()?.orcamentosAprovados ?? []; track o.idOrcamento) {
                  <option [ngValue]="o.idOrcamento">{{ o.codigo }} — {{ o.nome }} ({{ o.anoReferencia }})</option>
                }
              </select>
            </label>
            <label class="field field--checkbox">
              <input type="checkbox" [(ngModel)]="novoForm.escopoMultifilial" />
              <span>Escopo Consolidado (Multifilial)</span>
            </label>
            <label class="field field--checkbox">
              <input type="checkbox" [(ngModel)]="novoForm.permitirRebaixamentoMetodo" />
              <span>Permitir Fallback Explícito por Dados Insuficientes</span>
            </label>
          </div>

          <div class="form-actions">
            <button type="button" class="btn-outline" (click)="executarPrevia()" [disabled]="loading()">
              Simular Prévia Sem Salvar
            </button>
            <button type="button" class="btn-primary" (click)="criarForecast()" [disabled]="loading()">
              Gerar e Salvar Forecast
            </button>
          </div>

          @if (previaResultado(); as prev) {
            <div class="previa-box">
              <strong>Prévia Calculada ({{ prev.metodoPrincipal }} · {{ prev.confiabilidadeGeral }}):</strong>
              <span>Receita Líquida {{ formatMoney(prev.receitaLiquidaProjetada) }}</span>
              <span>Lucro Líquido {{ formatMoney(prev.lucroLiquidoProjetado) }}</span>
              <span>Caixa Final {{ formatMoney(prev.saldoCaixaFinalProjetado) }}</span>
            </div>
          }
        </section>
      }

      @if (loading()) {
        <div class="kpi-grid">
          <apex-skeleton height="98px"></apex-skeleton>
          <apex-skeleton height="98px"></apex-skeleton>
          <apex-skeleton height="98px"></apex-skeleton>
          <apex-skeleton height="98px"></apex-skeleton>
        </div>
      } @else {
        @if (detalhe(); as det) {
        <!-- KPI Cards -->
        <section class="kpi-grid" aria-label="Resumo executivo de projeção">
          <apex-kpi-card
            label="Receita Líquida Projetada"
            [value]="formatMoney(det.projecao.receitaLiquidaProjetada)"
            icon="trending-up-outline"
            tone="blue"
            [hint]="'Bruta: ' + formatMoney(det.projecao.receitaBrutaProjetada)"
          ></apex-kpi-card>

          <apex-kpi-card
            label="Lucro Líquido Projetado"
            [value]="formatMoney(det.projecao.lucroLiquidoProjetado)"
            icon="analytics-outline"
            tone="emerald"
            [hint]="'Margem líquida: ' + formatPercent(det.projecao.margemLiquidaProjetadaPct)"
            [hintTone]="(det.projecao.lucroLiquidoProjetado ?? 0) >= 0 ? 'positive' : 'danger'"
          ></apex-kpi-card>

          <apex-kpi-card
            label="Caixa Projetado Final"
            [value]="formatMoney(det.projecao.saldoCaixaFinalProjetado)"
            icon="wallet-outline"
            tone="cyan"
            [hint]="'Caixa real inicial: ' + formatMoney(det.projecao.saldoCaixaInicialBase)"
            [hintTone]="(det.projecao.saldoCaixaFinalProjetado ?? 0) >= 0 ? 'positive' : 'danger'"
          ></apex-kpi-card>

          <apex-kpi-card
            label="NCG Projetada Final"
            [value]="formatMoney(det.projecao.ncgFinalProjetada)"
            icon="speedometer-outline"
            tone="amber"
            [hint]="'Variação NCG: ' + formatMoney(det.projecao.variacaoNcgHorizonte)"
            [hintTone]="(det.projecao.variacaoNcgHorizonte ?? 0) > 0 ? 'attention' : 'positive'"
          ></apex-kpi-card>
        </section>

        <!-- Abas de Análise do Sublote 5.2 -->
        <nav class="forecast-tabs" role="tablist" aria-label="Seções do Planejamento e Forecast">
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'visao_geral'" class="tab-btn" [class.active]="aba() === 'visao_geral'" (click)="aba.set('visao_geral')">
            Visão Geral &amp; Cenários
          </button>
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'categorias'" class="tab-btn" [class.active]="aba() === 'categorias'" (click)="aba.set('categorias')">
            Receitas, Custos &amp; Despesas
          </button>
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'dre_17'" class="tab-btn" [class.active]="aba() === 'dre_17'" (click)="aba.set('dre_17')">
            DRE Projetada (17 Linhas)
          </button>
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'orcamento_vs_forecast'" class="tab-btn" [class.active]="aba() === 'orcamento_vs_forecast'" (click)="aba.set('orcamento_vs_forecast')">
            Orçamento × Forecast
          </button>
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'acuracia'" class="tab-btn" [class.active]="aba() === 'acuracia'" (click)="aba.set('acuracia')">
            Forecast × Realizado
          </button>
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'caixa_ncg'" class="tab-btn" [class.active]="aba() === 'caixa_ncg'" (click)="aba.set('caixa_ncg')">
            Caixa &amp; NCG
          </button>
          <button type="button" role="tab" [attr.aria-selected]="aba() === 'premissas_versoes'" class="tab-btn" [class.active]="aba() === 'premissas_versoes'" (click)="aba.set('premissas_versoes')">
            Premissas, Métodos &amp; Versões
          </button>
        </nav>

        <div role="tabpanel">
          <!-- ABA 1: VISÃO GERAL & CENÁRIOS -->
          @if (aba() === 'visao_geral') {
            <div class="two-col">
              <section class="card">
                <div class="card-header-row">
                  <h3>Trajetória de Receita Líquida &amp; Cone de Cenários</h3>
                  <apex-status-badge tone="info">{{ det.projecao.horizonteMeses }} meses</apex-status-badge>
                </div>
                <apex-forecast-range-chart
                  [points]="receitaConeChart()"
                  ariaTitle="Receita Líquida Realista, Cone Otimista-Pessimista e Orçado Aprovado"
                  primaryLabel="Receita Realista"
                ></apex-forecast-range-chart>
              </section>

              <section class="card">
                <div class="card-header-row">
                  <h3>Alertas &amp; Limitações de Dados</h3>
                  <apex-status-badge [tone]="confiabilidadeTone(det.projecao.confiabilidadeGeral)">
                    {{ rotuloConfiabilidade(det.projecao.confiabilidadeGeral) }}
                  </apex-status-badge>
                </div>

                @if (det.projecao.limitacoes.length) {
                  <ul class="alerts-list">
                    @for (lim of det.projecao.limitacoes; track $index) {
                      <li class="alert-item alert-item--warn">{{ lim }}</li>
                    }
                  </ul>
                }

                @if (det.projecao.alertasRisco.length) {
                  <ul class="alerts-list">
                    @for (al of det.projecao.alertasRisco; track al.codigo + $index) {
                      <li class="alert-item alert-item--danger">
                        <strong>[{{ al.severidade }}] {{ al.titulo }}</strong>
                        <p>{{ al.descricao }}</p>
                        <small>{{ al.acaoSugerida }}</small>
                      </li>
                    }
                  </ul>
                }

                @if (!det.projecao.limitacoes.length && !det.projecao.alertasRisco.length) {
                  <p class="muted-text">Sem limitações críticas ou alertas financeiros no horizonte selecionado.</p>
                }
              </section>
            </div>

            @if (comparativoCenarios(); as cen) {
              <section class="card">
                <h3>Comparativo Estruturado de Cenários ({{ cen.competenciaInicio }} a {{ cen.competenciaFim }})</h3>
                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Cenário</th>
                        <th>Receita Líquida</th>
                        <th>CMV</th>
                        <th>Despesas</th>
                        <th>Resultado Op.</th>
                        <th>Lucro Líquido</th>
                        <th>Margem Líq.</th>
                        <th>Caixa Final</th>
                        <th>NCG Final</th>
                        <th>Δ Lucro vs Base</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (r of cen.resumoPorCenario; track r.cenario) {
                        <tr>
                          <td><strong>{{ r.rotulo }}</strong></td>
                          <td>{{ formatMoney(r.receitaLiquidaTotal) }}</td>
                          <td>{{ formatMoney(r.cmvTotal) }}</td>
                          <td>{{ formatMoney(r.despesasTotais) }}</td>
                          <td>{{ formatMoney(r.resultadoOperacionalTotal) }}</td>
                          <td><strong>{{ formatMoney(r.lucroLiquidoTotal) }}</strong></td>
                          <td>{{ formatPercent(r.margemLiquidaMediaPct) }}</td>
                          <td>{{ formatMoney(r.saldoCaixaFinal) }}</td>
                          <td>{{ formatMoney(r.ncgFinal) }}</td>
                          <td>{{ formatSignedMoney(r.deltaLucroVsRealista) }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              </section>
            }
          }

          <!-- ABA 2: RECEITAS, CUSTOS E DESPESAS -->
          @if (aba() === 'categorias') {
            <section class="card">
              <h3>Composição Projetada por Grupo (Receitas, Deduções, CMV, Despesas e Tributos)</h3>
              <div class="table-scroll">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Grupo Gerencial</th>
                      <th>Tipo</th>
                      <th>Realista</th>
                      <th>Otimista</th>
                      <th>Pessimista</th>
                      <th>Orçado Ref.</th>
                      <th>Desvio vs Orçado</th>
                      <th>Confiabilidade</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (cat of det.projecao.porCategoria; track cat.codigo) {
                      <tr>
                        <td>{{ cat.nome }}</td>
                        <td>{{ cat.tipoGrupo }}</td>
                        <td>{{ formatMoney(cat.totalRealista) }}</td>
                        <td>{{ formatMoney(cat.totalOtimista) }}</td>
                        <td>{{ formatMoney(cat.totalPessimista) }}</td>
                        <td>{{ formatMoney(cat.totalOrcadoRef) }}</td>
                        <td>{{ formatSignedMoney(cat.desvioVsOrcado) }}</td>
                        <td>
                          <apex-status-badge [tone]="confiabilidadeTone(cat.confiabilidade)">
                            {{ rotuloConfiabilidade(cat.confiabilidade) }}
                          </apex-status-badge>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            </section>
          }

          <!-- ABA 3: DRE PROJETADA DE 17 LINHAS -->
          @if (aba() === 'dre_17') {
            <section class="card">
              <div class="card-header-row">
                <h3>DRE Gerencial Projetada — 17 Linhas Canônicas (Competência)</h3>
                <span class="muted-text">Subtotais 5, 7, 13, 15 e 17 derivados por equação contábil oficial</span>
              </div>
              <div class="table-scroll">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Linha Gerencial</th>
                      <th>Método</th>
                      <th>AV%</th>
                      <th>Realista</th>
                      <th>Otimista</th>
                      <th>Pessimista</th>
                      <th>Orçado Ref.</th>
                      <th>Confiabilidade</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (l of det.projecao.dreProjetada17Linhas; track l.numeroLinha) {
                      <tr [class.subtotal-row]="isSubtotal(l)">
                        <td>{{ l.numeroLinha }}</td>
                        <td>
                          <div>{{ l.titulo }}</div>
                          @if (l.contas.length) {
                            <small class="muted-text">{{ l.contas.length }} conta(s) analítica(s)</small>
                          }
                        </td>
                        <td>{{ isSubtotal(l) ? 'Derivado' : rotuloMetodo(l.metodoAplicado) }}</td>
                        <td>{{ formatPercent(l.analiseVerticalPct) }}</td>
                        <td><strong>{{ formatMoney(l.totalRealista) }}</strong></td>
                        <td>{{ formatMoney(l.totalOtimista) }}</td>
                        <td>{{ formatMoney(l.totalPessimista) }}</td>
                        <td>{{ formatMoney(l.totalOrcadoRef) }}</td>
                        <td>
                          <apex-status-badge [tone]="confiabilidadeTone(l.confiabilidade)">
                            {{ rotuloConfiabilidade(l.confiabilidade) }}
                          </apex-status-badge>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            </section>
          }

          <!-- ABA 4: ORÇAMENTO x FORECAST x ENCERRAMENTO DO EXERCÍCIO -->
          @if (aba() === 'orcamento_vs_forecast') {
            @if (comparativoExercicio(); as ex) {
              <section class="card">
                <div class="card-header-row">
                  <h3>Orçamento Aprovado × Realizado YTD × Forecast × Encerramento ({{ ex.anoExercicio }})</h3>
                  <apex-status-badge [tone]="riscoTone(ex.riscoExercicio.nivelRiscoExercicio)">
                    Risco {{ ex.riscoExercicio.nivelRiscoExercicio }}
                  </apex-status-badge>
                </div>

                <div class="risk-grid">
                  <div class="risk-pill">
                    <span>Margem Bruta Projetada:</span>
                    <strong>{{ formatPercent(ex.riscoExercicio.margemBrutaProjetadaPct) }}</strong>
                    <small>(Δ {{ formatPercent(ex.riscoExercicio.desvioMargemBrutaPp) }} p.p.)</small>
                  </div>
                  <div class="risk-pill">
                    <span>Margem Operacional Projetada:</span>
                    <strong>{{ formatPercent(ex.riscoExercicio.margemOperacionalProjetadaPct) }}</strong>
                    <small>(Δ {{ formatPercent(ex.riscoExercicio.desvioMargemOperacionalPp) }} p.p.)</small>
                  </div>
                  <div class="risk-pill">
                    <span>Margem Líquida Projetada:</span>
                    <strong>{{ formatPercent(ex.riscoExercicio.margemLiquidaProjetadaPct) }}</strong>
                    <small>(Δ {{ formatPercent(ex.riscoExercicio.desvioMargemLiquidaPp) }} p.p.)</small>
                  </div>
                </div>

                <apex-comparison-bars-chart
                  [items]="exercicioChartBars()"
                  ariaTitle="Receita Líquida Mensal: Orçado vs Realizado vs Encerramento Projetado"
                  orcadoLabel="Orçado Aprovado"
                  realizadoLabel="Realizado"
                  projetadoLabel="Encerramento"
                ></apex-comparison-bars-chart>

                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Linha</th>
                        <th>Orçado Aprovado</th>
                        <th>Realizado YTD</th>
                        <th>Forecast Restante</th>
                        <th>Projeção Encerramento</th>
                        <th>Desvio vs Orçado</th>
                        <th>Situação</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (linha of ex.linhasDre; track linha.numeroLinha) {
                        <tr [class.subtotal-row]="[5,7,13,15,17].includes(linha.numeroLinha)">
                          <td>{{ linha.titulo }}</td>
                          <td>{{ formatMoney(linha.orcadoAprovado) }}</td>
                          <td>{{ formatMoney(linha.realizadoYtd) }}</td>
                          <td>{{ formatMoney(linha.forecastRestante) }}</td>
                          <td><strong>{{ formatMoney(linha.projecaoEncerramento) }}</strong></td>
                          <td>{{ formatSignedMoney(linha.desvioValorVsOrcado) }}</td>
                          <td>{{ linha.situacaoMeta }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              </section>
            } @else {
              <apex-empty-state
                icon="pie-chart-outline"
                title="Carregando comparativo anual"
                description="O comparativo anual consolida orçamento aprovado, realizado YTD e forecast restante."
              ></apex-empty-state>
            }
          }

          <!-- ABA 5: FORECAST x REALIZADO (ACURÁCIA) -->
          @if (aba() === 'acuracia') {
            @if (acuracia(); as ac) {
              <section class="card">
                <div class="card-header-row">
                  <h3>Acurácia: Forecast Anterior × Realizado Superveniente (Corte {{ ac.dataBaseCorte }})</h3>
                  <apex-status-badge [tone]="confiabilidadeTone(ac.statusConfiabilidade)">
                    {{ rotuloConfiabilidade(ac.statusConfiabilidade) }}
                  </apex-status-badge>
                </div>

                @if (ac.limitacoes.length) {
                  <ul class="alerts-list">
                    @for (lim of ac.limitacoes; track $index) {
                      <li class="alert-item alert-item--warn">{{ lim }}</li>
                    }
                  </ul>
                }

                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Linha DRE</th>
                        <th>Meses Avaliados</th>
                        <th>MAE (R$)</th>
                        <th>MAPE (%)</th>
                        <th>wMAPE (%)</th>
                        <th>Viés Médio</th>
                        <th>Direção do Viés</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (ind of ac.indicadoresPorLinha; track ind.numeroLinha) {
                        <tr>
                          <td>{{ ind.titulo }}</td>
                          <td>{{ ind.qtdCompetenciasAvaliadas }}</td>
                          <td>{{ formatMoney(ind.mae) }}</td>
                          <td>{{ formatPercent(ind.mapePercentual) }}</td>
                          <td>{{ formatPercent(ind.wmapePercentual) }}</td>
                          <td>{{ formatSignedMoney(ind.viesMedio) }}</td>
                          <td>{{ ind.classificacaoVies }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>

                @if (ac.comparativoVersoesAnteriores.length) {
                  <h4>Histórico de Acurácia Entre Versões do Forecast</h4>
                  <div class="table-scroll">
                    <table class="data-table">
                      <thead>
                        <tr>
                          <th>Versão</th>
                          <th>Status</th>
                          <th>Data Corte</th>
                          <th>Competências Encerradas</th>
                          <th>MAE Receita</th>
                          <th>MAPE Receita</th>
                          <th>MAE Lucro</th>
                          <th>Viés Lucro</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (v of ac.comparativoVersoesAnteriores; track v.versaoId) {
                          <tr>
                            <td>v{{ v.numeroVersao }} — {{ v.rotuloVersao }}</td>
                            <td>{{ v.status }}</td>
                            <td>{{ v.dataBaseCorte }}</td>
                            <td>{{ v.competenciasAvaliadas }}</td>
                            <td>{{ formatMoney(v.receitaMae) }}</td>
                            <td>{{ formatPercent(v.receitaMapePct) }}</td>
                            <td>{{ formatMoney(v.lucroMae) }}</td>
                            <td>{{ formatSignedMoney(v.lucroViesMedio) }}</td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  </div>
                }
              </section>
            }
          }

          <!-- ABA 6: CAIXA & CAPITAL DE GIRO (NCG) -->
          @if (aba() === 'caixa_ncg') {
            <section class="banner banner--info">
              <strong>Separação Competência × Caixa:</strong> o faturamento projetado na DRE nunca entra diretamente como saldo disponível; o saldo inicial vem exclusivamente das contas financeiras ativas e novas vendas entram no caixa apenas após o PMR.
            </section>

            @if (det.projecao.fluxoCaixaCurtoPrazo.length) {
              <section class="card">
                <h3>Horizonte Tático Lote 3 (7 / 15 / 30 / 60 / 90 dias)</h3>
                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Cenário</th>
                        <th>7 dias</th>
                        <th>15 dias</th>
                        <th>30 dias</th>
                        <th>60 dias</th>
                        <th>90 dias</th>
                        <th>Menor Saldo</th>
                        <th>NCG Adicional</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (c of det.projecao.fluxoCaixaCurtoPrazo; track c.codigoCenario) {
                        <tr>
                          <td><strong>{{ c.nomeCenario || c.codigoCenario }}</strong></td>
                          <td>{{ formatMoney(c.saldoProjetado7Dias) }}</td>
                          <td>{{ formatMoney(c.saldoProjetado15Dias) }}</td>
                          <td>{{ formatMoney(c.saldoProjetado30Dias) }}</td>
                          <td>{{ formatMoney(c.saldoProjetado60Dias) }}</td>
                          <td>{{ formatMoney(c.saldoProjetado90Dias) }}</td>
                          <td>{{ formatMoney(c.menorSaldoProjetado) }}</td>
                          <td>{{ formatMoney(c.necessidadeCapitalGiroAdicional) }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              </section>
            }

            <div class="two-col">
              <section class="card">
                <h3>Fluxo de Caixa Mensal Projetado</h3>
                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Mês</th>
                        <th>Rec. Competência</th>
                        <th>Entr. Títulos</th>
                        <th>Entr. Novas Vendas</th>
                        <th>Saídas Totais</th>
                        <th>Caixa Final</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (m of det.projecao.fluxoCaixaMensal; track m.competenciaAnoMes) {
                        <tr>
                          <td>{{ m.rotulo }}</td>
                          <td>{{ formatMoney(m.receitaCompetenciaRef) }}</td>
                          <td>{{ formatMoney(m.recebimentosPrevistosTitulos) }}</td>
                          <td>{{ formatMoney(m.recebimentosProjetadosNovasVendas) }}</td>
                          <td>{{ formatMoney(m.pagamentosProjetadosTotal) }}</td>
                          <td><strong>{{ formatMoney(m.saldoCaixaProjetadoFinal) }}</strong></td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              </section>

              <section class="card">
                <h3>Evolução de Capital de Giro &amp; NCG</h3>
                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Mês</th>
                        <th>PMR / PME / PMP</th>
                        <th>NCG Projetada</th>
                        <th>Δ NCG</th>
                        <th>Saldo Tesouraria</th>
                        <th>Diagnóstico</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (n of det.projecao.ncgMensal; track n.competenciaAnoMes) {
                        <tr>
                          <td>{{ n.rotulo }}</td>
                          <td>{{ fmtDias(n.pmrProjetado) }} / {{ fmtDias(n.pmeProjetado) }} / {{ fmtDias(n.pmpProjetado) }}</td>
                          <td><strong>{{ formatMoney(n.ncgProjetada) }}</strong></td>
                          <td>{{ formatSignedMoney(n.variacaoNcg) }}</td>
                          <td>{{ formatMoney(n.saldoTesourariaProjetado) }}</td>
                          <td>{{ n.riscoCapitalGiro }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              </section>
            </div>
          }

          <!-- ABA 7: PREMISSAS, MÉTODOS & VERSÕES -->
          @if (aba() === 'premissas_versoes') {
            <div class="two-col">
              <section class="card">
                <h3>Premissas &amp; Regras Registradas (Trilha Auditável)</h3>
                @if (!det.premissas.length) {
                  <p class="muted-text">Nenhuma premissa customizada registrada nesta versão; cálculo utiliza séries puras.</p>
                } @else {
                  <div class="table-scroll">
                    <table class="data-table">
                      <thead>
                        <tr>
                          <th>Driver / Escopo</th>
                          <th>Alvo</th>
                          <th>Método / Valor</th>
                          <th>Justificativa</th>
                          <th>Responsável</th>
                        </tr>
                      </thead>
                      <tbody>
                        @for (p of det.premissas; track p.idForecastPremissa) {
                          <tr>
                            <td>{{ p.categoriaDriver }}</td>
                            <td>{{ p.planoContaCodigo ?? p.targetCodigo ?? p.escopo }}</td>
                            <td>
                              {{ p.metodoAssociado ? rotuloMetodo(p.metodoAssociado) : (p.valorPercentual !== null ? formatPercent(p.valorPercentual) : formatMoney(p.valorAbsoluto)) }}
                            </td>
                            <td>{{ p.justificativa }}</td>
                            <td>{{ p.criadoPorLogin }}</td>
                          </tr>
                        }
                      </tbody>
                    </table>
                  </div>
                }

                @if (canEditarVersao()) {
                  <div class="edit-box">
                    <h4>Ajustar Método e Premissas (Rascunho v{{ det.versaoSelecionada.numeroVersao }})</h4>
                    <div class="form-grid">
                      <label class="field">
                        <span>Método Principal</span>
                        <select [(ngModel)]="editPremissas.metodoPrincipal">
                          @for (m of opcoes()?.metodos ?? []; track m.codigo) {
                            <option [value]="m.codigo">{{ m.nome }}</option>
                          }
                        </select>
                      </label>
                      <label class="field">
                        <span>Janela Histórica (meses)</span>
                        <input type="number" [(ngModel)]="editPremissas.janelaHistoricaMeses" min="3" max="36" />
                      </label>
                      <label class="field">
                        <span>Crescimento Receita (%)</span>
                        <input type="number" step="0.5" [(ngModel)]="editPremissas.variacaoReceitaPct" />
                      </label>
                      <label class="field">
                        <span>Variação CMV (%)</span>
                        <input type="number" step="0.5" [(ngModel)]="editPremissas.variacaoCmvPct" />
                      </label>
                      <label class="field">
                        <span>Variação Despesas (%)</span>
                        <input type="number" step="0.5" [(ngModel)]="editPremissas.variacaoDespesasPct" />
                      </label>
                      <label class="field">
                        <span>Justificativa da Alteração (obrigatória)</span>
                        <input type="text" [(ngModel)]="editPremissas.justificativa" maxlength="600" placeholder="Ex.: Revisão após fechamento mensal" />
                      </label>
                    </div>
                    <div class="form-actions">
                      <button type="button" class="btn-primary" (click)="salvarPremissas()" [disabled]="loading()">
                        Aplicar Premissas e Recalcular
                      </button>
                    </div>
                  </div>
                }
              </section>

              <section class="card">
                <h3>Histórico de Versões do Planejamento</h3>
                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Versão</th>
                        <th>Status</th>
                        <th>Cenário</th>
                        <th>Método</th>
                        <th>Corte</th>
                        <th>Hash SHA-256</th>
                        <th>Ação</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (v of det.versoes; track v.idForecastVersao) {
                        <tr [class.active-row]="v.idForecastVersao === det.versaoSelecionada.idForecastVersao">
                          <td><strong>v{{ v.numeroVersao }}</strong> — {{ v.rotuloVersao }}</td>
                          <td>
                            <apex-status-badge [tone]="statusVersaoTone(v.status)">{{ v.status }}</apex-status-badge>
                          </td>
                          <td>{{ v.cenario }}</td>
                          <td>{{ rotuloMetodo(v.metodoPrincipal) }}</td>
                          <td>{{ v.dataBaseCorte }}</td>
                          <td><code>{{ v.snapshotHashSha256 ? v.snapshotHashSha256.slice(0, 12) + '...' : 'Rascunho' }}</code></td>
                          <td>
                            <button type="button" class="btn-outline btn-sm" (click)="selecionarVersao(v.idForecastVersao)">
                              Visualizar
                            </button>
                          </td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              </section>
            </div>
          }
        </div>
        } @else {
          <apex-empty-state
            icon="trending-up-outline"
            title="Nenhum planejamento de forecast selecionado"
            description="Crie um novo forecast para calcular receitas, margem, lucro gerencial, caixa separado e evolução de NCG."
          ></apex-empty-state>
        }
      }
    </ion-content>
  `,
  styles: [`
    .apex-page-wrap {
      --background: var(--apex-bg-canvas);
    }

    .header-actions,
    .meta-strip,
    .meta-actions,
    .form-actions {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }

    .meta-actions,
    .form-actions {
      margin-left: auto;
    }

    .card {
      background: var(--apex-bg-surface);
      border: 1px solid var(--apex-border-subtle);
      border-radius: 14px;
      padding: 16px;
      margin-bottom: 16px;
    }

    .card h3,
    .card h4 {
      margin: 0 0 12px;
      color: var(--apex-text-primary);
    }

    .card-header-row {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      margin-bottom: 12px;
    }

    .banner {
      padding: 12px 14px;
      border-radius: 12px;
      margin-bottom: 14px;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      font-size: 0.9rem;
    }

    .banner--info {
      background: color-mix(in srgb, var(--apex-brand-primary) 10%, var(--apex-bg-surface));
      border: 1px solid color-mix(in srgb, var(--apex-brand-primary) 30%, transparent);
      color: var(--apex-text-primary);
    }

    .banner--danger {
      background: color-mix(in srgb, var(--apex-status-danger) 12%, var(--apex-bg-surface));
      border: 1px solid color-mix(in srgb, var(--apex-status-danger) 35%, transparent);
      color: var(--apex-status-danger);
    }

    .filter-grid,
    .form-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
      gap: 12px;
    }

    .field {
      display: flex;
      flex-direction: column;
      gap: 6px;
      font-size: 0.82rem;
      font-weight: 600;
      color: var(--apex-text-muted);
    }

    .field input,
    .field select {
      background: var(--apex-bg-input);
      color: var(--apex-text-primary);
      border: 1px solid var(--apex-border-subtle);
      border-radius: 10px;
      padding: 8px 10px;
      font-size: 0.9rem;
    }

    .field--checkbox {
      flex-direction: row;
      align-items: center;
      padding-top: 18px;
    }

    .meta-strip {
      margin-top: 12px;
      padding-top: 12px;
      border-top: 1px solid var(--apex-border-subtle);
    }

    .meta-pill {
      font-size: 0.8rem;
      color: var(--apex-text-muted);
      background: var(--apex-bg-surface-subtle);
      padding: 4px 10px;
      border-radius: 999px;
    }

    .kpi-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
      gap: 12px;
      margin-bottom: 16px;
    }

    .forecast-tabs {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-bottom: 14px;
    }

    .tab-btn {
      border: 1px solid var(--apex-border-subtle);
      background: var(--apex-bg-surface);
      color: var(--apex-text-muted);
      border-radius: 999px;
      padding: 8px 14px;
      font-size: 0.85rem;
      font-weight: 600;
      cursor: pointer;
    }

    .tab-btn.active {
      background: var(--apex-fill-primary);
      color: var(--apex-fill-primary-contrast);
      border-color: var(--apex-fill-primary);
    }

    .two-col {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(min(100%, 320px), 1fr));
      gap: 16px;
    }

    .two-col > * {
      min-width: 0;
    }

    .table-scroll {
      overflow-x: auto;
    }

    .data-table {
      width: 100%;
      border-collapse: collapse;
      font-size: 0.84rem;
      font-variant-numeric: tabular-nums;
    }

    .data-table th,
    .data-table td {
      padding: 9px 10px;
      border-bottom: 1px solid var(--apex-border-subtle);
      text-align: left;
    }

    .data-table th {
      color: var(--apex-text-muted);
      font-weight: 700;
      white-space: nowrap;
    }

    .subtotal-row {
      background: color-mix(in srgb, var(--apex-brand-primary) 7%, var(--apex-bg-surface));
      font-weight: 700;
    }

    .active-row {
      background: color-mix(in srgb, var(--apex-brand-primary) 10%, var(--apex-bg-surface));
    }

    .alerts-list {
      list-style: none;
      margin: 0 0 10px;
      padding: 0;
      display: grid;
      gap: 8px;
    }

    .alert-item {
      border-radius: 10px;
      padding: 10px 12px;
      font-size: 0.85rem;
    }

    .alert-item p {
      margin: 4px 0;
    }

    .alert-item--warn {
      background: color-mix(in srgb, var(--apex-status-warning) 12%, var(--apex-bg-surface));
      border-left: 3px solid var(--apex-status-warning);
    }

    .alert-item--danger {
      background: color-mix(in srgb, var(--apex-status-danger) 12%, var(--apex-bg-surface));
      border-left: 3px solid var(--apex-status-danger);
    }

    .risk-grid {
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      margin-bottom: 14px;
    }

    .risk-pill {
      background: var(--apex-bg-surface-subtle);
      border: 1px solid var(--apex-border-subtle);
      border-radius: 10px;
      padding: 8px 12px;
      display: flex;
      gap: 6px;
      align-items: baseline;
      font-size: 0.84rem;
    }

    .edit-box,
    .previa-box {
      margin-top: 16px;
      padding-top: 14px;
      border-top: 1px solid var(--apex-border-subtle);
      display: grid;
      gap: 12px;
    }

    .btn-primary,
    .btn-outline,
    .btn-link {
      border-radius: 10px;
      padding: 8px 14px;
      font-size: 0.85rem;
      font-weight: 600;
      cursor: pointer;
      border: 1px solid transparent;
    }

    .btn-sm {
      padding: 5px 10px;
      font-size: 0.8rem;
    }

    .btn-primary {
      background: var(--apex-fill-primary);
      color: var(--apex-fill-primary-contrast);
    }

    .btn-outline {
      background: transparent;
      border-color: var(--apex-border-subtle);
      color: var(--apex-text-primary);
    }

    .btn-link {
      background: transparent;
      color: inherit;
      text-decoration: underline;
    }

    .muted-text {
      color: var(--apex-text-muted);
      font-size: 0.84rem;
    }
  `]
})
export class FinanceForecastPage implements OnInit {
  private readonly api = inject(ApexApiService);
  private readonly session = inject(SessionService);
  private readonly toast = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);

  private readonly reloadAnalises$ = new Subject<{
    forecastId: number;
    versaoId: number | null;
    query: {
      versaoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    };
  }>();
  private ultimoForecastCarregadoId: number | null = null;

  readonly breadcrumbs: ApexBreadcrumb[] = [
    { label: 'Início', link: '/' },
    { label: 'Financeiro', link: '/finance/indicators' },
    { label: 'Forecast Estratégico' }
  ];

  readonly aba = signal<ForecastTab>('visao_geral');
  readonly loading = signal<boolean>(false);
  readonly erro = signal<string | null>(null);
  readonly showCriarForm = signal<boolean>(false);

  readonly opcoes = signal<ForecastOpcoesResponse | null>(null);
  readonly forecasts = signal<ForecastResumo[]>([]);
  readonly selectedForecastId = signal<number | null>(null);
  readonly selectedVersaoId = signal<number | null>(null);
  readonly detalhe = signal<ForecastDetalheResponse | null>(null);
  readonly comparativoCenarios = signal<ForecastComparativoCenariosResponse | null>(null);
  readonly comparativoExercicio = signal<ForecastComparativoExercicioResponse | null>(null);
  readonly acuracia = signal<ForecastAcuraciaResponse | null>(null);
  readonly previaResultado = signal<ForecastDetalheResponse['projecao'] | null>(null);

  filtroFilialId: number | null = null;
  filtroCentroCustoId: number | null = null;
  filtroConsolidarFiliais = false;

  novoForm: {
    codigo: string;
    nome: string;
    anoReferencia: number;
    competenciaInicio: string;
    horizonteMeses: number;
    janelaHistoricaMeses: number;
    metodoPrincipal: MetodoForecast;
    tipoCenario: TipoCenarioForecast;
    orcamentoReferenciaId: number | null;
    escopoMultifilial: boolean;
    permitirRebaixamentoMetodo: boolean;
  } = {
    codigo: '',
    nome: '',
    anoReferencia: new Date().getFullYear(),
    competenciaInicio: `${new Date().getFullYear()}-${String(new Date().getMonth() + 1).padStart(2, '0')}`,
    horizonteMeses: 6,
    janelaHistoricaMeses: 12,
    metodoPrincipal: 'MEDIA_MOVEL',
    tipoCenario: 'REALISTA',
    orcamentoReferenciaId: null,
    escopoMultifilial: false,
    permitirRebaixamentoMetodo: false
  };

  editPremissas: {
    metodoPrincipal: MetodoForecast;
    janelaHistoricaMeses: number;
    variacaoReceitaPct: number | null;
    variacaoCmvPct: number | null;
    variacaoDespesasPct: number | null;
    justificativa: string;
  } = {
    metodoPrincipal: 'MEDIA_MOVEL',
    janelaHistoricaMeses: 12,
    variacaoReceitaPct: null,
    variacaoCmvPct: null,
    variacaoDespesasPct: null,
    justificativa: ''
  };

  readonly canManage = computed(() =>
    this.session.hasAnyRole(FORECAST_MANAGE_ROLES) && (this.opcoes()?.podeGerenciar ?? true)
  );
  readonly canExport = computed(() =>
    this.session.hasAnyRole(FORECAST_EXPORT_ROLES) && (this.opcoes()?.podeExportar ?? true)
  );
  readonly canEditarVersao = computed(() => {
    const det = this.detalhe();
    return Boolean(
      this.canManage() &&
      det &&
      det.podeEditar &&
      det.versaoSelecionada.status === 'RASCUNHO'
    );
  });

  readonly receitaConeChart = computed<ApexForecastRangePoint[]>(() => {
    const det = this.detalhe();
    if (!det) {
      return [];
    }
    const linhaRec = det.projecao.dreProjetada17Linhas.find((l) => l.numeroLinha === 5);
    if (!linhaRec) {
      return [];
    }
    return linhaRec.meses.map((m) => ({
      label: m.rotulo,
      realista: m.valorRealista ?? null,
      otimista: m.valorOtimista ?? null,
      pessimista: m.valorPessimista ?? null,
      orcado: m.valorOrcadoRef ?? null,
      realizado: m.valorRealizadoRef ?? null
    }));
  });

  readonly exercicioChartBars = computed<ApexComparisonBarItem[]>(() => {
    const ex = this.comparativoExercicio();
    if (!ex) {
      return [];
    }
    return ex.serieMensal.map((s) => ({
      label: s.rotulo,
      orcado: s.receitaOrcada ?? 0,
      realizado: s.receitaRealizada ?? 0,
      projetado: s.receitaEncerramento ?? 0
    }));
  });

  constructor() {
    this.reloadAnalises$
      .pipe(
        switchMap(({ forecastId, versaoId, query }) =>
          forkJoin({
            detalhe: this.api.getForecastDetalhe(forecastId, query).pipe(
              catchError((err) => {
                this.tratarErro(err);
                return of(null);
              })
            ),
            cenarios: this.api.getForecastComparativoCenarios(forecastId, query).pipe(catchError(() => of(null))),
            exercicio: this.api.getForecastComparativoExercicio(forecastId, query).pipe(catchError(() => of(null))),
            acuracia: this.api.getForecastAcuracia(forecastId, { versaoId }).pipe(catchError(() => of(null)))
          })
        ),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(({ detalhe, cenarios, exercicio, acuracia }) => {
        if (detalhe) {
          this.detalhe.set(detalhe);
          this.sincronizarFormPremissas(detalhe);
        }
        this.comparativoCenarios.set(cenarios);
        this.comparativoExercicio.set(exercicio);
        this.acuracia.set(acuracia);
        this.loading.set(false);
      });
  }

  ngOnInit(): void {
    this.carregarInicial();
  }

  carregarInicial(): void {
    this.loading.set(true);
    this.erro.set(null);
    this.api
      .getForecastOpcoes()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (op) => {
          this.opcoes.set(op);
          this.novoForm.anoReferencia = op.anoExercicioPadrao;
          this.novoForm.competenciaInicio = op.competenciaAtual;
          this.carregarLista();
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  carregarLista(selecionarId?: number | null): void {
    this.api
      .listarForecasts()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (lista) => {
          this.forecasts.set(lista);
          const alvo = selecionarId ?? this.selectedForecastId() ?? lista[0]?.idForecastPlanejamento ?? null;
          if (alvo) {
            this.selecionarForecast(alvo);
          } else {
            this.ultimoForecastCarregadoId = null;
            this.detalhe.set(null);
            this.comparativoCenarios.set(null);
            this.comparativoExercicio.set(null);
            this.acuracia.set(null);
            this.loading.set(false);
          }
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  selecionarForecast(id: number | null): void {
    if (id !== this.ultimoForecastCarregadoId) {
      this.filtroFilialId = null;
      this.filtroCentroCustoId = null;
      this.filtroConsolidarFiliais = false;
      this.ultimoForecastCarregadoId = id;
    }
    this.selectedForecastId.set(id);
    this.selectedVersaoId.set(null);
    if (!id) {
      this.detalhe.set(null);
      this.comparativoCenarios.set(null);
      this.comparativoExercicio.set(null);
      this.acuracia.set(null);
      return;
    }
    this.recarregarAnalises();
  }

  selecionarVersao(versaoId: number): void {
    this.selectedVersaoId.set(versaoId);
    this.recarregarAnalises();
  }

  onToggleConsolidarFiliais(): void {
    if (this.filtroConsolidarFiliais) {
      this.filtroFilialId = null;
    }
    this.recarregarAnalises();
  }

  recarregarAnalises(): void {
    const id = this.selectedForecastId();
    if (!id) {
      return;
    }
    const versaoId = this.selectedVersaoId();
    const query = {
      versaoId,
      filialFiltroId: this.filtroConsolidarFiliais ? null : this.filtroFilialId,
      consolidarFiliais: this.filtroConsolidarFiliais,
      centroCustoFiltroId: this.filtroCentroCustoId
    };
    this.loading.set(true);
    this.erro.set(null);
    this.reloadAnalises$.next({ forecastId: id, versaoId, query });
  }

  toggleCriarModal(): void {
    this.showCriarForm.update((v) => !v);
  }

  executarPrevia(): void {
    this.loading.set(true);
    this.erro.set(null);
    this.api
      .simularForecastPrevia({
        anoReferencia: Number(this.novoForm.anoReferencia),
        competenciaInicio: this.novoForm.competenciaInicio || null,
        horizonteMeses: Number(this.novoForm.horizonteMeses),
        janelaHistoricaMeses: Number(this.novoForm.janelaHistoricaMeses),
        metodoPrincipal: this.novoForm.metodoPrincipal,
        tipoCenario: this.novoForm.tipoCenario,
        orcamentoReferenciaId: this.novoForm.orcamentoReferenciaId,
        consolidarFiliais: this.novoForm.escopoMultifilial,
        permitirRebaixamentoMetodo: this.novoForm.permitirRebaixamentoMetodo
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (prev) => {
          this.previaResultado.set(prev);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  criarForecast(): void {
    if (!this.novoForm.codigo.trim() || !this.novoForm.nome.trim()) {
      this.erro.set('Informe o código e o nome do planejamento de forecast.');
      return;
    }
    const payload: CriarForecastRequest = {
      codigo: this.novoForm.codigo.trim(),
      nome: this.novoForm.nome.trim(),
      anoReferencia: Number(this.novoForm.anoReferencia),
      competenciaInicio: this.novoForm.competenciaInicio || null,
      horizonteMeses: Number(this.novoForm.horizonteMeses),
      janelaHistoricaMeses: Number(this.novoForm.janelaHistoricaMeses),
      metodoPrincipal: this.novoForm.metodoPrincipal,
      tipoCenario: this.novoForm.tipoCenario,
      orcamentoReferenciaId: this.novoForm.orcamentoReferenciaId,
      escopoMultifilial: this.novoForm.escopoMultifilial,
      permitirRebaixamentoMetodo: this.novoForm.permitirRebaixamentoMetodo
    };
    this.loading.set(true);
    this.erro.set(null);
    this.api
      .criarForecast(payload)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (det) => {
          this.showCriarForm.set(false);
          this.previaResultado.set(null);
          this.toast.success('Planejamento de forecast criado com sucesso.');
          this.carregarLista(det.planejamento.idForecastPlanejamento);
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  salvarPremissas(): void {
    const det = this.detalhe();
    if (!det || !this.editPremissas.justificativa.trim() || this.editPremissas.justificativa.trim().length < 5) {
      this.erro.set('Informe uma justificativa de pelo menos 5 caracteres para auditar a alteração.');
      return;
    }
    const premissasCenario: ForecastPremissasCenarioInput = {
      ...(det.versaoSelecionada.premissasCenario ?? {}),
      variacaoReceitaPct: this.editPremissas.variacaoReceitaPct,
      variacaoCmvPct: this.editPremissas.variacaoCmvPct,
      variacaoDespesasPct: this.editPremissas.variacaoDespesasPct
    };
    const regrasExistentes = this.extrairRegrasExistentes(det);
    this.loading.set(true);
    this.api
      .atualizarPremissasForecast(
        det.planejamento.idForecastPlanejamento,
        det.versaoSelecionada.idForecastVersao,
        {
          version: det.versaoSelecionada.version,
          justificativa: this.editPremissas.justificativa.trim(),
          metodoPrincipal: this.editPremissas.metodoPrincipal,
          janelaHistoricaMeses: Number(this.editPremissas.janelaHistoricaMeses),
          premissasCenario,
          regrasLinhas: regrasExistentes.length > 0 ? regrasExistentes : undefined
        }
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.editPremissas.justificativa = '';
          this.toast.success('Premissas atualizadas e projeções recalculadas.');
          this.recarregarAnalises();
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  recalcularVersaoAtual(): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.loading.set(true);
    this.api
      .recalcularForecast(
        det.planejamento.idForecastPlanejamento,
        det.versaoSelecionada.idForecastVersao,
        { version: det.versaoSelecionada.version, justificativa: 'Recálculo manual pelo gestor' }
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.toast.success('Forecast recalculado com os dados atualizados.');
          this.recarregarAnalises();
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  publicarVersaoAtual(): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.loading.set(true);
    this.api
      .publicarVersaoForecast(
        det.planejamento.idForecastPlanejamento,
        det.versaoSelecionada.idForecastVersao,
        { version: det.versaoSelecionada.version, justificativa: 'Publicação e congelamento executivo da versão' }
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.toast.success('Versão publicada e selada com hash SHA-256.');
          this.recarregarAnalises();
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  arquivarVersaoAtual(): void {
    const det = this.detalhe();
    if (!det || det.versaoSelecionada.status === 'ARQUIVADO') {
      return;
    }
    this.loading.set(true);
    this.api
      .arquivarVersaoForecast(
        det.planejamento.idForecastPlanejamento,
        det.versaoSelecionada.idForecastVersao,
        { version: det.versaoSelecionada.version, justificativa: 'Arquivamento gerencial da versão de forecast' }
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.toast.success('Versão arquivada com trilha de auditoria.');
          this.recarregarAnalises();
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  criarNovaVersaoRascunho(): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.loading.set(true);
    this.api
      .criarNovaVersaoForecast(det.planejamento.idForecastPlanejamento, {
        versaoOrigemId: det.versaoSelecionada.idForecastVersao,
        justificativa: 'Nova revisão derivada da versão publicada'
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (nova) => {
          this.selectedVersaoId.set(nova.versaoSelecionada.idForecastVersao);
          this.toast.success(`Versão v${nova.versaoSelecionada.numeroVersao} criada em rascunho.`);
          this.recarregarAnalises();
        },
        error: (err) => {
          this.loading.set(false);
          this.tratarErro(err);
        }
      });
  }

  exportar(formato: 'CSV' | 'JSON'): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.api
      .exportarForecast(det.planejamento.idForecastPlanejamento, formato, {
        versaoId: det.versaoSelecionada.idForecastVersao,
        filialFiltroId: this.filtroConsolidarFiliais ? null : this.filtroFilialId,
        consolidarFiliais: this.filtroConsolidarFiliais,
        centroCustoFiltroId: this.filtroCentroCustoId
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (conteudo) => {
          const mime = formato === 'CSV' ? 'text/csv;charset=utf-8' : 'application/json;charset=utf-8';
          const blob = new Blob([conteudo], { type: mime });
          const url = URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = `forecast-${det.planejamento.codigo}.${formato.toLowerCase()}`;
          a.click();
          URL.revokeObjectURL(url);
          this.toast.success(`Exportação ${formato} gerada com trilha de auditoria.`);
        },
        error: (err) => this.tratarErro(err)
      });
  }

  private extrairRegrasExistentes(det: ForecastDetalheResponse): ForecastRegraLinhaInput[] {
    const premissas = det.premissas ?? [];
    const ajustesPorChave = new Map<string, Record<string, number>>();
    for (const p of premissas) {
      if (
        p.ativo &&
        p.categoriaDriver === 'AJUSTE_OPERACIONAL_MANUAL' &&
        p.competenciaAnoMes &&
        p.valorAbsoluto !== null &&
        p.valorAbsoluto !== undefined
      ) {
        const base = p.planoContaId ? `CONTA_${p.planoContaId}` : (p.targetCodigo ?? '');
        const key = `${base}_CC_${p.centroCustoId ?? 0}`;
        const bucket = ajustesPorChave.get(key) ?? {};
        bucket[p.competenciaAnoMes] = p.valorAbsoluto;
        ajustesPorChave.set(key, bucket);
      }
    }
    const regras: ForecastRegraLinhaInput[] = [];
    for (const p of premissas) {
      if (!p.ativo || p.categoriaDriver !== 'REGRA_METODO_LINHA' || !p.metodoAssociado) {
        continue;
      }
      const matchLinha = /^LINHA_(\d+)$/.exec(p.targetCodigo ?? '');
      const numeroLinhaDre = matchLinha ? Number(matchLinha[1]) : null;
      const base = p.planoContaId ? `CONTA_${p.planoContaId}` : (p.targetCodigo ?? '');
      const key = `${base}_CC_${p.centroCustoId ?? 0}`;
      const ajustes = ajustesPorChave.get(key);
      regras.push({
        numeroLinhaDre,
        planoContaId: p.planoContaId ?? null,
        centroCustoId: p.centroCustoId ?? null,
        metodo: p.metodoAssociado,
        janelaMediaMovel: p.janelaMovel ?? null,
        taxaCrescimentoPct: p.valorPercentual ?? null,
        modoCrescimento: p.modoCrescimento ?? null,
        estabilizarTendencia: p.estabilizarTendencia ?? null,
        valorBaseManual: p.valorAbsoluto ?? null,
        ajustesManuaisPorMes: ajustes ?? null,
        justificativa: p.justificativa
      });
    }
    return regras;
  }

  isSubtotal(linha: ForecastDreLinha): boolean {
    return [5, 7, 13, 15, 17].includes(linha.numeroLinha);
  }

  rotuloMetodo(metodo: MetodoForecast): string {
    return METODO_LABELS[metodo] ?? metodo;
  }

  rotuloConfiabilidade(st: StatusConfiabilidadeIndicador): string {
    switch (st) {
      case 'CALCULADO':
        return 'Calculado';
      case 'SIMULADO_OU_PROJETADO':
        return 'Projetado';
      case 'DADOS_INSUFICIENTES':
        return 'Dados Insuficientes';
      case 'DADOS_DESATUALIZADOS':
        return 'Dados Desatualizados';
      case 'DIVISAO_POR_ZERO':
        return 'Divisão por Zero';
      default:
        return 'Indisponível';
    }
  }

  confiabilidadeTone(st: StatusConfiabilidadeIndicador): ApexBadgeTone {
    switch (st) {
      case 'CALCULADO':
        return 'success';
      case 'SIMULADO_OU_PROJETADO':
        return 'info';
      case 'DADOS_DESATUALIZADOS':
      case 'DADOS_INSUFICIENTES':
        return 'warning';
      default:
        return 'danger';
    }
  }

  statusVersaoTone(status: string): ApexBadgeTone {
    if (status === 'PUBLICADO') {
      return 'success';
    }
    if (status === 'ARQUIVADO') {
      return 'neutral';
    }
    return 'info';
  }

  riscoTone(nivel: string): ApexBadgeTone {
    if (nivel === 'CRITICO' || nivel === 'ALTO') {
      return 'danger';
    }
    if (nivel === 'MODERADO') {
      return 'warning';
    }
    return 'success';
  }

  formatMoney(val?: number | null): string {
    if (val === null || val === undefined || !Number.isFinite(val)) {
      return 'N/D';
    }
    return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(val);
  }

  formatSignedMoney(val?: number | null): string {
    if (val === null || val === undefined || !Number.isFinite(val)) {
      return 'N/D';
    }
    return (val > 0 ? '+' : '') + this.formatMoney(val);
  }

  formatPercent(val?: number | null): string {
    if (val === null || val === undefined || !Number.isFinite(val)) {
      return 'N/D';
    }
    return `${val.toFixed(2).replace('.', ',')}%`;
  }

  fmtDias(val?: number | null): string {
    if (val === null || val === undefined || !Number.isFinite(val)) {
      return 'N/D';
    }
    return `${val.toFixed(0)}d`;
  }

  private sincronizarFormPremissas(det: ForecastDetalheResponse): void {
    this.editPremissas = {
      metodoPrincipal: det.versaoSelecionada.metodoPrincipal,
      janelaHistoricaMeses: det.versaoSelecionada.mesesHistoricoAnalisados,
      variacaoReceitaPct: det.versaoSelecionada.premissasCenario?.variacaoReceitaPct ?? null,
      variacaoCmvPct: det.versaoSelecionada.premissasCenario?.variacaoCmvPct ?? null,
      variacaoDespesasPct: det.versaoSelecionada.premissasCenario?.variacaoDespesasPct ?? null,
      justificativa: ''
    };
  }

  private tratarErro(err: unknown): void {
    const apiErr = err as { error?: { detail?: string; message?: string }; message?: string };
    this.erro.set(
      apiErr?.error?.detail ?? apiErr?.error?.message ?? apiErr?.message ?? 'Erro ao carregar planejamento financeiro e forecast.'
    );
  }
}
