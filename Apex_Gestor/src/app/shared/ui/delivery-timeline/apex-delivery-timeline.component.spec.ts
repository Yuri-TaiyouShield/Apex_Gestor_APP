import { TestBed } from '@angular/core/testing';

import { registerLazyIcons } from '../../../core/lazy-icons';
import { HistoricoEventoResponse } from '../../../core/models/logistics.models';
import { ApexDeliveryTimelineComponent } from './apex-delivery-timeline.component';

describe('ApexDeliveryTimelineComponent', () => {
  const sampleEvents: HistoricoEventoResponse[] = [
    {
      id: 1,
      ordemEntregaId: 100,
      etapa: 'PEDIDO_APROVADO',
      statusAnterior: null,
      statusNovo: 'AGENDADA',
      descricao: 'Pedido liberado no caixa',
      atorUsuarioId: null,
      atorNome: null,
      origem: 'SISTEMA',
      ocorridoEm: '2026-12-14T08:00:00'
    },
    {
      id: 2,
      ordemEntregaId: 100,
      cargaId: 50,
      etapa: 'EM_TRANSPORTE',
      statusAnterior: 'CARREGADA',
      statusNovo: 'EM_TRANSPORTE',
      descricao: 'Saída autorizada na doca 2',
      atorUsuarioId: 12,
      atorNome: 'Ana Despachante',
      origem: 'WEB',
      ocorridoEm: '2026-12-14T09:15:00'
    },
    {
      id: 3,
      ordemEntregaId: 100,
      cargaId: 50,
      etapa: 'ENTREGA_CONCLUIDA',
      statusAnterior: 'CHEGADA_DESTINO',
      statusNovo: 'ENTREGUE',
      descricao: 'Entregue integralmente na portaria',
      atorUsuarioId: 25,
      atorNome: null,
      origem: 'MOBILE_MOTORISTA',
      latitude: -15.79389,
      longitude: -47.88278,
      precisaoM: 12,
      capturedAtClient: '2026-12-14T10:30:00',
      ocorridoEm: '2026-12-14T10:30:05'
    }
  ];

  beforeEach(() => {
    registerLazyIcons();
    TestBed.configureTestingModule({
      imports: [ApexDeliveryTimelineComponent]
    });
  });

  it('exibe estado vazio quando nao ha eventos', () => {
    const fixture = TestBed.createComponent(ApexDeliveryTimelineComponent);
    fixture.componentRef.setInput('events', []);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nenhum evento cronológico');
  });

  it('renderiza eventos cronologicos com ator, origem, transicao, observacoes, coordenadas e ordem reversa', () => {
    const fixture = TestBed.createComponent(ApexDeliveryTimelineComponent);
    fixture.componentRef.setInput('events', sampleEvents);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.orderedEvents().map((e) => e.id)).toEqual([1, 2, 3]);
    expect(cmp.actorLabel(sampleEvents[0])).toBe('Sistema');
    expect(cmp.actorLabel(sampleEvents[1])).toBe('Ana Despachante');
    expect(cmp.actorLabel(sampleEvents[2])).toBe('Usuário #25');
    expect(cmp.hasCoords(sampleEvents[2])).toBeTrue();
    expect(cmp.hasCoords(sampleEvents[0])).toBeFalse();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Pedido Aprovado');
    expect(text).toContain('Em Transporte');
    expect(text).toContain('Entrega Concluída');
    expect(text).toContain('Mobile Motorista');
    expect(text).toContain('Ana Despachante');
    expect(text).toContain('-15.79389');
    expect(text).toContain('±12 m');

    const deliveredMilestone = cmp.milestoneSteps().find((m) => m.etapa === 'ENTREGA_CONCLUIDA');
    expect(deliveredMilestone?.reached).toBeTrue();
    expect(deliveredMilestone?.isLatest).toBeTrue();

    fixture.componentRef.setInput('reverseOrder', true);
    fixture.detectChanges();
    expect(cmp.orderedEvents().map((e) => e.id)).toEqual([3, 2, 1]);
  });
});
