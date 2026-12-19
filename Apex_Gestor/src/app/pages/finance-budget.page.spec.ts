import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  albumsOutline,
  analyticsOutline,
  barChartOutline,
  calculatorOutline,
  layersOutline,
  pieChartOutline,
  shieldCheckmarkOutline,
  speedometerOutline,
  timeOutline,
  trendingUpOutline,
  walletOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { routes } from '../app.routes';
import { APEX_NAV_ITEMS } from '../core/feature-menu.config';
import {
  OrcamentoComparativoResponse,
  OrcamentoDashboardResponse,
  OrcamentoDetalheResponse,
  OrcamentoOpcoesResponse,
  OrcamentoResumo
} from '../core/models';
import { FinanceBudgetPage } from './finance-budget.page';

describe('FinanceBudgetPage', () => {
  let fixture: ComponentFixture<FinanceBudgetPage>;
  let component: FinanceBudgetPage;
  let api: jasmine.SpyObj<ApexApiService>;
  const userSignal = signal<{ login: string; roles: string[] } | null>({
    login: 'dono',
    roles: ['ROLE_DONO']
  });

  const sampleOpcoes: OrcamentoOpcoesResponse = {
    filiais: [
      { idFilial: 1, codigo: 'F1', nome: 'Matriz Centro' },
      { idFilial: 2, codigo: 'F2', nome: 'Filial Sul' }
    ],
    planoContas: [
      {
        idPlanoConta: 1,
        contaPaiId: null,
        codigo: '1',
        nome: 'Receita Bruta',
        tipoConta: 'RECEITA',
        natureza: 'CREDITO',
        classificacaoCusto: 'NAO_APLICAVEL',
        grupoDre: 'RECEITA_BRUTA',
        ordemExibicao: 10,
        aceitaLancamento: false,
        sistemaPadrao: true,
        ativo: true,
        filhas: [
          {
            idPlanoConta: 10,
            contaPaiId: 1,
            codigo: '1.01',
            nome: 'Vendas PDV',
            tipoConta: 'RECEITA',
            natureza: 'CREDITO',
            classificacaoCusto: 'VARIAVEL',
            grupoDre: 'RECEITA_BRUTA',
            ordemExibicao: 20,
            aceitaLancamento: true,
            sistemaPadrao: true,
            ativo: true,
            filhas: []
          }
        ]
      }
    ],
    centrosCusto: [
      {
        idCentroCusto: 5,
        codigo: 'CC-COM',
        nome: 'Comercial',
        tipoOperacional: 'COMERCIAL',
        ativo: true
      }
    ],
    parametrosInteligencia: {
      segmentoNegocio: 'VAREJO',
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
    },
    alcadaGerenteMaximo: 10000,
    exigirAprovadorDistinto: true,
    permitirExcecaoUnipessoal: false,
    autoaprovacaoPermitidaParaUsuarioAtual: false,
    competenciasEncerradas: ['2026-01']
  };

  const sampleResumo: OrcamentoResumo = {
    idOrcamento: 100,
    empresaId: 1,
    filialId: 1,
    filialNome: 'Matriz Centro',
    codigo: 'ORC-2026',
    nome: 'Orçamento Anual 2026',
    periodicidade: 'ANUAL',
    anoReferencia: 2026,
    mesInicio: 1,
    mesFim: 12,
    dataInicio: '2026-01-01',
    dataFim: '2026-12-31',
    escopoMultifilial: true,
    versaoVigenteId: 101,
    versaoVigenteNumero: 1,
    statusVigente: 'APROVADO',
    totalVersoes: 1,
    totalReceitasOrcadas: 120000,
    totalDespesasOrcadas: 40000,
    resultadoLiquidoOrcado: 80000,
    periodoEncerrado: false,
    ativo: true,
    criadoPor: 'fin',
    criadoEm: '2026-11-18T10:00:00',
    version: 0
  };

  const sampleDashboard: OrcamentoDashboardResponse = {
    orcamentoDestaque: sampleResumo,
    indicadores: {
      receitaBrutaOrcada: 120000,
      receitaBrutaRealizada: 100000,
      receitaLiquidaOrcada: 120000,
      receitaLiquidaRealizada: 100000,
      deducoesOrcadas: 0,
      deducoesRealizadas: 0,
      cmvOrcado: 0,
      cmvRealizado: 0,
      lucroBrutoOrcado: 120000,
      lucroBrutoRealizado: 100000,
      despesaOrcada: 40000,
      despesaRealizada: 32000,
      lucroOrcado: 80000,
      lucroRealizado: 68000,
      margemOrcadaPercentual: 66.67,
      margemRealizadaPercentual: 68.0,
      investimentoOrcado: 0,
      desvioAbsolutoReceita: -20000,
      desvioPercentualReceita: -16.67,
      desvioAbsolutoDespesa: -8000,
      desvioPercentualDespesa: -20.0,
      desvioAbsolutoLucro: -12000,
      desvioPercentualLucro: -15.0,
      saldoOrcamentarioReceita: -20000,
      saldoOrcamentarioDespesa: 8000,
      saldoOrcamentarioLucro: -12000,
      percentualExecucaoReceita: 83.33,
      percentualExecucaoDespesa: 80.0,
      percentualExecucaoGeral: 82.5,
      valorComprometidoEmAberto: 2000,
      valorComprometidoTotal: 34000,
      percentualComprometimentoOrcamento: 85.0,
      receitaProjetadaEncerramento: 110000,
      despesaProjetadaEncerramento: 36000,
      lucroProjetadoEncerramento: 74000,
      margemProjetadaPercentual: 67.27,
      classificacaoDesvioReceita: 'DESFAVORAVEL',
      classificacaoDesvioDespesa: 'FAVORAVEL',
      classificacaoDesvioLucro: 'DESFAVORAVEL',
      lancamentosSemClassificacao: 2,
      valorSemClassificacao: 500,
      premissaProjecao: 'Período em andamento.'
    },
    evolucaoMensal: [
      {
        competenciaAnoMes: '2026-11',
        rotuloMes: 'nov/26',
        competenciaEncerrada: false,
        receitaOrcada: 10000,
        receitaRealizada: 9000,
        despesaOrcada: 4000,
        despesaRealizada: 3200,
        despesaComprometida: 3500,
        lucroOrcado: 6000,
        lucroRealizado: 5800,
        lucroProjetado: 5900
      }
    ],
    porGrupoDre: [
      {
        referenciaId: null,
        codigo: 'DESPESA_PESSOAL',
        nome: 'Despesas com Pessoal',
        tipoInterpretacao: 'DESPESA',
        valorOrcado: 40000,
        valorRealizado: 32000,
        valorComprometidoTotal: 34000,
        valorProjetado: 36000,
        desvioAbsoluto: -8000,
        desvioPercentual: -20,
        saldoOrcamentario: 8000,
        percentualExecucao: 80,
        classificacaoDesvio: 'FAVORAVEL'
      }
    ],
    porCentroCusto: [],
    porFilial: [],
    topDesviosFavoraveis: [],
    topDesviosDesfavoraveis: [],
    orcamentosDisponiveis: [sampleResumo],
    semOrcamentoNoFiltro: false,
    mensagemStatus: 'OK',
    alertas: []
  };

  const sampleDetalhe: OrcamentoDetalheResponse = {
    orcamento: sampleResumo,
    versaoSelecionada: {
      idOrcamentoVersao: 101,
      numeroVersao: 1,
      rotuloVersao: 'v1 - Baseline Inicial',
      status: 'APROVADO',
      vigente: true,
      totalReceitasOrcadas: 120000,
      totalDeducoesOrcadas: 0,
      totalCmvOrcado: 0,
      totalDespesasOrcadas: 40000,
      totalInvestimentosOrcados: 0,
      resultadoLiquidoOrcado: 80000,
      margemLiquidaOrcadaPct: 66.67,
      snapshotHash: 'a'.repeat(64),
      submetidoPorUsuarioId: 2,
      submetidoPor: 'fin',
      aprovadoPorUsuarioId: 1,
      aprovadoPor: 'dono',
      criadoPor: 'fin',
      criadoEm: '2026-11-18T10:00:00',
      version: 2
    },
    versoes: [],
    itens: [
      {
        idOrcamentoItem: 50,
        planoContaId: 10,
        contaPaiId: 1,
        planoContaCodigo: '1.01',
        planoContaNome: 'Vendas PDV',
        tipoConta: 'RECEITA',
        natureza: 'CREDITO',
        classificacaoCusto: 'VARIAVEL',
        grupoDre: 'RECEITA_BRUTA',
        competenciaAnoMes: '2026-11',
        competenciaEncerrada: false,
        valorOrcado: 10000,
        version: 0
      }
    ],
    historicoAprovacoes: [
      {
        idOrcamentoAprovacao: 70,
        orcamentoVersaoId: 101,
        acao: 'APROVADO',
        statusAnterior: 'SUBMETIDO',
        statusNovo: 'APROVADO',
        usuarioId: 1,
        usuarioLogin: 'dono',
        papelUsuario: 'ROLE_DONO',
        parecer: 'Aprovado dentro da alçada anual.',
        autoaprovacaoUnipessoal: false,
        snapshotHash: 'a'.repeat(64),
        criadoEm: '2026-11-18T11:00:00'
      }
    ],
    podeEditarItens: false,
    podeSubmeter: false,
    podeAprovar: false,
    podeReabrir: false,
    podeCriarNovaVersao: true,
    bloqueioSodMesmoUsuario: false,
    motivoBloqueioEdicaoOuSod: 'Versão aprovada e imutável.'
  };

  const sampleComparativo: OrcamentoComparativoResponse = {
    orcamentoId: 100,
    versaoId: 101,
    numeroVersao: 1,
    rotuloVersao: 'v1 - Baseline Inicial',
    statusVersao: 'APROVADO',
    codigoOrcamento: 'ORC-2026',
    nomeOrcamento: 'Orçamento Anual 2026',
    periodicidade: 'ANUAL',
    dataInicio: '2026-01-01',
    dataFim: '2026-12-31',
    empresaId: 1,
    filialFiltroId: 1,
    consolidadoEmpresa: false,
    indicadores: sampleDashboard.indicadores!,
    linhasHierarquicas: [
      {
        planoContaId: 1,
        contaPaiId: null,
        codigo: '1',
        nome: 'Receita Bruta',
        tipoConta: 'RECEITA',
        natureza: 'CREDITO',
        classificacaoCusto: 'NAO_APLICAVEL',
        grupoDre: 'RECEITA_BRUTA',
        sintetica: true,
        valorOrcado: 120000,
        valorRealizado: 100000,
        valorComprometidoEmAberto: 0,
        valorComprometidoTotal: 100000,
        valorProjetado: 110000,
        desvioAbsoluto: -20000,
        desvioPercentual: -16.67,
        saldoOrcamentario: -20000,
        percentualExecucao: 83.33,
        percentualComprometimento: 83.33,
        classificacaoDesvio: 'DESFAVORAVEL',
        statusSemaforo: 'AMARELO',
        filhas: []
      }
    ],
    porGrupoDre: sampleDashboard.porGrupoDre,
    porCentroCusto: [],
    porFilial: [],
    serieMensal: sampleDashboard.evolucaoMensal,
    alertasClassificacao: ['2 lançamentos sem classificação']
  };

  beforeAll(() => {
    addIcons({
      'albums-outline': albumsOutline,
      'analytics-outline': analyticsOutline,
      'bar-chart-outline': barChartOutline,
      'calculator-outline': calculatorOutline,
      'layers-outline': layersOutline,
      'pie-chart-outline': pieChartOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline,
      'speedometer-outline': speedometerOutline,
      'time-outline': timeOutline,
      'trending-up-outline': trendingUpOutline,
      'wallet-outline': walletOutline
    });
  });

  beforeEach(async () => {
    userSignal.set({ login: 'dono', roles: ['ROLE_DONO'] });
    api = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'getOrcamentoOpcoes',
      'listarOrcamentos',
      'getOrcamentoDashboard',
      'getOrcamentoDetalhe',
      'getOrcamentoComparativo',
      'criarOrcamento',
      'atualizarItensOrcamento',
      'gerarBaseHistoricaOrcamento',
      'transicionarVersaoOrcamento',
      'criarNovaVersaoOrcamento',
      'exportarOrcamento'
    ]);

    api.getOrcamentoOpcoes.and.returnValue(of(sampleOpcoes));
    api.listarOrcamentos.and.returnValue(of([sampleResumo]));
    api.getOrcamentoDashboard.and.returnValue(of(sampleDashboard));
    api.getOrcamentoDetalhe.and.returnValue(of(sampleDetalhe));
    api.getOrcamentoComparativo.and.returnValue(of(sampleComparativo));
    api.criarOrcamento.and.returnValue(of(sampleDetalhe));
    api.criarNovaVersaoOrcamento.and.returnValue(of(sampleDetalhe));
    api.transicionarVersaoOrcamento.and.returnValue(of(sampleDetalhe));
    api.exportarOrcamento.and.returnValue(of('Codigo;Conta\n1;Receita'));

    await TestBed.configureTestingModule({
      imports: [FinanceBudgetPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: api },
        { provide: AuthService, useValue: { user: userSignal } }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(FinanceBudgetPage);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('registers /finance/budget route and menu entry with FINANCIAL_CORE + ADVANCED_FINANCE excluding ADVOGADO', () => {
    const route = routes.find((r) => r.path === 'finance/budget');
    const menu = APEX_NAV_ITEMS.find((m) => m.path === '/finance/budget');

    expect(route).toBeDefined();
    expect(route?.data?.['features']).toEqual(['FINANCIAL_CORE', 'ADVANCED_FINANCE']);
    expect(menu?.requiredFeatures).toEqual(['FINANCIAL_CORE', 'ADVANCED_FINANCE']);
    expect(menu?.allowedRoles).not.toContain('ROLE_ADVOGADO');
    expect(menu?.allowedRoles).not.toContain('ROLE_VENDEDOR');
  });

  it('loads executive budget dashboard, chart series and highlights unclassified launches', () => {
    expect(api.getOrcamentoOpcoes).toHaveBeenCalled();
    expect(api.getOrcamentoDashboard).toHaveBeenCalled();
    expect(component.chartSeries().length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Sinalização Contábil');
    expect(fixture.nativeElement.textContent).toContain('Despesas com Pessoal');
  });

  it('enforces RBAC role flags across DONO, FINANCEIRO, CONTADOR and AUDITOR', () => {
    expect(component.canManage()).toBeTrue();
    expect(component.canApprove()).toBeTrue();
    expect(component.canExport()).toBeTrue();

    userSignal.set({ login: 'fin', roles: ['ROLE_FINANCEIRO'] });
    expect(component.canManage()).toBeTrue();
    expect(component.canApprove()).toBeFalse();
    expect(component.canExport()).toBeTrue();

    userSignal.set({ login: 'cont', roles: ['ROLE_CONTADOR'] });
    expect(component.canManage()).toBeFalse();
    expect(component.canApprove()).toBeFalse();
    expect(component.canExport()).toBeTrue();

    userSignal.set({ login: 'aud', roles: ['ROLE_AUDITOR'] });
    expect(component.canManage()).toBeFalse();
    expect(component.canApprove()).toBeFalse();
    expect(component.canExport()).toBeFalse();
  });

  it('filters out synthetic accounts from editable analytic list and handles API errors gracefully', () => {
    expect(component.contasAnaliticas().map((c) => c.codigo)).toEqual(['1.01']);

    api.criarOrcamento.and.returnValue(throwError(() => ({ error: { detail: 'Período histórico encerrado.' } })));
    component.criarOrcamento();
    expect(component.erro()).toContain('Período histórico encerrado.');
  });

  it('opens new version and triggers SoD transitions on governance tab', () => {
    component.aba.set('governanca');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Snapshot SHA-256 Íntegro');
    component.parecerWorkflow = 'Revisão aprovada pelo proprietário.';
    component.criarNovaVersao();
    expect(api.criarNovaVersaoOrcamento).toHaveBeenCalled();
  });

  it('cobre edicao de itens, base historica, transicoes, exportacao, hierarquia comparativa e helpers', () => {
    const createObjectUrlSpy = spyOn(URL, 'createObjectURL').and.returnValue('blob:mock');
    const revokeObjectUrlSpy = spyOn(URL, 'revokeObjectURL');
    spyOn(HTMLAnchorElement.prototype, 'click').and.stub();

    component.novoForm.periodicidade = 'TRIMESTRAL';
    component.novoForm.periodoReferencia = 10;
    component.onPeriodicidadeNovoChange();
    expect(component.novoForm.periodoReferencia).toBe(4);

    component.novoForm.periodicidade = 'MENSAL';
    component.novoForm.periodoReferencia = 99;
    component.onPeriodicidadeNovoChange();
    expect(component.novoForm.periodoReferencia).toBe(1);

    component.onOrcamentoChange();
    component.abrirOrcamento(100, 'comparativo');
    expect(component.aba()).toBe('comparativo');

    component.selecionarVersao(101);
    expect(api.getOrcamentoDetalhe).toHaveBeenCalledWith(100, 101);

    // Competencia travada & adicionar/atualizar/remover item
    expect(component.isCompetenciaTravada('')).toBeFalse();
    expect(component.isCompetenciaTravada('2020-01')).toBeTrue();
    expect(component.isCompetenciaTravada('2026-10')).toBeTrue();
    expect(component.isCompetenciaTravada('2099-12')).toBeFalse();

    const prevItemCount = component.itensEditaveis().length;
    component.novoItem = { planoContaId: 1, centroCustoId: null, filialAlocacaoId: null, competenciaAnoMes: '2020-01', valorOrcado: 100, observacao: '' };
    component.adicionarItemRascunho();
    expect(component.erro()).toContain('encerrada');

    component.erro.set(null);
    component.novoItem = { planoContaId: 0, centroCustoId: null, filialAlocacaoId: null, competenciaAnoMes: '', valorOrcado: 100, observacao: '' };
    component.adicionarItemRascunho();
    expect(component.erro()).toContain('Selecione a conta');

    component.erro.set(null);
    component.novoItem = { planoContaId: 1, centroCustoId: null, filialAlocacaoId: null, competenciaAnoMes: '2099-12', valorOrcado: 500, observacao: 'Nova premissa' };
    component.adicionarItemRascunho();
    expect(component.itensEditaveis().length).toBe(prevItemCount + 1);
    component.novoItem.valorOrcado = 750;
    component.adicionarItemRascunho();
    expect(component.itensEditaveis().length).toBe(prevItemCount + 1);
    component.removerItemRascunho(component.itensEditaveis().length - 1);
    expect(component.itensEditaveis().length).toBe(prevItemCount);

    api.atualizarItensOrcamento.and.returnValue(of(sampleDetalhe));
    component.salvarItens();
    expect(component.mensagemSucesso()).toContain('Itens orçamentários salvos');

    api.gerarBaseHistoricaOrcamento.and.returnValue(of(sampleDetalhe));
    component.gerarBaseHistorica();
    expect(component.mensagemSucesso()).toContain('Base histórica carregada');

    component.parecerWorkflow = 'Submeter para revisao';
    component.transicionar('SUBMETIDO');
    expect(api.transicionarVersaoOrcamento).toHaveBeenCalled();

    component.exportar('CSV');
    component.exportar('JSON');
    expect(createObjectUrlSpy).toHaveBeenCalled();
    expect(revokeObjectUrlSpy).toHaveBeenCalled();

    api.exportarOrcamento.and.returnValue(throwError(() => ({ error: { message: 'Sem permissao CSV' } })));
    component.exportar('CSV');
    expect(component.erro()).toBe('Sem permissao CSV');

    // Helpers & comparativo tree flattening
    component.comparativo.set({
      ...sampleComparativo,
      linhasHierarquicas: [
        {
          planoContaId: 1,
          codigo: '1',
          nome: 'Receitas',
          tipoConta: 'RECEITA',
          sintetica: true,
          valorOrcado: 1000,
          valorRealizado: 900,
          valorComprometidoEmAberto: 0,
          valorComprometidoTotal: 900,
          valorProjetado: 950,
          desvioAbsoluto: -100,
          desvioPercentual: -10,
          saldoOrcamentario: -100,
          percentualExecucao: 90,
          percentualComprometimento: 90,
          classificacaoDesvio: 'NEUTRO',
          statusSemaforo: 'NEUTRO',
          filhas: [
            {
              planoContaId: 2,
              codigo: '1.01',
              nome: 'Vendas',
              tipoConta: 'RECEITA',
              sintetica: false,
              valorOrcado: 1000,
              valorRealizado: 900,
              valorComprometidoEmAberto: 0,
              valorComprometidoTotal: 900,
              valorProjetado: 950,
              desvioAbsoluto: -100,
              desvioPercentual: -10,
              saldoOrcamentario: -100,
              percentualExecucao: 90,
              percentualComprometimento: 90,
              classificacaoDesvio: 'FAVORAVEL',
              statusSemaforo: 'VERDE',
              filhas: []
            }
          ]
        }
      ]
    });
    expect(component.linhasComparativasPlanas().length).toBe(2);
    expect(component.nomeConta(10)).toContain('Vendas PDV');
    expect(component.nomeConta(999)).toBe('Conta #999');
    expect(component.nomeCentroCusto(null)).toBe('Geral');
    expect(component.nomeCentroCusto(99)).toBe('CC #99');
    expect(component.nomeFilial(null)).toBe('Padrão');
    expect(component.nomeFilial(99)).toBe('Filial #99');
    expect(component.badgeStatusTone('SUBMETIDO')).toBe('info');
    expect(component.badgeStatusTone('REJEITADO')).toBe('danger');
    expect(component.badgeStatusTone('ARQUIVADO')).toBe('neutral');
    expect(component.badgeStatusTone('RASCUNHO')).toBe('warning');
    expect(component.badgeDesvioTone('FAVORAVEL')).toBe('success');
    expect(component.badgeDesvioTone('DESFAVORAVEL')).toBe('danger');
    expect(component.badgeDesvioTone('NEUTRO')).toBe('neutral');
    expect(component.toneParaClassificacao('FAVORAVEL')).toBe('positive');
    expect(component.toneParaClassificacao('DESFAVORAVEL')).toBe('danger');
    expect(component.toneParaClassificacao('NEUTRO')).toBe('neutral');
    expect(component.formatSignedCurrency(10)).toContain('+');
    expect(component.formatSignedCurrency(-10)).toContain('-');
    expect(component.formatPercent(null)).toBe('0,00%');
  });
});
