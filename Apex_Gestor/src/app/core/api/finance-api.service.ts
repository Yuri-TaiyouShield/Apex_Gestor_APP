import { HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';

import { Produto } from '../models/catalog.models';
import {
  AdmCalcRequest,
  AplicarPrecoProdutoRequest,
  BaixaTituloFinanceiroRequest,
  BalancoPatrimonialGerencialRequest,
  BalancoPatrimonialGerencialResponse,
  CentroCustoBootstrapResponse,
  CentroCustoRequest,
  CentroCustoResponse,
  ConciliacaoItemResponse,
  ConciliacaoManualRequest,
  ConciliacaoResumoResponse,
  ConsolidacaoCompetenciaResponse,
  ContaFinanceiraRequest,
  ContaFinanceiraResponse,
  ContaPagar,
  ContaReceber,
  Despesa,
  DreComparativoFiliaisResponse,
  DreDrillDownResponse,
  DreEvolucaoResponse,
  DreGerencialResponse,
  DreQueryParams,
  EstornoMovimentacaoRequest,
  FinancialCalculationResponse,
  FluxoCaixaCenarioProjecao,
  FluxoCaixaPainelResponse,
  FluxoCaixaPrevistoItem,
  FluxoCaixaQueryParams,
  FluxoCaixaSimulacaoRequest,
  GerarParcelasRequest,
  ImportacaoExtratoRequest,
  IndicadoresQueryParams,
  InvestimentosRetornoPainel,
  LaborCalculationRequest,
  MovimentacaoFinanceiraResponse,
  OrigemClassificacaoFinanceira,
  PainelInteligenciaAdministrativaResponse,
  ParametroInteligenciaAdministrativa,
  PendenciaClassificacaoResponse,
  PlanoContasBootstrapResponse,
  PlanoContasRequest,
  PlanoContasResponse,
  PricingCalculationRequest,
  PricingCalculationResponse,
  ReclassificacaoManualRequest,
  RegraClassificacaoRequest,
  RegraClassificacaoResponse,
  RelatorioFinanceiro,
  RelatorioOperacional,
  ResultadoClassificacaoLote,
  SimulacaoInvestimentoRequest,
  SimulacaoPrecificacaoRequest,
  SimulacaoPrecificacaoResponse,
  TaxCalculationRequest,
  TipoDespesa,
  TransferenciaInternaRequest
} from '../models/finance-core.models';
import {
  ArquivarForecastRequest,
  AtualizarItensOrcamentoRequest,
  AtualizarPremissasForecastRequest,
  CalcularForecastPreviaRequest,
  CriarForecastRequest,
  CriarNovaVersaoForecastRequest,
  CriarNovaVersaoOrcamentoRequest,
  CriarOrcamentoRequest,
  ForecastAcuraciaResponse,
  ForecastComparativoCenariosResponse,
  ForecastComparativoExercicioResponse,
  ForecastDetalheResponse,
  ForecastOpcoesResponse,
  ForecastProjecaoCalculada,
  ForecastResumo,
  GerarBaseOrcamentoRequest,
  OrcamentoComparativoResponse,
  OrcamentoDashboardResponse,
  OrcamentoDetalheResponse,
  OrcamentoOpcoesResponse,
  OrcamentoResumo,
  PublicarForecastRequest,
  StatusVersaoForecast,
  StatusVersaoOrcamento,
  TipoCenarioForecast,
  TipoPeriodicidadeOrcamento,
  TransicaoOrcamentoRequest
} from '../models/finance-planning.models';
import { ApiTransportService } from './api-transport.service';

@Injectable({ providedIn: 'root' })
export class FinanceApiService {
  private readonly transport = inject(ApiTransportService);

  accountsReceivable(): Observable<ContaReceber[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<ContaReceber[]>(
          this.transport.config.apiUrl('/api/financeiro/operacional/contas-receber')
        )
      )
    );
  }

  accountsPayable(): Observable<ContaPagar[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<ContaPagar[]>(
          this.transport.config.apiUrl('/api/financeiro/operacional/contas-pagar')
        )
      )
    );
  }

  createAccountPayable(payload: Partial<ContaPagar>): Observable<ContaPagar> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ContaPagar>(
          this.transport.config.apiUrl('/api/financeiro/operacional/contas-pagar'),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  expenses(): Observable<Despesa[]> {
    return this.transport.list<Despesa>('/api/despesas');
  }

  expenseTypes(): Observable<TipoDespesa[]> {
    return this.transport.list<TipoDespesa>('/api/despesas/tipos');
  }

  listTiposDespesa(options: { refresh?: boolean } = {}): Observable<TipoDespesa[]> {
    return this.transport.list<TipoDespesa>('/api/despesas/tipos', options);
  }

  createTipoDespesa(payload: Partial<TipoDespesa>): Observable<TipoDespesa> {
    return this.transport.create<TipoDespesa>('/api/despesas/tipos', payload);
  }

  updateTipoDespesa(id: number, payload: Partial<TipoDespesa>): Observable<TipoDespesa> {
    return this.transport.update<TipoDespesa>('/api/despesas/tipos', id, payload);
  }

  pagarDespesa(id: number, dataPagamento?: string): Observable<Despesa> {
    return this.transport.patch<Despesa>(
      `/api/despesas/${id}/pagar`,
      dataPagamento ? { dataPagamento } : {}
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  // --- Lote 1: Fundação Financeira ---

  listPlanoContas(somenteAtivos?: boolean): Observable<PlanoContasResponse[]> {
    const params = this.transport.buildParams({ somenteAtivos });
    return this.transport.getWithOptionalParams<PlanoContasResponse[]>('/api/financeiro/plano-contas', params);
  }

  getPlanoContasTree(somenteAtivos?: boolean): Observable<PlanoContasResponse[]> {
    const params = this.transport.buildParams({ somenteAtivos });
    return this.transport.getWithOptionalParams<PlanoContasResponse[]>('/api/financeiro/plano-contas/arvore', params);
  }

  bootstrapPlanoContasPadrao(): Observable<PlanoContasBootstrapResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<PlanoContasBootstrapResponse>(
          this.transport.config.apiUrl('/api/financeiro/plano-contas/inicializar-padrao'),
          {}
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  createPlanoConta(payload: PlanoContasRequest): Observable<PlanoContasResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<PlanoContasResponse>(this.transport.config.apiUrl('/api/financeiro/plano-contas'), payload)
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  updatePlanoConta(id: number, payload: PlanoContasRequest): Observable<PlanoContasResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<PlanoContasResponse>(
          this.transport.config.apiUrl(`/api/financeiro/plano-contas/${id}`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  togglePlanoContaStatus(id: number, ativo: boolean): Observable<PlanoContasResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.patch<PlanoContasResponse>(
          this.transport.config.apiUrl(`/api/financeiro/plano-contas/${id}/status?ativo=${ativo}`),
          {}
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  listCentrosCusto(somenteAtivos?: boolean): Observable<CentroCustoResponse[]> {
    const params = this.transport.buildParams({ somenteAtivos });
    return this.transport.getWithOptionalParams<CentroCustoResponse[]>('/api/financeiro/centros-custo', params);
  }

  bootstrapCentrosCustoPadrao(): Observable<CentroCustoBootstrapResponse | CentroCustoResponse[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CentroCustoBootstrapResponse | CentroCustoResponse[]>(
          this.transport.config.apiUrl('/api/financeiro/centros-custo/inicializar-padrao'),
          {}
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  createCentroCusto(payload: CentroCustoRequest): Observable<CentroCustoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CentroCustoResponse>(this.transport.config.apiUrl('/api/financeiro/centros-custo'), payload)
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  updateCentroCusto(id: number, payload: CentroCustoRequest): Observable<CentroCustoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<CentroCustoResponse>(
          this.transport.config.apiUrl(`/api/financeiro/centros-custo/${id}`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  toggleCentroCustoStatus(id: number, ativo: boolean): Observable<CentroCustoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.patch<CentroCustoResponse>(
          this.transport.config.apiUrl(`/api/financeiro/centros-custo/${id}/status?ativo=${ativo}`),
          {}
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  listRegrasClassificacao(origemTipo?: string, somenteAtivas?: boolean): Observable<RegraClassificacaoResponse[]> {
    const params = this.transport.buildParams({ origemTipo, somenteAtivas });
    return this.transport.getWithOptionalParams<RegraClassificacaoResponse[]>(
      '/api/financeiro/classificacoes/regras',
      params
    );
  }

  createRegraClassificacao(payload: RegraClassificacaoRequest): Observable<RegraClassificacaoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<RegraClassificacaoResponse>(
          this.transport.config.apiUrl('/api/financeiro/classificacoes/regras'),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  updateRegraClassificacao(id: number, payload: RegraClassificacaoRequest): Observable<RegraClassificacaoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<RegraClassificacaoResponse>(
          this.transport.config.apiUrl(`/api/financeiro/classificacoes/regras/${id}`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  toggleRegraClassificacaoStatus(id: number, ativo: boolean): Observable<RegraClassificacaoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.patch<RegraClassificacaoResponse>(
          this.transport.config.apiUrl(`/api/financeiro/classificacoes/regras/${id}/status?ativo=${ativo}`),
          {}
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  getPendenciasClassificacao(
    origemTipo?: OrigemClassificacaoFinanceira | string
  ): Observable<PendenciaClassificacaoResponse> {
    const params = this.transport.buildParams({ origemTipo });
    return this.transport.getWithOptionalParams<PendenciaClassificacaoResponse>(
      '/api/financeiro/classificacoes/pendentes',
      params
    );
  }

  aplicarClassificacaoAutomatica(origemTipo?: string): Observable<ResultadoClassificacaoLote> {
    const params = this.transport.buildParams({ origemTipo });
    return this.transport.postWithOptionalParams<ResultadoClassificacaoLote>(
      '/api/financeiro/classificacoes/aplicar-automatico',
      {},
      params
    ).pipe(
      tap(() => {
        this.transport.invalidate('/api/financeiro');
        this.transport.invalidate('/api/despesas');
      })
    );
  }

  reclassificarManualmente(payload: ReclassificacaoManualRequest): Observable<unknown> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post(this.transport.config.apiUrl('/api/financeiro/classificacoes/manual'), payload)
      ),
      tap(() => {
        this.transport.invalidate('/api/financeiro');
        this.transport.invalidate('/api/despesas');
      })
    );
  }

  getConsolidacaoCompetencia(competencia?: string): Observable<ConsolidacaoCompetenciaResponse> {
    const params = this.transport.buildParams({ competencia });
    return this.transport.getWithOptionalParams<ConsolidacaoCompetenciaResponse>(
      '/api/financeiro/consolidacao/competencia',
      params
    );
  }

  recalcularConsolidacaoCompetencia(competencia?: string): Observable<ConsolidacaoCompetenciaResponse> {
    const params = this.transport.buildParams({ competencia });
    return this.transport.postWithOptionalParams<ConsolidacaoCompetenciaResponse>(
      '/api/financeiro/consolidacao/competencia/recalcular',
      {},
      params
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  financialReport(inicio: string, fim: string): Observable<RelatorioFinanceiro> {
    const params = new HttpParams().set('inicio', inicio).set('fim', fim);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<RelatorioFinanceiro>(this.transport.config.apiUrl('/api/relatorios/financeiro'), { params })
      )
    );
  }

  operationalReport(kind: 'clientes' | 'estoque' | 'funcionarios' | 'vendas' | 'fornecedores'): Observable<RelatorioOperacional> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<RelatorioOperacional>(this.transport.config.apiUrl(`/api/relatorios/${kind}`)))
    );
  }

  laborCalculation(payload: LaborCalculationRequest): Observable<FinancialCalculationResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<FinancialCalculationResponse>(
          this.transport.config.apiUrl('/api/financeiro/calculos/trabalhista'),
          payload
        )
      )
    );
  }

  taxCalculation(payload: TaxCalculationRequest): Observable<FinancialCalculationResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<FinancialCalculationResponse>(
          this.transport.config.apiUrl('/api/financeiro/calculos/tributario'),
          payload
        )
      )
    );
  }

  admCalcCalculation(payload: AdmCalcRequest): Observable<FinancialCalculationResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<FinancialCalculationResponse>(
          this.transport.config.apiUrl('/api/financeiro/calculos/admcalc'),
          payload
        )
      )
    );
  }

  pricingCalculation(payload: PricingCalculationRequest): Observable<PricingCalculationResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<PricingCalculationResponse>(
          this.transport.config.apiUrl('/api/financeiro/precificacao'),
          payload
        )
      )
    );
  }

  // --- Lote 2: DRE Gerencial ---

  getDreGerencial(query: DreQueryParams = {}): Observable<DreGerencialResponse> {
    const params = this.buildDreParams(query);
    return this.transport.getWithOptionalParams<DreGerencialResponse>('/api/financeiro/dre', params);
  }

  getDreLancamentos(
    query: DreQueryParams & {
      numeroLinha?: number | null;
      codigoLinha?: string | null;
      grupoDre?: string | null;
      planoContaId?: number | null;
    } = {}
  ): Observable<DreDrillDownResponse> {
    const params = this.buildDreParams({
      ...query,
      numeroLinha: query.numeroLinha !== undefined && query.numeroLinha !== null ? String(query.numeroLinha) : undefined,
      codigoLinha: query.codigoLinha ?? undefined,
      grupoDre: query.grupoDre ?? undefined,
      planoContaId: query.planoContaId !== undefined && query.planoContaId !== null ? String(query.planoContaId) : undefined
    });
    return this.transport.getWithOptionalParams<DreDrillDownResponse>('/api/financeiro/dre/lancamentos', params);
  }

  getDreEvolucao(query: {
    competenciaInicio?: string;
    competenciaFim?: string;
    meses?: number;
    centroCustoId?: number | null;
    filialFiltroId?: number | null;
    consolidarFiliais?: boolean;
  } = {}): Observable<DreEvolucaoResponse> {
    const params = this.transport.buildParams({
      competenciaInicio: query.competenciaInicio,
      competenciaFim: query.competenciaFim,
      meses: query.meses !== undefined ? String(query.meses) : undefined,
      centroCustoId: query.centroCustoId !== undefined && query.centroCustoId !== null ? String(query.centroCustoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais
    });
    return this.transport.getWithOptionalParams<DreEvolucaoResponse>('/api/financeiro/dre/evolucao', params);
  }

  getDreComparativoFiliais(query: DreQueryParams = {}): Observable<DreComparativoFiliaisResponse> {
    const params = this.buildDreParams(query);
    return this.transport.getWithOptionalParams<DreComparativoFiliaisResponse>(
      '/api/financeiro/dre/comparativo-filiais',
      params
    );
  }

  exportarDreCsv(query: DreQueryParams = {}): Observable<string> {
    let params = this.buildDreParams(query) ?? new HttpParams();
    params = params.set('formato', 'CSV');
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl('/api/financeiro/dre/exportar'), {
          params,
          responseType: 'text'
        })
      )
    );
  }

  exportarDreJson(query: DreQueryParams = {}): Observable<DreGerencialResponse> {
    let params = this.buildDreParams(query) ?? new HttpParams();
    params = params.set('formato', 'JSON');
    return this.transport.getWithOptionalParams<DreGerencialResponse>('/api/financeiro/dre/exportar', params);
  }

  // --- Lote 3: Fluxo de Caixa & Conciliação ---

  getFluxoCaixaPainel(query: FluxoCaixaQueryParams = {}): Observable<FluxoCaixaPainelResponse> {
    const params = this.buildFluxoCaixaParams(query);
    return this.transport.getWithOptionalParams<FluxoCaixaPainelResponse>('/api/financeiro/fluxo-caixa', params);
  }

  simularFluxoCaixa(
    payload: FluxoCaixaSimulacaoRequest,
    query: FluxoCaixaQueryParams = {}
  ): Observable<FluxoCaixaCenarioProjecao[]> {
    const params = this.buildFluxoCaixaParams(query);
    return this.transport.postWithOptionalParams<FluxoCaixaCenarioProjecao[]>(
      '/api/financeiro/fluxo-caixa/simular',
      payload,
      params
    );
  }

  listContasFinanceiras(consolidarFiliais = false): Observable<ContaFinanceiraResponse[]> {
    const params = this.transport.buildParams({
      consolidarFiliais: consolidarFiliais ? true : undefined
    });
    return this.transport.getWithOptionalParams<ContaFinanceiraResponse[]>('/api/financeiro/fluxo-caixa/contas', params);
  }

  bootstrapContasFinanceiras(): Observable<ContaFinanceiraResponse[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ContaFinanceiraResponse[]>(
          this.transport.config.apiUrl('/api/financeiro/fluxo-caixa/contas/bootstrap'),
          {}
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  createContaFinanceira(payload: ContaFinanceiraRequest): Observable<ContaFinanceiraResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ContaFinanceiraResponse>(
          this.transport.config.apiUrl('/api/financeiro/fluxo-caixa/contas'),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  updateContaFinanceira(id: number, payload: ContaFinanceiraRequest): Observable<ContaFinanceiraResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<ContaFinanceiraResponse>(
          this.transport.config.apiUrl(`/api/financeiro/fluxo-caixa/contas/${id}`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  gerarParcelasFluxoCaixa(
    payload: GerarParcelasRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<FluxoCaixaPrevistoItem[]> {
    return this.transport.postWithIdempotency<FluxoCaixaPrevistoItem[]>(
      '/api/financeiro/fluxo-caixa/parcelas/gerar',
      payload,
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  baixarContaReceber(
    id: number,
    payload: BaixaTituloFinanceiroRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<MovimentacaoFinanceiraResponse> {
    return this.transport.postWithIdempotency<MovimentacaoFinanceiraResponse>(
      `/api/financeiro/fluxo-caixa/contas-receber/${id}/baixar`,
      payload,
      idempotencyKey
    ).pipe(
      tap(() => {
        this.transport.invalidate('/api/financeiro');
        this.transport.invalidate('/api/despesas');
      })
    );
  }

  baixarContaPagar(
    id: number,
    payload: BaixaTituloFinanceiroRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<MovimentacaoFinanceiraResponse> {
    return this.transport.postWithIdempotency<MovimentacaoFinanceiraResponse>(
      `/api/financeiro/fluxo-caixa/contas-pagar/${id}/baixar`,
      payload,
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  transferirEntreContas(
    payload: TransferenciaInternaRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<MovimentacaoFinanceiraResponse[]> {
    return this.transport.postWithIdempotency<MovimentacaoFinanceiraResponse[]>(
      '/api/financeiro/fluxo-caixa/transferencias',
      payload,
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  estornarMovimentacaoFinanceira(
    id: number,
    payload: EstornoMovimentacaoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<MovimentacaoFinanceiraResponse> {
    return this.transport.postWithIdempotency<MovimentacaoFinanceiraResponse>(
      `/api/financeiro/fluxo-caixa/movimentacoes/${id}/estornar`,
      payload,
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  getConciliacaoFinanceira(contaFinanceiraId?: number | null): Observable<ConciliacaoResumoResponse> {
    const params = this.transport.buildParams({
      contaFinanceiraId:
        contaFinanceiraId !== undefined && contaFinanceiraId !== null ? String(contaFinanceiraId) : undefined
    });
    return this.transport.getWithOptionalParams<ConciliacaoResumoResponse>(
      '/api/financeiro/fluxo-caixa/conciliacao',
      params
    );
  }

  importarExtratoConciliacao(
    payload: ImportacaoExtratoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<ConciliacaoResumoResponse> {
    return this.transport.postWithIdempotency<ConciliacaoResumoResponse>(
      '/api/financeiro/fluxo-caixa/conciliacao/importar',
      payload,
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro')));
  }

  conciliarManualmente(payload: ConciliacaoManualRequest): Observable<ConciliacaoItemResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ConciliacaoItemResponse>(
          this.transport.config.apiUrl('/api/financeiro/fluxo-caixa/conciliacao/conciliar'),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  // --- Lote 4: Inteligência Administrativa ---

  getIndicadoresPainel(query: IndicadoresQueryParams = {}): Observable<PainelInteligenciaAdministrativaResponse> {
    const params = this.transport.buildParams({
      competencia: query.competencia,
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      filialId: query.filialId !== undefined && query.filialId !== null ? String(query.filialId) : undefined,
      consolidarFiliais: query.consolidarFiliais
    });
    return this.transport.getWithOptionalParams<PainelInteligenciaAdministrativaResponse>(
      '/api/financeiro/indicadores',
      params
    );
  }

  getIndicadoresParametros(): Observable<ParametroInteligenciaAdministrativa> {
    return this.transport.getWithOptionalParams<ParametroInteligenciaAdministrativa>(
      '/api/financeiro/indicadores/parametros'
    );
  }

  salvarIndicadoresParametros(
    payload: ParametroInteligenciaAdministrativa
  ): Observable<ParametroInteligenciaAdministrativa> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<ParametroInteligenciaAdministrativa>(
          this.transport.config.apiUrl('/api/financeiro/indicadores/parametros'),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  getBalancoPatrimonialGerencial(competencia?: string): Observable<BalancoPatrimonialGerencialResponse> {
    const params = this.transport.buildParams({ competencia });
    return this.transport.getWithOptionalParams<BalancoPatrimonialGerencialResponse>(
      '/api/financeiro/indicadores/balanco-patrimonial',
      params
    );
  }

  salvarBalancoPatrimonialGerencial(
    payload: BalancoPatrimonialGerencialRequest
  ): Observable<BalancoPatrimonialGerencialResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<BalancoPatrimonialGerencialResponse>(
          this.transport.config.apiUrl('/api/financeiro/indicadores/balanco-patrimonial'),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro'))
    );
  }

  simularPrecificacaoInteligente(
    payload: SimulacaoPrecificacaoRequest
  ): Observable<SimulacaoPrecificacaoResponse> {
    return this.transport.postWithOptionalParams<SimulacaoPrecificacaoResponse>(
      '/api/financeiro/indicadores/precificacao/simular',
      payload
    );
  }

  aplicarPrecoProdutoAutorizado(payload: AplicarPrecoProdutoRequest): Observable<Produto> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<Produto>(
          this.transport.config.apiUrl('/api/financeiro/indicadores/precificacao/aplicar-preco'),
          payload
        )
      ),
      tap(() => {
        this.transport.invalidate('/api/produtos');
        this.transport.invalidate('/api/financeiro');
      })
    );
  }

  simularInvestimentoIndicadores(
    payload: SimulacaoInvestimentoRequest,
    competencia?: string
  ): Observable<InvestimentosRetornoPainel> {
    const params = this.transport.buildParams({ competencia });
    return this.transport.postWithOptionalParams<InvestimentosRetornoPainel>(
      '/api/financeiro/indicadores/investimentos/simular',
      payload,
      params
    );
  }

  // --- Sublote 5.1: Orçamento Empresarial ---

  getOrcamentoOpcoes(anoReferencia?: number): Observable<OrcamentoOpcoesResponse> {
    const params = this.transport.buildParams({
      anoReferencia: anoReferencia !== undefined ? String(anoReferencia) : undefined
    });
    return this.transport.getWithOptionalParams<OrcamentoOpcoesResponse>('/api/financeiro/orcamentos/opcoes', params);
  }

  listarOrcamentos(query: {
    anoReferencia?: number | null;
    periodicidade?: TipoPeriodicidadeOrcamento | null;
    status?: StatusVersaoOrcamento | null;
    filialFiltroId?: number | null;
    somenteAtivos?: boolean;
  } = {}): Observable<OrcamentoResumo[]> {
    const params = this.transport.buildParams({
      anoReferencia: query.anoReferencia !== undefined && query.anoReferencia !== null ? String(query.anoReferencia) : undefined,
      periodicidade: query.periodicidade ?? undefined,
      status: query.status ?? undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      somenteAtivos: query.somenteAtivos
    });
    return this.transport.getWithOptionalParams<OrcamentoResumo[]>('/api/financeiro/orcamentos', params);
  }

  getOrcamentoDashboard(query: {
    orcamentoId?: number | null;
    anoReferencia?: number | null;
    periodicidade?: TipoPeriodicidadeOrcamento | null;
    filialFiltroId?: number | null;
    consolidarFiliais?: boolean;
    centroCustoFiltroId?: number | null;
  } = {}): Observable<OrcamentoDashboardResponse> {
    const params = this.transport.buildParams({
      orcamentoId: query.orcamentoId !== undefined && query.orcamentoId !== null ? String(query.orcamentoId) : undefined,
      anoReferencia: query.anoReferencia !== undefined && query.anoReferencia !== null ? String(query.anoReferencia) : undefined,
      periodicidade: query.periodicidade ?? undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.getWithOptionalParams<OrcamentoDashboardResponse>(
      '/api/financeiro/orcamentos/dashboard',
      params
    );
  }

  getOrcamentoDetalhe(id: number, versaoId?: number | null): Observable<OrcamentoDetalheResponse> {
    const params = this.transport.buildParams({
      versaoId: versaoId !== undefined && versaoId !== null ? String(versaoId) : undefined
    });
    return this.transport.getWithOptionalParams<OrcamentoDetalheResponse>(`/api/financeiro/orcamentos/${id}`, params);
  }

  criarOrcamento(payload: CriarOrcamentoRequest): Observable<OrcamentoDetalheResponse> {
    const idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey();
    return this.transport.postWithIdempotency<OrcamentoDetalheResponse>(
      '/api/financeiro/orcamentos',
      { ...payload, idempotencyKey },
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro/orcamentos')));
  }

  atualizarItensOrcamento(
    orcamentoId: number,
    versaoId: number,
    payload: AtualizarItensOrcamentoRequest
  ): Observable<OrcamentoDetalheResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<OrcamentoDetalheResponse>(
          this.transport.config.apiUrl(`/api/financeiro/orcamentos/${orcamentoId}/versoes/${versaoId}/itens`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro/orcamentos'))
    );
  }

  gerarBaseHistoricaOrcamento(
    orcamentoId: number,
    versaoId: number,
    payload: GerarBaseOrcamentoRequest
  ): Observable<OrcamentoDetalheResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<OrcamentoDetalheResponse>(
          this.transport.config.apiUrl(
            `/api/financeiro/orcamentos/${orcamentoId}/versoes/${versaoId}/gerar-base-historica`
          ),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro/orcamentos'))
    );
  }

  transicionarVersaoOrcamento(
    orcamentoId: number,
    versaoId: number,
    payload: TransicaoOrcamentoRequest
  ): Observable<OrcamentoDetalheResponse> {
    const idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey();
    return this.transport.postWithIdempotency<OrcamentoDetalheResponse>(
      `/api/financeiro/orcamentos/${orcamentoId}/versoes/${versaoId}/transicao`,
      { ...payload, idempotencyKey },
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro/orcamentos')));
  }

  criarNovaVersaoOrcamento(
    orcamentoId: number,
    payload: CriarNovaVersaoOrcamentoRequest = {}
  ): Observable<OrcamentoDetalheResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<OrcamentoDetalheResponse>(
          this.transport.config.apiUrl(`/api/financeiro/orcamentos/${orcamentoId}/nova-versao`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro/orcamentos'))
    );
  }

  getOrcamentoComparativo(
    orcamentoId: number,
    query: {
      versaoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    } = {}
  ): Observable<OrcamentoComparativoResponse> {
    const params = this.transport.buildParams({
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.getWithOptionalParams<OrcamentoComparativoResponse>(
      `/api/financeiro/orcamentos/${orcamentoId}/comparativo`,
      params
    );
  }

  exportarOrcamento(
    orcamentoId: number,
    formato: 'CSV' | 'JSON',
    query: {
      versaoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    } = {}
  ): Observable<string> {
    const params = this.transport.buildParams({
      formato,
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(
          this.transport.config.apiUrl(`/api/financeiro/orcamentos/${orcamentoId}/exportar`),
          { params, responseType: 'text' }
        )
      )
    );
  }

  // --- Sublote 5.2: Forecast ---

  getForecastOpcoes(anoExercicio?: number | null): Observable<ForecastOpcoesResponse> {
    const params = this.transport.buildParams({
      anoExercicio: anoExercicio !== undefined && anoExercicio !== null ? String(anoExercicio) : undefined
    });
    return this.transport.getWithOptionalParams<ForecastOpcoesResponse>('/api/financeiro/forecast/opcoes', params);
  }

  listarForecasts(query: {
    anoExercicio?: number | null;
    tipoCenario?: TipoCenarioForecast | null;
    status?: StatusVersaoForecast | null;
    filialFiltroId?: number | null;
    somenteAtivos?: boolean;
  } = {}): Observable<ForecastResumo[]> {
    const params = this.transport.buildParams({
      anoExercicio: query.anoExercicio !== undefined && query.anoExercicio !== null ? String(query.anoExercicio) : undefined,
      tipoCenario: query.tipoCenario ?? undefined,
      status: query.status ?? undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      somenteAtivos: query.somenteAtivos
    });
    return this.transport.getWithOptionalParams<ForecastResumo[]>('/api/financeiro/forecast', params);
  }

  getForecastDetalhe(
    id: number,
    query: {
      versaoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    } = {}
  ): Observable<ForecastDetalheResponse> {
    const params = this.transport.buildParams({
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.getWithOptionalParams<ForecastDetalheResponse>(`/api/financeiro/forecast/${id}`, params);
  }

  simularForecastPrevia(payload: CalcularForecastPreviaRequest): Observable<ForecastProjecaoCalculada> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ForecastProjecaoCalculada>(
          this.transport.config.apiUrl('/api/financeiro/forecast/simular-previa'),
          payload
        )
      )
    );
  }

  criarForecast(payload: CriarForecastRequest): Observable<ForecastDetalheResponse> {
    const idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey();
    return this.transport.postWithIdempotency<ForecastDetalheResponse>(
      '/api/financeiro/forecast',
      { ...payload, idempotencyKey },
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro/forecast')));
  }

  atualizarPremissasForecast(
    forecastId: number,
    versaoId: number,
    payload: AtualizarPremissasForecastRequest
  ): Observable<ForecastDetalheResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<ForecastDetalheResponse>(
          this.transport.config.apiUrl(`/api/financeiro/forecast/${forecastId}/versoes/${versaoId}/premissas`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro/forecast'))
    );
  }

  recalcularForecast(
    forecastId: number,
    versaoId: number,
    payload: { version: number; justificativa?: string }
  ): Observable<ForecastDetalheResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ForecastDetalheResponse>(
          this.transport.config.apiUrl(`/api/financeiro/forecast/${forecastId}/versoes/${versaoId}/recalcular`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro/forecast'))
    );
  }

  publicarVersaoForecast(
    forecastId: number,
    versaoId: number,
    payload: PublicarForecastRequest
  ): Observable<ForecastDetalheResponse> {
    const idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey();
    return this.transport.postWithIdempotency<ForecastDetalheResponse>(
      `/api/financeiro/forecast/${forecastId}/versoes/${versaoId}/publicar`,
      { ...payload, idempotencyKey },
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro/forecast')));
  }

  arquivarVersaoForecast(
    forecastId: number,
    versaoId: number,
    payload: ArquivarForecastRequest
  ): Observable<ForecastDetalheResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ForecastDetalheResponse>(
          this.transport.config.apiUrl(`/api/financeiro/forecast/${forecastId}/versoes/${versaoId}/arquivar`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/financeiro/forecast'))
    );
  }

  criarNovaVersaoForecast(
    forecastId: number,
    payload: CriarNovaVersaoForecastRequest = {}
  ): Observable<ForecastDetalheResponse> {
    const idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey();
    return this.transport.postWithIdempotency<ForecastDetalheResponse>(
      `/api/financeiro/forecast/${forecastId}/nova-versao`,
      { ...payload, idempotencyKey },
      idempotencyKey
    ).pipe(tap(() => this.transport.invalidate('/api/financeiro/forecast')));
  }

  getForecastComparativoCenarios(
    forecastId: number,
    query: {
      versaoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    } = {}
  ): Observable<ForecastComparativoCenariosResponse> {
    const params = this.transport.buildParams({
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.getWithOptionalParams<ForecastComparativoCenariosResponse>(
      `/api/financeiro/forecast/${forecastId}/comparativo-cenarios`,
      params
    );
  }

  getForecastComparativoExercicio(
    forecastId: number,
    query: {
      versaoId?: number | null;
      orcamentoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    } = {}
  ): Observable<ForecastComparativoExercicioResponse> {
    const params = this.transport.buildParams({
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      orcamentoId: query.orcamentoId !== undefined && query.orcamentoId !== null ? String(query.orcamentoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.getWithOptionalParams<ForecastComparativoExercicioResponse>(
      `/api/financeiro/forecast/${forecastId}/comparativo-exercicio`,
      params
    );
  }

  getForecastAcuracia(
    forecastId: number,
    query: { versaoId?: number | null; linhaDre?: number | null } = {}
  ): Observable<ForecastAcuraciaResponse> {
    const params = this.transport.buildParams({
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      linhaDre: query.linhaDre !== undefined && query.linhaDre !== null ? String(query.linhaDre) : undefined
    });
    return this.transport.getWithOptionalParams<ForecastAcuraciaResponse>(
      `/api/financeiro/forecast/${forecastId}/acuracia`,
      params
    );
  }

  exportarForecast(
    forecastId: number,
    formato: 'CSV' | 'JSON',
    query: {
      versaoId?: number | null;
      filialFiltroId?: number | null;
      consolidarFiliais?: boolean;
      centroCustoFiltroId?: number | null;
    } = {}
  ): Observable<string> {
    const params = this.transport.buildParams({
      formato,
      versaoId: query.versaoId !== undefined && query.versaoId !== null ? String(query.versaoId) : undefined,
      filialFiltroId: query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      centroCustoFiltroId: query.centroCustoFiltroId !== undefined && query.centroCustoFiltroId !== null ? String(query.centroCustoFiltroId) : undefined
    });
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`/api/financeiro/forecast/${forecastId}/exportar`), {
          params,
          responseType: 'text'
        })
      )
    );
  }

  private buildFluxoCaixaParams(query: FluxoCaixaQueryParams): HttpParams | undefined {
    return this.transport.buildParams({
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      contaFinanceiraId:
        query.contaFinanceiraId !== undefined && query.contaFinanceiraId !== null
          ? String(query.contaFinanceiraId)
          : undefined,
      centroCustoId:
        query.centroCustoId !== undefined && query.centroCustoId !== null ? String(query.centroCustoId) : undefined,
      filialFiltroId:
        query.filialFiltroId !== undefined && query.filialFiltroId !== null
          ? String(query.filialFiltroId)
          : undefined,
      consolidarFiliais: query.consolidarFiliais
    });
  }

  private buildDreParams(
    query: DreQueryParams & {
      numeroLinha?: string | number | null;
      codigoLinha?: string | null;
      grupoDre?: string | null;
      planoContaId?: string | number | null;
    }
  ): HttpParams | undefined {
    return this.transport.buildParams({
      tipoPeriodo: query.tipoPeriodo,
      competencia: query.competencia,
      ano: query.ano !== undefined && query.ano !== null ? String(query.ano) : undefined,
      trimestre: query.trimestre !== undefined && query.trimestre !== null ? String(query.trimestre) : undefined,
      semestre: query.semestre !== undefined && query.semestre !== null ? String(query.semestre) : undefined,
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      compararPeriodoAnterior: query.compararPeriodoAnterior,
      competenciaComparacao: query.competenciaComparacao,
      comparacaoInicio: query.comparacaoInicio,
      comparacaoFim: query.comparacaoFim,
      centroCustoId:
        query.centroCustoId !== undefined && query.centroCustoId !== null ? String(query.centroCustoId) : undefined,
      filialFiltroId:
        query.filialFiltroId !== undefined && query.filialFiltroId !== null ? String(query.filialFiltroId) : undefined,
      consolidarFiliais: query.consolidarFiliais,
      numeroLinha: query.numeroLinha !== undefined && query.numeroLinha !== null ? String(query.numeroLinha) : undefined,
      codigoLinha: query.codigoLinha !== undefined && query.codigoLinha !== null ? String(query.codigoLinha) : undefined,
      grupoDre: query.grupoDre !== undefined && query.grupoDre !== null ? String(query.grupoDre) : undefined,
      planoContaId:
        query.planoContaId !== undefined && query.planoContaId !== null ? String(query.planoContaId) : undefined
    });
  }
}
