import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { registerLazyIcons } from '../../core/lazy-icons';
import { DashboardLogisticaResponse } from '../../core/models/logistics.models';
import { SessionService } from '../../core/session.service';
import { LogisticsDashboardPage } from './logistics-dashboard.page';

describe('LogisticsDashboardPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;

  const sampleDashboard: DashboardLogisticaResponse = {
    dataInicio: '2026-12-01',
    dataFim: '2026-12-14',
    contadores: {
      hoje: 5,
      proximosDias: 12,
      atrasadas: 2,
      aguardandoSeparacao: 4,
      emSeparacao: 3,
      aguardandoConferencia: 2,
      aguardandoCarregamento: 6,
      prontasExpedicao: 3,
      emTransito: 7,
      concluidas: 28,
      parciais: 1,
      comOcorrencia: 2,
      canceladas: 1,
      pedidosSemAgendamento: 3,
      prioritarias: 4
    },
    series: {
      porDia: [
        { chave: '2026-12-13', label: '2026-12-13', valor: 14 },
        { chave: '2026-12-14', label: '2026-12-14', valor: 18 }
      ],
      porPeriodo: [
        { chave: 'MANHA', label: 'Manhã', valor: 19 },
        { chave: 'TARDE', label: 'Tarde', valor: 13 }
      ],
      porFilial: [{ chave: '1', label: 'Matriz DF', valor: 32 }],
      porMotorista: [
        { chave: '10', label: 'Carlos Silva', valor: 20 },
        { chave: '11', label: 'Marcos Lima', valor: 12 }
      ],
      porVeiculo: [{ chave: '20', label: 'ABC-1234', valor: 32 }],
      porRegiao: [{ chave: '30', label: 'Taguatinga', valor: 22 }]
    },
    percentuais: {
      concluidas: 87.5,
      atrasadas: 6.25,
      integrais: 84.38,
      parciais: 3.12
    },
    temposMedios: {
      vendaEntregaMin: 245,
      separacaoMin: 34,
      carregamentoMin: 18
    }
  };

  beforeEach(async () => {
    localStorage.clear();
    registerLazyIcons();
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', ['obterDashboardLogistica']);
    apiSpy.obterDashboardLogistica.and.returnValue(of(sampleDashboard));

    await TestBed.configureTestingModule({
      imports: [LogisticsDashboardPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy }
      ]
    }).compileComponents();

    const session = TestBed.inject(SessionService);
    session.setRoles(['ROLE_GERENTE']);
    session.setTenantBranchContext({ filialId: 1, filialNome: 'Matriz DF' });
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('renderiza todos os 15 contadores operacionais, percentuais, tempos medios e graficos SVG', () => {
    const fixture = TestBed.createComponent(LogisticsDashboardPage);
    fixture.detectChanges();

    const cmp = fixture.componentInstance;
    expect(cmp.counterCards().length).toBe(15);
    expect(cmp.dailyChartPoints().length).toBe(2);
    expect(cmp.periodoDonutSlices().length).toBe(2);
    expect(cmp.funnelComparisonItems().length).toBe(4);
    expect(cmp.canViewReports()).toBeTrue();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Entregas Hoje');
    expect(text).toContain('Sem Agendamento');
    expect(text).toContain('Prioritárias');
    expect(text).toContain('Com Ocorrência');
    expect(text).toContain('Matriz DF');
    expect(fixture.nativeElement.querySelectorAll('svg').length).toBeGreaterThanOrEqual(4);
  });

  it('aplica filtros dimensionais nos graficos SVG, alterna modos e presets de periodo', () => {
    const fixture = TestBed.createComponent(LogisticsDashboardPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    cmp.filtroMotorista.set('10');
    expect(cmp.fleetChartPoints().length).toBe(1);
    expect(cmp.fleetChartPoints()[0].label).toBe('Carlos Silva');

    cmp.fleetChartView.set('VEICULO');
    expect(cmp.fleetChartPoints()[0].label).toBe('ABC-1234');

    cmp.geoChartView.set('REGIAO');
    expect(cmp.geoChartPoints()[0].label).toBe('Taguatinga');

    cmp.dailyMode.set('bar');
    fixture.detectChanges();
    const pressedModeBtns = fixture.nativeElement.querySelectorAll('.l5-mode-btn[aria-pressed="true"]');
    expect(pressedModeBtns.length).toBe(3);
    cmp.applyPresetToday();
    cmp.resetPeriod();
    expect(apiSpy.obterDashboardLogistica).toHaveBeenCalledTimes(3);

    cmp.navigateTo('/logistics/occurrences');
    expect(navSpy).toHaveBeenCalledWith(['/logistics/occurrences']);
  });

  it('trata erro ao carregar dashboard exibindo mensagem de erro', () => {
    apiSpy.obterDashboardLogistica.and.returnValue(
      throwError(() => ({ status: 500, error: { message: 'Falha ao consultar KPIs' } }))
    );
    const fixture = TestBed.createComponent(LogisticsDashboardPage);
    fixture.detectChanges();

    expect(fixture.componentInstance.errorMessages()).toEqual(['Falha ao consultar KPIs']);
  });
});
