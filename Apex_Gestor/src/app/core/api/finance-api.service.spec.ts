import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { AuthService } from '../auth.service';
import { ApiTransportService } from './api-transport.service';
import { FinanceApiService } from './finance-api.service';

describe('FinanceApiService', () => {
  let service: FinanceApiService;
  let transport: ApiTransportService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        ApiTransportService,
        FinanceApiService,
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => p } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(true) } },
        { provide: AuthService, useValue: { user: () => ({ login: 'qa', roles: ['ROLE_DONO'] }) } }
      ]
    });
    service = TestBed.inject(FinanceApiService);
    transport = TestBed.inject(ApiTransportService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  const flushGet = (expectedUrl: string, body: string | object | null = []) => {
    const req = httpMock.expectOne((r) => r.method === 'GET' && r.urlWithParams === expectedUrl);
    req.flush(body);
  };

  it('cobre endpoints operacionais de contas, despesas e relatorios', () => {
    service.accountsReceivable().subscribe();
    flushGet('/api/financeiro/operacional/contas-receber', []);

    service.accountsPayable().subscribe();
    flushGet('/api/financeiro/operacional/contas-pagar', []);

    service.createAccountPayable({ descricao: 'Aluguel' }).subscribe();
    httpMock.expectOne('/api/financeiro/operacional/contas-pagar').flush({ id: 1 });

    service.expenses().subscribe();
    flushGet('/api/despesas', []);

    service.expenseTypes().subscribe();
    flushGet('/api/despesas/tipos', []);

    service.listTiposDespesa({ refresh: true }).subscribe();
    flushGet('/api/despesas/tipos', []);

    service.createTipoDespesa({ nome: 'Fixa' }).subscribe();
    httpMock.expectOne('/api/despesas/tipos').flush({ id: 1 });

    service.updateTipoDespesa(1, { nome: 'Variavel' }).subscribe();
    httpMock.expectOne('/api/despesas/tipos/1').flush({ id: 1 });

    service.pagarDespesa(10).subscribe();
    const payNoDate = httpMock.expectOne('/api/despesas/10/pagar');
    expect(payNoDate.request.body).toEqual({});
    payNoDate.flush({});

    service.pagarDespesa(10, '2026-12-01').subscribe();
    const payWithDate = httpMock.expectOne('/api/despesas/10/pagar');
    expect(payWithDate.request.body).toEqual({ dataPagamento: '2026-12-01' });
    payWithDate.flush({});

    service.financialReport('2026-01-01', '2026-12-31').subscribe();
    flushGet('/api/relatorios/financeiro?inicio=2026-01-01&fim=2026-12-31', {});

    service.operationalReport('vendas').subscribe();
    flushGet('/api/relatorios/vendas', {});

    service.laborCalculation({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/calculos/trabalhista').flush({});
    service.taxCalculation({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/calculos/tributario').flush({});
    service.admCalcCalculation({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/calculos/admcalc').flush({});
    service.pricingCalculation({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/precificacao').flush({});
  });

  it('cobre fundacao financeira (plano de contas, centros de custo, regras, classificacoes e consolidacao)', () => {
    service.listPlanoContas(true).subscribe();
    flushGet('/api/financeiro/plano-contas?somenteAtivos=true', []);

    service.getPlanoContasTree(false).subscribe();
    flushGet('/api/financeiro/plano-contas/arvore?somenteAtivos=false', []);

    service.bootstrapPlanoContasPadrao().subscribe();
    httpMock.expectOne('/api/financeiro/plano-contas/inicializar-padrao').flush({});

    service.createPlanoConta({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/plano-contas').flush({});

    service.updatePlanoConta(5, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/plano-contas/5').flush({});

    service.togglePlanoContaStatus(5, false).subscribe();
    httpMock.expectOne('/api/financeiro/plano-contas/5/status?ativo=false').flush({});

    service.listCentrosCusto(true).subscribe();
    flushGet('/api/financeiro/centros-custo?somenteAtivos=true', []);

    service.bootstrapCentrosCustoPadrao().subscribe();
    httpMock.expectOne('/api/financeiro/centros-custo/inicializar-padrao').flush({});

    service.createCentroCusto({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/centros-custo').flush({});

    service.updateCentroCusto(3, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/centros-custo/3').flush({});

    service.toggleCentroCustoStatus(3, true).subscribe();
    httpMock.expectOne('/api/financeiro/centros-custo/3/status?ativo=true').flush({});

    service.listRegrasClassificacao('DESPESA', true).subscribe();
    flushGet('/api/financeiro/classificacoes/regras?origemTipo=DESPESA&somenteAtivas=true', []);

    service.createRegraClassificacao({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/classificacoes/regras').flush({});

    service.updateRegraClassificacao(7, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/classificacoes/regras/7').flush({});

    service.toggleRegraClassificacaoStatus(7, false).subscribe();
    httpMock.expectOne('/api/financeiro/classificacoes/regras/7/status?ativo=false').flush({});

    service.getPendenciasClassificacao('DESPESA').subscribe();
    flushGet('/api/financeiro/classificacoes/pendentes?origemTipo=DESPESA', {});

    service.aplicarClassificacaoAutomatica('DESPESA').subscribe();
    httpMock.expectOne('/api/financeiro/classificacoes/aplicar-automatico?origemTipo=DESPESA').flush({});

    service.reclassificarManualmente({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/classificacoes/manual').flush({});

    service.getConsolidacaoCompetencia('2026-11').subscribe();
    flushGet('/api/financeiro/consolidacao/competencia?competencia=2026-11', {});

    service.recalcularConsolidacaoCompetencia('2026-11').subscribe((res) => expect(res).toBeTruthy());
    httpMock.expectOne('/api/financeiro/consolidacao/competencia/recalcular?competencia=2026-11').flush({});
  });

  it('cobre DRE, Fluxo de Caixa, Conciliacao e Indicadores com query vazia e populada', () => {
    service.getDreGerencial().subscribe();
    flushGet('/api/financeiro/dre', {});

    service.getDreGerencial({
      tipoPeriodo: 'MENSAL',
      competencia: '2026-11',
      ano: 2026,
      trimestre: 4,
      semestre: 2,
      centroCustoId: 1,
      filialFiltroId: 2,
      consolidarFiliais: true
    }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/dre' && r.params.get('ano') === '2026').flush({});

    service.getDreLancamentos().subscribe();
    flushGet('/api/financeiro/dre/lancamentos', {});
    service.getDreLancamentos({ numeroLinha: 5, codigoLinha: 'REC', grupoDre: 'G', planoContaId: 10 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/dre/lancamentos' && r.params.get('numeroLinha') === '5').flush({});

    service.getDreEvolucao().subscribe();
    flushGet('/api/financeiro/dre/evolucao', {});
    service.getDreEvolucao({ meses: 6, centroCustoId: 1, filialFiltroId: 2, consolidarFiliais: true }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/dre/evolucao' && r.params.get('meses') === '6').flush({});

    service.getDreComparativoFiliais({}).subscribe();
    flushGet('/api/financeiro/dre/comparativo-filiais', {});

    service.exportarDreCsv({}).subscribe();
    httpMock.expectOne('/api/financeiro/dre/exportar?formato=CSV').flush('csv');

    service.exportarDreJson({ ano: 2026 }).subscribe();
    flushGet('/api/financeiro/dre/exportar?ano=2026&formato=JSON', {});

    service.getFluxoCaixaPainel().subscribe();
    flushGet('/api/financeiro/fluxo-caixa', {});
    service.getFluxoCaixaPainel({ contaFinanceiraId: 1, centroCustoId: 2, filialFiltroId: 3, consolidarFiliais: false }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/fluxo-caixa' && r.params.get('contaFinanceiraId') === '1').flush({});

    service.simularFluxoCaixa({} as never, {}).subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/simular').flush([]);

    service.listContasFinanceiras(false).subscribe();
    flushGet('/api/financeiro/fluxo-caixa/contas', []);
    service.listContasFinanceiras(true).subscribe();
    flushGet('/api/financeiro/fluxo-caixa/contas?consolidarFiliais=true', []);

    service.bootstrapContasFinanceiras().subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/contas/bootstrap').flush([]);
    service.createContaFinanceira({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/contas').flush({});
    service.updateContaFinanceira(1, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/contas/1').flush({});

    service.gerarParcelasFluxoCaixa({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/parcelas/gerar').flush([]);
    service.baixarContaReceber(1, {} as never, 'k-rec').subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/contas-receber/1/baixar').flush({});
    service.baixarContaPagar(2, {} as never, 'k-pag').subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/contas-pagar/2/baixar').flush({});
    service.transferirEntreContas({} as never, 'k-trf').subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/transferencias').flush([]);
    service.estornarMovimentacaoFinanceira(9, {} as never, 'k-est').subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/movimentacoes/9/estornar').flush({});

    service.getConciliacaoFinanceira(null).subscribe();
    flushGet('/api/financeiro/fluxo-caixa/conciliacao', {});
    service.getConciliacaoFinanceira(4).subscribe();
    flushGet('/api/financeiro/fluxo-caixa/conciliacao?contaFinanceiraId=4', {});
    service.importarExtratoConciliacao({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/conciliacao/importar').flush({});
    service.conciliarManualmente({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/fluxo-caixa/conciliacao/conciliar').flush({});

    service.getIndicadoresPainel().subscribe();
    flushGet('/api/financeiro/indicadores', {});
    service.getIndicadoresPainel({ competencia: '2026-11', filialId: 2, consolidarFiliais: true }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/indicadores' && r.params.get('filialId') === '2').flush({});

    service.getIndicadoresParametros().subscribe();
    flushGet('/api/financeiro/indicadores/parametros', {});
    service.salvarIndicadoresParametros({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/indicadores/parametros').flush({});

    service.getBalancoPatrimonialGerencial('2026-11').subscribe();
    flushGet('/api/financeiro/indicadores/balanco-patrimonial?competencia=2026-11', {});
    service.salvarBalancoPatrimonialGerencial({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/indicadores/balanco-patrimonial').flush({});

    service.simularPrecificacaoInteligente({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/indicadores/precificacao/simular').flush({});
    service.aplicarPrecoProdutoAutorizado({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/indicadores/precificacao/aplicar-preco').flush({});
    service.simularInvestimentoIndicadores({} as never, '2026-11').subscribe((res) => expect(res).toBeTruthy());
    httpMock.expectOne('/api/financeiro/indicadores/investimentos/simular?competencia=2026-11').flush({});
  });

  it('cobre Orcamentos e Forecast com todos os filtros nulos vs preenchidos', () => {
    const spyInv = spyOn(transport, 'invalidate').and.callThrough();

    service.getOrcamentoOpcoes().subscribe();
    flushGet('/api/financeiro/orcamentos/opcoes', {});
    service.getOrcamentoOpcoes(2026).subscribe();
    flushGet('/api/financeiro/orcamentos/opcoes?anoReferencia=2026', {});

    service.listarOrcamentos().subscribe();
    flushGet('/api/financeiro/orcamentos', []);
    service.listarOrcamentos({ anoReferencia: 2026, periodicidade: 'ANUAL', status: 'APROVADO', filialFiltroId: 1, somenteAtivos: true }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/orcamentos' && r.params.get('periodicidade') === 'ANUAL').flush([]);

    service.getOrcamentoDashboard().subscribe();
    flushGet('/api/financeiro/orcamentos/dashboard', {});
    service.getOrcamentoDashboard({ orcamentoId: 5, anoReferencia: 2026, periodicidade: 'MENSAL', filialFiltroId: 1, consolidarFiliais: true, centroCustoFiltroId: 2 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/orcamentos/dashboard' && r.params.get('orcamentoId') === '5').flush({});

    service.getOrcamentoDetalhe(5, null).subscribe();
    flushGet('/api/financeiro/orcamentos/5', {});
    service.getOrcamentoDetalhe(5, 11).subscribe();
    flushGet('/api/financeiro/orcamentos/5?versaoId=11', {});

    service.criarOrcamento({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/orcamentos').flush({});
    service.atualizarItensOrcamento(5, 11, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/orcamentos/5/versoes/11/itens').flush({});
    service.gerarBaseHistoricaOrcamento(5, 11, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/orcamentos/5/versoes/11/gerar-base-historica').flush({});
    service.transicionarVersaoOrcamento(5, 11, { acao: 'SUBMETER', version: 0, idempotencyKey: 'orc-k1' } as never).subscribe();
    httpMock.expectOne('/api/financeiro/orcamentos/5/versoes/11/transicao').flush({});
    service.criarNovaVersaoOrcamento(5).subscribe();
    httpMock.expectOne('/api/financeiro/orcamentos/5/nova-versao').flush({});

    service.getOrcamentoComparativo(5).subscribe();
    flushGet('/api/financeiro/orcamentos/5/comparativo', {});
    service.getOrcamentoComparativo(5, { versaoId: 11, filialFiltroId: 2, consolidarFiliais: true, centroCustoFiltroId: 3 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/orcamentos/5/comparativo' && r.params.get('versaoId') === '11').flush({});

    service.exportarOrcamento(5, 'CSV').subscribe();
    httpMock.expectOne('/api/financeiro/orcamentos/5/exportar?formato=CSV').flush('csv');
    service.exportarOrcamento(5, 'JSON', { versaoId: 11, filialFiltroId: 2, consolidarFiliais: false, centroCustoFiltroId: 3 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/orcamentos/5/exportar' && r.params.get('formato') === 'JSON').flush('{}');

    // Forecast
    service.getForecastOpcoes(null).subscribe();
    flushGet('/api/financeiro/forecast/opcoes', {});
    service.getForecastOpcoes(2026).subscribe();
    flushGet('/api/financeiro/forecast/opcoes?anoExercicio=2026', {});

    service.listarForecasts().subscribe();
    flushGet('/api/financeiro/forecast', []);
    service.listarForecasts({ anoExercicio: 2026, tipoCenario: 'REALISTA', status: 'PUBLICADO', filialFiltroId: 1, somenteAtivos: true }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/forecast' && r.params.get('tipoCenario') === 'REALISTA').flush([]);

    service.getForecastDetalhe(9).subscribe();
    flushGet('/api/financeiro/forecast/9', {});
    service.getForecastDetalhe(9, { versaoId: 2, filialFiltroId: 1, consolidarFiliais: true, centroCustoFiltroId: 3 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/forecast/9' && r.params.get('versaoId') === '2').flush({});

    service.simularForecastPrevia({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/simular-previa').flush({});
    service.criarForecast({} as never).subscribe();
    httpMock.expectOne('/api/financeiro/forecast').flush({});
    service.atualizarPremissasForecast(9, 2, {} as never).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/versoes/2/premissas').flush({});
    service.recalcularForecast(9, 2, { version: 0 }).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/versoes/2/recalcular').flush({});
    service.publicarVersaoForecast(9, 2, { version: 0 } as never).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/versoes/2/publicar').flush({});
    service.arquivarVersaoForecast(9, 2, { version: 0 } as never).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/versoes/2/arquivar').flush({});
    service.criarNovaVersaoForecast(9).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/nova-versao').flush({});

    service.getForecastComparativoCenarios(9).subscribe();
    flushGet('/api/financeiro/forecast/9/comparativo-cenarios', {});
    service.getForecastComparativoCenarios(9, { versaoId: 2, filialFiltroId: 1, consolidarFiliais: false, centroCustoFiltroId: 3 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/forecast/9/comparativo-cenarios' && r.params.get('versaoId') === '2').flush({});

    service.getForecastComparativoExercicio(9).subscribe();
    flushGet('/api/financeiro/forecast/9/comparativo-exercicio', {});
    service.getForecastComparativoExercicio(9, { versaoId: 2, orcamentoId: 5, filialFiltroId: 1, consolidarFiliais: true, centroCustoFiltroId: 3 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/forecast/9/comparativo-exercicio' && r.params.get('orcamentoId') === '5').flush({});

    service.getForecastAcuracia(9).subscribe();
    flushGet('/api/financeiro/forecast/9/acuracia', {});
    service.getForecastAcuracia(9, { versaoId: 2, linhaDre: 5 }).subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/acuracia?versaoId=2&linhaDre=5').flush({});

    service.exportarForecast(9, 'CSV').subscribe();
    httpMock.expectOne('/api/financeiro/forecast/9/exportar?formato=CSV').flush('csv');
    service.exportarForecast(9, 'JSON', { versaoId: 2, filialFiltroId: 1, consolidarFiliais: true, centroCustoFiltroId: 3 }).subscribe();
    httpMock.expectOne((r) => r.url === '/api/financeiro/forecast/9/exportar' && r.params.get('formato') === 'JSON').flush('{}');

    expect(spyInv).toHaveBeenCalledWith('/api/financeiro/orcamentos');
    expect(spyInv).toHaveBeenCalledWith('/api/financeiro/forecast');
  });
});
