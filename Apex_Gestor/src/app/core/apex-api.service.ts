import { EnvironmentInjector, Injectable, Type, inject } from '@angular/core';
import { Observable, defer, from, switchMap } from 'rxjs';

import { ApiTransportService } from './api/api-transport.service';
import type { AdminApiService } from './api/admin-api.service';
import type { CashierApiService } from './api/cashier-api.service';
import type { CatalogApiService } from './api/catalog-api.service';
import type { FinanceApiService } from './api/finance-api.service';
import type { FiscalApiService } from './api/fiscal-api.service';
import type { LogisticsApiService } from './api/logistics-api.service';
import type { CheckoutVendaPayload, SalesApiService } from './api/sales-api.service';
import type { B2cCartMergeRequest, B2cCartMergeResponse } from './models/auth.models';
import type { Cliente, EstoqueMovimentacao, Fornecedor, Produto } from './models/catalog.models';
import type { FilialInfo, FilialRequest, Identifiable, Usuario } from './models/common.models';
import type {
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
  FinancialAuditEvent,
  FinancialCalculationResponse,
  FinancialDocument,
  FinancialDocumentRequest,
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
  SignFinancialDocumentRequest,
  SimulacaoInvestimentoRequest,
  SimulacaoPrecificacaoRequest,
  SimulacaoPrecificacaoResponse,
  TaxCalculationRequest,
  TipoDespesa,
  TransferenciaInternaRequest
} from './models/finance-core.models';
import type {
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
} from './models/finance-planning.models';
import type {
  NfeXmlEfetivacaoRequest,
  NfeXmlPreview,
  NotaFiscalEntrada,
  ProdutoFornecedor
} from './models/fiscal.models';
import type { PageQueryParams, PageResponse } from './models/pagination.models';
import type {
  AbrirRetornoRequest,
  AdicionarOrdensCargaRequest,
  AgendamentoEntrega,
  AgendamentoListQuery,
  AprovarDivergenciaRequest,
  AtualizarCargaRequest,
  AutorizarSaidaRequest,
  BiparSeparacaoRequest,
  CalendarioAgendamentoDiaResponse,
  CalendarioAgendamentoQuery,
  CancelarAgendamentoRequest,
  CancelarCargaRequest,
  CancelarOrdemEntregaRequest,
  CancelarSeparacaoRequest,
  CargaListQuery,
  CargaResponse,
  CatalogoRelatorioItemDto,
  ChecklistSaidaResponse,
  ChegadaResponse,
  ClassificarModalidadeRequest,
  ClassificarModalidadeResponse,
  ComprovanteEntregaResponse,
  ConferenciaResponse,
  ConferirRetornoRequest,
  CriarAgendamentoRequest,
  CriarCargaRequest,
  CriarOcorrenciaRequest,
  CriarOrdemEntregaRequest,
  CriarSeparacaoRequest,
  CriarVolumeRequest,
  DashboardLogisticaQuery,
  DashboardLogisticaResponse,
  DisponibilidadeQuery,
  DisponibilidadeSlotResponse,
  DivergenciaSeparacaoResponse,
  EncerrarCargaRequest,
  EncerrarCargaResponse,
  EntregarBalcaoRequest,
  EvidenciaArquivoResponse,
  FiltroRelatorioLogistico,
  FinalizarCarregamentoRequest,
  FinalizarSeparacaoRequest,
  FormatoExportacaoRelatorio,
  GerarVolumesRequest,
  IndicadoresLogisticaResponse,
  IniciarConferenciaRequest,
  LogisticsParametrosFilial,
  MotoristaCargaResponse,
  NotificacaoOutboxListQuery,
  NotificacaoOutboxResponse,
  OcorrenciaListQuery,
  OcorrenciaResponse,
  OrdemEntregaListQuery,
  OrdemEntregaResponse,
  PedidoPendenteLogistica,
  QuestionarioQualidadeResponse,
  ReagendarAgendamentoRequest,
  ReagendarDestinoOrdemRequest,
  RegistrarCarregamentoRequest,
  RegistrarChegadaRequest,
  RegistrarConferenciaRequest,
  RegistrarPodRequest,
  RegistrarQuestionarioRequest,
  RelatorioLogisticoResponse,
  ReordenarParadasRequest,
  RetornoListQuery,
  RetornoMercadoriaResponse,
  RomaneioConsolidadoClientesResponse,
  SeparacaoFilaResumoResponse,
  SeparacaoListQuery,
  SeparacaoLoteResponse,
  SepararItemRequest,
  TimelineOrdemResponse,
  TipoRelatorioLogistico,
  TratarOcorrenciaRequest,
  UploadEvidenciaBase64Request,
  UploadEvidenciaMultipartParams,
  VincularDocumentoRequest
} from './models/logistics.models';
import type {
  CaixaFecharOperacaoPayload,
  CaixaFecharSessaoPayload,
  CaixaOperacaoConferencia,
  CaixaSessao,
  CaixaTerminal,
  CondicaoPagamento,
  CreditoCliente,
  DashboardVendedor,
  FormaPagamento,
  RecebimentoPagamento,
  RecebimentoVendaPayload,
  Venda,
  VendaDevolucaoRequest
} from './models/sales-pdv.models';

const loadCatalog = (): Promise<Type<CatalogApiService>> =>
  import('./api/catalog-api.service').then((m) => m.CatalogApiService);
const loadAdmin = (): Promise<Type<AdminApiService>> =>
  import('./api/admin-api.service').then((m) => m.AdminApiService);
const loadCashier = (): Promise<Type<CashierApiService>> =>
  import('./api/cashier-api.service').then((m) => m.CashierApiService);
const loadSales = (): Promise<Type<SalesApiService>> =>
  import('./api/sales-api.service').then((m) => m.SalesApiService);
const loadFiscal = (): Promise<Type<FiscalApiService>> =>
  import('./api/fiscal-api.service').then((m) => m.FiscalApiService);
const loadFinance = (): Promise<Type<FinanceApiService>> =>
  import('./api/finance-api.service').then((m) => m.FinanceApiService);
const loadLogistics = (): Promise<Type<LogisticsApiService>> =>
  import('./api/logistics-api.service').then((m) => m.LogisticsApiService);

/**
 * Facade compatível com os consumidores existentes.
 * Operações pesadas de domínio carregam seus serviços sob demanda (lazy chunks)
 * para manter o bundle inicial enxuto.
 */
@Injectable({ providedIn: 'root' })
export class ApexApiService {
  private readonly transport = inject(ApiTransportService);
  private readonly injector = inject(EnvironmentInjector);

  private lazy<S, R>(loader: () => Promise<Type<S>>, call: (svc: S) => Observable<R>): Observable<R> {
    return defer(() => from(loader()).pipe(switchMap((ServiceClass) => call(this.injector.get(ServiceClass)))));
  }

  minhasFiliais(): Observable<FilialInfo[]> {
    return this.transport.list<FilialInfo>('/api/filiais/minhas');
  }

  list<T>(endpoint: string, options: { refresh?: boolean } = {}): Observable<T[]> {
    return this.transport.list<T>(endpoint, options);
  }

  listPage<T>(endpoint: string, query: PageQueryParams = {}): Observable<PageResponse<T>> {
    return this.transport.listPage<T>(endpoint, query);
  }

  getById<T>(endpoint: string, id: number | string): Observable<T> {
    return this.transport.getById<T>(endpoint, id);
  }

  create<T>(endpoint: string, payload: Partial<T>): Observable<T> {
    return this.transport.create<T>(endpoint, payload);
  }

  update<T>(endpoint: string, id: number | string, payload: Partial<T>): Observable<T> {
    return this.transport.update<T>(endpoint, id, payload);
  }

  patch<T>(path: string, payload: object = {}): Observable<T> {
    return this.transport.patch<T>(path, payload);
  }

  reactivate<T>(path: string, payload: object = {}): Observable<T> {
    return this.transport.reactivate<T>(path, payload);
  }

  delete<T>(path: string): Observable<T> {
    return this.transport.delete<T>(path);
  }

  // --- Catálogo & Estoque ---

  products(): Observable<Produto[]> {
    return this.list<Produto>('/api/produtos');
  }

  productsPage(query: PageQueryParams = {}): Observable<PageResponse<Produto>> {
    return this.lazy(loadCatalog, (s) => s.productsPage(query));
  }

  clients(): Observable<Cliente[]> {
    return this.list<Cliente>('/api/clientes');
  }

  clientsPage(query: PageQueryParams = {}): Observable<PageResponse<Cliente>> {
    return this.lazy(loadCatalog, (s) => s.clientsPage(query));
  }

  suppliersPage(query: PageQueryParams = {}): Observable<PageResponse<Fornecedor>> {
    return this.lazy(loadCatalog, (s) => s.suppliersPage(query));
  }

  listEstoqueMovimentacoes(produtoId?: number): Observable<EstoqueMovimentacao[]> {
    return this.lazy(loadCatalog, (s) => s.listEstoqueMovimentacoes(produtoId));
  }

  registrarMovimentacaoEstoque(payload: EstoqueMovimentacao): Observable<EstoqueMovimentacao> {
    return this.lazy(loadCatalog, (s) => s.registrarMovimentacaoEstoque(payload));
  }

  // --- Administração & Governança ---

  filiais(options: { refresh?: boolean } = {}): Observable<FilialInfo[]> {
    return this.lazy(loadAdmin, (s) => s.filiais(options));
  }

  createFilial(payload: FilialRequest): Observable<FilialInfo> {
    return this.lazy(loadAdmin, (s) => s.createFilial(payload));
  }

  updateFilial(id: number, payload: Partial<FilialRequest>): Observable<FilialInfo> {
    return this.lazy(loadAdmin, (s) => s.updateFilial(id, payload));
  }

  users(): Observable<Usuario[]> {
    return this.list<Usuario>('/api/usuarios');
  }

  financialDocuments(): Observable<FinancialDocument[]> {
    return this.lazy(loadAdmin, (s) => s.financialDocuments());
  }

  createFinancialDocument(payload: FinancialDocumentRequest): Observable<FinancialDocument> {
    return this.lazy(loadAdmin, (s) => s.createFinancialDocument(payload));
  }

  signFinancialDocument(id: number, payload: SignFinancialDocumentRequest): Observable<FinancialDocument> {
    return this.lazy(loadAdmin, (s) => s.signFinancialDocument(id, payload));
  }

  financialAudit(): Observable<FinancialAuditEvent[]> {
    return this.lazy(loadAdmin, (s) => s.financialAudit());
  }

  // --- Vendas & Pagamentos ---

  paymentMethods(): Observable<FormaPagamento[]> {
    return this.list<FormaPagamento>('/api/formaspagamento');
  }

  paymentConditions(): Observable<CondicaoPagamento[]> {
    return this.list<CondicaoPagamento>('/api/condicoes-pagamento');
  }

  sellerDashboard(): Observable<DashboardVendedor> {
    return this.lazy(loadSales, (s) => s.sellerDashboard());
  }

  salesHistory(q = '', status = ''): Observable<Venda[]> {
    return this.lazy(loadSales, (s) => s.salesHistory(q, status));
  }

  returnSale(id: number, payload: VendaDevolucaoRequest): Observable<unknown> {
    return this.lazy(loadSales, (s) => s.returnSale(id, payload));
  }

  mergeB2cCart(payload: B2cCartMergeRequest): Observable<B2cCartMergeResponse> {
    return this.lazy(loadSales, (s) => s.mergeB2cCart(payload));
  }

  checkoutVenda(payload: CheckoutVendaPayload): Observable<Identifiable> {
    return this.lazy(loadSales, (s) => s.checkoutVenda(payload));
  }

  updateVendaObservacoes(
    id: number,
    payload: { observacao?: string; observacaoEntrega?: string; observacaoFinanceira?: string }
  ): Observable<Venda> {
    return this.lazy(loadSales, (s) => s.updateVendaObservacoes(id, payload));
  }

  // --- Caixa ---

  currentCashier(): Observable<CaixaSessao | null> {
    return this.lazy(loadCashier, (s) => s.currentCashier());
  }

  openCashier(payload: number | {
    valor?: number;
    valorTrocoInicial?: number;
    terminalId?: number | null;
    operadorLogin?: string;
    observacao?: string;
  }): Observable<CaixaSessao> {
    return this.lazy(loadCashier, (s) => s.openCashier(payload));
  }

  operacaoCaixaAtual(): Observable<CaixaOperacaoConferencia | null> {
    return this.lazy(loadCashier, (s) => s.operacaoCaixaAtual());
  }

  abrirOperacaoCaixaFilial(observacao?: string): Observable<CaixaOperacaoConferencia> {
    return this.lazy(loadCashier, (s) => s.abrirOperacaoCaixaFilial(observacao));
  }

  conferenciaOperacaoCaixa(id: number): Observable<CaixaOperacaoConferencia> {
    return this.lazy(loadCashier, (s) => s.conferenciaOperacaoCaixa(id));
  }

  fecharOperacaoCaixaFilial(id: number, payload: CaixaFecharOperacaoPayload): Observable<CaixaOperacaoConferencia> {
    return this.lazy(loadCashier, (s) => s.fecharOperacaoCaixaFilial(id, payload));
  }

  listarTerminaisCaixa(): Observable<CaixaTerminal[]> {
    return this.lazy(loadCashier, (s) => s.listarTerminaisCaixa());
  }

  criarTerminalCaixa(payload: { codigo: string; nome: string }): Observable<CaixaTerminal> {
    return this.lazy(loadCashier, (s) => s.criarTerminalCaixa(payload));
  }

  sessoesCaixaAbertas(): Observable<CaixaSessao[]> {
    return this.lazy(loadCashier, (s) => s.sessoesCaixaAbertas());
  }

  cashierSupply(id: number, valor: number, observacao = 'Suprimento operacional'): Observable<CaixaSessao> {
    return this.lazy(loadCashier, (s) => s.cashierSupply(id, valor, observacao));
  }

  cashierWithdraw(id: number, valor: number, observacao = 'Sangria operacional'): Observable<CaixaSessao> {
    return this.lazy(loadCashier, (s) => s.cashierWithdraw(id, valor, observacao));
  }

  closeCashier(id: number, payload?: number | CaixaFecharSessaoPayload): Observable<CaixaSessao> {
    return this.lazy(loadCashier, (s) => s.closeCashier(id, payload));
  }

  pendingCashierSales(): Observable<Venda[]> {
    return this.lazy(loadCashier, (s) => s.pendingCashierSales());
  }

  receiveCashierSale(
    id: number,
    payload: RecebimentoPagamento[] | RecebimentoVendaPayload,
    idempotencyKey?: string
  ): Observable<Venda> {
    return this.lazy(loadCashier, (s) => s.receiveCashierSale(id, payload, idempotencyKey));
  }

  cashierCredits(clienteId: number): Observable<CreditoCliente[]> {
    return this.lazy(loadCashier, (s) => s.cashierCredits(clienteId));
  }

  cashierHistory(): Observable<CaixaSessao[]> {
    return this.lazy(loadCashier, (s) => s.cashierHistory());
  }

  rejectCashierSale(id: number, motivo: string): Observable<Venda> {
    return this.lazy(loadCashier, (s) => s.rejectCashierSale(id, motivo));
  }

  // --- Financeiro & Planejamento ---

  accountsReceivable(): Observable<ContaReceber[]> {
    return this.lazy(loadFinance, (s) => s.accountsReceivable());
  }

  accountsPayable(): Observable<ContaPagar[]> {
    return this.lazy(loadFinance, (s) => s.accountsPayable());
  }

  createAccountPayable(payload: Partial<ContaPagar>): Observable<ContaPagar> {
    return this.lazy(loadFinance, (s) => s.createAccountPayable(payload));
  }

  expenses(): Observable<Despesa[]> {
    return this.list<Despesa>('/api/despesas');
  }

  expenseTypes(): Observable<TipoDespesa[]> {
    return this.list<TipoDespesa>('/api/despesas/tipos');
  }

  listTiposDespesa(options: { refresh?: boolean } = {}): Observable<TipoDespesa[]> {
    return this.list<TipoDespesa>('/api/despesas/tipos', options);
  }

  createTipoDespesa(payload: Partial<TipoDespesa>): Observable<TipoDespesa> {
    return this.create<TipoDespesa>('/api/despesas/tipos', payload);
  }

  updateTipoDespesa(id: number, payload: Partial<TipoDespesa>): Observable<TipoDespesa> {
    return this.update<TipoDespesa>('/api/despesas/tipos', id, payload);
  }

  pagarDespesa(id: number, dataPagamento?: string): Observable<Despesa> {
    return this.lazy(loadFinance, (s) => s.pagarDespesa(id, dataPagamento));
  }

  listPlanoContas(somenteAtivos?: boolean): Observable<PlanoContasResponse[]> {
    return this.lazy(loadFinance, (s) => s.listPlanoContas(somenteAtivos));
  }

  getPlanoContasTree(somenteAtivos?: boolean): Observable<PlanoContasResponse[]> {
    return this.lazy(loadFinance, (s) => s.getPlanoContasTree(somenteAtivos));
  }

  bootstrapPlanoContasPadrao(): Observable<PlanoContasBootstrapResponse> {
    return this.lazy(loadFinance, (s) => s.bootstrapPlanoContasPadrao());
  }

  createPlanoConta(payload: PlanoContasRequest): Observable<PlanoContasResponse> {
    return this.lazy(loadFinance, (s) => s.createPlanoConta(payload));
  }

  updatePlanoConta(id: number, payload: PlanoContasRequest): Observable<PlanoContasResponse> {
    return this.lazy(loadFinance, (s) => s.updatePlanoConta(id, payload));
  }

  togglePlanoContaStatus(id: number, ativo: boolean): Observable<PlanoContasResponse> {
    return this.lazy(loadFinance, (s) => s.togglePlanoContaStatus(id, ativo));
  }

  listCentrosCusto(somenteAtivos?: boolean): Observable<CentroCustoResponse[]> {
    return this.lazy(loadFinance, (s) => s.listCentrosCusto(somenteAtivos));
  }

  bootstrapCentrosCustoPadrao(): Observable<CentroCustoBootstrapResponse | CentroCustoResponse[]> {
    return this.lazy(loadFinance, (s) => s.bootstrapCentrosCustoPadrao());
  }

  createCentroCusto(payload: CentroCustoRequest): Observable<CentroCustoResponse> {
    return this.lazy(loadFinance, (s) => s.createCentroCusto(payload));
  }

  updateCentroCusto(id: number, payload: CentroCustoRequest): Observable<CentroCustoResponse> {
    return this.lazy(loadFinance, (s) => s.updateCentroCusto(id, payload));
  }

  toggleCentroCustoStatus(id: number, ativo: boolean): Observable<CentroCustoResponse> {
    return this.lazy(loadFinance, (s) => s.toggleCentroCustoStatus(id, ativo));
  }

  listRegrasClassificacao(origemTipo?: string, somenteAtivas?: boolean): Observable<RegraClassificacaoResponse[]> {
    return this.lazy(loadFinance, (s) => s.listRegrasClassificacao(origemTipo, somenteAtivas));
  }

  createRegraClassificacao(payload: RegraClassificacaoRequest): Observable<RegraClassificacaoResponse> {
    return this.lazy(loadFinance, (s) => s.createRegraClassificacao(payload));
  }

  updateRegraClassificacao(id: number, payload: RegraClassificacaoRequest): Observable<RegraClassificacaoResponse> {
    return this.lazy(loadFinance, (s) => s.updateRegraClassificacao(id, payload));
  }

  toggleRegraClassificacaoStatus(id: number, ativo: boolean): Observable<RegraClassificacaoResponse> {
    return this.lazy(loadFinance, (s) => s.toggleRegraClassificacaoStatus(id, ativo));
  }

  getPendenciasClassificacao(
    origemTipo?: OrigemClassificacaoFinanceira | string
  ): Observable<PendenciaClassificacaoResponse> {
    return this.lazy(loadFinance, (s) => s.getPendenciasClassificacao(origemTipo));
  }

  aplicarClassificacaoAutomatica(origemTipo?: string): Observable<ResultadoClassificacaoLote> {
    return this.lazy(loadFinance, (s) => s.aplicarClassificacaoAutomatica(origemTipo));
  }

  reclassificarManualmente(payload: ReclassificacaoManualRequest): Observable<unknown> {
    return this.lazy(loadFinance, (s) => s.reclassificarManualmente(payload));
  }

  getConsolidacaoCompetencia(competencia?: string): Observable<ConsolidacaoCompetenciaResponse> {
    return this.lazy(loadFinance, (s) => s.getConsolidacaoCompetencia(competencia));
  }

  recalcularConsolidacaoCompetencia(competencia?: string): Observable<ConsolidacaoCompetenciaResponse> {
    return this.lazy(loadFinance, (s) => s.recalcularConsolidacaoCompetencia(competencia));
  }

  financialReport(inicio: string, fim: string): Observable<RelatorioFinanceiro> {
    return this.lazy(loadFinance, (s) => s.financialReport(inicio, fim));
  }

  operationalReport(kind: 'clientes' | 'estoque' | 'funcionarios' | 'vendas' | 'fornecedores'): Observable<RelatorioOperacional> {
    return this.lazy(loadFinance, (s) => s.operationalReport(kind));
  }

  laborCalculation(payload: LaborCalculationRequest): Observable<FinancialCalculationResponse> {
    return this.lazy(loadFinance, (s) => s.laborCalculation(payload));
  }

  taxCalculation(payload: TaxCalculationRequest): Observable<FinancialCalculationResponse> {
    return this.lazy(loadFinance, (s) => s.taxCalculation(payload));
  }

  admCalcCalculation(payload: AdmCalcRequest): Observable<FinancialCalculationResponse> {
    return this.lazy(loadFinance, (s) => s.admCalcCalculation(payload));
  }

  pricingCalculation(payload: PricingCalculationRequest): Observable<PricingCalculationResponse> {
    return this.lazy(loadFinance, (s) => s.pricingCalculation(payload));
  }

  getDreGerencial(query: DreQueryParams = {}): Observable<DreGerencialResponse> {
    return this.lazy(loadFinance, (s) => s.getDreGerencial(query));
  }

  getDreLancamentos(
    query: DreQueryParams & {
      numeroLinha?: number | null;
      codigoLinha?: string | null;
      grupoDre?: string | null;
      planoContaId?: number | null;
    } = {}
  ): Observable<DreDrillDownResponse> {
    return this.lazy(loadFinance, (s) => s.getDreLancamentos(query));
  }

  getDreEvolucao(query: {
    competenciaInicio?: string;
    competenciaFim?: string;
    meses?: number;
    centroCustoId?: number | null;
    filialFiltroId?: number | null;
    consolidarFiliais?: boolean;
  } = {}): Observable<DreEvolucaoResponse> {
    return this.lazy(loadFinance, (s) => s.getDreEvolucao(query));
  }

  getDreComparativoFiliais(query: DreQueryParams = {}): Observable<DreComparativoFiliaisResponse> {
    return this.lazy(loadFinance, (s) => s.getDreComparativoFiliais(query));
  }

  exportarDreCsv(query: DreQueryParams = {}): Observable<string> {
    return this.lazy(loadFinance, (s) => s.exportarDreCsv(query));
  }

  exportarDreJson(query: DreQueryParams = {}): Observable<DreGerencialResponse> {
    return this.lazy(loadFinance, (s) => s.exportarDreJson(query));
  }

  getFluxoCaixaPainel(query: FluxoCaixaQueryParams = {}): Observable<FluxoCaixaPainelResponse> {
    return this.lazy(loadFinance, (s) => s.getFluxoCaixaPainel(query));
  }

  simularFluxoCaixa(
    payload: FluxoCaixaSimulacaoRequest,
    query: FluxoCaixaQueryParams = {}
  ): Observable<FluxoCaixaCenarioProjecao[]> {
    return this.lazy(loadFinance, (s) => s.simularFluxoCaixa(payload, query));
  }

  listContasFinanceiras(consolidarFiliais = false): Observable<ContaFinanceiraResponse[]> {
    return this.lazy(loadFinance, (s) => s.listContasFinanceiras(consolidarFiliais));
  }

  bootstrapContasFinanceiras(): Observable<ContaFinanceiraResponse[]> {
    return this.lazy(loadFinance, (s) => s.bootstrapContasFinanceiras());
  }

  createContaFinanceira(payload: ContaFinanceiraRequest): Observable<ContaFinanceiraResponse> {
    return this.lazy(loadFinance, (s) => s.createContaFinanceira(payload));
  }

  updateContaFinanceira(id: number, payload: ContaFinanceiraRequest): Observable<ContaFinanceiraResponse> {
    return this.lazy(loadFinance, (s) => s.updateContaFinanceira(id, payload));
  }

  gerarParcelasFluxoCaixa(
    payload: GerarParcelasRequest,
    idempotencyKey?: string
  ): Observable<FluxoCaixaPrevistoItem[]> {
    return this.lazy(loadFinance, (s) => s.gerarParcelasFluxoCaixa(payload, idempotencyKey));
  }

  baixarContaReceber(
    id: number,
    payload: BaixaTituloFinanceiroRequest,
    idempotencyKey?: string
  ): Observable<MovimentacaoFinanceiraResponse> {
    return this.lazy(loadFinance, (s) => s.baixarContaReceber(id, payload, idempotencyKey));
  }

  baixarContaPagar(
    id: number,
    payload: BaixaTituloFinanceiroRequest,
    idempotencyKey?: string
  ): Observable<MovimentacaoFinanceiraResponse> {
    return this.lazy(loadFinance, (s) => s.baixarContaPagar(id, payload, idempotencyKey));
  }

  transferirEntreContas(
    payload: TransferenciaInternaRequest,
    idempotencyKey?: string
  ): Observable<MovimentacaoFinanceiraResponse[]> {
    return this.lazy(loadFinance, (s) => s.transferirEntreContas(payload, idempotencyKey));
  }

  estornarMovimentacaoFinanceira(
    id: number,
    payload: EstornoMovimentacaoRequest,
    idempotencyKey?: string
  ): Observable<MovimentacaoFinanceiraResponse> {
    return this.lazy(loadFinance, (s) => s.estornarMovimentacaoFinanceira(id, payload, idempotencyKey));
  }

  getConciliacaoFinanceira(contaFinanceiraId?: number | null): Observable<ConciliacaoResumoResponse> {
    return this.lazy(loadFinance, (s) => s.getConciliacaoFinanceira(contaFinanceiraId));
  }

  importarExtratoConciliacao(
    payload: ImportacaoExtratoRequest,
    idempotencyKey?: string
  ): Observable<ConciliacaoResumoResponse> {
    return this.lazy(loadFinance, (s) => s.importarExtratoConciliacao(payload, idempotencyKey));
  }

  conciliarManualmente(payload: ConciliacaoManualRequest): Observable<ConciliacaoItemResponse> {
    return this.lazy(loadFinance, (s) => s.conciliarManualmente(payload));
  }

  getIndicadoresPainel(query: IndicadoresQueryParams = {}): Observable<PainelInteligenciaAdministrativaResponse> {
    return this.lazy(loadFinance, (s) => s.getIndicadoresPainel(query));
  }

  getIndicadoresParametros(): Observable<ParametroInteligenciaAdministrativa> {
    return this.lazy(loadFinance, (s) => s.getIndicadoresParametros());
  }

  salvarIndicadoresParametros(
    payload: ParametroInteligenciaAdministrativa
  ): Observable<ParametroInteligenciaAdministrativa> {
    return this.lazy(loadFinance, (s) => s.salvarIndicadoresParametros(payload));
  }

  getBalancoPatrimonialGerencial(competencia?: string): Observable<BalancoPatrimonialGerencialResponse> {
    return this.lazy(loadFinance, (s) => s.getBalancoPatrimonialGerencial(competencia));
  }

  salvarBalancoPatrimonialGerencial(
    payload: BalancoPatrimonialGerencialRequest
  ): Observable<BalancoPatrimonialGerencialResponse> {
    return this.lazy(loadFinance, (s) => s.salvarBalancoPatrimonialGerencial(payload));
  }

  simularPrecificacaoInteligente(
    payload: SimulacaoPrecificacaoRequest
  ): Observable<SimulacaoPrecificacaoResponse> {
    return this.lazy(loadFinance, (s) => s.simularPrecificacaoInteligente(payload));
  }

  aplicarPrecoProdutoAutorizado(payload: AplicarPrecoProdutoRequest): Observable<Produto> {
    return this.lazy(loadFinance, (s) => s.aplicarPrecoProdutoAutorizado(payload));
  }

  simularInvestimentoIndicadores(
    payload: SimulacaoInvestimentoRequest,
    competencia?: string
  ): Observable<InvestimentosRetornoPainel> {
    return this.lazy(loadFinance, (s) => s.simularInvestimentoIndicadores(payload, competencia));
  }

  getOrcamentoOpcoes(anoReferencia?: number): Observable<OrcamentoOpcoesResponse> {
    return this.lazy(loadFinance, (s) => s.getOrcamentoOpcoes(anoReferencia));
  }

  listarOrcamentos(query: {
    anoReferencia?: number | null;
    periodicidade?: TipoPeriodicidadeOrcamento | null;
    status?: StatusVersaoOrcamento | null;
    filialFiltroId?: number | null;
    somenteAtivos?: boolean;
  } = {}): Observable<OrcamentoResumo[]> {
    return this.lazy(loadFinance, (s) => s.listarOrcamentos(query));
  }

  getOrcamentoDashboard(query: {
    orcamentoId?: number | null;
    anoReferencia?: number | null;
    periodicidade?: TipoPeriodicidadeOrcamento | null;
    filialFiltroId?: number | null;
    consolidarFiliais?: boolean;
    centroCustoFiltroId?: number | null;
  } = {}): Observable<OrcamentoDashboardResponse> {
    return this.lazy(loadFinance, (s) => s.getOrcamentoDashboard(query));
  }

  getOrcamentoDetalhe(id: number, versaoId?: number | null): Observable<OrcamentoDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.getOrcamentoDetalhe(id, versaoId));
  }

  criarOrcamento(payload: CriarOrcamentoRequest): Observable<OrcamentoDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.criarOrcamento(payload));
  }

  atualizarItensOrcamento(
    orcamentoId: number,
    versaoId: number,
    payload: AtualizarItensOrcamentoRequest
  ): Observable<OrcamentoDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.atualizarItensOrcamento(orcamentoId, versaoId, payload));
  }

  gerarBaseHistoricaOrcamento(
    orcamentoId: number,
    versaoId: number,
    payload: GerarBaseOrcamentoRequest
  ): Observable<OrcamentoDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.gerarBaseHistoricaOrcamento(orcamentoId, versaoId, payload));
  }

  transicionarVersaoOrcamento(
    orcamentoId: number,
    versaoId: number,
    payload: TransicaoOrcamentoRequest
  ): Observable<OrcamentoDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.transicionarVersaoOrcamento(orcamentoId, versaoId, payload));
  }

  criarNovaVersaoOrcamento(
    orcamentoId: number,
    payload: CriarNovaVersaoOrcamentoRequest = {}
  ): Observable<OrcamentoDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.criarNovaVersaoOrcamento(orcamentoId, payload));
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
    return this.lazy(loadFinance, (s) => s.getOrcamentoComparativo(orcamentoId, query));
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
    return this.lazy(loadFinance, (s) => s.exportarOrcamento(orcamentoId, formato, query));
  }

  getForecastOpcoes(anoExercicio?: number | null): Observable<ForecastOpcoesResponse> {
    return this.lazy(loadFinance, (s) => s.getForecastOpcoes(anoExercicio));
  }

  listarForecasts(query: {
    anoExercicio?: number | null;
    tipoCenario?: TipoCenarioForecast | null;
    status?: StatusVersaoForecast | null;
    filialFiltroId?: number | null;
    somenteAtivos?: boolean;
  } = {}): Observable<ForecastResumo[]> {
    return this.lazy(loadFinance, (s) => s.listarForecasts(query));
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
    return this.lazy(loadFinance, (s) => s.getForecastDetalhe(id, query));
  }

  simularForecastPrevia(payload: CalcularForecastPreviaRequest): Observable<ForecastProjecaoCalculada> {
    return this.lazy(loadFinance, (s) => s.simularForecastPrevia(payload));
  }

  criarForecast(payload: CriarForecastRequest): Observable<ForecastDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.criarForecast(payload));
  }

  atualizarPremissasForecast(
    forecastId: number,
    versaoId: number,
    payload: AtualizarPremissasForecastRequest
  ): Observable<ForecastDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.atualizarPremissasForecast(forecastId, versaoId, payload));
  }

  recalcularForecast(
    forecastId: number,
    versaoId: number,
    payload: { version: number; justificativa?: string }
  ): Observable<ForecastDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.recalcularForecast(forecastId, versaoId, payload));
  }

  publicarVersaoForecast(
    forecastId: number,
    versaoId: number,
    payload: PublicarForecastRequest
  ): Observable<ForecastDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.publicarVersaoForecast(forecastId, versaoId, payload));
  }

  arquivarVersaoForecast(
    forecastId: number,
    versaoId: number,
    payload: ArquivarForecastRequest
  ): Observable<ForecastDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.arquivarVersaoForecast(forecastId, versaoId, payload));
  }

  criarNovaVersaoForecast(
    forecastId: number,
    payload: CriarNovaVersaoForecastRequest = {}
  ): Observable<ForecastDetalheResponse> {
    return this.lazy(loadFinance, (s) => s.criarNovaVersaoForecast(forecastId, payload));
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
    return this.lazy(loadFinance, (s) => s.getForecastComparativoCenarios(forecastId, query));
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
    return this.lazy(loadFinance, (s) => s.getForecastComparativoExercicio(forecastId, query));
  }

  getForecastAcuracia(
    forecastId: number,
    query: { versaoId?: number | null; linhaDre?: number | null } = {}
  ): Observable<ForecastAcuraciaResponse> {
    return this.lazy(loadFinance, (s) => s.getForecastAcuracia(forecastId, query));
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
    return this.lazy(loadFinance, (s) => s.exportarForecast(forecastId, formato, query));
  }

  // --- Fiscal (NF-e / NFC-e) ---

  invoiceEntry(payload: Identifiable, idempotencyKey?: string): Observable<Identifiable> {
    return this.lazy(loadFiscal, (s) => s.invoiceEntry(payload, idempotencyKey));
  }

  preAnalisarNfeXmlFile(file: File): Observable<NfeXmlPreview> {
    return this.lazy(loadFiscal, (s) => s.preAnalisarNfeXmlFile(file));
  }

  preAnalisarNfeXmlTexto(xml: string): Observable<NfeXmlPreview> {
    return this.lazy(loadFiscal, (s) => s.preAnalisarNfeXmlTexto(xml));
  }

  efetivarNfeXml(
    payload: NfeXmlEfetivacaoRequest,
    idempotencyKey?: string
  ): Observable<NotaFiscalEntrada> {
    return this.lazy(loadFiscal, (s) => s.efetivarNfeXml(payload, idempotencyKey));
  }

  listarNfsEntrada(refresh = false): Observable<NotaFiscalEntrada[]> {
    return this.lazy(loadFiscal, (s) => s.listarNfsEntrada(refresh));
  }

  detalharNfEntrada(id: number): Observable<NotaFiscalEntrada> {
    return this.lazy(loadFiscal, (s) => s.detalharNfEntrada(id));
  }

  listarDeParaFornecedor(refresh = false): Observable<ProdutoFornecedor[]> {
    return this.lazy(loadFiscal, (s) => s.listarDeParaFornecedor(refresh));
  }

  // --- Logística e Entregas ---

  getLogisticsParametros(): Observable<LogisticsParametrosFilial> {
    return this.lazy(loadLogistics, (s) => s.getParametros());
  }

  saveLogisticsParametros(payload: LogisticsParametrosFilial): Observable<LogisticsParametrosFilial> {
    return this.lazy(loadLogistics, (s) => s.saveParametros(payload));
  }

  classificarModalidade(payload: ClassificarModalidadeRequest): Observable<ClassificarModalidadeResponse> {
    return this.lazy(loadLogistics, (s) => s.classificarModalidade(payload));
  }

  consultarDisponibilidadeLogistica(query: DisponibilidadeQuery = {}): Observable<DisponibilidadeSlotResponse[]> {
    return this.lazy(loadLogistics, (s) => s.consultarDisponibilidade(query));
  }

  listarPedidosPendentesLogistica(
    query: { q?: string; vendaId?: number; clienteId?: number } = {}
  ): Observable<PedidoPendenteLogistica[]> {
    return this.lazy(loadLogistics, (s) => s.listarPedidosPendentes(query));
  }

  listarAgendamentosLogistica(query: AgendamentoListQuery = {}): Observable<AgendamentoEntrega[]> {
    return this.lazy(loadLogistics, (s) => s.listarAgendamentos(query));
  }

  listarAgendamentosPorVenda(vendaId: number): Observable<AgendamentoEntrega[]> {
    return this.lazy(loadLogistics, (s) => s.listarAgendamentosPorVenda(vendaId));
  }

  listarAgendamentosPorCliente(clienteId: number): Observable<AgendamentoEntrega[]> {
    return this.lazy(loadLogistics, (s) => s.listarAgendamentosPorCliente(clienteId));
  }

  calendarioAgendamentosLogistica(query: CalendarioAgendamentoQuery = {}): Observable<CalendarioAgendamentoDiaResponse[]> {
    return this.lazy(loadLogistics, (s) => s.calendarioAgendamentos(query));
  }

  criarAgendamentoLogistica(
    payload: CriarAgendamentoRequest,
    idempotencyKey?: string
  ): Observable<AgendamentoEntrega> {
    return this.lazy(loadLogistics, (s) => s.criarAgendamento(payload, idempotencyKey));
  }

  reagendarAgendamentoLogistica(id: number, payload: ReagendarAgendamentoRequest): Observable<AgendamentoEntrega> {
    return this.lazy(loadLogistics, (s) => s.reagendarAgendamento(id, payload));
  }

  cancelarAgendamentoLogistica(id: number, payload: CancelarAgendamentoRequest = {}): Observable<AgendamentoEntrega> {
    return this.lazy(loadLogistics, (s) => s.cancelarAgendamento(id, payload));
  }

  listarFilasSeparacao(): Observable<SeparacaoFilaResumoResponse[]> {
    return this.lazy(loadLogistics, (s) => s.listarFilasSeparacao());
  }

  listarSeparacoes(query: SeparacaoListQuery = {}): Observable<PageResponse<SeparacaoLoteResponse>> {
    return this.lazy(loadLogistics, (s) => s.listarSeparacoes(query));
  }

  obterSeparacao(id: number): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.obterSeparacao(id));
  }

  criarSeparacao(payload: CriarSeparacaoRequest, idempotencyKey?: string): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.criarSeparacao(payload, idempotencyKey));
  }

  liberarSeparacao(id: number): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.liberarSeparacao(id));
  }

  iniciarSeparacao(id: number, separadorUsuarioId?: number | null): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.iniciarSeparacao(id, separadorUsuarioId));
  }

  separarItem(loteId: number, itemId: number, payload: SepararItemRequest): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.separarItem(loteId, itemId, payload));
  }

  biparSeparacao(loteId: number, payload: BiparSeparacaoRequest): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.biparSeparacao(loteId, payload));
  }

  finalizarSeparacao(loteId: number, payload: FinalizarSeparacaoRequest = {}): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.finalizarSeparacao(loteId, payload));
  }

  cancelarSeparacao(loteId: number, payload: CancelarSeparacaoRequest): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.cancelarSeparacao(loteId, payload));
  }

  entregarBalcaoSeparacao(
    loteId: number,
    payload: EntregarBalcaoRequest,
    idempotencyKey?: string
  ): Observable<SeparacaoLoteResponse> {
    return this.lazy(loadLogistics, (s) => s.entregarBalcaoSeparacao(loteId, payload, idempotencyKey));
  }

  baixarPdfSeparacao(loteId: number): Observable<Blob> {
    return this.lazy(loadLogistics, (s) => s.baixarPdfSeparacao(loteId));
  }

  iniciarConferencia(
    loteId: number,
    payload: IniciarConferenciaRequest = {},
    idempotencyKey?: string
  ): Observable<ConferenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.iniciarConferencia(loteId, payload, idempotencyKey));
  }

  obterConferenciaDoLote(loteId: number): Observable<ConferenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterConferenciaDoLote(loteId));
  }

  obterConferencia(conferenciaId: number): Observable<ConferenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterConferencia(conferenciaId));
  }

  registrarConferencia(
    conferenciaId: number,
    payload: RegistrarConferenciaRequest
  ): Observable<ConferenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.registrarConferencia(conferenciaId, payload));
  }

  aprovarDivergenciaSeparacao(
    divergenciaId: number,
    payload: AprovarDivergenciaRequest
  ): Observable<DivergenciaSeparacaoResponse> {
    return this.lazy(loadLogistics, (s) => s.aprovarDivergenciaSeparacao(divergenciaId, payload));
  }

  // --- Logística Lote 3: Ordens de Entrega, Cargas/Romaneios e Expedição ---

  listarOrdensEntrega(query: OrdemEntregaListQuery = {}): Observable<PageResponse<OrdemEntregaResponse>> {
    return this.lazy(loadLogistics, (s) => s.listarOrdensEntrega(query));
  }

  obterOrdemEntrega(id: number): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterOrdemEntrega(id));
  }

  obterOrdemEntregaPorQr(token: string): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterOrdemEntregaPorQr(token));
  }

  gerarOrdemEntrega(
    payload: CriarOrdemEntregaRequest,
    idempotencyKey?: string
  ): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.gerarOrdemEntrega(payload, idempotencyKey));
  }

  gerarVolumesOrdem(ordemId: number, payload: GerarVolumesRequest): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.gerarVolumesOrdem(ordemId, payload));
  }

  adicionarVolumeOrdem(ordemId: number, payload: CriarVolumeRequest): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.adicionarVolumeOrdem(ordemId, payload));
  }

  removerVolumeOrdem(ordemId: number, volumeId: number): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.removerVolumeOrdem(ordemId, volumeId));
  }

  vincularDocumentoOrdem(ordemId: number, payload: VincularDocumentoRequest): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.vincularDocumentoOrdem(ordemId, payload));
  }

  removerDocumentoOrdem(ordemId: number, docId: number): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.removerDocumentoOrdem(ordemId, docId));
  }

  reagendarDestinoOrdem(
    ordemId: number,
    payload: ReagendarDestinoOrdemRequest
  ): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.reagendarDestinoOrdem(ordemId, payload));
  }

  cancelarOrdemEntrega(
    ordemId: number,
    payload: CancelarOrdemEntregaRequest
  ): Observable<OrdemEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.cancelarOrdemEntrega(ordemId, payload));
  }

  baixarPdfOrdemEntrega(ordemId: number): Observable<Blob> {
    return this.lazy(loadLogistics, (s) => s.baixarPdfOrdemEntrega(ordemId));
  }

  listarCargas(query: CargaListQuery = {}): Observable<PageResponse<CargaResponse>> {
    return this.lazy(loadLogistics, (s) => s.listarCargas(query));
  }

  obterCarga(id: number): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterCarga(id));
  }

  criarCarga(payload: CriarCargaRequest, idempotencyKey?: string): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.criarCarga(payload, idempotencyKey));
  }

  atualizarCarga(id: number, payload: AtualizarCargaRequest): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.atualizarCarga(id, payload));
  }

  adicionarOrdensCarga(id: number, payload: AdicionarOrdensCargaRequest): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.adicionarOrdensCarga(id, payload));
  }

  removerOrdemCarga(id: number, ordemId: number): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.removerOrdemCarga(id, ordemId));
  }

  reordenarParadasCarga(id: number, payload: ReordenarParadasRequest): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.reordenarParadasCarga(id, payload));
  }

  cancelarCarga(id: number, payload: CancelarCargaRequest): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.cancelarCarga(id, payload));
  }

  obterRomaneioPorCliente(id: number): Observable<RomaneioConsolidadoClientesResponse> {
    return this.lazy(loadLogistics, (s) => s.obterRomaneioPorCliente(id));
  }

  baixarPdfRomaneio(id: number, agruparPorCliente = false): Observable<Blob> {
    return this.lazy(loadLogistics, (s) => s.baixarPdfRomaneio(id, agruparPorCliente));
  }

  baixarPdfCarregamentoLifo(id: number): Observable<Blob> {
    return this.lazy(loadLogistics, (s) => s.baixarPdfCarregamentoLifo(id));
  }

  avaliarChecklistSaida(id: number): Observable<ChecklistSaidaResponse> {
    return this.lazy(loadLogistics, (s) => s.avaliarChecklistSaida(id));
  }

  iniciarCarregamentoCarga(id: number): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.iniciarCarregamentoCarga(id));
  }

  registrarCarregamentoCarga(
    id: number,
    payload: RegistrarCarregamentoRequest,
    idempotencyKey?: string
  ): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.registrarCarregamentoCarga(id, payload, idempotencyKey));
  }

  finalizarCarregamentoCarga(
    id: number,
    payload: FinalizarCarregamentoRequest = {}
  ): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.finalizarCarregamentoCarga(id, payload));
  }

  autorizarSaidaCarga(
    id: number,
    payload: AutorizarSaidaRequest = {},
    idempotencyKey?: string
  ): Observable<CargaResponse> {
    return this.lazy(loadLogistics, (s) => s.autorizarSaidaCarga(id, payload, idempotencyKey));
  }

  // --- Logística Lote 4: Transporte, Acompanhamento Cronológico, POD, Evidências LGPD e Outbox ---

  obterTimelineOrdem(ordemId: number): Observable<TimelineOrdemResponse> {
    return this.lazy(loadLogistics, (s) => s.obterTimelineOrdem(ordemId));
  }

  listarMinhasCargasMotorista(): Observable<MotoristaCargaResponse[]> {
    return this.lazy(loadLogistics, (s) => s.listarMinhasCargasMotorista());
  }

  registrarChegadaOrdem(
    ordemId: number,
    payload: RegistrarChegadaRequest = {},
    idempotencyKey?: string
  ): Observable<ChegadaResponse> {
    return this.lazy(loadLogistics, (s) => s.registrarChegadaOrdem(ordemId, payload, idempotencyKey));
  }

  uploadEvidenciaMultipart(
    arquivo: Blob | File,
    params: UploadEvidenciaMultipartParams,
    fileName?: string
  ): Observable<EvidenciaArquivoResponse> {
    return this.lazy(loadLogistics, (s) => s.uploadEvidenciaMultipart(arquivo, params, fileName));
  }

  uploadEvidenciaBase64(payload: UploadEvidenciaBase64Request): Observable<EvidenciaArquivoResponse> {
    return this.lazy(loadLogistics, (s) => s.uploadEvidenciaBase64(payload));
  }

  baixarEvidenciaConteudo(evidenciaId: number): Observable<Blob> {
    return this.lazy(loadLogistics, (s) => s.baixarEvidenciaConteudo(evidenciaId));
  }

  registrarPodOrdem(
    ordemId: number,
    payload: RegistrarPodRequest,
    idempotencyKey?: string
  ): Observable<ComprovanteEntregaResponse> {
    return this.lazy(loadLogistics, (s) => s.registrarPodOrdem(ordemId, payload, idempotencyKey));
  }

  registrarQualidadeOrdem(
    ordemId: number,
    payload: RegistrarQuestionarioRequest
  ): Observable<QuestionarioQualidadeResponse> {
    return this.lazy(loadLogistics, (s) => s.registrarQualidadeOrdem(ordemId, payload));
  }

  encerrarCargaTransporte(
    cargaId: number,
    payload: EncerrarCargaRequest = {}
  ): Observable<EncerrarCargaResponse> {
    return this.lazy(loadLogistics, (s) => s.encerrarCargaTransporte(cargaId, payload));
  }

  listarNotificacoesLogistica(
    query: NotificacaoOutboxListQuery = {}
  ): Observable<PageResponse<NotificacaoOutboxResponse>> {
    return this.lazy(loadLogistics, (s) => s.listarNotificacoesLogistica(query));
  }

  // --- Lote 5: Ocorrências, Retornos, Dashboard, Indicadores e 20 Relatórios ---

  listarOcorrenciasLogistica(query: OcorrenciaListQuery = {}): Observable<PageResponse<OcorrenciaResponse>> {
    return this.lazy(loadLogistics, (s) => s.listarOcorrencias(query));
  }

  obterOcorrenciaLogistica(id: number): Observable<OcorrenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterOcorrencia(id));
  }

  criarOcorrenciaLogistica(
    payload: CriarOcorrenciaRequest,
    idempotencyKey?: string
  ): Observable<OcorrenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.criarOcorrencia(payload, idempotencyKey));
  }

  tratarOcorrenciaLogistica(id: number, payload: TratarOcorrenciaRequest): Observable<OcorrenciaResponse> {
    return this.lazy(loadLogistics, (s) => s.tratarOcorrencia(id, payload));
  }

  listarRetornosLogistica(query: RetornoListQuery = {}): Observable<PageResponse<RetornoMercadoriaResponse>> {
    return this.lazy(loadLogistics, (s) => s.listarRetornos(query));
  }

  obterRetornoLogistica(id: number): Observable<RetornoMercadoriaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterRetorno(id));
  }

  abrirRetornoLogistica(
    payload: AbrirRetornoRequest,
    idempotencyKey?: string
  ): Observable<RetornoMercadoriaResponse> {
    return this.lazy(loadLogistics, (s) => s.abrirRetorno(payload, idempotencyKey));
  }

  conferirRetornoLogistica(
    id: number,
    payload: ConferirRetornoRequest,
    idempotencyKey?: string
  ): Observable<RetornoMercadoriaResponse> {
    return this.lazy(loadLogistics, (s) => s.conferirRetorno(id, payload, idempotencyKey));
  }

  encerrarCargaRetornoLogistica(cargaId: number): Observable<RetornoMercadoriaResponse> {
    return this.lazy(loadLogistics, (s) => s.encerrarCargaRetorno(cargaId));
  }

  obterDashboardLogistica(query: DashboardLogisticaQuery = {}): Observable<DashboardLogisticaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterDashboardLogistica(query));
  }

  obterIndicadoresLogistica(query: DashboardLogisticaQuery = {}): Observable<IndicadoresLogisticaResponse> {
    return this.lazy(loadLogistics, (s) => s.obterIndicadoresLogistica(query));
  }

  listarCatalogoRelatoriosLogistica(): Observable<CatalogoRelatorioItemDto[]> {
    return this.lazy(loadLogistics, (s) => s.listarCatalogoRelatoriosLogistica());
  }

  executarRelatorioLogistico(
    tipo: TipoRelatorioLogistico,
    filtro: FiltroRelatorioLogistico = {}
  ): Observable<RelatorioLogisticoResponse> {
    return this.lazy(loadLogistics, (s) => s.executarRelatorioLogistico(tipo, filtro));
  }

  exportarRelatorioLogistico(
    tipo: TipoRelatorioLogistico,
    formato: FormatoExportacaoRelatorio = 'CSV',
    filtro: FiltroRelatorioLogistico = {}
  ): Observable<Blob> {
    return this.lazy(loadLogistics, (s) => s.exportarRelatorioLogistico(tipo, formato, filtro));
  }
}
