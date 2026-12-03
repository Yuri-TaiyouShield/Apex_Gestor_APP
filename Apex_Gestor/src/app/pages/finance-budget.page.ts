import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular/standalone';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import {
  AcaoOrcamentoAprovacao,
  AtualizarItensOrcamentoRequest,
  CriarOrcamentoRequest,
  OrcamentoComparativoLinha,
  OrcamentoComparativoResponse,
  OrcamentoDashboardResponse,
  OrcamentoDetalheResponse,
  OrcamentoItemInput,
  OrcamentoOpcoesResponse,
  OrcamentoResumo,
  PlanoContasResponse,
  StatusVersaoOrcamento,
  TipoPeriodicidadeOrcamento
} from '../core/models';
import {
  ApexBadgeTone,
  ApexComparisonBarItem,
  ApexComparisonBarsChartComponent,
  ApexEmptyStateComponent,
  ApexKpiCardComponent,
  ApexPageHeaderComponent,
  ApexSkeletonComponent,
  ApexStatusBadgeComponent
} from '../shared/ui';

type BudgetTab = 'dashboard' | 'orcamentos' | 'planejamento' | 'comparativo' | 'governanca';

interface FlattenedComparativoRow {
  row: OrcamentoComparativoLinha;
  depth: number;
}

@Component({
  selector: 'app-finance-budget-page',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    IonContent,
    ApexPageHeaderComponent,
    ApexKpiCardComponent,
    ApexStatusBadgeComponent,
    ApexEmptyStateComponent,
    ApexSkeletonComponent,
    ApexComparisonBarsChartComponent
  ],
  template: `
    <ion-content>
      <div class="budget-shell">
      <apex-page-header
        kicker="Sublote 5.1 • Planejamento & Controladoria Estratégica"
        title="Orçamento Empresarial & Execução Orçamentária"
        subtitle="Planejamento mensal, trimestral e anual por filial, centro de custo e plano de contas, com versionamento imutável SHA-256, segregação de funções (SoD) e comparativo Orçado × Realizado em regime de competência."
        [breadcrumbs]="[{ label: 'Financeiro', link: '/finance' }, { label: 'Orçamento Empresarial' }]"
      >
        <div class="header-toolbar">
          <a routerLink="/finance/dre" class="btn btn--ghost">DRE Gerencial</a>
          <a routerLink="/finance/cash-flow" class="btn btn--ghost">Fluxo de Caixa</a>
          <a routerLink="/finance/indicators" class="btn btn--ghost">Indicadores</a>
          @if (canExport() && comparativo()) {
            <button type="button" class="btn btn--outline" [disabled]="exportando()" (click)="exportar('CSV')">
              {{ exportando() ? 'Exportando...' : 'Exportar CSV' }}
            </button>
            <button type="button" class="btn btn--primary" [disabled]="exportando()" (click)="exportar('JSON')">
              Exportar JSON
            </button>
          }
        </div>
      </apex-page-header>

      @if (mensagemSucesso()) {
        <div class="alert alert--success" role="status">
          <span>{{ mensagemSucesso() }}</span>
          <button type="button" class="alert__close" aria-label="Fechar aviso" (click)="mensagemSucesso.set(null)">×</button>
        </div>
      }

      @if (erro()) {
        <div class="alert alert--error" role="alert">
          <span>{{ erro() }}</span>
          <button type="button" class="alert__close" aria-label="Fechar aviso" (click)="erro.set(null)">×</button>
        </div>
      }

      <!-- Barra de Contexto e Filtros -->
      <section class="card filter-panel" aria-label="Filtros do Orçamento Empresarial">
        <div class="filter-grid">
          <label class="field">
            <span>Ano de Referência</span>
            <input type="number" min="2020" max="2100" [(ngModel)]="filtroAno" (change)="recarregarTudo()" />
          </label>

          <label class="field">
            <span>Periodicidade</span>
            <select [(ngModel)]="filtroPeriodicidade" (change)="recarregarTudo()">
              <option value="">Todas</option>
              <option value="MENSAL">Mensal</option>
              <option value="TRIMESTRAL">Trimestral</option>
              <option value="ANUAL">Anual</option>
            </select>
          </label>

          <label class="field">
            <span>Orçamento Selecionado</span>
            <select [(ngModel)]="orcamentoSelecionadoId" (change)="onOrcamentoChange()">
              <option [ngValue]="null">Automático (Vigente)</option>
              @for (o of orcamentos(); track o.idOrcamento) {
                <option [ngValue]="o.idOrcamento">
                  {{ o.codigo }} — {{ o.nome }} ({{ o.statusVigente || 'RASCUNHO' }})
                </option>
              }
            </select>
          </label>

          <label class="field">
            <span>Filial / Consolidação</span>
            <select [(ngModel)]="filtroFilialId" [disabled]="filtroConsolidarFiliais" (change)="carregarAnalises()">
              <option [ngValue]="null">Filial Ativa</option>
              @for (f of opcoes()?.filiais ?? []; track f.idFilial) {
                <option [ngValue]="f.idFilial">{{ f.codigo }} — {{ f.nome }}</option>
              }
            </select>
          </label>

          <label class="field">
            <span>Centro de Custo</span>
            <select [(ngModel)]="filtroCentroCustoId" (change)="carregarAnalises()">
              <option [ngValue]="null">Todos os Centros</option>
              @for (cc of opcoes()?.centrosCusto ?? []; track cc.idCentroCusto) {
                <option [ngValue]="cc.idCentroCusto">{{ cc.codigo }} — {{ cc.nome }}</option>
              }
            </select>
          </label>

          <label class="field field--checkbox">
            <input type="checkbox" [(ngModel)]="filtroConsolidarFiliais" (change)="carregarAnalises()" />
            <span>Consolidar Filiais</span>
          </label>
        </div>
      </section>

      <!-- Abas Funcionais -->
      <nav class="budget-tabs" role="tablist" aria-label="Visões de Orçamento Empresarial">
        <button
          type="button"
          role="tab"
          [attr.aria-selected]="aba() === 'dashboard'"
          class="tab-btn"
          [class.active]="aba() === 'dashboard'"
          (click)="aba.set('dashboard')"
        >
          Dashboard Executivo
        </button>
        <button
          type="button"
          role="tab"
          [attr.aria-selected]="aba() === 'orcamentos'"
          class="tab-btn"
          [class.active]="aba() === 'orcamentos'"
          (click)="aba.set('orcamentos')"
        >
          Lista &amp; Criação ({{ orcamentos().length }})
        </button>
        <button
          type="button"
          role="tab"
          [attr.aria-selected]="aba() === 'planejamento'"
          class="tab-btn"
          [class.active]="aba() === 'planejamento'"
          (click)="aba.set('planejamento')"
        >
          Grade Orçamentária (Contas &amp; CC)
        </button>
        <button
          type="button"
          role="tab"
          [attr.aria-selected]="aba() === 'comparativo'"
          class="tab-btn"
          [class.active]="aba() === 'comparativo'"
          (click)="aba.set('comparativo')"
        >
          Orçado × Realizado &amp; Desvios
        </button>
        <button
          type="button"
          role="tab"
          [attr.aria-selected]="aba() === 'governanca'"
          class="tab-btn"
          [class.active]="aba() === 'governanca'"
          (click)="aba.set('governanca')"
        >
          Versionamento, SoD &amp; Histórico
        </button>
      </nav>

      <div role="tabpanel">
      <!-- ABA 1: DASHBOARD EXECUTIVO -->
      @if (aba() === 'dashboard') {
        @if (carregandoDashboard()) {
          <div class="kpi-grid">
            @for (s of [1, 2, 3, 4, 5, 6]; track s) {
              <apex-skeleton height="128px"></apex-skeleton>
            }
          </div>
        } @else {
          @if (dashboard(); as dash) {
            @if (!dash.semOrcamentoNoFiltro && dash.indicadores) {
              @if (dash.indicadores; as ind) {
                @if (ind.lancamentosSemClassificacao > 0) {
                  <div class="alert alert--warning" role="status">
                    <span>
                      <strong>Sinalização Contábil:</strong> {{ ind.lancamentosSemClassificacao }} lançamento(s) realizado(s)
                      sem classificação gerencial ({{ formatCurrency(ind.valorSemClassificacao) }}).
                      Classifique-os na <a routerLink="/finance/foundation">Fundação Financeira</a> para precisão integral por conta.
                    </span>
                  </div>
                }

                <section class="kpi-grid" aria-label="Indicadores executivos do orçamento">
                  <apex-kpi-card
                    label="Receita Líquida Orçada × Real"
                    [value]="formatCurrency(ind.receitaLiquidaRealizada)"
                    [hint]="'Orçado: ' + formatCurrency(ind.receitaLiquidaOrcada) + ' (' + formatPercent(ind.percentualExecucaoReceita) + ') · Desvio: ' + formatSignedCurrency(ind.desvioAbsolutoReceita)"
                    [hintTone]="toneParaClassificacao(ind.classificacaoDesvioReceita)"
                    tone="blue"
                    icon="trending-up-outline"
                  ></apex-kpi-card>

                  <apex-kpi-card
                    label="Despesas Orçadas × Realizadas"
                    [value]="formatCurrency(ind.despesaRealizada)"
                    [hint]="'Orçado: ' + formatCurrency(ind.despesaOrcada) + ' (' + formatPercent(ind.percentualExecucaoDespesa) + ') · Saldo Orç.: ' + formatCurrency(ind.saldoOrcamentarioDespesa)"
                    [hintTone]="toneParaClassificacao(ind.classificacaoDesvioDespesa)"
                    tone="violet"
                    icon="wallet-outline"
                  ></apex-kpi-card>

                  <apex-kpi-card
                    label="Lucro Orçado × Realizado"
                    [value]="formatCurrency(ind.lucroRealizado)"
                    [hint]="'Orçado: ' + formatCurrency(ind.lucroOrcado) + ' · Margem Orç: ' + formatPercent(ind.margemOrcadaPercentual) + ' / Real: ' + formatPercent(ind.margemRealizadaPercentual)"
                    [hintTone]="toneParaClassificacao(ind.classificacaoDesvioLucro)"
                    tone="emerald"
                    icon="analytics-outline"
                  ></apex-kpi-card>

                  <apex-kpi-card
                    label="Execução & Comprometimento"
                    [value]="formatPercent(ind.percentualComprometimentoOrcamento)"
                    [hint]="'Comprometido Total: ' + formatCurrency(ind.valorComprometidoTotal) + ' · Em aberto: ' + formatCurrency(ind.valorComprometidoEmAberto)"
                    hintTone="neutral"
                    tone="amber"
                    icon="shield-checkmark-outline"
                  ></apex-kpi-card>

                  <apex-kpi-card
                    label="Projeção de Encerramento"
                    [value]="formatCurrency(ind.lucroProjetadoEncerramento)"
                    [hint]="'Margem Proj.: ' + formatPercent(ind.margemProjetadaPercentual) + ' · Rec.: ' + formatCurrency(ind.receitaProjetadaEncerramento) + ' · Desp.: ' + formatCurrency(ind.despesaProjetadaEncerramento)"
                    [hintTone]="ind.lucroProjetadoEncerramento >= ind.lucroOrcado ? 'positive' : 'danger'"
                    tone="cyan"
                    icon="speedometer-outline"
                  ></apex-kpi-card>
                </section>

                <section class="dashboard-split">
                  <article class="card chart-card">
                    <div class="card-head">
                      <div>
                        <h2>Evolução Orçado × Realizado × Projetado (Resultado Mensal)</h2>
                        <p class="muted">{{ ind.premissaProjecao }}</p>
                      </div>
                      @if (dash.orcamentoDestaque; as dest) {
                        <apex-status-badge [tone]="badgeStatusTone(dest.statusVigente)">
                          {{ dest.codigo }} • {{ dest.statusVigente || 'RASCUNHO' }}
                        </apex-status-badge>
                      }
                    </div>
                    <apex-comparison-bars-chart
                      [items]="chartSeries()"
                      [loading]="carregandoDashboard()"
                      orcadoLabel="Lucro Orçado"
                      realizadoLabel="Lucro Realizado"
                      projetadoLabel="Lucro Projetado"
                      ariaTitle="Evolução mensal orçado versus realizado e projetado"
                    ></apex-comparison-bars-chart>
                  </article>

                  <article class="card">
                    <h2>Destaques de Desvios</h2>
                    <div class="desvios-stack">
                      <div class="desvios-block">
                        <h3>Maiores Desvios Desfavoráveis</h3>
                        @if (!dash.topDesviosDesfavoraveis.length) {
                          <p class="muted">Nenhum desvio desfavorável no momento.</p>
                        } @else {
                          @for (item of dash.topDesviosDesfavoraveis; track item.planoContaId) {
                            <div class="desvio-row">
                              <div>
                                <strong>{{ item.codigo }} — {{ item.nome }}</strong>
                                <small>Orçado {{ formatCurrency(item.valorOrcado) }} · Real {{ formatCurrency(item.valorRealizado) }}</small>
                              </div>
                              <span class="pill pill--danger">{{ formatSignedCurrency(item.desvioAbsoluto) }}</span>
                            </div>
                          }
                        }
                      </div>

                      <div class="desvios-block">
                        <h3>Maiores Economias / Superávits</h3>
                        @if (!dash.topDesviosFavoraveis.length) {
                          <p class="muted">Sem desvios favoráveis apurados.</p>
                        } @else {
                          @for (item of dash.topDesviosFavoraveis; track item.planoContaId) {
                            <div class="desvio-row">
                              <div>
                                <strong>{{ item.codigo }} — {{ item.nome }}</strong>
                                <small>Orçado {{ formatCurrency(item.valorOrcado) }} · Real {{ formatCurrency(item.valorRealizado) }}</small>
                              </div>
                              <span class="pill pill--success">{{ formatCurrency(item.saldoOrcamentario) }}</span>
                            </div>
                          }
                        }
                      </div>
                    </div>
                  </article>
                </section>

                <!-- Resumos por Grupo DRE, Centro de Custo e Filial -->
                <section class="dimensions-grid">
                  <article class="card">
                    <h3>Por Categoria / Grupo DRE</h3>
                    <div class="table-scroll">
                      <table class="data-table">
                        <thead>
                          <tr>
                            <th>Grupo DRE</th>
                            <th class="num">Orçado</th>
                            <th class="num">Realizado</th>
                            <th class="num">Desvio</th>
                            <th>Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (g of dash.porGrupoDre; track g.codigo) {
                            <tr>
                              <td>{{ g.nome }}</td>
                              <td class="num">{{ formatCurrency(g.valorOrcado) }}</td>
                              <td class="num">{{ formatCurrency(g.valorRealizado) }}</td>
                              <td class="num">{{ formatSignedCurrency(g.desvioAbsoluto) }} ({{ formatPercent(g.desvioPercentual) }})</td>
                              <td><apex-status-badge [tone]="badgeDesvioTone(g.classificacaoDesvio)">{{ g.classificacaoDesvio }}</apex-status-badge></td>
                            </tr>
                          }
                        </tbody>
                      </table>
                    </div>
                  </article>

                  <article class="card">
                    <h3>Por Centro de Custo</h3>
                    @if (!dash.porCentroCusto.length) {
                      <p class="muted">Nenhum centro de custo vinculado aos lançamentos deste orçamento.</p>
                    } @else {
                      <div class="table-scroll">
                        <table class="data-table">
                          <thead>
                            <tr>
                              <th>Centro de Custo</th>
                              <th class="num">Orçado</th>
                              <th class="num">Realizado</th>
                              <th class="num">Exec. %</th>
                              <th>Status</th>
                            </tr>
                          </thead>
                          <tbody>
                            @for (cc of dash.porCentroCusto; track cc.codigo) {
                              <tr>
                                <td>{{ cc.codigo }} — {{ cc.nome }}</td>
                                <td class="num">{{ formatCurrency(cc.valorOrcado) }}</td>
                                <td class="num">{{ formatCurrency(cc.valorRealizado) }}</td>
                                <td class="num">{{ formatPercent(cc.percentualExecucao) }}</td>
                                <td><apex-status-badge [tone]="badgeDesvioTone(cc.classificacaoDesvio)">{{ cc.classificacaoDesvio }}</apex-status-badge></td>
                              </tr>
                            }
                          </tbody>
                        </table>
                      </div>
                    }
                  </article>

                  <article class="card">
                    <h3>Por Filial</h3>
                    <div class="table-scroll">
                      <table class="data-table">
                        <thead>
                          <tr>
                            <th>Filial</th>
                            <th class="num">Orçado (Resultado)</th>
                            <th class="num">Realizado</th>
                            <th class="num">Projetado</th>
                            <th>Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          @for (f of dash.porFilial; track f.codigo) {
                            <tr>
                              <td>{{ f.nome }}</td>
                              <td class="num">{{ formatCurrency(f.valorOrcado) }}</td>
                              <td class="num">{{ formatCurrency(f.valorRealizado) }}</td>
                              <td class="num">{{ formatCurrency(f.valorProjetado) }}</td>
                              <td><apex-status-badge [tone]="badgeDesvioTone(f.classificacaoDesvio)">{{ f.classificacaoDesvio }}</apex-status-badge></td>
                            </tr>
                          }
                        </tbody>
                      </table>
                    </div>
                  </article>
                </section>
              }
            } @else {
              <section class="card">
                <apex-empty-state
                  icon="pie-chart-outline"
                  title="Nenhum orçamento ativo no filtro atual"
                  [description]="dash.mensagemStatus || 'Crie seu primeiro orçamento mensal, trimestral ou anual na aba Lista & Criação.'"
                >
                  @if (canManage()) {
                    <button type="button" class="btn btn--primary" (click)="aba.set('orcamentos')">
                      Criar Orçamento Empresarial
                    </button>
                  }
                </apex-empty-state>
              </section>
            }
          } @else {
            <section class="card">
              <apex-empty-state
                icon="pie-chart-outline"
                title="Nenhum orçamento ativo no filtro atual"
                description="Crie seu primeiro orçamento mensal, trimestral ou anual na aba Lista & Criação."
              >
                @if (canManage()) {
                  <button type="button" class="btn btn--primary" (click)="aba.set('orcamentos')">
                    Criar Orçamento Empresarial
                  </button>
                }
              </apex-empty-state>
            </section>
          }
        }
      }

      <!-- ABA 2: LISTA & CRIAÇÃO DE ORÇAMENTOS -->
      @if (aba() === 'orcamentos') {
        <section class="split-list-create">
          @if (canManage()) {
            <article class="card">
              <h2>Novo Orçamento Empresarial</h2>
              <p class="muted">Defina horizonte mensal, trimestral ou anual e opcionalmente inicialize pela base histórica da DRE.</p>
              <form class="form-grid" (ngSubmit)="criarOrcamento()">
                <label class="field">
                  <span>Código Único *</span>
                  <input type="text" maxlength="40" required [(ngModel)]="novoForm.codigo" name="codigo" placeholder="ORC-2026-ANUAL" />
                </label>

                <label class="field">
                  <span>Nome do Orçamento *</span>
                  <input type="text" maxlength="140" required [(ngModel)]="novoForm.nome" name="nome" placeholder="Planejamento Anual 2026" />
                </label>

                <label class="field">
                  <span>Periodicidade</span>
                  <select [(ngModel)]="novoForm.periodicidade" (ngModelChange)="onPeriodicidadeNovoChange()" name="periodicidade">
                    <option value="MENSAL">Mensal</option>
                    <option value="TRIMESTRAL">Trimestral</option>
                    <option value="ANUAL">Anual</option>
                  </select>
                </label>

                <label class="field">
                  <span>Ano</span>
                  <input type="number" min="2020" max="2100" required [(ngModel)]="novoForm.anoReferencia" name="anoReferencia" />
                </label>

                @if (novoForm.periodicidade === 'MENSAL') {
                  <label class="field">
                    <span>Mês (1–12)</span>
                    <input type="number" min="1" max="12" [(ngModel)]="novoForm.periodoReferencia" name="mesRef" />
                  </label>
                }

                @if (novoForm.periodicidade === 'TRIMESTRAL') {
                  <label class="field">
                    <span>Trimestre (1–4)</span>
                    <select [(ngModel)]="novoForm.periodoReferencia" name="trimRef">
                      <option [ngValue]="1">1º Trimestre (Jan–Mar)</option>
                      <option [ngValue]="2">2º Trimestre (Abr–Jun)</option>
                      <option [ngValue]="3">3º Trimestre (Jul–Set)</option>
                      <option [ngValue]="4">4º Trimestre (Out–Dez)</option>
                    </select>
                  </label>
                }

                <label class="field">
                  <span>Centro de Custo Padrão</span>
                  <select [(ngModel)]="novoForm.centroCustoPadraoId" name="ccPadrao">
                    <option [ngValue]="null">Nenhum (Multi-Centro)</option>
                    @for (cc of opcoes()?.centrosCusto ?? []; track cc.idCentroCusto) {
                      <option [ngValue]="cc.idCentroCusto">{{ cc.codigo }} — {{ cc.nome }}</option>
                    }
                  </select>
                </label>

                <label class="field field--full">
                  <span>Descrição / Premissas</span>
                  <input type="text" maxlength="500" [(ngModel)]="novoForm.descricao" name="descricao" placeholder="Metas de crescimento, teto de despesas operacionais..." />
                </label>

                <label class="field field--checkbox">
                  <input type="checkbox" [(ngModel)]="novoForm.escopoMultifilial" name="multifilial" />
                  <span>Escopo Multi-Filial</span>
                </label>

                <label class="field field--checkbox">
                  <input type="checkbox" [(ngModel)]="novoForm.preencherBaseHistorica" name="baseHistorica" />
                  <span>Gerar base pela DRE do ano anterior</span>
                </label>

                @if (novoForm.preencherBaseHistorica) {
                  <label class="field">
                    <span>Ajuste Base (%)</span>
                    <input type="number" step="0.5" [(ngModel)]="novoForm.percentualAjusteBaseHistorica" name="ajusteBase" />
                  </label>
                }

                <div class="form-actions field--full">
                  <button type="submit" class="btn btn--primary" [disabled]="salvando()">
                    {{ salvando() ? 'Criando...' : 'Criar Orçamento (v1 Rascunho)' }}
                  </button>
                </div>
              </form>
            </article>
          }

          <article class="card">
            <h2>Orçamentos Cadastrados</h2>
            @if (!orcamentos().length) {
              <apex-empty-state
                icon="albums-outline"
                title="Sem orçamentos neste filtro"
                description="Utilize o formulário ao lado ou altere os filtros superiores."
              ></apex-empty-state>
            } @else {
              <div class="table-scroll">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Código / Nome</th>
                      <th>Período</th>
                      <th>Filial / Escopo</th>
                      <th class="num">Receita Orç.</th>
                      <th class="num">Despesa Orç.</th>
                      <th class="num">Resultado Orç.</th>
                      <th>Status</th>
                      <th>Ações</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (o of orcamentos(); track o.idOrcamento) {
                      <tr [class.selected-row]="o.idOrcamento === detalhe()?.orcamento?.idOrcamento">
                        <td>
                          <strong>{{ o.codigo }}</strong>
                          <div class="sub">{{ o.nome }}</div>
                        </td>
                        <td>
                          {{ o.periodicidade }} ({{ o.dataInicio }} a {{ o.dataFim }})
                          @if (o.periodoEncerrado) {
                            <div class="sub"><apex-status-badge tone="neutral">Encerrado</apex-status-badge></div>
                          }
                        </td>
                        <td>{{ o.filialNome }}</td>
                        <td class="num">{{ formatCurrency(o.totalReceitasOrcadas) }}</td>
                        <td class="num">{{ formatCurrency(o.totalDespesasOrcadas) }}</td>
                        <td class="num">{{ formatCurrency(o.resultadoLiquidoOrcado) }}</td>
                        <td>
                          <apex-status-badge [tone]="badgeStatusTone(o.statusVigente)">
                            v{{ o.versaoVigenteNumero ?? 1 }} • {{ o.statusVigente || 'RASCUNHO' }}
                          </apex-status-badge>
                        </td>
                        <td class="actions-cell">
                          <button type="button" class="btn btn--sm btn--outline" (click)="abrirOrcamento(o.idOrcamento, 'planejamento')">
                            Planejar
                          </button>
                          <button type="button" class="btn btn--sm btn--ghost" (click)="abrirOrcamento(o.idOrcamento, 'comparativo')">
                            Comparar
                          </button>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          </article>
        </section>
      }

      <!-- ABA 3: GRADE ORÇAMENTÁRIA POR CONTA, CENTRO DE CUSTO E FILIAL -->
      @if (aba() === 'planejamento') {
        @if (detalhe(); as det) {
          <section class="card">
            <div class="card-head">
              <div>
                <h2>{{ det.orcamento.codigo }} — {{ det.orcamento.nome }} ({{ det.versaoSelecionada.rotuloVersao }})</h2>
                <p class="muted">
                  Apenas contas analíticas aceitam valores orçados (contas sintéticas consolidam automaticamente sem dupla contagem).
                  Competências passadas ou contabilmente confirmadas ficam bloqueadas contra alteração retroativa.
                </p>
              </div>
              <apex-status-badge [tone]="badgeStatusTone(det.versaoSelecionada.status)">
                {{ det.versaoSelecionada.status }}
              </apex-status-badge>
            </div>

            @if (det.motivoBloqueioEdicaoOuSod) {
              <div class="alert alert--info" role="status">
                <span>{{ det.motivoBloqueioEdicaoOuSod }}</span>
              </div>
            }

            @if (det.podeEditarItens) {
              <div class="planner-controls">
                <div class="inline-form">
                  <label class="field">
                    <span>Conta Analítica *</span>
                    <select [(ngModel)]="novoItem.planoContaId">
                      @for (c of contasAnaliticas(); track c.idPlanoConta) {
                        <option [ngValue]="c.idPlanoConta">{{ c.codigo }} — {{ c.nome }} ({{ c.tipoConta }})</option>
                      }
                    </select>
                  </label>

                  <label class="field">
                    <span>Centro de Custo</span>
                    <select [(ngModel)]="novoItem.centroCustoId">
                      <option [ngValue]="null">Geral / Padrão</option>
                      @for (cc of opcoes()?.centrosCusto ?? []; track cc.idCentroCusto) {
                        <option [ngValue]="cc.idCentroCusto">{{ cc.codigo }} — {{ cc.nome }}</option>
                      }
                    </select>
                  </label>

                  @if (det.orcamento.escopoMultifilial) {
                    <label class="field">
                      <span>Filial Alocação</span>
                      <select [(ngModel)]="novoItem.filialAlocacaoId">
                        @for (f of opcoes()?.filiais ?? []; track f.idFilial) {
                          <option [ngValue]="f.idFilial">{{ f.codigo }} — {{ f.nome }}</option>
                        }
                      </select>
                    </label>
                  }

                  <label class="field">
                    <span>Competência (YYYY-MM)</span>
                    <select [(ngModel)]="novoItem.competenciaAnoMes">
                      @for (comp of competenciasDoOrcamento(); track comp) {
                        <option [ngValue]="comp" [disabled]="isCompetenciaTravada(comp)">
                          {{ comp }}{{ isCompetenciaTravada(comp) ? ' (Fechada)' : '' }}
                        </option>
                      }
                    </select>
                  </label>

                  <label class="field">
                    <span>Valor Orçado (R$)</span>
                    <input type="number" min="0" step="0.01" [(ngModel)]="novoItem.valorOrcado" />
                  </label>

                  <label class="field">
                    <span>Observação</span>
                    <input type="text" maxlength="400" [(ngModel)]="novoItem.observacao" placeholder="Premissa ou memória..." />
                  </label>

                  <div class="planner-btn-wrap">
                    <button
                      type="button"
                      class="btn btn--outline"
                      [disabled]="isCompetenciaTravada(novoItem.competenciaAnoMes)"
                      (click)="adicionarItemRascunho()"
                    >
                      + Adicionar / Atualizar Linha
                    </button>
                  </div>
                </div>

                <div class="base-hist-bar">
                  <label class="field field--inline">
                    <span>Ano Base DRE:</span>
                    <input type="number" min="2020" max="2100" [(ngModel)]="baseHistoricaAno" />
                  </label>
                  <label class="field field--inline">
                    <span>Ajuste (%):</span>
                    <input type="number" step="0.5" [(ngModel)]="baseHistoricaAjustePct" />
                  </label>
                  <button type="button" class="btn btn--ghost" [disabled]="salvando()" (click)="gerarBaseHistorica()">
                    Puxar Base Histórica DRE
                  </button>
                </div>
              </div>
            }

            @if (!itensEditaveis().length) {
              <apex-empty-state
                icon="calculator-outline"
                title="Versão sem itens orçados"
                description="Adicione valores por conta analítica, centro de custo e competência acima ou gere a base histórica pela DRE."
              ></apex-empty-state>
            } @else {
              <div class="table-scroll">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Competência</th>
                      <th>Plano de Contas</th>
                      <th>Centro de Custo</th>
                      <th>Filial</th>
                      <th class="num">Valor Orçado (R$)</th>
                      <th>Observação</th>
                      @if (det.podeEditarItens) {
                        <th>Remover</th>
                      }
                    </tr>
                  </thead>
                  <tbody>
                    @for (it of itensEditaveis(); track $index) {
                      <tr>
                        <td>
                          <strong>{{ it.competenciaAnoMes }}</strong>
                          @if (isCompetenciaTravada(it.competenciaAnoMes)) {
                            <div class="sub"><apex-status-badge tone="neutral">Fechado</apex-status-badge></div>
                          }
                        </td>
                        <td>{{ nomeConta(it.planoContaId) }}</td>
                        <td>{{ nomeCentroCusto(it.centroCustoId) }}</td>
                        <td>{{ nomeFilial(it.filialAlocacaoId) }}</td>
                        <td class="num">
                          @if (det.podeEditarItens && !isCompetenciaTravada(it.competenciaAnoMes)) {
                            <input
                              type="number"
                              min="0"
                              step="0.01"
                              class="table-input"
                              [(ngModel)]="it.valorOrcado"
                            />
                          } @else {
                            {{ formatCurrency(it.valorOrcado) }}
                          }
                        </td>
                        <td>{{ it.observacao || '—' }}</td>
                        @if (det.podeEditarItens) {
                          <td>
                            <button
                              type="button"
                              class="btn btn--sm btn--danger"
                              [disabled]="isCompetenciaTravada(it.competenciaAnoMes)"
                              (click)="removerItemRascunho($index)"
                            >
                              Excluir
                            </button>
                          </td>
                        }
                      </tr>
                    }
                  </tbody>
                </table>
              </div>

              @if (det.podeEditarItens) {
                <div class="save-bar">
                  <button type="button" class="btn btn--primary" [disabled]="salvando()" (click)="salvarItens()">
                    {{ salvando() ? 'Salvando...' : 'Salvar Itens do Rascunho' }}
                  </button>
                </div>
              }
            }
          </section>
        } @else {
          <section class="card">
            <apex-empty-state
              icon="layers-outline"
              title="Selecione um orçamento"
              description="Escolha um orçamento na aba Lista & Criação ou no seletor superior para editar os lançamentos."
            ></apex-empty-state>
          </section>
        }
      }

      <!-- ABA 4: COMPARATIVO ORÇADO × REALIZADO & DESVIOS -->
      @if (aba() === 'comparativo') {
        @if (comparativo(); as comp) {
          <section class="card">
            <div class="card-head">
              <div>
                <h2>Comparativo Contábil — {{ comp.codigoOrcamento }} (v{{ comp.numeroVersao }} • {{ comp.statusVersao }})</h2>
                <p class="muted">
                  Período: {{ comp.dataInicio }} a {{ comp.dataFim }} • Regime de Competência (DRE) + Comprometimento Futuro (Fluxo de Caixa)
                </p>
              </div>
              <span class="pill pill--info">
                Receitas: menor = Desfavorável · Despesas/Custos: menor = Favorável
              </span>
            </div>

            @if (comp.alertasClassificacao.length) {
              <div class="alert alert--warning" role="status">
                <div>
                  @for (a of comp.alertasClassificacao; track a) {
                    <div>• {{ a }}</div>
                  }
                </div>
              </div>
            }

            <div class="table-scroll">
              <table class="data-table">
                <thead>
                  <tr>
                    <th>Conta Gerencial</th>
                    <th>Natureza</th>
                    <th class="num">Orçado</th>
                    <th class="num">Realizado (DRE)</th>
                    <th class="num">Comprometido Total</th>
                    <th class="num">Projetado</th>
                    <th class="num">Desvio (R$ / %)</th>
                    <th class="num">Saldo Orç.</th>
                    <th class="num">Exec. %</th>
                    <th>Desvio</th>
                  </tr>
                </thead>
                <tbody>
                  @for (rowWrap of linhasComparativasPlanas(); track rowWrap.row.planoContaId) {
                    <tr [class.sintetica-row]="rowWrap.row.sintetica">
                      <td>
                        <span [style.padding-left.px]="rowWrap.depth * 18">
                          {{ rowWrap.row.codigo }} — {{ rowWrap.row.nome }}
                        </span>
                      </td>
                      <td>{{ rowWrap.row.tipoConta }}</td>
                      <td class="num">{{ formatCurrency(rowWrap.row.valorOrcado) }}</td>
                      <td class="num">{{ formatCurrency(rowWrap.row.valorRealizado) }}</td>
                      <td class="num">{{ formatCurrency(rowWrap.row.valorComprometidoTotal) }}</td>
                      <td class="num">{{ formatCurrency(rowWrap.row.valorProjetado) }}</td>
                      <td class="num">
                        {{ formatSignedCurrency(rowWrap.row.desvioAbsoluto) }}
                        <small class="sub">{{ formatPercent(rowWrap.row.desvioPercentual) }}</small>
                      </td>
                      <td class="num">{{ formatCurrency(rowWrap.row.saldoOrcamentario) }}</td>
                      <td class="num">{{ formatPercent(rowWrap.row.percentualExecucao) }}</td>
                      <td>
                        <apex-status-badge [tone]="badgeDesvioTone(rowWrap.row.classificacaoDesvio)">
                          {{ rowWrap.row.classificacaoDesvio }}
                        </apex-status-badge>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </section>
        } @else {
          <section class="card">
            <apex-empty-state
              icon="analytics-outline"
              title="Selecione um orçamento para comparar"
              description="Carregue um orçamento válido para comparar cada conta gerencial contra a DRE em regime de competência."
            ></apex-empty-state>
          </section>
        }
      }

      <!-- ABA 5: VERSIONAMENTO, WORKFLOW SoD & HISTÓRICO DE APROVAÇÕES -->
      @if (aba() === 'governanca') {
        @if (detalhe(); as det) {
          <section class="gov-grid">
            <article class="card">
              <div class="card-head">
                <div>
                  <h2>Ciclo de Vida, SoD e Snapshot SHA-256</h2>
                  <p class="muted">
                    Versões aprovadas tornam-se imutáveis e seladas com hash SHA-256. Alterações posteriores exigem nova versão formal.
                  </p>
                </div>
                @if (det.podeCriarNovaVersao) {
                  <button type="button" class="btn btn--outline" [disabled]="salvando()" (click)="criarNovaVersao()">
                    + Nova Versão (Revisão Formal)
                  </button>
                }
              </div>

              @if (det.bloqueioSodMesmoUsuario) {
                <div class="alert alert--warning" role="status">
                  <span>
                    <strong>Segregação de Funções (SoD) Ativa:</strong> você submeteu a versão atual e não pode autoaprovar.
                    Outro aprovador elegível deve concluir a revisão.
                  </span>
                </div>
              }

              <div class="workflow-box">
                <div class="meta-kv">
                  <span><strong>Versão Selecionada:</strong> v{{ det.versaoSelecionada.numeroVersao }} — {{ det.versaoSelecionada.rotuloVersao }}</span>
                  <span><strong>Status:</strong> {{ det.versaoSelecionada.status }}</span>
                  <span><strong>Submetido por:</strong> {{ det.versaoSelecionada.submetidoPor || '—' }}</span>
                  <span><strong>Aprovado por:</strong> {{ det.versaoSelecionada.aprovadoPor || '—' }}</span>
                </div>

                @if (det.versaoSelecionada.snapshotHash) {
                  <div class="hash-box">
                    <strong>Snapshot SHA-256 Íntegro:</strong>
                    <code>{{ det.versaoSelecionada.snapshotHash }}</code>
                  </div>
                }

                <label class="field">
                  <span>Parecer / Justificativa Formal (mínimo 10 caracteres para aprovação, rejeição ou exceção unipessoal)</span>
                  <textarea rows="3" maxlength="600" [(ngModel)]="parecerWorkflow" placeholder="Registre o parecer financeiro ou de diretoria..."></textarea>
                </label>

                <div class="workflow-actions">
                  @if (det.podeSubmeter) {
                    <button type="button" class="btn btn--primary" [disabled]="salvando()" (click)="transicionar('SUBMETIDO')">
                      Submeter para Aprovação
                    </button>
                  }
                  @if (det.podeReabrir) {
                    <button type="button" class="btn btn--outline" [disabled]="salvando()" (click)="transicionar('REABERTO')">
                      Reabrir para Revisão (Rascunho)
                    </button>
                  }
                  @if (det.podeAprovar) {
                    <button type="button" class="btn btn--success" [disabled]="salvando()" (click)="transicionar('APROVADO')">
                      Aprovar &amp; Selar Versão (SHA-256)
                    </button>
                  }
                  @if (canApprove() && det.versaoSelecionada.status === 'SUBMETIDO') {
                    <button type="button" class="btn btn--danger" [disabled]="salvando()" (click)="transicionar('REJEITADO')">
                      Rejeitar / Devolver
                    </button>
                  }
                  @if (canApprove() && det.versaoSelecionada.status !== 'ARQUIVADO') {
                    <button type="button" class="btn btn--ghost" [disabled]="salvando()" (click)="transicionar('ARQUIVADO')">
                      Arquivar Versão
                    </button>
                  }
                </div>
              </div>

              <h3>Versões do Orçamento</h3>
              <div class="table-scroll">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Versão</th>
                      <th>Rótulo</th>
                      <th>Status</th>
                      <th class="num">Resultado Orç.</th>
                      <th>Snapshot SHA-256</th>
                      <th>Ação</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (v of det.versoes; track v.idOrcamentoVersao) {
                      <tr [class.selected-row]="v.idOrcamentoVersao === det.versaoSelecionada.idOrcamentoVersao">
                        <td>
                          v{{ v.numeroVersao }}
                          @if (v.vigente) {
                            <apex-status-badge tone="success">Vigente</apex-status-badge>
                          }
                        </td>
                        <td>{{ v.rotuloVersao }}</td>
                        <td><apex-status-badge [tone]="badgeStatusTone(v.status)">{{ v.status }}</apex-status-badge></td>
                        <td class="num">{{ formatCurrency(v.resultadoLiquidoOrcado) }}</td>
                        <td>
                          <code>{{ v.snapshotHash ? (v.snapshotHash | slice:0:16) + '…' : 'Não selado' }}</code>
                        </td>
                        <td>
                          <button type="button" class="btn btn--sm btn--outline" (click)="selecionarVersao(v.idOrcamentoVersao)">
                            Inspecionar
                          </button>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            </article>

            <article class="card">
              <h2>Histórico Auditável de Aprovações e Transições</h2>
              @if (!det.historicoAprovacoes.length) {
                <apex-empty-state
                  icon="time-outline"
                  title="Sem transições registradas"
                  description="As submissões, aprovações, rejeições e arquivamentos aparecerão nesta trilha imutável."
                ></apex-empty-state>
              } @else {
                <div class="table-scroll">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th>Data / Hora</th>
                        <th>Ação</th>
                        <th>Transição</th>
                        <th>Usuário (Papel)</th>
                        <th>Parecer</th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (h of det.historicoAprovacoes; track h.idOrcamentoAprovacao) {
                        <tr>
                          <td>{{ h.criadoEm | date:'dd/MM/yyyy HH:mm' }}</td>
                          <td>
                            <apex-status-badge
                              [tone]="h.acao === 'APROVADO' ? 'success' : (h.acao === 'REJEITADO' ? 'danger' : 'info')"
                            >{{ h.acao }}</apex-status-badge>
                            @if (h.autoaprovacaoUnipessoal) {
                              <div class="sub"><apex-status-badge tone="warning">Exceção Unipessoal</apex-status-badge></div>
                            }
                          </td>
                          <td>{{ h.statusAnterior }} → {{ h.statusNovo }}</td>
                          <td>{{ h.usuarioLogin }} <small class="sub">{{ h.papelUsuario }}</small></td>
                          <td>{{ h.parecer || '—' }}</td>
                        </tr>
                      }
                    </tbody>
                  </table>
                </div>
              }
            </article>
          </section>
        } @else {
          <section class="card">
            <apex-empty-state
              icon="layers-outline"
              title="Nenhum orçamento selecionado"
              description="Selecione um orçamento para gerenciar versões, submissões, aprovações SoD e histórico auditável."
            ></apex-empty-state>
          </section>
        }
      }
      </div>
      </div>
    </ion-content>
  `,
  styleUrl: './finance-budget.page.css'
})
export class FinanceBudgetPage implements OnInit {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);

  readonly aba = signal<BudgetTab>('dashboard');
  readonly opcoes = signal<OrcamentoOpcoesResponse | null>(null);
  readonly orcamentos = signal<OrcamentoResumo[]>([]);
  readonly dashboard = signal<OrcamentoDashboardResponse | null>(null);
  readonly detalhe = signal<OrcamentoDetalheResponse | null>(null);
  readonly comparativo = signal<OrcamentoComparativoResponse | null>(null);

  readonly carregandoDashboard = signal(false);
  readonly salvando = signal(false);
  readonly exportando = signal(false);
  readonly erro = signal<string | null>(null);
  readonly mensagemSucesso = signal<string | null>(null);

  filtroAno = new Date().getFullYear();
  filtroPeriodicidade: TipoPeriodicidadeOrcamento | '' = '';
  orcamentoSelecionadoId: number | null = null;
  versaoSelecionadaId: number | null = null;
  filtroFilialId: number | null = null;
  filtroCentroCustoId: number | null = null;
  filtroConsolidarFiliais = false;

  parecerWorkflow = '';
  baseHistoricaAno = new Date().getFullYear() - 1;
  baseHistoricaAjustePct = 5;

  novoForm: CriarOrcamentoRequest = {
    codigo: '',
    nome: '',
    descricao: '',
    periodicidade: 'ANUAL',
    anoReferencia: new Date().getFullYear(),
    periodoReferencia: new Date().getMonth() + 1,
    escopoMultifilial: false,
    centroCustoPadraoId: null,
    preencherBaseHistorica: false,
    percentualAjusteBaseHistorica: 5
  };

  novoItem: OrcamentoItemInput = {
    planoContaId: 0,
    centroCustoId: null,
    filialAlocacaoId: null,
    competenciaAnoMes: `${new Date().getFullYear()}-${String(new Date().getMonth() + 1).padStart(2, '0')}`,
    valorOrcado: 0,
    observacao: ''
  };

  readonly itensEditaveis = signal<OrcamentoItemInput[]>([]);

  readonly canManage = computed(() =>
    this.hasAnyRole([
      'ROLE_SYSADMIN',
      'ROLE_DONO',
      'ROLE_DONO_GERENTE',
      'ROLE_GERENTE',
      'ROLE_GESTOR',
      'ROLE_ADMIN',
      'ROLE_ADMINISTRACAO',
      'ROLE_FINANCEIRO',
      'ROLE_FINANCAS'
    ])
  );

  readonly canApprove = computed(() =>
    this.hasAnyRole([
      'ROLE_SYSADMIN',
      'ROLE_DONO',
      'ROLE_DONO_GERENTE',
      'ROLE_GERENTE',
      'ROLE_GESTOR',
      'ROLE_ADMIN',
      'ROLE_ADMINISTRACAO'
    ])
  );

  readonly canExport = computed(() =>
    this.hasAnyRole([
      'ROLE_SYSADMIN',
      'ROLE_DONO',
      'ROLE_DONO_GERENTE',
      'ROLE_GERENTE',
      'ROLE_GESTOR',
      'ROLE_ADMIN',
      'ROLE_ADMINISTRACAO',
      'ROLE_FINANCEIRO',
      'ROLE_FINANCAS',
      'ROLE_CONTADOR'
    ])
  );

  readonly contasAnaliticas = computed<PlanoContasResponse[]>(() => {
    const out: PlanoContasResponse[] = [];
    const visit = (nodes: PlanoContasResponse[]) => {
      for (const n of nodes) {
        const hasChildren = (n.filhas?.length ?? 0) > 0;
        if (n.aceitaLancamento && !hasChildren && n.ativo) {
          out.push(n);
        }
        if (n.filhas?.length) {
          visit(n.filhas);
        }
      }
    };
    visit(this.opcoes()?.planoContas ?? []);
    return out;
  });

  readonly competenciasDoOrcamento = computed<string[]>(() => {
    const orc = this.detalhe()?.orcamento;
    if (!orc) {
      return [];
    }
    const list: string[] = [];
    for (let m = orc.mesInicio; m <= orc.mesFim; m++) {
      list.push(`${orc.anoReferencia}-${String(m).padStart(2, '0')}`);
    }
    return list;
  });

  readonly chartSeries = computed<ApexComparisonBarItem[]>(() =>
    (this.dashboard()?.evolucaoMensal ?? []).map((p) => ({
      label: p.rotuloMes,
      orcado: p.lucroOrcado,
      realizado: p.lucroRealizado,
      projetado: p.lucroProjetado
    }))
  );

  readonly linhasComparativasPlanas = computed<FlattenedComparativoRow[]>(() => {
    const out: FlattenedComparativoRow[] = [];
    const walk = (nodes: OrcamentoComparativoLinha[], depth: number) => {
      for (const n of nodes) {
        out.push({ row: n, depth });
        if (n.filhas?.length) {
          walk(n.filhas, depth + 1);
        }
      }
    };
    walk(this.comparativo()?.linhasHierarquicas ?? [], 0);
    return out;
  });

  ngOnInit(): void {
    this.recarregarTudo();
  }

  recarregarTudo(): void {
    this.erro.set(null);
    this.api.getOrcamentoOpcoes(this.filtroAno).subscribe({
      next: (opc) => {
        this.opcoes.set(opc);
        const analiticas = this.contasAnaliticas();
        if (analiticas.length && !this.novoItem.planoContaId) {
          this.novoItem.planoContaId = analiticas[0].idPlanoConta;
        }
      },
      error: (err) => this.tratarErro(err)
    });

    this.api
      .listarOrcamentos({
        anoReferencia: this.filtroAno,
        periodicidade: this.filtroPeriodicidade || null
      })
      .subscribe({
        next: (lista) => {
          this.orcamentos.set(lista);
          if (!lista.length) {
            this.orcamentoSelecionadoId = null;
            this.versaoSelecionadaId = null;
            this.detalhe.set(null);
            this.comparativo.set(null);
          } else if (
            this.orcamentoSelecionadoId === null ||
            !lista.some((o) => o.idOrcamento === this.orcamentoSelecionadoId)
          ) {
            const vig = lista.find((o) => o.statusVigente === 'APROVADO') ?? lista[0];
            this.orcamentoSelecionadoId = vig.idOrcamento;
            this.versaoSelecionadaId = null;
          }
          this.carregarAnalises();
        },
        error: (err) => this.tratarErro(err)
      });
  }

  onPeriodicidadeNovoChange(): void {
    const atual = Number(this.novoForm.periodoReferencia ?? 1);
    if (this.novoForm.periodicidade === 'TRIMESTRAL') {
      if (atual < 1 || atual > 4) {
        this.novoForm.periodoReferencia = Math.min(4, Math.max(1, Math.ceil(atual / 3)));
      }
    } else if (this.novoForm.periodicidade === 'MENSAL') {
      if (atual < 1 || atual > 12) {
        this.novoForm.periodoReferencia = 1;
      }
    }
  }

  onOrcamentoChange(): void {
    this.versaoSelecionadaId = null;
    this.carregarAnalises();
  }

  carregarAnalises(): void {
    this.carregandoDashboard.set(true);
    this.api
      .getOrcamentoDashboard({
        orcamentoId: this.orcamentoSelecionadoId,
        anoReferencia: this.filtroAno,
        periodicidade: this.filtroPeriodicidade || null,
        filialFiltroId: this.filtroConsolidarFiliais ? null : this.filtroFilialId,
        consolidarFiliais: this.filtroConsolidarFiliais,
        centroCustoFiltroId: this.filtroCentroCustoId
      })
      .subscribe({
        next: (dash) => {
          this.dashboard.set(dash);
          this.carregandoDashboard.set(false);
          const targetId = this.orcamentoSelecionadoId ?? dash.orcamentoDestaque?.idOrcamento ?? null;
          if (targetId) {
            this.carregarDetalheEComparativo(targetId, this.versaoSelecionadaId);
          } else {
            this.detalhe.set(null);
            this.comparativo.set(null);
          }
        },
        error: (err) => {
          this.carregandoDashboard.set(false);
          this.tratarErro(err);
        }
      });
  }

  abrirOrcamento(orcamentoId: number, abaDestino: BudgetTab): void {
    this.orcamentoSelecionadoId = orcamentoId;
    this.versaoSelecionadaId = null;
    this.aba.set(abaDestino);
    this.carregarDetalheEComparativo(orcamentoId, null);
  }

  selecionarVersao(versaoId: number): void {
    const id = this.detalhe()?.orcamento.idOrcamento;
    if (!id) {
      return;
    }
    this.versaoSelecionadaId = versaoId;
    this.carregarDetalheEComparativo(id, versaoId);
  }

  criarOrcamento(): void {
    this.erro.set(null);
    this.mensagemSucesso.set(null);
    this.salvando.set(true);

    this.api.criarOrcamento(this.novoForm).subscribe({
      next: (det) => {
        this.salvando.set(false);
        this.mensagemSucesso.set(`Orçamento ${det.orcamento.codigo} criado em Rascunho (v1).`);
        this.orcamentoSelecionadoId = det.orcamento.idOrcamento;
        this.versaoSelecionadaId = det.versaoSelecionada.idOrcamentoVersao;
        this.aplicarDetalhe(det);
        this.novoForm.codigo = '';
        this.novoForm.nome = '';
        this.filtroAno = det.orcamento.anoReferencia;
        this.aba.set('planejamento');
        this.recarregarTudo();
      },
      error: (err) => {
        this.salvando.set(false);
        this.tratarErro(err);
      }
    });
  }

  adicionarItemRascunho(): void {
    if (!this.novoItem.planoContaId || !this.novoItem.competenciaAnoMes) {
      this.erro.set('Selecione a conta analítica e a competência para adicionar o item.');
      return;
    }
    if (this.isCompetenciaTravada(this.novoItem.competenciaAnoMes)) {
      this.erro.set('A competência selecionada está encerrada e não aceita novos lançamentos.');
      return;
    }
    const lista = [...this.itensEditaveis()];
    const idx = lista.findIndex(
      (i) =>
        i.planoContaId === this.novoItem.planoContaId &&
        (i.centroCustoId ?? null) === (this.novoItem.centroCustoId ?? null) &&
        (i.filialAlocacaoId ?? null) === (this.novoItem.filialAlocacaoId ?? null) &&
        i.competenciaAnoMes === this.novoItem.competenciaAnoMes
    );
    const copia: OrcamentoItemInput = {
      planoContaId: this.novoItem.planoContaId,
      centroCustoId: this.novoItem.centroCustoId ?? null,
      filialAlocacaoId: this.novoItem.filialAlocacaoId ?? null,
      competenciaAnoMes: this.novoItem.competenciaAnoMes,
      valorOrcado: Number(this.novoItem.valorOrcado ?? 0),
      observacao: this.novoItem.observacao?.trim() || null
    };
    if (idx >= 0) {
      lista[idx] = copia;
    } else {
      lista.push(copia);
    }
    this.itensEditaveis.set(lista);
  }

  removerItemRascunho(index: number): void {
    const lista = [...this.itensEditaveis()];
    lista.splice(index, 1);
    this.itensEditaveis.set(lista);
  }

  salvarItens(): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.erro.set(null);
    this.mensagemSucesso.set(null);
    this.salvando.set(true);

    const req: AtualizarItensOrcamentoRequest = {
      version: det.versaoSelecionada.version,
      itens: this.itensEditaveis()
    };

    this.api
      .atualizarItensOrcamento(det.orcamento.idOrcamento, det.versaoSelecionada.idOrcamentoVersao, req)
      .subscribe({
        next: (updated) => {
          this.salvando.set(false);
          this.aplicarDetalhe(updated);
          this.mensagemSucesso.set('Itens orçamentários salvos e consolidados com sucesso.');
          this.carregarAnalises();
        },
        error: (err) => {
          this.salvando.set(false);
          this.tratarErro(err);
        }
      });
  }

  gerarBaseHistorica(): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.erro.set(null);
    this.salvando.set(true);
    this.api
      .gerarBaseHistoricaOrcamento(det.orcamento.idOrcamento, det.versaoSelecionada.idOrcamentoVersao, {
        version: det.versaoSelecionada.version,
        anoHistoricoReferencia: this.baseHistoricaAno,
        percentualAjuste: this.baseHistoricaAjustePct,
        substituirItensExistentes: false
      })
      .subscribe({
        next: (updated) => {
          this.salvando.set(false);
          this.aplicarDetalhe(updated);
          this.mensagemSucesso.set('Base histórica carregada a partir da DRE Gerencial.');
          this.carregarAnalises();
        },
        error: (err) => {
          this.salvando.set(false);
          this.tratarErro(err);
        }
      });
  }

  transicionar(acao: AcaoOrcamentoAprovacao): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.erro.set(null);
    this.mensagemSucesso.set(null);
    this.salvando.set(true);

    this.api
      .transicionarVersaoOrcamento(det.orcamento.idOrcamento, det.versaoSelecionada.idOrcamentoVersao, {
        acao,
        version: det.versaoSelecionada.version,
        parecer: this.parecerWorkflow
      })
      .subscribe({
        next: (updated) => {
          this.salvando.set(false);
          this.parecerWorkflow = '';
          this.aplicarDetalhe(updated);
          this.mensagemSucesso.set(`Transição ${acao} executada com trilha auditável.`);
          this.recarregarTudo();
        },
        error: (err) => {
          this.salvando.set(false);
          this.tratarErro(err);
        }
      });
  }

  criarNovaVersao(): void {
    const det = this.detalhe();
    if (!det) {
      return;
    }
    this.erro.set(null);
    this.salvando.set(true);

    this.api
      .criarNovaVersaoOrcamento(det.orcamento.idOrcamento, {
        versaoOrigemId: det.versaoSelecionada.idOrcamentoVersao,
        justificativaRevisao: this.parecerWorkflow || 'Revisão formal aberta pelo gestor'
      })
      .subscribe({
        next: (updated) => {
          this.salvando.set(false);
          this.versaoSelecionadaId = updated.versaoSelecionada.idOrcamentoVersao;
          this.aplicarDetalhe(updated);
          this.mensagemSucesso.set(
            `Nova versão v${updated.versaoSelecionada.numeroVersao} aberta em Rascunho sem alterar a versão anterior.`
          );
          this.recarregarTudo();
        },
        error: (err) => {
          this.salvando.set(false);
          this.tratarErro(err);
        }
      });
  }

  exportar(formato: 'CSV' | 'JSON'): void {
    const orcId = this.comparativo()?.orcamentoId ?? this.detalhe()?.orcamento.idOrcamento;
    if (!orcId) {
      return;
    }
    this.exportando.set(true);
    this.api
      .exportarOrcamento(orcId, formato, {
        versaoId: this.versaoSelecionadaId,
        filialFiltroId: this.filtroConsolidarFiliais ? null : this.filtroFilialId,
        consolidarFiliais: this.filtroConsolidarFiliais,
        centroCustoFiltroId: this.filtroCentroCustoId
      })
      .subscribe({
        next: (conteudo) => {
          this.exportando.set(false);
          const mime = formato === 'CSV' ? 'text/csv;charset=utf-8' : 'application/json;charset=utf-8';
          const blob = new Blob([conteudo], { type: mime });
          const url = URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = `orcamento-${orcId}.${formato.toLowerCase()}`;
          a.click();
          URL.revokeObjectURL(url);
          this.mensagemSucesso.set(`Exportação ${formato} gerada com auditoria.`);
        },
        error: (err) => {
          this.exportando.set(false);
          this.tratarErro(err);
        }
      });
  }

  isCompetenciaTravada(comp: string): boolean {
    if (!comp) {
      return false;
    }
    const now = new Date();
    const anoMesAtual = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
    if (comp < anoMesAtual) {
      return true;
    }
    const encerradas = this.opcoes()?.competenciasEncerradas ?? [];
    return encerradas.includes(comp);
  }

  nomeConta(id: number): string {
    const c = this.contasAnaliticas().find((x) => x.idPlanoConta === id);
    return c ? `${c.codigo} — ${c.nome}` : `Conta #${id}`;
  }

  nomeCentroCusto(id?: number | null): string {
    if (!id) {
      return 'Geral';
    }
    const cc = (this.opcoes()?.centrosCusto ?? []).find((x) => x.idCentroCusto === id);
    return cc ? `${cc.codigo} — ${cc.nome}` : `CC #${id}`;
  }

  nomeFilial(id?: number | null): string {
    if (!id) {
      return 'Padrão';
    }
    const f = (this.opcoes()?.filiais ?? []).find((x) => x.idFilial === id);
    return f ? f.nome : `Filial #${id}`;
  }

  badgeStatusTone(status?: StatusVersaoOrcamento | null): ApexBadgeTone {
    switch (status) {
      case 'APROVADO':
        return 'success';
      case 'SUBMETIDO':
        return 'info';
      case 'REJEITADO':
        return 'danger';
      case 'ARQUIVADO':
        return 'neutral';
      default:
        return 'warning';
    }
  }

  badgeDesvioTone(classif: string): ApexBadgeTone {
    if (classif === 'FAVORAVEL') {
      return 'success';
    }
    if (classif === 'DESFAVORAVEL') {
      return 'danger';
    }
    return 'neutral';
  }

  toneParaClassificacao(classif: string): 'positive' | 'danger' | 'neutral' {
    if (classif === 'FAVORAVEL') {
      return 'positive';
    }
    if (classif === 'DESFAVORAVEL') {
      return 'danger';
    }
    return 'neutral';
  }

  formatCurrency(val?: number | null): string {
    return new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(val ?? 0);
  }

  formatSignedCurrency(val?: number | null): string {
    const num = val ?? 0;
    const prefix = num > 0 ? '+' : '';
    return prefix + this.formatCurrency(num);
  }

  formatPercent(val?: number | null): string {
    return `${(val ?? 0).toFixed(2).replace('.', ',')}%`;
  }

  private carregarDetalheEComparativo(orcamentoId: number, versaoId: number | null): void {
    this.api.getOrcamentoDetalhe(orcamentoId, versaoId).subscribe({
      next: (det) => this.aplicarDetalhe(det),
      error: (err) => this.tratarErro(err)
    });

    this.api
      .getOrcamentoComparativo(orcamentoId, {
        versaoId,
        filialFiltroId: this.filtroConsolidarFiliais ? null : this.filtroFilialId,
        consolidarFiliais: this.filtroConsolidarFiliais,
        centroCustoFiltroId: this.filtroCentroCustoId
      })
      .subscribe({
        next: (comp) => this.comparativo.set(comp),
        error: (err) => this.tratarErro(err)
      });
  }

  private aplicarDetalhe(det: OrcamentoDetalheResponse): void {
    this.detalhe.set(det);
    this.itensEditaveis.set(
      det.itens.map((i) => ({
        planoContaId: i.planoContaId,
        centroCustoId: i.centroCustoId ?? null,
        filialAlocacaoId: i.filialAlocacaoId ?? null,
        competenciaAnoMes: i.competenciaAnoMes,
        valorOrcado: i.valorOrcado,
        observacao: i.observacao ?? ''
      }))
    );
    const comps = this.competenciasDoOrcamento();
    if (comps.length && (!comps.includes(this.novoItem.competenciaAnoMes) || this.isCompetenciaTravada(this.novoItem.competenciaAnoMes))) {
      this.novoItem.competenciaAnoMes = comps.find((c) => !this.isCompetenciaTravada(c)) ?? comps[0];
    }
  }

  private hasAnyRole(allowed: readonly string[]): boolean {
    const roles = this.auth.user()?.roles ?? [];
    return roles.some((r) => allowed.includes(r));
  }

  private tratarErro(err: unknown): void {
    const apiErr = err as { error?: { detail?: string; message?: string }; message?: string };
    this.erro.set(
      apiErr?.error?.detail ?? apiErr?.error?.message ?? apiErr?.message ?? 'Erro ao processar operação orçamentária.'
    );
  }
}
