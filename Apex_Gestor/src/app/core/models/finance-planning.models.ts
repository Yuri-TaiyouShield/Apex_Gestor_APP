import {
  CentroCustoResponse,
  ClassificacaoCusto,
  FluxoCaixaCenarioProjecao,
  GrupoDreGerencial,
  NaturezaContaGerencial,
  ParametroInteligenciaAdministrativa,
  PlanoContasResponse,
  StatusConfiabilidadeIndicador,
  TipoContaGerencial
} from './finance-core.models';

// ============================================================================
// Sublote 5.1 - Orcamento Empresarial (Contratos Java x TypeScript)
// ============================================================================

export type TipoPeriodicidadeOrcamento = 'MENSAL' | 'TRIMESTRAL' | 'ANUAL';

export type StatusVersaoOrcamento = 'RASCUNHO' | 'SUBMETIDO' | 'APROVADO' | 'REJEITADO' | 'ARQUIVADO';

export type AcaoOrcamentoAprovacao = 'SUBMETIDO' | 'APROVADO' | 'REJEITADO' | 'REABERTO' | 'ARQUIVADO';

export interface OrcamentoItemInput {
  planoContaId: number;
  centroCustoId?: number | null;
  filialAlocacaoId?: number | null;
  competenciaAnoMes: string;
  valorOrcado: number;
  observacao?: string | null;
}

export interface CriarOrcamentoRequest {
  codigo: string;
  nome: string;
  descricao?: string | null;
  periodicidade: TipoPeriodicidadeOrcamento;
  anoReferencia: number;
  periodoReferencia?: number | null;
  escopoMultifilial: boolean;
  centroCustoPadraoId?: number | null;
  preencherBaseHistorica: boolean;
  percentualAjusteBaseHistorica?: number | null;
  itens?: OrcamentoItemInput[];
  idempotencyKey?: string;
}

export interface AtualizarItensOrcamentoRequest {
  version: number;
  itens: OrcamentoItemInput[];
  justificativaRevisao?: string | null;
}

export interface GerarBaseOrcamentoRequest {
  version: number;
  anoHistoricoReferencia?: number | null;
  percentualAjuste?: number | null;
  substituirItensExistentes: boolean;
}

export interface TransicaoOrcamentoRequest {
  acao: AcaoOrcamentoAprovacao;
  version: number;
  parecer?: string | null;
  idempotencyKey?: string;
}

export interface CriarNovaVersaoOrcamentoRequest {
  versaoOrigemId?: number | null;
  rotuloVersao?: string | null;
  justificativaRevisao?: string | null;
}

export interface OrcamentoFilialOpcao {
  idFilial: number;
  codigo: string;
  nome: string;
}

export interface OrcamentoOpcoesResponse {
  filiais: OrcamentoFilialOpcao[];
  planoContas: PlanoContasResponse[];
  centrosCusto: CentroCustoResponse[];
  parametrosInteligencia: ParametroInteligenciaAdministrativa;
  alcadaGerenteMaximo?: number | null;
  exigirAprovadorDistinto: boolean;
  permitirExcecaoUnipessoal: boolean;
  autoaprovacaoPermitidaParaUsuarioAtual: boolean;
  competenciasEncerradas: string[];
}

export interface OrcamentoItemDetalhe {
  idOrcamentoItem: number;
  planoContaId: number;
  contaPaiId?: number | null;
  planoContaCodigo: string;
  planoContaNome: string;
  tipoConta?: TipoContaGerencial | null;
  natureza?: NaturezaContaGerencial | null;
  classificacaoCusto?: ClassificacaoCusto | null;
  grupoDre?: GrupoDreGerencial | null;
  centroCustoId?: number | null;
  centroCustoCodigo?: string | null;
  centroCustoNome?: string | null;
  filialAlocacaoId?: number | null;
  filialAlocacaoNome?: string | null;
  competenciaAnoMes: string;
  competenciaEncerrada: boolean;
  valorOrcado: number;
  observacao?: string | null;
  version: number;
}

export interface OrcamentoAprovacaoHistorico {
  idOrcamentoAprovacao: number;
  orcamentoVersaoId: number;
  acao: AcaoOrcamentoAprovacao;
  statusAnterior: StatusVersaoOrcamento;
  statusNovo: StatusVersaoOrcamento;
  usuarioId?: number | null;
  usuarioLogin: string;
  papelUsuario?: string | null;
  parecer?: string | null;
  autoaprovacaoUnipessoal: boolean;
  snapshotHash?: string | null;
  criadoEm: string;
}

export interface OrcamentoVersaoResumo {
  idOrcamentoVersao: number;
  numeroVersao: number;
  versaoOrigemId?: number | null;
  rotuloVersao: string;
  status: StatusVersaoOrcamento;
  vigente: boolean;
  justificativaRevisao?: string | null;
  totalReceitasOrcadas: number;
  totalDeducoesOrcadas: number;
  totalCmvOrcado: number;
  totalDespesasOrcadas: number;
  totalInvestimentosOrcados: number;
  resultadoLiquidoOrcado: number;
  margemLiquidaOrcadaPct: number;
  snapshotHash?: string | null;
  submetidoPorUsuarioId?: number | null;
  submetidoPor?: string | null;
  submetidoEm?: string | null;
  aprovadoPorUsuarioId?: number | null;
  aprovadoPor?: string | null;
  aprovadoEm?: string | null;
  criadoPor?: string | null;
  criadoEm: string;
  version: number;
}

export interface OrcamentoResumo {
  idOrcamento: number;
  empresaId: number;
  filialId: number;
  filialNome: string;
  codigo: string;
  nome: string;
  descricao?: string | null;
  periodicidade: TipoPeriodicidadeOrcamento;
  anoReferencia: number;
  mesInicio: number;
  mesFim: number;
  dataInicio: string;
  dataFim: string;
  escopoMultifilial: boolean;
  centroCustoPadraoId?: number | null;
  centroCustoPadraoNome?: string | null;
  versaoVigenteId?: number | null;
  versaoVigenteNumero?: number | null;
  statusVigente?: StatusVersaoOrcamento | null;
  totalVersoes: number;
  totalReceitasOrcadas: number;
  totalDespesasOrcadas: number;
  resultadoLiquidoOrcado: number;
  periodoEncerrado: boolean;
  ativo: boolean;
  criadoPor?: string | null;
  criadoEm: string;
  version: number;
}

export interface OrcamentoDetalheResponse {
  orcamento: OrcamentoResumo;
  versaoSelecionada: OrcamentoVersaoResumo;
  versoes: OrcamentoVersaoResumo[];
  itens: OrcamentoItemDetalhe[];
  historicoAprovacoes: OrcamentoAprovacaoHistorico[];
  podeEditarItens: boolean;
  podeSubmeter: boolean;
  podeAprovar: boolean;
  podeReabrir: boolean;
  podeCriarNovaVersao: boolean;
  bloqueioSodMesmoUsuario: boolean;
  motivoBloqueioEdicaoOuSod?: string | null;
}

export interface OrcamentoIndicadoresExecucao {
  receitaBrutaOrcada: number;
  receitaBrutaRealizada: number;
  receitaLiquidaOrcada: number;
  receitaLiquidaRealizada: number;
  deducoesOrcadas: number;
  deducoesRealizadas: number;
  cmvOrcado: number;
  cmvRealizado: number;
  lucroBrutoOrcado: number;
  lucroBrutoRealizado: number;
  despesaOrcada: number;
  despesaRealizada: number;
  lucroOrcado: number;
  lucroRealizado: number;
  margemOrcadaPercentual: number;
  margemRealizadaPercentual: number;
  investimentoOrcado: number;
  desvioAbsolutoReceita: number;
  desvioPercentualReceita: number;
  desvioAbsolutoDespesa: number;
  desvioPercentualDespesa: number;
  desvioAbsolutoLucro: number;
  desvioPercentualLucro: number;
  saldoOrcamentarioReceita: number;
  saldoOrcamentarioDespesa: number;
  saldoOrcamentarioLucro: number;
  percentualExecucaoReceita: number;
  percentualExecucaoDespesa: number;
  percentualExecucaoGeral: number;
  valorComprometidoEmAberto: number;
  valorComprometidoTotal: number;
  percentualComprometimentoOrcamento: number;
  receitaProjetadaEncerramento: number;
  despesaProjetadaEncerramento: number;
  lucroProjetadoEncerramento: number;
  margemProjetadaPercentual: number;
  classificacaoDesvioReceita: 'FAVORAVEL' | 'DESFAVORAVEL' | 'NO_ALVO' | string;
  classificacaoDesvioDespesa: 'FAVORAVEL' | 'DESFAVORAVEL' | 'NO_ALVO' | string;
  classificacaoDesvioLucro: 'FAVORAVEL' | 'DESFAVORAVEL' | 'NO_ALVO' | string;
  lancamentosSemClassificacao: number;
  valorSemClassificacao: number;
  premissaProjecao: string;
}

export interface OrcamentoComparativoLinha {
  planoContaId: number;
  contaPaiId?: number | null;
  codigo: string;
  nome: string;
  tipoConta?: TipoContaGerencial | null;
  natureza?: NaturezaContaGerencial | null;
  classificacaoCusto?: ClassificacaoCusto | null;
  grupoDre?: GrupoDreGerencial | null;
  sintetica: boolean;
  valorOrcado: number;
  valorRealizado: number;
  valorComprometidoEmAberto: number;
  valorComprometidoTotal: number;
  valorProjetado: number;
  desvioAbsoluto: number;
  desvioPercentual: number;
  saldoOrcamentario: number;
  percentualExecucao: number;
  percentualComprometimento: number;
  classificacaoDesvio: 'FAVORAVEL' | 'DESFAVORAVEL' | 'NO_ALVO' | string;
  statusSemaforo: 'VERDE' | 'AMARELO' | 'VERMELHO' | 'NEUTRO' | string;
  filhas: OrcamentoComparativoLinha[];
}

export interface OrcamentoSerieMensal {
  competenciaAnoMes: string;
  rotuloMes: string;
  competenciaEncerrada: boolean;
  receitaOrcada: number;
  receitaRealizada: number;
  despesaOrcada: number;
  despesaRealizada: number;
  despesaComprometida: number;
  lucroOrcado: number;
  lucroRealizado: number;
  lucroProjetado: number;
}

export interface OrcamentoDimensaoResumo {
  referenciaId?: number | null;
  codigo: string;
  nome: string;
  tipoInterpretacao: string;
  valorOrcado: number;
  valorRealizado: number;
  valorComprometidoTotal: number;
  valorProjetado: number;
  desvioAbsoluto: number;
  desvioPercentual: number;
  saldoOrcamentario: number;
  percentualExecucao: number;
  classificacaoDesvio: string;
}

export interface OrcamentoComparativoResponse {
  orcamentoId: number;
  versaoId: number;
  numeroVersao: number;
  rotuloVersao: string;
  statusVersao: StatusVersaoOrcamento;
  codigoOrcamento: string;
  nomeOrcamento: string;
  periodicidade: TipoPeriodicidadeOrcamento;
  dataInicio: string;
  dataFim: string;
  empresaId: number;
  filialFiltroId?: number | null;
  consolidadoEmpresa: boolean;
  centroCustoFiltroId?: number | null;
  indicadores: OrcamentoIndicadoresExecucao;
  linhasHierarquicas: OrcamentoComparativoLinha[];
  porGrupoDre: OrcamentoDimensaoResumo[];
  porCentroCusto: OrcamentoDimensaoResumo[];
  porFilial: OrcamentoDimensaoResumo[];
  serieMensal: OrcamentoSerieMensal[];
  alertasClassificacao: string[];
}

export interface OrcamentoDashboardResponse {
  orcamentoDestaque?: OrcamentoResumo | null;
  indicadores?: OrcamentoIndicadoresExecucao | null;
  evolucaoMensal: OrcamentoSerieMensal[];
  porGrupoDre: OrcamentoDimensaoResumo[];
  porCentroCusto: OrcamentoDimensaoResumo[];
  porFilial: OrcamentoDimensaoResumo[];
  topDesviosFavoraveis: OrcamentoComparativoLinha[];
  topDesviosDesfavoraveis: OrcamentoComparativoLinha[];
  orcamentosDisponiveis: OrcamentoResumo[];
  semOrcamentoNoFiltro: boolean;
  mensagemStatus: string;
  alertas: string[];
}





// ==================== LOTE 5.2 — PLANEJAMENTO FINANCEIRO E MOTOR DE FORECAST ====================

export type MetodoForecast =
  | 'MEDIA_HISTORICA'
  | 'MEDIA_MOVEL'
  | 'TENDENCIA_LINEAR'
  | 'SAZONALIDADE'
  | 'CRESCIMENTO_PARAMETRIZADO'
  | 'ORCAMENTO_APROVADO'
  | 'AJUSTE_MANUAL';

export type TipoCenarioForecast = 'REALISTA' | 'OTIMISTA' | 'PESSIMISTA' | 'PERSONALIZADO';
export type StatusVersaoForecast = 'RASCUNHO' | 'PUBLICADO' | 'ARQUIVADO';
export type ModoCrescimentoForecast = 'MENSAL' | 'ANUAL_YOY';

export interface MetodoForecastOpcao {
  codigo: MetodoForecast;
  nome: string;
  descricao: string;
  minimoMesesHistorico: number;
  requerOrcamentoAprovado: boolean;
}

export interface TipoCenarioForecastOpcao {
  codigo: TipoCenarioForecast;
  nome: string;
  descricao: string;
}

export interface ForecastPremissasCenarioInput {
  variacaoReceitaPct?: number | null;
  variacaoCmvPct?: number | null;
  variacaoDespesasPct?: number | null;
  variacaoDespesaPessoalPct?: number | null;
  inflacaoReajustePct?: number | null;
  variacaoPrecoPct?: number | null;
  percentualRealizacaoRecebiveis?: number | null;
  percentualRecuperacaoVencidos?: number | null;
  percentualContingenciaSaidas?: number | null;
  deltaPmrDias?: number | null;
  deltaPmeDias?: number | null;
  deltaPmpDias?: number | null;
  pmrFallbackDias?: number | null;
  pmeFallbackDias?: number | null;
  pmpFallbackDias?: number | null;
  fatoresSazonalidadePorMes?: Record<number, number>;
}

export interface ForecastRegraLinhaInput {
  numeroLinhaDre?: number | null;
  planoContaId?: number | null;
  centroCustoId?: number | null;
  metodo: MetodoForecast;
  janelaMediaMovel?: number | null;
  taxaCrescimentoPct?: number | null;
  modoCrescimento?: ModoCrescimentoForecast | null;
  estabilizarTendencia?: boolean | null;
  valorBaseManual?: number | null;
  ajustesManuaisPorMes?: Record<string, number> | null;
  justificativa?: string | null;
}

export interface CriarForecastRequest {
  codigo: string;
  nome: string;
  descricao?: string | null;
  anoReferencia: number;
  competenciaInicio?: string | null;
  horizonteMeses: number;
  tipoCenario: TipoCenarioForecast;
  metodoPrincipal: MetodoForecast;
  janelaHistoricaMeses?: number | null;
  escopoMultifilial?: boolean | null;
  permitirRebaixamentoMetodo?: boolean | null;
  filialAlocacaoId?: number | null;
  centroCustoPadraoId?: number | null;
  orcamentoReferenciaId?: number | null;
  versaoOrcamentoRefId?: number | null;
  premissasCenario?: ForecastPremissasCenarioInput | null;
  regrasLinhas?: ForecastRegraLinhaInput[] | null;
  observacoes?: string | null;
  idempotencyKey?: string | null;
}

export interface CalcularForecastPreviaRequest {
  anoReferencia: number;
  competenciaInicio?: string | null;
  horizonteMeses: number;
  tipoCenario?: TipoCenarioForecast | null;
  metodoPrincipal?: MetodoForecast | null;
  janelaHistoricaMeses?: number | null;
  consolidarFiliais?: boolean | null;
  permitirRebaixamentoMetodo?: boolean | null;
  filialFiltroId?: number | null;
  centroCustoFiltroId?: number | null;
  orcamentoReferenciaId?: number | null;
  versaoOrcamentoRefId?: number | null;
  premissasCenario?: ForecastPremissasCenarioInput | null;
  regrasLinhas?: ForecastRegraLinhaInput[] | null;
}

export interface AtualizarPremissasForecastRequest {
  version: number;
  justificativa: string;
  metodoPrincipal?: MetodoForecast | null;
  janelaHistoricaMeses?: number | null;
  permitirRebaixamentoMetodo?: boolean | null;
  premissasCenario?: ForecastPremissasCenarioInput | null;
  regrasLinhas?: ForecastRegraLinhaInput[] | null;
}

export interface PublicarForecastRequest {
  version: number;
  justificativa: string;
  idempotencyKey?: string | null;
}

export interface ArquivarForecastRequest {
  version: number;
  justificativa: string;
}

export interface CriarNovaVersaoForecastRequest {
  versaoOrigemId?: number | null;
  rotuloVersao?: string | null;
  tipoCenario?: TipoCenarioForecast | null;
  justificativa?: string | null;
  idempotencyKey?: string | null;
}

export interface ForecastOpcoesResponse {
  anoExercicioPadrao: number;
  competenciaAtual: string;
  filiais: OrcamentoFilialOpcao[];
  planoContas: PlanoContasResponse[];
  centrosCusto: CentroCustoResponse[];
  orcamentosAprovados: OrcamentoResumo[];
  metodos: MetodoForecastOpcao[];
  cenarios: TipoCenarioForecastOpcao[];
  benchmarksLote4?: ParametroInteligenciaAdministrativa | null;
  competenciasHistoricasComMovimento: number;
  podeGerenciar: boolean;
  podeExportar: boolean;
}

export interface ForecastVersaoResumo {
  idForecastVersao: number;
  forecastPlanejamentoId: number;
  numeroVersao: number;
  versaoOrigemId?: number | null;
  orcamentoVersaoRefId?: number | null;
  rotuloVersao: string;
  cenario: TipoCenarioForecast;
  status: StatusVersaoForecast;
  metodoPrincipal: MetodoForecast;
  mesesHistoricoAnalisados: number;
  horizonteMeses: number;
  competenciaInicio: string;
  competenciaFim: string;
  dataBaseCorte: string;
  permitirRebaixamentoMetodo: boolean;
  confiabilidadeGeral: StatusConfiabilidadeIndicador;
  limitacoes: string[];
  premissasCenario?: ForecastPremissasCenarioInput | null;
  observacoes?: string | null;
  receitaBrutaProjetada?: number | null;
  deducoesProjetadas?: number | null;
  receitaLiquidaProjetada?: number | null;
  cmvProjetado?: number | null;
  despesasProjetadas?: number | null;
  resultadoOperacionalProjetado?: number | null;
  lucroLiquidoProjetado?: number | null;
  margemLiquidaProjetadaPct?: number | null;
  geracaoCaixaAcumulada?: number | null;
  saldoCaixaFinalProjetado?: number | null;
  ncgFinalProjetada?: number | null;
  usuarioGeradorLogin?: string | null;
  geradoEm: string;
  publicadoPorLogin?: string | null;
  publicadoEm?: string | null;
  snapshotHashSha256?: string | null;
  version: number;
}

export interface ForecastResumo {
  idForecastPlanejamento: number;
  empresaId: number;
  filialId: number;
  escopoMultifilial: boolean;
  codigo: string;
  nome: string;
  descricao?: string | null;
  anoReferencia: number;
  horizonteMesesPadrao: number;
  centroCustoPadraoId?: number | null;
  orcamentoReferenciaId?: number | null;
  versaoPublicadaId?: number | null;
  ativo: boolean;
  versaoVigente?: ForecastVersaoResumo | null;
}

export interface ForecastPremissaDetalhe {
  idForecastPremissa: number;
  categoriaDriver: string;
  escopo: string;
  targetCodigo?: string | null;
  filialAlocacaoId?: number | null;
  planoContaId?: number | null;
  planoContaCodigo?: string | null;
  planoContaNome?: string | null;
  centroCustoId?: number | null;
  centroCustoNome?: string | null;
  competenciaAnoMes?: string | null;
  metodoAssociado?: MetodoForecast | null;
  janelaMovel?: number | null;
  modoCrescimento?: ModoCrescimentoForecast | null;
  estabilizarTendencia?: boolean | null;
  valorPercentual?: number | null;
  valorAbsoluto?: number | null;
  fatorMultiplicador: number;
  origem: string;
  justificativa: string;
  ordemAplicacao: number;
  ativo: boolean;
  criadoPorLogin: string;
  criadoEm: string;
  atualizadoPorLogin?: string | null;
  atualizadoEm?: string | null;
}

export interface ForecastCelulaMensal {
  competenciaAnoMes: string;
  rotulo: string;
  valorRealista?: number | null;
  valorOtimista?: number | null;
  valorPessimista?: number | null;
  valorPersonalizado?: number | null;
  valorOrcadoRef?: number | null;
  valorRealizadoRef?: number | null;
  confiabilidade: StatusConfiabilidadeIndicador;
  metodoAplicado: MetodoForecast;
  explicacao: string;
}

export interface ForecastContaProjetada {
  planoContaId: number;
  codigoConta: string;
  nomeConta: string;
  numeroLinhaDre: number;
  codigoLinhaDre: string;
  metodoSolicitado: MetodoForecast;
  metodoAplicado: MetodoForecast;
  confiabilidade: StatusConfiabilidadeIndicador;
  totalRealista?: number | null;
  totalOtimista?: number | null;
  totalPessimista?: number | null;
  totalPersonalizado?: number | null;
  totalOrcadoRef?: number | null;
  meses: ForecastCelulaMensal[];
  limitacoes: string[];
}

export interface ForecastDreLinha {
  numeroLinha: number;
  codigoLinha: string;
  titulo: string;
  tipoLinha: string;
  sinalDemonstracao: string;
  metodoSolicitado: MetodoForecast;
  metodoAplicado: MetodoForecast;
  confiabilidade: StatusConfiabilidadeIndicador;
  baseHistoricaMeses: number;
  totalRealista?: number | null;
  totalOtimista?: number | null;
  totalPessimista?: number | null;
  totalPersonalizado?: number | null;
  totalOrcadoRef?: number | null;
  analiseVerticalPct?: number | null;
  explicacaoCalculo: string;
  meses: ForecastCelulaMensal[];
  contas: ForecastContaProjetada[];
}

export interface ForecastDimensaoProjetada {
  idReferencia: number;
  codigo: string;
  nome: string;
  tipoGrupo: string;
  totalRealista?: number | null;
  totalOtimista?: number | null;
  totalPessimista?: number | null;
  totalOrcadoRef?: number | null;
  desvioVsOrcado?: number | null;
  confiabilidade: StatusConfiabilidadeIndicador;
}

export interface ForecastFluxoCaixaMensal {
  competenciaAnoMes: string;
  rotulo: string;
  receitaCompetenciaRef?: number | null;
  recebimentosPrevistosTitulos: number;
  recebimentosProjetadosNovasVendas: number;
  recebimentosProjetadosTotal: number;
  pagamentosPrevistosTitulos: number;
  pagamentosProjetadosNovosCustos: number;
  pagamentosProjetadosTotal: number;
  geracaoLiquidaCaixaProjetada: number;
  saldoCaixaProjetadoInicial: number;
  saldoCaixaProjetadoFinal: number;
  confiabilidade: StatusConfiabilidadeIndicador;
  observacaoCalculo: string;
}

export interface ForecastNcgMensal {
  competenciaAnoMes: string;
  rotulo: string;
  pmrProjetado?: number | null;
  pmeProjetado?: number | null;
  pmpProjetado?: number | null;
  cicloFinanceiroProjetado?: number | null;
  contasReceberProjetado?: number | null;
  estoquesProjetado?: number | null;
  fornecedoresProjetado?: number | null;
  ncgProjetada?: number | null;
  variacaoNcg?: number | null;
  cglProjetado?: number | null;
  saldoTesourariaProjetado?: number | null;
  riscoCapitalGiro: string;
  confiabilidade: StatusConfiabilidadeIndicador;
  observacaoCalculo: string;
}

export interface ForecastAlertaRisco {
  codigo: string;
  severidade: string;
  categoria: string;
  titulo: string;
  descricao: string;
  competenciaReferencia?: string | null;
  acaoSugerida: string;
}

export interface ForecastProjecaoCalculada {
  anoReferencia: number;
  competenciaInicio: string;
  competenciaFim: string;
  dataBaseCorte: string;
  horizonteMeses: number;
  mesesHistoricoSolicitados: number;
  mesesHistoricoEfetivos: number;
  tipoCenario: TipoCenarioForecast;
  metodoPrincipal: MetodoForecast;
  confiabilidadeGeral: StatusConfiabilidadeIndicador;
  statusConfiabilidadeCaixa: StatusConfiabilidadeIndicador;
  statusConfiabilidadeNcg: StatusConfiabilidadeIndicador;
  limitacoes: string[];
  alertasRisco: ForecastAlertaRisco[];
  receitaBrutaProjetada?: number | null;
  deducoesProjetadas?: number | null;
  receitaLiquidaProjetada?: number | null;
  cmvProjetado?: number | null;
  despesasProjetadas?: number | null;
  resultadoOperacionalProjetado?: number | null;
  lucroLiquidoProjetado?: number | null;
  margemLiquidaProjetadaPct?: number | null;
  geracaoCaixaAcumulada?: number | null;
  saldoCaixaInicialBase: number;
  saldoCaixaFinalProjetado?: number | null;
  ncgInicialBase?: number | null;
  ncgFinalProjetada?: number | null;
  variacaoNcgHorizonte?: number | null;
  dreProjetada17Linhas: ForecastDreLinha[];
  porCategoria: ForecastDimensaoProjetada[];
  porCentroCusto: ForecastDimensaoProjetada[];
  porFilial: ForecastDimensaoProjetada[];
  fluxoCaixaCurtoPrazo: FluxoCaixaCenarioProjecao[];
  fluxoCaixaMensal: ForecastFluxoCaixaMensal[];
  ncgMensal: ForecastNcgMensal[];
}

export interface ForecastDetalheResponse {
  planejamento: ForecastResumo;
  versaoSelecionada: ForecastVersaoResumo;
  versoes: ForecastVersaoResumo[];
  premissas: ForecastPremissaDetalhe[];
  projecao: ForecastProjecaoCalculada;
  podeEditar: boolean;
  podePublicar: boolean;
  podeExportar: boolean;
}

export interface ForecastCenarioComparativoSerie {
  competencia: string;
  rotulo: string;
  receitaRealista?: number | null;
  receitaOtimista?: number | null;
  receitaPessimista?: number | null;
  receitaPersonalizado?: number | null;
  lucroRealista?: number | null;
  lucroOtimista?: number | null;
  lucroPessimista?: number | null;
  lucroPersonalizado?: number | null;
  caixaFinalRealista?: number | null;
  caixaFinalOtimista?: number | null;
  caixaFinalPessimista?: number | null;
  ncgRealista?: number | null;
  ncgOtimista?: number | null;
  ncgPessimista?: number | null;
}

export interface ForecastCenarioResumo {
  cenario: TipoCenarioForecast;
  rotulo: string;
  receitaLiquidaTotal?: number | null;
  cmvTotal?: number | null;
  despesasTotais?: number | null;
  resultadoOperacionalTotal?: number | null;
  lucroLiquidoTotal?: number | null;
  margemLiquidaMediaPct?: number | null;
  saldoCaixaFinal?: number | null;
  ncgFinal?: number | null;
  deltaLucroVsRealista?: number | null;
  confiabilidade: StatusConfiabilidadeIndicador;
}

export interface ForecastComparativoCenariosResponse {
  forecastId: number;
  versaoId: number;
  competenciaInicio: string;
  competenciaFim: string;
  serieMensal: ForecastCenarioComparativoSerie[];
  resumoPorCenario: ForecastCenarioResumo[];
  statusConfiabilidade: StatusConfiabilidadeIndicador;
  limitacoes: string[];
}

export interface ForecastComparativoExercicioLinha {
  numeroLinha: number;
  codigoLinha: string;
  titulo: string;
  tipoLinha: string;
  orcadoAprovado?: number | null;
  realizadoYtd?: number | null;
  forecastRestante?: number | null;
  projecaoEncerramento?: number | null;
  desvioValorVsOrcado?: number | null;
  desvioPercentualVsOrcado?: number | null;
  situacaoMeta: string;
  confiabilidade: StatusConfiabilidadeIndicador;
}

export interface ForecastComparativoExercicioSerie {
  competencia: string;
  rotulo: string;
  competenciaEncerrada: boolean;
  receitaOrcada?: number | null;
  receitaRealizada?: number | null;
  receitaForecast?: number | null;
  receitaEncerramento?: number | null;
  lucroOrcado?: number | null;
  lucroRealizado?: number | null;
  lucroForecast?: number | null;
  lucroEncerramento?: number | null;
  caixaFinalProjetado?: number | null;
  ncgProjetada?: number | null;
}

export interface ForecastRiscoExercicio {
  margemBrutaOrcadaPct?: number | null;
  margemBrutaProjetadaPct?: number | null;
  desvioMargemBrutaPp?: number | null;
  margemOperacionalOrcadaPct?: number | null;
  margemOperacionalProjetadaPct?: number | null;
  desvioMargemOperacionalPp?: number | null;
  margemLiquidaOrcadaPct?: number | null;
  margemLiquidaProjetadaPct?: number | null;
  desvioMargemLiquidaPp?: number | null;
  margemLiquidaMinimaParametroPct?: number | null;
  riscoEstouroDespesa: boolean;
  riscoQuebraReceita: boolean;
  riscoCompressaoMargem: boolean;
  nivelRiscoExercicio: string;
  alertas: ForecastAlertaRisco[];
}

export interface ForecastComparativoExercicioResponse {
  forecastId: number;
  versaoId: number;
  anoExercicio: number;
  mesCorte: string;
  orcamentoReferenciaId?: number | null;
  versaoOrcamentoId?: number | null;
  orcamentoCodigo?: string | null;
  orcamentoStatus: string;
  linhasDre: ForecastComparativoExercicioLinha[];
  serieMensal: ForecastComparativoExercicioSerie[];
  riscoExercicio: ForecastRiscoExercicio;
  statusConfiabilidade: StatusConfiabilidadeIndicador;
  limitacoes: string[];
}

export interface ForecastAcuraciaCompetencia {
  competencia: string;
  rotulo: string;
  previsto?: number | null;
  realizado?: number | null;
  desvioRealizadoVsForecast?: number | null;
  erroAbsoluto?: number | null;
  viesForecastMinusRealizado?: number | null;
  apePercentual?: number | null;
}

export interface ForecastAcuraciaLinha {
  numeroLinha: number;
  codigoLinha: string;
  titulo: string;
  qtdCompetenciasAvaliadas: number;
  mae?: number | null;
  mapePercentual?: number | null;
  wmapePercentual?: number | null;
  viesMedio?: number | null;
  viesMedioPercentual?: number | null;
  classificacaoVies: string;
  statusConfiabilidadeMape: StatusConfiabilidadeIndicador;
  serieMensal: ForecastAcuraciaCompetencia[];
  limitacoes: string[];
}

export interface ForecastAcuraciaVersao {
  versaoId: number;
  numeroVersao: number;
  rotuloVersao: string;
  status: StatusVersaoForecast;
  dataBaseCorte: string;
  competenciasAvaliadas: number;
  receitaMae?: number | null;
  receitaMapePct?: number | null;
  lucroMae?: number | null;
  lucroViesMedio?: number | null;
  statusConfiabilidade: StatusConfiabilidadeIndicador;
}

export interface ForecastAcuraciaResponse {
  forecastId: number;
  versaoAvaliadaId: number;
  dataBaseCorte: string;
  competenciasAvaliadas: string[];
  indicadoresPorLinha: ForecastAcuraciaLinha[];
  comparativoVersoesAnteriores: ForecastAcuraciaVersao[];
  statusConfiabilidade: StatusConfiabilidadeIndicador;
  limitacoes: string[];
}
