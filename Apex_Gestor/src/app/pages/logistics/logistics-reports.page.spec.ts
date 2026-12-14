import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import {
  IndicadoresLogisticaResponse,
  RelatorioLogisticoResponse
} from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { ToastService } from '../../core/ui/toast.service';
import { TIPO_RELATORIO_LOGISTICO_FALLBACK } from './logistics.constants';
import { LogisticsReportsPage } from './logistics-reports.page';

describe('LogisticsReportsPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleIndicators: IndicadoresLogisticaResponse = {
    dataInicio: '2026-11-15',
    dataFim: '2026-12-14',
    otifPercent: 91.5,
    onTimePercent: 94.0,
    inFullPercent: 96.2,
    orderFillRatePercent: 95.0,
    lineFillRatePercent: 97.4,
    unitFillRatePercent: 98.1,
    leadTimeMediaHoras: 18.4,
    leadTimeP50Horas: 14.0,
    leadTimeP90Horas: 32.5,
    tempoFilaLiberacaoMin: 25,
    tempoPickingPackingMin: 42,
    tempoDocaEsperaMin: 18,
    tempoTransitoMin: 95,
    taxaParciaisPercent: 4.5,
    taxaInsucessoPercent: 2.1,
    ocupacaoPesoMediaPercent: 78.3,
    ocupacaoVolumeMediaPercent: 71.2,
    ocupacaoEfetivaMediaPercent: 74.8,
    custoLogisticoMedioPorEntrega: 48.9,
    produtividadePorFuncionario: [
      {
        usuarioId: 12,
        nome: 'Ana Separadora',
        lotesConcluidos: 16,
        linhasSeparadas: 320,
        unidadesSeparadas: 1450,
        horasTrabalhadas: 24,
        linhasPorHora: 13.33,
        unidadesPorHora: 60.42,
        acuracidadePercent: 99.1
      }
    ],
    totalEntregasConsideradas: 120,
    totalCanceladasExcluidasDenominador: 7
  };

  const sampleReport: RelatorioLogisticoResponse = {
    tipo: 'ENTREGAS_PERIODO',
    titulo: 'Entregas por Período',
    descricao: 'Visão consolidada de todas as ordens de entrega no período',
    dataInicio: '2026-11-15',
    dataFim: '2026-12-21',
    geradoEm: '2026-12-14T11:00:00',
    totalRegistros: 1,
    resumo: { totalOrdens: 1, pesoTotalKg: 120, freteTotal: 45 },
    colunas: [
      { chave: 'numeroOrdem', titulo: 'Ordem' },
      { chave: 'clienteNome', titulo: 'Cliente' },
      { chave: 'status', titulo: 'Status' }
    ],
    linhas: [{ numeroOrdem: 'OE-0001', clienteNome: 'Obra Alfa', status: 'ENTREGUE' }]
  };

  beforeEach(async () => {
    localStorage.clear();
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'obterIndicadoresLogistica',
      'listarCatalogoRelatoriosLogistica',
      'executarRelatorioLogistico',
      'exportarRelatorioLogistico',
      'listMotoristas',
      'listVeiculos',
      'listRegioes'
    ]);
    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger']);

    apiSpy.obterIndicadoresLogistica.and.returnValue(of(sampleIndicators));
    apiSpy.listarCatalogoRelatoriosLogistica.and.returnValue(of([...TIPO_RELATORIO_LOGISTICO_FALLBACK]));
    apiSpy.executarRelatorioLogistico.and.returnValue(of(sampleReport));
    apiSpy.exportarRelatorioLogistico.and.returnValue(of(new Blob(['csv;data'], { type: 'text/csv' })));
    apiSpy.listMotoristas.and.returnValue(of([]));
    apiSpy.listVeiculos.and.returnValue(of([]));
    apiSpy.listRegioes.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [LogisticsReportsPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy }
      ]
    }).compileComponents();

    const session = TestBed.inject(SessionService);
    session.setRoles(['ROLE_GERENTE']);
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('exibe indicadores OTIF, Fill Rate, Lead Time, ocupacao, produtividade e nota de cancelamentos excluidos', () => {
    const fixture = TestBed.createComponent(LogisticsReportsPage);
    fixture.detectChanges();

    const cmp = fixture.componentInstance;
    expect(cmp.stageDecompositionPoints().length).toBe(4);
    expect(cmp.productivityRows().length).toBe(1);

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('OTIF');
    expect(text).toContain('Order Fill Rate');
    expect(text).toContain('7 cancelamento(s) excluído(s) do denominador');
    expect(text).toContain('Ana Separadora');
  });

  it('lista os 20 relatorios, gera preview em ApexDataTable e exporta CSV e PDF', () => {
    const fixture = TestBed.createComponent(LogisticsReportsPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.catalog().length).toBe(20);

    cmp.selectTab('REPORTS');
    fixture.detectChanges();
    const radios = fixture.nativeElement.querySelectorAll('.l5-catalog-grid [role="radio"]');
    expect(radios.length).toBe(20);
    expect(radios[0].getAttribute('aria-checked')).toBe('true');
    expect(apiSpy.executarRelatorioLogistico).toHaveBeenCalledWith('ENTREGAS_PERIODO', jasmine.any(Object));
    expect(cmp.reportColumns().length).toBe(3);
    expect(cmp.resumoEntries().length).toBe(3);
    expect(fixture.nativeElement.textContent).toContain('Obra Alfa');

    cmp.selectReportType('ENTREGAS_POR_MOTORISTA');
    fixture.detectChanges();
    const checkedRadios = Array.from(fixture.nativeElement.querySelectorAll('.l5-catalog-grid [role="radio"][aria-checked="true"]'));
    expect(checkedRadios.length).toBe(1);
    expect(cmp.showMotoristaFilter()).toBeTrue();

    cmp.exportReport('CSV');
    expect(apiSpy.exportarRelatorioLogistico).toHaveBeenCalledWith(
      'ENTREGAS_POR_MOTORISTA',
      'CSV',
      jasmine.any(Object)
    );

    apiSpy.exportarRelatorioLogistico.and.returnValue(of(new Blob(['%PDF-1.4'], { type: 'application/pdf' })));
    cmp.exportReport('PDF');
    expect(apiSpy.exportarRelatorioLogistico).toHaveBeenCalledWith(
      'ENTREGAS_POR_MOTORISTA',
      'PDF',
      jasmine.any(Object)
    );
    expect(toastSpy.success).toHaveBeenCalledTimes(2);
  });

  it('trata falhas ao carregar indicadores e exportar relatorio', () => {
    apiSpy.obterIndicadoresLogistica.and.returnValue(
      throwError(() => ({ status: 403, error: { message: 'Sem permissao' } }))
    );
    apiSpy.exportarRelatorioLogistico.and.returnValue(
      throwError(() => ({ status: 422, error: { message: 'Falha PDF' } }))
    );

    const fixture = TestBed.createComponent(LogisticsReportsPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.errorMessages()).toEqual(['Sem permissao']);

    cmp.selectTab('REPORTS');
    cmp.exportReport('PDF');
    expect(cmp.errorMessages()).toEqual(['Falha PDF']);
  });
});
