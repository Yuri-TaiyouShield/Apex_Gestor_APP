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
import { Subject, of, throwError } from 'rxjs';

import { routes } from '../app.routes';
import { ApexApiService } from '../core/apex-api.service';
import { APEX_NAV_ITEMS } from '../core/feature-menu.config';
import {
  ApexRole,
  ForecastAcuraciaResponse,
  ForecastComparativoCenariosResponse,
  ForecastComparativoExercicioResponse,
  ForecastDetalheResponse,
  ForecastOpcoesResponse,
  ForecastResumo
} from '../core/models';
import { SessionService } from '../core/session.service';
import { FinanceForecastPage } from './finance-forecast.page';

describe('FinanceForecastPage', () => {
  let fixture: ComponentFixture<FinanceForecastPage>;
  let component: FinanceForecastPage;
  let api: jasmine.SpyObj<ApexApiService>;
  const rolesSignal = signal<ApexRole[]>(['ROLE_FINANCEIRO']);

  const sampleOpcoes: ForecastOpcoesResponse = {
    anoExercicioPadrao: 2026,
    competenciaAtual: '2026-11',
    filiais: [{ idFilial: 1, codigo: 'MAT', nome: 'Matriz' }],
    planoContas: [],
    centrosCusto: [],
    orcamentosAprovados: [],
    metodos: [
      { codigo: 'MEDIA_HISTORICA', nome: 'Média Histórica', descricao: 'Média', minimoMesesHistorico: 1, requerOrcamentoAprovado: false },
      { codigo: 'MEDIA_MOVEL', nome: 'Média Móvel (k meses)', descricao: 'MM', minimoMesesHistorico: 2, requerOrcamentoAprovado: false },
      { codigo: 'TENDENCIA_LINEAR', nome: 'Tendência Linear (OLS)', descricao: 'OLS', minimoMesesHistorico: 3, requerOrcamentoAprovado: false },
      { codigo: 'SAZONALIDADE', nome: 'Sazonalidade', descricao: 'Sazonal', minimoMesesHistorico: 12, requerOrcamentoAprovado: false },
      { codigo: 'CRESCIMENTO_PARAMETRIZADO', nome: 'Crescimento Parametrizado', descricao: 'Taxa', minimoMesesHistorico: 1, requerOrcamentoAprovado: false },
      { codigo: 'ORCAMENTO_APROVADO', nome: 'Orçamento Aprovado', descricao: 'V18', minimoMesesHistorico: 0, requerOrcamentoAprovado: true },
      { codigo: 'AJUSTE_MANUAL', nome: 'Ajuste Manual', descricao: 'Manual', minimoMesesHistorico: 0, requerOrcamentoAprovado: false }
    ],
    cenarios: [
      { codigo: 'REALISTA', nome: 'Realista (Base)', descricao: 'Base' },
      { codigo: 'OTIMISTA', nome: 'Otimista', descricao: 'Otimista' },
      { codigo: 'PESSIMISTA', nome: 'Pessimista', descricao: 'Pessimista' },
      { codigo: 'PERSONALIZADO', nome: 'Personalizado', descricao: 'Custom' }
    ],
    competenciasHistoricasComMovimento: 6,
    podeGerenciar: true,
    podeExportar: true
  };

  const sampleResumo: ForecastResumo = {
    idForecastPlanejamento: 10,
    empresaId: 1,
    filialId: 1,
    escopoMultifilial: false,
    codigo: 'FC-2026',
    nome: 'Forecast Estratégico',
    anoReferencia: 2026,
    horizonteMesesPadrao: 3,
    ativo: true
  };

  const sampleDetalhe: ForecastDetalheResponse = {
    planejamento: sampleResumo,
    versaoSelecionada: {
      idForecastVersao: 101,
      forecastPlanejamentoId: 10,
      numeroVersao: 1,
      rotuloVersao: 'v1 - REALISTA',
      cenario: 'REALISTA',
      status: 'RASCUNHO',
      metodoPrincipal: 'MEDIA_MOVEL',
      mesesHistoricoAnalisados: 6,
      horizonteMeses: 3,
      competenciaInicio: '2026-11',
      competenciaFim: '2027-01',
      dataBaseCorte: '2026-10',
      permitirRebaixamentoMetodo: false,
      confiabilidadeGeral: 'SIMULADO_OU_PROJETADO',
      limitacoes: ['Sazonalidade requer >= 12 meses quando aplicável.'],
      receitaBrutaProjetada: 30000,
      deducoesProjetadas: 3000,
      receitaLiquidaProjetada: 27000,
      cmvProjetado: 12000,
      despesasProjetadas: 6000,
      resultadoOperacionalProjetado: 9000,
      lucroLiquidoProjetado: 7500,
      margemLiquidaProjetadaPct: 27.78,
      geracaoCaixaAcumulada: 4200,
      saldoCaixaFinalProjetado: 19200,
      ncgFinalProjetada: 8100,
      geradoEm: '2026-11-22T01:00:00',
      version: 0
    },
    versoes: [],
    premissas: [
      {
        idForecastPremissa: 1,
        categoriaDriver: 'CRESCIMENTO_RECEITA',
        escopo: 'GLOBAL',
        targetCodigo: 'RECEITA',
        fatorMultiplicador: 1,
        valorPercentual: 5,
        origem: 'MANUAL_GESTOR',
        justificativa: 'Expansão de carteira B2B',
        ordemAplicacao: 10,
        ativo: true,
        criadoPorLogin: 'fin_gestor',
        criadoEm: '2026-11-22T01:00:00'
      }
    ],
    projecao: {
      anoReferencia: 2026,
      competenciaInicio: '2026-11',
      competenciaFim: '2027-01',
      dataBaseCorte: '2026-10',
      horizonteMeses: 3,
      mesesHistoricoSolicitados: 6,
      mesesHistoricoEfetivos: 6,
      tipoCenario: 'REALISTA',
      metodoPrincipal: 'MEDIA_MOVEL',
      confiabilidadeGeral: 'SIMULADO_OU_PROJETADO',
      statusConfiabilidadeCaixa: 'SIMULADO_OU_PROJETADO',
      statusConfiabilidadeNcg: 'SIMULADO_OU_PROJETADO',
      limitacoes: ['Sazonalidade requer >= 12 meses quando aplicável.'],
      alertasRisco: [],
      receitaBrutaProjetada: 30000,
      deducoesProjetadas: 3000,
      receitaLiquidaProjetada: 27000,
      cmvProjetado: 12000,
      despesasProjetadas: 6000,
      resultadoOperacionalProjetado: 9000,
      lucroLiquidoProjetado: 7500,
      margemLiquidaProjetadaPct: 27.78,
      geracaoCaixaAcumulada: 4200,
      saldoCaixaInicialBase: 15000,
      saldoCaixaFinalProjetado: 19200,
      ncgInicialBase: 7900,
      ncgFinalProjetada: 8100,
      variacaoNcgHorizonte: 200,
      dreProjetada17Linhas: [
        {
          numeroLinha: 5,
          codigoLinha: 'RECEITA_LIQUIDA',
          titulo: '5. (=) Receita Líquida',
          tipoLinha: 'SUBTOTAL',
          sinalDemonstracao: '=',
          metodoSolicitado: 'MEDIA_MOVEL',
          metodoAplicado: 'MEDIA_MOVEL',
          confiabilidade: 'SIMULADO_OU_PROJETADO',
          baseHistoricaMeses: 6,
          totalRealista: 27000,
          totalOtimista: 29700,
          totalPessimista: 22950,
          totalPersonalizado: 27000,
          totalOrcadoRef: 25000,
          analiseVerticalPct: 100,
          explicacaoCalculo: 'Subtotal DRE',
          meses: [
            {
              competenciaAnoMes: '2026-11',
              rotulo: 'nov/26',
              valorRealista: 9000,
              valorOtimista: 9900,
              valorPessimista: 7650,
              valorPersonalizado: 9000,
              valorOrcadoRef: 8300,
              valorRealizadoRef: 8800,
              confiabilidade: 'SIMULADO_OU_PROJETADO',
              metodoAplicado: 'MEDIA_MOVEL',
              explicacao: 'Derivação'
            }
          ],
          contas: []
        }
      ],
      porCategoria: [],
      porCentroCusto: [],
      porFilial: [],
      fluxoCaixaCurtoPrazo: [],
      fluxoCaixaMensal: [
        {
          competenciaAnoMes: '2026-11',
          rotulo: 'nov/26',
          receitaCompetenciaRef: 9000,
          recebimentosPrevistosTitulos: 3000,
          recebimentosProjetadosNovasVendas: 5400,
          recebimentosProjetadosTotal: 8400,
          pagamentosPrevistosTitulos: 1200,
          pagamentosProjetadosNovosCustos: 5800,
          pagamentosProjetadosTotal: 7000,
          geracaoLiquidaCaixaProjetada: 1400,
          saldoCaixaProjetadoInicial: 15000,
          saldoCaixaProjetadoFinal: 16400,
          confiabilidade: 'SIMULADO_OU_PROJETADO',
          observacaoCalculo: 'Separado de competência'
        }
      ],
      ncgMensal: [
        {
          competenciaAnoMes: '2026-11',
          rotulo: 'nov/26',
          pmrProjetado: 30,
          pmeProjetado: 25,
          pmpProjetado: 20,
          cicloFinanceiroProjetado: 35,
          contasReceberProjetado: 9500,
          estoquesProjetado: 3200,
          fornecedoresProjetado: 4600,
          ncgProjetada: 8100,
          variacaoNcg: 200,
          cglProjetado: 12000,
          saldoTesourariaProjetado: 3900,
          riscoCapitalGiro: 'EQUILIBRADO',
          confiabilidade: 'SIMULADO_OU_PROJETADO',
          observacaoCalculo: 'NCG controlada'
        }
      ]
    },
    podeEditar: true,
    podePublicar: true,
    podeExportar: true
  };

  const sampleCenarios: ForecastComparativoCenariosResponse = {
    forecastId: 10,
    versaoId: 101,
    competenciaInicio: '2026-11',
    competenciaFim: '2027-01',
    serieMensal: [],
    resumoPorCenario: [
      {
        cenario: 'REALISTA',
        rotulo: 'Realista (Base)',
        receitaLiquidaTotal: 27000,
        cmvTotal: 12000,
        despesasTotais: 6000,
        resultadoOperacionalTotal: 9000,
        lucroLiquidoTotal: 7500,
        margemLiquidaMediaPct: 27.78,
        saldoCaixaFinal: 19200,
        ncgFinal: 8100,
        deltaLucroVsRealista: 0,
        confiabilidade: 'SIMULADO_OU_PROJETADO'
      }
    ],
    statusConfiabilidade: 'SIMULADO_OU_PROJETADO',
    limitacoes: []
  };

  const sampleExercicio: ForecastComparativoExercicioResponse = {
    forecastId: 10,
    versaoId: 101,
    anoExercicio: 2026,
    mesCorte: '2026-11',
    orcamentoStatus: 'APROVADO',
    linhasDre: [],
    serieMensal: [],
    riscoExercicio: {
      margemBrutaProjetadaPct: 55.5,
      margemOperacionalProjetadaPct: 33.3,
      margemLiquidaProjetadaPct: 27.78,
      riscoEstouroDespesa: false,
      riscoQuebraReceita: false,
      riscoCompressaoMargem: false,
      nivelRiscoExercicio: 'BAIXO',
      alertas: []
    },
    statusConfiabilidade: 'SIMULADO_OU_PROJETADO',
    limitacoes: []
  };

  const sampleAcuracia: ForecastAcuraciaResponse = {
    forecastId: 10,
    versaoAvaliadaId: 101,
    dataBaseCorte: '2026-10',
    competenciasAvaliadas: [],
    indicadoresPorLinha: [],
    comparativoVersoesAnteriores: [],
    statusConfiabilidade: 'DADOS_INSUFICIENTES',
    limitacoes: ['Sem competências encerradas após corte.']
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
    rolesSignal.set(['ROLE_FINANCEIRO']);
    api = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'getForecastOpcoes',
      'listarForecasts',
      'getForecastDetalhe',
      'getForecastComparativoCenarios',
      'getForecastComparativoExercicio',
      'getForecastAcuracia',
      'simularForecastPrevia',
      'criarForecast',
      'atualizarPremissasForecast',
      'recalcularForecast',
      'publicarVersaoForecast',
      'arquivarVersaoForecast',
      'criarNovaVersaoForecast',
      'exportarForecast'
    ]);
    api.getForecastOpcoes.and.returnValue(of(sampleOpcoes));
    api.listarForecasts.and.returnValue(of([sampleResumo]));
    api.getForecastDetalhe.and.returnValue(of(sampleDetalhe));
    api.getForecastComparativoCenarios.and.returnValue(of(sampleCenarios));
    api.getForecastComparativoExercicio.and.returnValue(of(sampleExercicio));
    api.getForecastAcuracia.and.returnValue(of(sampleAcuracia));
    api.simularForecastPrevia.and.returnValue(of(sampleDetalhe.projecao));
    api.criarForecast.and.returnValue(of(sampleDetalhe));
    api.atualizarPremissasForecast.and.returnValue(of(sampleDetalhe));
    api.arquivarVersaoForecast.and.returnValue(of(sampleDetalhe));
    api.recalcularForecast.and.returnValue(of(sampleDetalhe));
    api.publicarVersaoForecast.and.returnValue(of(sampleDetalhe));
    api.criarNovaVersaoForecast.and.returnValue(of(sampleDetalhe));
    api.exportarForecast.and.returnValue(of('csv;ok'));

    const sessionMock = {
      hasAnyRole: (allowed?: readonly ApexRole[]) => {
        if (!allowed || !allowed.length) {
          return true;
        }
        const cur = rolesSignal();
        return cur.some((r) => allowed.includes(r));
      }
    };

    await TestBed.configureTestingModule({
      imports: [FinanceForecastPage],
      providers: [
        provideRouter(routes),
        { provide: ApexApiService, useValue: api },
        { provide: SessionService, useValue: sessionMock }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(FinanceForecastPage);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('registers /finance/forecast in routes and menu with consistent RBAC and license features', () => {
    const route = routes.find((r) => r.path === 'finance/forecast');
    const nav = APEX_NAV_ITEMS.find((n) => n.path === '/finance/forecast');

    expect(route).toBeDefined();
    expect(nav).toBeDefined();
    expect(route?.data?.['features']).toEqual(['FINANCIAL_CORE', 'ADVANCED_FINANCE']);
    expect(nav?.requiredFeatures).toEqual(['FINANCIAL_CORE', 'ADVANCED_FINANCE']);
    expect([...(nav?.allowedRoles ?? [])].sort()).toEqual(
      [...((route?.data?.['roles'] as readonly ApexRole[]) ?? [])].sort()
    );
  });

  it('renders KPI summary, DRE tabs and cash/NCG separation cleanly', () => {
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Planejamento Financeiro & Forecast');
    expect(el.textContent).toContain('27.000');

    component.aba.set('dre_17');
    fixture.detectChanges();
    expect(el.textContent).toContain('5. (=) Receita Líquida');

    component.aba.set('caixa_ncg');
    fixture.detectChanges();
    expect(el.textContent).toContain('Separação Competência × Caixa');
    expect(el.textContent).toContain('16.400');
  });

  it('hides edit/create/export controls for ROLE_AUDITOR read-only users', () => {
    rolesSignal.set(['ROLE_AUDITOR']);
    api.getForecastOpcoes.and.returnValue(of({ ...sampleOpcoes, podeGerenciar: false, podeExportar: false }));
    api.getForecastDetalhe.and.returnValue(of({ ...sampleDetalhe, podeEditar: false, podePublicar: false, podeExportar: false }));
    component.carregarInicial();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Modo somente leitura');
    expect(el.textContent).not.toContain('+ Novo Forecast');
    expect(el.textContent).not.toContain('Publicar Versão');
    expect(el.textContent).not.toContain('Exportar CSV');
  });

  it('preserves existing line rules and manual adjustments when saving global premises', () => {
    component.detalhe.set({
      ...sampleDetalhe,
      premissas: [
        ...sampleDetalhe.premissas,
        {
          idForecastPremissa: 21,
          categoriaDriver: 'REGRA_METODO_LINHA',
          escopo: 'LINHA_DRE',
          targetCodigo: 'LINHA_1',
          metodoAssociado: 'AJUSTE_MANUAL',
          fatorMultiplicador: 1,
          valorAbsoluto: 8500,
          origem: 'MANUAL_GESTOR',
          justificativa: 'Campanha comercial especifica',
          ordemAplicacao: 20,
          ativo: true,
          criadoPorLogin: 'fin_gestor',
          criadoEm: '2026-11-22T01:00:00'
        },
        {
          idForecastPremissa: 22,
          categoriaDriver: 'AJUSTE_OPERACIONAL_MANUAL',
          escopo: 'COMPETENCIA',
          targetCodigo: 'LINHA_1',
          competenciaAnoMes: '2026-11',
          metodoAssociado: 'AJUSTE_MANUAL',
          fatorMultiplicador: 1,
          valorAbsoluto: 9200,
          origem: 'MANUAL_GESTOR',
          justificativa: 'Campanha comercial especifica',
          ordemAplicacao: 21,
          ativo: true,
          criadoPorLogin: 'fin_gestor',
          criadoEm: '2026-11-22T01:00:00'
        }
      ]
    });
    component.editPremissas.variacaoReceitaPct = 8;
    component.editPremissas.justificativa = 'Ajuste global preservando regras especificas';
    component.salvarPremissas();

    expect(api.atualizarPremissasForecast).toHaveBeenCalled();
    const sent = api.atualizarPremissasForecast.calls.mostRecent().args[2];
    expect(sent.regrasLinhas?.length).toBe(1);
    expect(sent.regrasLinhas?.[0].numeroLinhaDre).toBe(1);
    expect(sent.regrasLinhas?.[0].ajustesManuaisPorMes?.['2026-11']).toBe(9200);
  });

  it('resets scope filters on forecast switch, cancels stale analysis loads with switchMap and archives version', () => {
    const slowDet = new Subject<ForecastDetalheResponse>();
    const fastDet = new Subject<ForecastDetalheResponse>();
    api.getForecastDetalhe.and.returnValues(slowDet.asObservable(), fastDet.asObservable(), of(sampleDetalhe));

    component.filtroFilialId = 2;
    component.filtroCentroCustoId = 7;
    component.filtroConsolidarFiliais = true;

    component.selecionarForecast(20);
    expect(component.filtroFilialId).toBeNull();
    expect(component.filtroCentroCustoId).toBeNull();
    expect(component.filtroConsolidarFiliais).toBeFalse();
    expect(api.getForecastDetalhe).toHaveBeenCalledWith(20, {
      versaoId: null,
      filialFiltroId: null,
      consolidarFiliais: false,
      centroCustoFiltroId: null
    });

    // Dispara segundo carregamento antes de o primeiro responder (switchMap deve cancelar slowDet)
    component.selecionarForecast(30);
    const det30: ForecastDetalheResponse = {
      ...sampleDetalhe,
      planejamento: { ...sampleResumo, idForecastPlanejamento: 30, codigo: 'FC-30' }
    };
    fastDet.next(det30);
    fastDet.complete();

    const det20Obsoleto: ForecastDetalheResponse = {
      ...sampleDetalhe,
      planejamento: { ...sampleResumo, idForecastPlanejamento: 20, codigo: 'FC-20-STALE' }
    };
    slowDet.next(det20Obsoleto);
    slowDet.complete();

    expect(component.detalhe()?.planejamento.idForecastPlanejamento).toBe(30);

    component.arquivarVersaoAtual();
    expect(api.arquivarVersaoForecast).toHaveBeenCalledWith(
      30,
      101,
      jasmine.objectContaining({ version: 0 })
    );
  });

  it('cobre criacao, previa, publicacao, recalculo, exportacao, nova versao, validacoes e helpers', () => {
    spyOn(URL, 'createObjectURL').and.returnValue('blob:forecast');
    spyOn(URL, 'revokeObjectURL');
    spyOn(HTMLAnchorElement.prototype, 'click').and.stub();

    component.toggleCriarModal();
    expect(component.showCriarForm()).toBeTrue();

    // Validation on empty codigo/nome
    component.novoForm.codigo = '';
    component.novoForm.nome = '';
    component.criarForecast();
    expect(component.erro()).toContain('Informe o código');

    // Preview simulation & create success
    component.executarPrevia();
    expect(api.simularForecastPrevia).toHaveBeenCalled();
    expect(component.previaResultado()).toBeTruthy();

    component.novoForm.codigo = 'FC-2027';
    component.novoForm.nome = 'Forecast Expansao';
    component.criarForecast();
    expect(api.criarForecast).toHaveBeenCalled();
    expect(component.showCriarForm()).toBeFalse();

    // Validation on short justificativa
    component.editPremissas.justificativa = 'abc';
    component.salvarPremissas();
    expect(component.erro()).toContain('pelo menos 5 caracteres');

    // Recalculate, publish, new version, export CSV/JSON + error branches
    component.recalcularVersaoAtual();
    expect(api.recalcularForecast).toHaveBeenCalled();

    component.publicarVersaoAtual();
    expect(api.publicarVersaoForecast).toHaveBeenCalled();

    component.criarNovaVersaoRascunho();
    expect(api.criarNovaVersaoForecast).toHaveBeenCalled();

    component.selecionarVersao(101);
    component.filtroFilialId = 2;
    component.filtroConsolidarFiliais = true;
    component.onToggleConsolidarFiliais();
    expect(component.filtroFilialId).toBeNull();

    component.exportar('CSV');
    component.exportar('JSON');
    expect(api.exportarForecast).toHaveBeenCalledTimes(2);

    api.exportarForecast.and.returnValue(throwError(() => ({ error: { detail: 'Falha export' } })));
    component.exportar('CSV');
    expect(component.erro()).toBe('Falha export');

    // Helpers, tones and formatters
    expect(component.isSubtotal(sampleDetalhe.projecao.dreProjetada17Linhas[0])).toBeTrue();
    expect(component.rotuloMetodo('MEDIA_MOVEL')).toBeTruthy();
    expect(component.rotuloConfiabilidade('CALCULADO')).toBe('Calculado');
    expect(component.rotuloConfiabilidade('SIMULADO_OU_PROJETADO')).toBe('Projetado');
    expect(component.rotuloConfiabilidade('DADOS_INSUFICIENTES')).toBe('Dados Insuficientes');
    expect(component.rotuloConfiabilidade('DADOS_DESATUALIZADOS')).toBe('Dados Desatualizados');
    expect(component.rotuloConfiabilidade('DIVISAO_POR_ZERO')).toBe('Divisão por Zero');
    expect(component.rotuloConfiabilidade('INDISPONIVEL')).toBe('Indisponível');

    expect(component.confiabilidadeTone('CALCULADO')).toBe('success');
    expect(component.confiabilidadeTone('SIMULADO_OU_PROJETADO')).toBe('info');
    expect(component.confiabilidadeTone('DADOS_DESATUALIZADOS')).toBe('warning');
    expect(component.confiabilidadeTone('DIVISAO_POR_ZERO')).toBe('danger');

    expect(component.statusVersaoTone('PUBLICADO')).toBe('success');
    expect(component.statusVersaoTone('ARQUIVADO')).toBe('neutral');
    expect(component.statusVersaoTone('RASCUNHO')).toBe('info');

    expect(component.riscoTone('CRITICO')).toBe('danger');
    expect(component.riscoTone('ALTO')).toBe('danger');
    expect(component.riscoTone('MODERADO')).toBe('warning');
    expect(component.riscoTone('BAIXO')).toBe('success');

    expect(component.formatMoney(null)).toBe('N/D');
    expect(component.formatMoney(100)).toContain('100');
    expect(component.formatSignedMoney(null)).toBe('N/D');
    expect(component.formatSignedMoney(50)).toContain('+');
    expect(component.formatPercent(null)).toBe('N/D');
    expect(component.formatPercent(12.34)).toBe('12,34%');
    expect(component.fmtDias(null)).toBe('N/D');
    expect(component.fmtDias(14.8)).toBe('15d');

    component.selecionarForecast(null);
    expect(component.detalhe()).toBeNull();
  });
});
