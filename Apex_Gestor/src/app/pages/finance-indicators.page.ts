import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { IonContent } from '@ionic/angular/standalone';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import {
  BalancoPatrimonialGerencialRequest,
  IndicadoresQueryParams,
  InvestimentosRetornoPainel,
  PainelInteligenciaAdministrativaResponse,
  ParametroInteligenciaAdministrativa,
  Produto,
  SimulacaoInvestimentoRequest,
  SimulacaoPrecificacaoRequest,
  SimulacaoPrecificacaoResponse
} from '../core/models';
import { IndicatorsBalancoTabComponent } from './finance/indicators/indicators-balanco-tab.component';
import { IndicatorsCapitalGiroTabComponent } from './finance/indicators/indicators-capital-giro-tab.component';
import { IndicatorsDiagnosticosTabComponent } from './finance/indicators/indicators-diagnosticos-tab.component';
import { IndicatorsEquilibrioTabComponent } from './finance/indicators/indicators-equilibrio-tab.component';
import { IndicatorsInvestimentosTabComponent } from './finance/indicators/indicators-investimentos-tab.component';
import { IndicatorsOverviewTabComponent } from './finance/indicators/indicators-overview-tab.component';
import { IndicatorsPrecificacaoTabComponent } from './finance/indicators/indicators-precificacao-tab.component';
import { IndicatorsRentabilidadeTabComponent } from './finance/indicators/indicators-rentabilidade-tab.component';
import {
  INDICATORS_EDIT_ROLES,
  IndicatorsTab,
  confiabilidadeBadgeClass,
  formatIndicatorByUnit,
  formatIndicatorCurrency,
  formatIndicatorCurrencyOrNA,
  formatIndicatorDaysOrNA,
  formatIndicatorIndex,
  formatIndicatorIndexOrNA,
  formatIndicatorPercent,
  formatIndicatorPercentOrNA,
  formatIndicatorUnitsOrNA,
  rentabilidadeBadgeClass,
  severidadeBadgeClass
} from './finance/indicators/indicators.constants';

@Component({
  selector: 'app-finance-indicators-page',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    IonContent,
    IndicatorsOverviewTabComponent,
    IndicatorsRentabilidadeTabComponent,
    IndicatorsEquilibrioTabComponent,
    IndicatorsPrecificacaoTabComponent,
    IndicatorsCapitalGiroTabComponent,
    IndicatorsBalancoTabComponent,
    IndicatorsInvestimentosTabComponent,
    IndicatorsDiagnosticosTabComponent
  ],
  templateUrl: './finance-indicators.page.html',
  styleUrl: './finance-indicators.page.css'
})
export class FinanceIndicatorsPage implements OnInit {
  private readonly api = inject(ApexApiService);
  private readonly auth = inject(AuthService);

  readonly carregando = signal(false);
  readonly erro = signal<string | null>(null);
  readonly mensagemSucesso = signal<string | null>(null);

  readonly abaAtiva = signal<IndicatorsTab>('visao-geral');
  readonly painel = signal<PainelInteligenciaAdministrativaResponse | null>(null);
  readonly precificacaoResultado = signal<SimulacaoPrecificacaoResponse | null>(null);
  readonly investimentoResultado = signal<InvestimentosRetornoPainel | null>(null);
  readonly produtosCatalogo = signal<Produto[]>([]);

  filtroCompetencia = new Date().toISOString().slice(0, 7);
  filtroDataInicio = '';
  filtroDataFim = '';
  filtroConsolidarFiliais = false;
  private readonly filtroCategoriaCatalogoSignal = signal('TODAS');

  get filtroCategoriaCatalogo(): string {
    return this.filtroCategoriaCatalogoSignal();
  }

  set filtroCategoriaCatalogo(value: string) {
    this.filtroCategoriaCatalogoSignal.set(value);
  }

  precifForm: SimulacaoPrecificacaoRequest = {
    produtoId: undefined,
    custoAquisicaoBase: 50,
    freteCompraValor: 0,
    seguroCompraValor: 0,
    impostosNaoRecuperaveisValor: 0,
    despesasAcessoriasValor: 0,
    aliquotaTributosVendaPercentual: 8,
    taxaCartaoPercentual: 2.5,
    comissaoVendaPercentual: 2,
    freteVendaVariavelPercentual: 0,
    outrasDespesasVariaveisPercentual: 0,
    margemLucroDesejadaPercentual: 20,
    precoPraticadoAtual: 75,
    descontoPromocionalSimuladoPercentual: 10,
    variacaoCustoSimuladaPercentual: 5
  };

  aplicarPrecoValor = 0;
  aplicarPrecoJustificativa = '';

  balancoForm: BalancoPatrimonialGerencialRequest = {
    competenciaAnoMes: this.filtroCompetencia,
    disponibilidadesCaixaBancos: 0,
    contasReceberOperacionais: 0,
    estoquesOperacionais: 0,
    adiantamentosOperacionais: 0,
    despesasAntecipadas: 0,
    outrosAtivosCirculantes: 0,
    realizavelLongoPrazo: 0,
    investimentosLongoPrazo: 0,
    imobilizadoBruto: 0,
    depreciacaoAcumulada: 0,
    intangivel: 0,
    fornecedoresOperacionaisCp: 0,
    obrigacoesTributariasTrabalhistasCp: 0,
    outrasObrigacoesOperacionaisCp: 0,
    emprestimosFinanciamentosCp: 0,
    emprestimosFinanciamentosLp: 0,
    outrasObrigacoesLp: 0,
    capitalSocial: 0,
    reservasCapitalLucros: 0,
    lucrosPrejuizosAcumulados: 0,
    depreciacaoAmortizacaoPeriodo: 0,
    amortizacaoPrincipalDividaPeriodo: 0,
    usarSaldosOperacionaisErp: true,
    confirmadoGestor: false,
    observacoes: ''
  };

  investimentoForm: SimulacaoInvestimentoRequest = {
    nomeProjeto: 'Expansão / Novo Equipamento',
    investimentoInicial: 10000,
    taxaDescontoPeriodicaPercentual: 1.5
  };
  fluxosProjetoTexto = '3000, 3500, 4000, 4500';

  parametrosForm: ParametroInteligenciaAdministrativa = {
    segmentoNegocio: 'VAREJO_GERAL',
    retornoMinimoMensalPercentual: 1.5,
    capitalInvestidoReferencia: 0,
    taxaDescontoAnualPercentual: 12,
    margemContribuicaoMinimaPercentual: 25,
    margemLiquidaMinimaPercentual: 8,
    markupMargemDesejadaPadrao: 20,
    aliquotaTributosVendaPadrao: 8,
    taxaCartaoMediaPadrao: 2.5,
    comissaoVendaPadrao: 2,
    freteVariavelVendaPadrao: 0,
    cicloFinanceiroMaximoDias: 45,
    pmeMaximoDias: 60,
    liquidezCorrenteMinima: 1.2,
    liquidezSecaMinima: 0.9,
    liquidezImediataMinima: 0.3,
    endividamentoGeralMaximoPercentual: 60
  };

  readonly podeEditar = computed(() => {
    const roles = this.auth.user()?.roles ?? [];
    return roles.some((r) => INDICATORS_EDIT_ROLES.includes(r));
  });

  readonly indicadoresCatalogoFiltrados = computed(() => {
    const lista = this.painel()?.catalogoIndicadores ?? [];
    const categoria = this.filtroCategoriaCatalogoSignal();
    if (categoria === 'TODAS') {
      return lista;
    }
    return lista.filter((i) => i.categoriaIndicador === categoria);
  });

  readonly confiabilidadeBadgeClass = confiabilidadeBadgeClass;
  readonly rentabilidadeBadgeClass = rentabilidadeBadgeClass;
  readonly severidadeBadgeClass = severidadeBadgeClass;
  readonly formatByUnit = formatIndicatorByUnit;
  readonly formatCurrency = formatIndicatorCurrency;
  readonly formatCurrencyOrNA = formatIndicatorCurrencyOrNA;
  readonly formatPercent = formatIndicatorPercent;
  readonly formatPercentOrNA = formatIndicatorPercentOrNA;
  readonly formatDaysOrNA = formatIndicatorDaysOrNA;
  readonly formatIndex = formatIndicatorIndex;
  readonly formatIndexOrNA = formatIndicatorIndexOrNA;
  readonly formatUnitsOrNA = formatIndicatorUnitsOrNA;

  ngOnInit(): void {
    this.carregarProdutosCatalogo();
    this.carregarPainel();
  }

  carregarProdutosCatalogo(): void {
    this.api.products().subscribe({
      next: (prods) => this.produtosCatalogo.set((prods ?? []).filter((p) => p.status !== 0)),
      error: () => {
        // Silencioso para não bloquear o painel caso catálogo esteja vazio ou restrito
      }
    });
  }

  onCompetenciaChange(): void {
    this.balancoForm.competenciaAnoMes = this.filtroCompetencia;
    this.carregarPainel();
  }

  carregarPainel(): void {
    this.carregando.set(true);
    this.erro.set(null);
    const params: IndicadoresQueryParams = {
      competencia: this.filtroCompetencia,
      dataInicio: this.filtroDataInicio || undefined,
      dataFim: this.filtroDataFim || undefined,
      consolidarFiliais: this.filtroConsolidarFiliais
    };
    this.api.getIndicadoresPainel(params).subscribe({
      next: (res) => {
        this.painel.set(res);
        this.precificacaoResultado.set(res.precificacaoPadrao);
        this.aplicarPrecoValor = res.precificacaoPadrao.precoRecomendado;
        this.precifForm = {
          ...this.precifForm,
          produtoId: res.precificacaoPadrao.produtoId ?? undefined,
          custoAquisicaoBase: res.precificacaoPadrao.custoAquisicaoBase,
          aliquotaTributosVendaPercentual: res.parametrosVigentes.aliquotaTributosVendaPadrao,
          taxaCartaoPercentual: res.parametrosVigentes.taxaCartaoMediaPadrao,
          comissaoVendaPercentual: res.parametrosVigentes.comissaoVendaPadrao,
          freteVendaVariavelPercentual: res.parametrosVigentes.freteVariavelVendaPadrao,
          margemLucroDesejadaPercentual: res.precificacaoPadrao.margemLucroDesejadaPercentual,
          precoPraticadoAtual: res.precificacaoPadrao.precoPraticadoAtual ?? undefined
        };
        this.investimentoResultado.set(res.investimentosRetorno);
        this.parametrosForm = { ...res.parametrosVigentes };
        this.balancoForm = {
          competenciaAnoMes: res.balancoPatrimonial.competenciaAnoMes,
          disponibilidadesCaixaBancos: res.balancoPatrimonial.disponibilidadesCaixaBancos,
          contasReceberOperacionais: res.balancoPatrimonial.contasReceberOperacionais,
          estoquesOperacionais: res.balancoPatrimonial.estoquesOperacionais,
          adiantamentosOperacionais: res.balancoPatrimonial.adiantamentosOperacionais,
          despesasAntecipadas: res.balancoPatrimonial.despesasAntecipadas,
          outrosAtivosCirculantes: res.balancoPatrimonial.outrosAtivosCirculantes,
          realizavelLongoPrazo: res.balancoPatrimonial.realizavelLongoPrazo,
          investimentosLongoPrazo: res.balancoPatrimonial.investimentosLongoPrazo,
          imobilizadoBruto: res.balancoPatrimonial.imobilizadoBruto,
          depreciacaoAcumulada: res.balancoPatrimonial.depreciacaoAcumulada,
          intangivel: res.balancoPatrimonial.intangivel,
          fornecedoresOperacionaisCp: res.balancoPatrimonial.fornecedoresOperacionaisCp,
          obrigacoesTributariasTrabalhistasCp: res.balancoPatrimonial.obrigacoesTributariasTrabalhistasCp,
          outrasObrigacoesOperacionaisCp: res.balancoPatrimonial.outrasObrigacoesOperacionaisCp,
          emprestimosFinanciamentosCp: res.balancoPatrimonial.emprestimosFinanciamentosCp,
          emprestimosFinanciamentosLp: res.balancoPatrimonial.emprestimosFinanciamentosLp,
          outrasObrigacoesLp: res.balancoPatrimonial.outrasObrigacoesLp,
          capitalSocial: res.balancoPatrimonial.capitalSocial,
          reservasCapitalLucros: res.balancoPatrimonial.reservasCapitalLucros,
          lucrosPrejuizosAcumulados: res.balancoPatrimonial.lucrosPrejuizosAcumulados,
          depreciacaoAmortizacaoPeriodo: res.balancoPatrimonial.depreciacaoAmortizacaoPeriodo,
          amortizacaoPrincipalDividaPeriodo: res.balancoPatrimonial.amortizacaoPrincipalDividaPeriodo,
          usarSaldosOperacionaisErp: res.balancoPatrimonial.sincronizadoOperacional,
          confirmadoGestor: res.balancoPatrimonial.confirmadoGestor,
          observacoes: res.balancoPatrimonial.observacoes ?? ''
        };
        this.carregando.set(false);
      },
      error: () => {
        this.erro.set('Não foi possível carregar o painel de Inteligência Administrativa.');
        this.carregando.set(false);
      }
    });
  }

  onSelecionarProdutoPrecificacao(produtoIdRaw: number | string | null | undefined): void {
    const produtoId =
      produtoIdRaw === null || produtoIdRaw === undefined || produtoIdRaw === '' ? undefined : Number(produtoIdRaw);
    if (!produtoId || Number.isNaN(produtoId)) {
      this.precifForm = { ...this.precifForm, produtoId: undefined };
      return;
    }
    const prod = this.produtosCatalogo().find((p) => p.idProduto === produtoId);
    if (!prod) {
      this.precifForm = { ...this.precifForm, produtoId };
      return;
    }
    const impostosProd = (prod.icms ?? 0) + (prod.ipi ?? 0) + (prod.pis ?? 0) + (prod.cofins ?? 0);
    const aliqPadrao = this.painel()?.parametrosVigentes.aliquotaTributosVendaPadrao ?? this.precifForm.aliquotaTributosVendaPercentual;
    this.precifForm = {
      ...this.precifForm,
      produtoId: prod.idProduto,
      custoAquisicaoBase: prod.custo ?? this.precifForm.custoAquisicaoBase,
      precoPraticadoAtual: prod.valorVenda ?? undefined,
      aliquotaTributosVendaPercentual: impostosProd > 0 ? impostosProd : aliqPadrao
    };
    this.simularPrecificacao();
  }

  simularPrecificacao(): void {
    this.erro.set(null);
    this.api.simularPrecificacaoInteligente(this.precifForm).subscribe({
      next: (res) => {
        this.precificacaoResultado.set(res);
        this.aplicarPrecoValor = res.precoRecomendado;
        this.mensagemSucesso.set('Simulação de precificação atualizada (sem alteração nos preços do catálogo).');
      },
      error: () => this.erro.set('Verifique os percentuais informados na simulação de precificação.')
    });
  }

  aplicarPrecoAutorizado(produtoId: number): void {
    if (!this.aplicarPrecoJustificativa.trim() || this.aplicarPrecoValor <= 0) {
      this.erro.set('Informe o novo preço e a justificativa antes de atualizar o produto.');
      return;
    }
    this.api
      .aplicarPrecoProdutoAutorizado({
        produtoId,
        novoValorVenda: this.aplicarPrecoValor,
        novaMargemPercentual: this.precificacaoResultado()?.margemLucroDesejadaPercentual ?? null,
        justificativa: this.aplicarPrecoJustificativa.trim()
      })
      .subscribe({
        next: () => {
          this.mensagemSucesso.set('Preço comercial atualizado no cadastro do produto com trilha de auditoria.');
          this.aplicarPrecoJustificativa = '';
          this.carregarProdutosCatalogo();
          this.carregarPainel();
        },
        error: () => this.erro.set('Falha ao atualizar o preço do produto.')
      });
  }

  salvarBalancoPatrimonial(): void {
    this.erro.set(null);
    const syncErp = Boolean(this.balancoForm.usarSaldosOperacionaisErp);
    const payload: BalancoPatrimonialGerencialRequest = {
      ...this.balancoForm,
      disponibilidadesCaixaBancos: syncErp ? null : this.balancoForm.disponibilidadesCaixaBancos,
      contasReceberOperacionais: syncErp ? null : this.balancoForm.contasReceberOperacionais,
      estoquesOperacionais: syncErp ? null : this.balancoForm.estoquesOperacionais,
      fornecedoresOperacionaisCp: syncErp ? null : this.balancoForm.fornecedoresOperacionaisCp
    };
    this.api.salvarBalancoPatrimonialGerencial(payload).subscribe({
      next: () => {
        this.mensagemSucesso.set('Balanço Patrimonial Gerencial salvo com sucesso.');
        this.carregarPainel();
      },
      error: () => this.erro.set('Falha ao salvar o Balanço Patrimonial Gerencial.')
    });
  }

  simularInvestimento(): void {
    const fluxos = this.fluxosProjetoTexto
      .split(',')
      .map((s) => Number(s.trim()))
      .filter((n) => !Number.isNaN(n));
    const payload: SimulacaoInvestimentoRequest = {
      ...this.investimentoForm,
      fluxosCaixaProjetados: fluxos
    };
    this.api.simularInvestimentoIndicadores(payload, this.filtroCompetencia).subscribe({
      next: (res) => {
        this.investimentoResultado.set(res);
        this.mensagemSucesso.set('Simulação de VPL, TIR e Payback calculada.');
      },
      error: () => this.erro.set('Não foi possível simular a viabilidade do investimento.')
    });
  }

  salvarParametros(): void {
    this.api.salvarIndicadoresParametros(this.parametrosForm).subscribe({
      next: () => {
        this.mensagemSucesso.set('Benchmarks e parâmetros salvos.');
        this.carregarPainel();
      },
      error: () => this.erro.set('Falha ao salvar os parâmetros da empresa.')
    });
  }
}
