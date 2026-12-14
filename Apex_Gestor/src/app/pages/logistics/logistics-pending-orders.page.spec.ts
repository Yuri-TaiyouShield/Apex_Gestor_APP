import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { alertCircleOutline, calendarOutline, clipboardOutline, syncOutline, warningOutline } from 'ionicons/icons';
import { of } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsPendingOrdersPage } from './logistics-pending-orders.page';

describe('LogisticsPendingOrdersPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  beforeEach(() => {
    addIcons({
      'calendar-outline': calendarOutline,
      'clipboard-outline': clipboardOutline,
      'sync-outline': syncOutline,
      'warning-outline': warningOutline,
      'alert-circle-outline': alertCircleOutline
    });

    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarPedidosPendentes',
      'listJanelas',
      'listRegioes',
      'listRotas',
      'consultarDisponibilidade',
      'criarAgendamento'
    ]);
    apiSpy.listarPedidosPendentes.and.returnValue(
      of([
        {
          vendaId: 50,
          numeroVenda: 'V-50',
          clienteId: 1,
          clienteNome: 'Construtora Alfa',
          dataVenda: '2026-12-07T10:00:00',
          statusVenda: 'PAGA',
          estoqueMovimentado: true,
          saldoPendenteTotal: 100,
          valorTotal: 1000,
          valorFrete: 50,
          enderecoEntregaId: 7,
          enderecoResumo: 'Rua A, 100',
          regiaoId: 2,
          observacaoEntrega: 'Descarregar no portao 2',
          itens: [
            {
              produtoId: 10,
              descricaoProduto: 'Cimento CP-II 50kg',
              unidadeMedida: 'SC',
              quantidadeVendida: 100,
              quantidadeAgendada: 0,
              saldoPendente: 100
            }
          ]
        }
      ])
    );
    apiSpy.listJanelas.and.returnValue(
      of([
        {
          id: 1,
          codigo: 'MANHA',
          nome: 'Manha',
          horaInicio: '08:00',
          horaFim: '12:00',
          capacidadePedidos: 10,
          capacidadePesoKg: 2000,
          capacidadeVolumeM3: 10,
          ativo: true
        }
      ])
    );
    apiSpy.listRegioes.and.returnValue(of([]));
    apiSpy.listRotas.and.returnValue(of([]));
    apiSpy.consultarDisponibilidade.and.returnValue(
      of([
        {
          dataEntrega: '2026-12-08',
          janelaId: 1,
          janelaCodigo: 'MANHA',
          janelaNome: 'Manha',
          horaInicio: '08:00',
          horaFim: '12:00',
          modalidade: 'ENTREGA_DOMICILIO',
          regiaoId: 2,
          capacidadePedidos: 10,
          pedidosAlocados: 2,
          vagasRestantes: 8,
          capacidadePesoKg: 2000,
          pesoAlocadoKg: 100,
          capacidadeVolumeM3: 10,
          volumeAlocadoM3: 1,
          bloqueado: false,
          motivoBloqueio: null
        }
      ])
    );
    apiSpy.criarAgendamento.and.returnValue(of({ id: 99, vendaId: 50, itens: [] }) as never);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);

    TestBed.configureTestingModule({
      imports: [LogisticsPendingOrdersPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { queryParamMap: of(convertToParamMap({ vendaId: '50' })) } },
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy }
      ]
    });
  });

  it('aplica split 40/30/30 usando saldoPendente, valida saldo negativo em tempo real e envia lotes com dataAgendada', () => {
    const fixture = TestBed.createComponent(LogisticsPendingOrdersPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.selectedOrder()?.vendaId).toBe(50);
    expect(cmp.lots().length).toBe(1);
    expect(cmp.allocatedForItem(10)).toBe(100);
    expect(cmp.remainingForItem(cmp.selectedOrder()!.itens[0])).toBe(0);
    expect(cmp.lots()[0].disponibilidade?.slots.length).toBe(1);

    // Split 40 / 30 / 30
    cmp.applySplit403030Preset();
    expect(cmp.lots().length).toBe(3);
    expect(cmp.lots()[0].quantidades[10]).toBe(40);
    expect(cmp.lots()[1].quantidades[10]).toBe(30);
    expect(cmp.lots()[2].quantidades[10]).toBe(30);
    expect(cmp.hasNegativeBalance()).toBeFalse();
    expect(cmp.canSubmitLots()).toBeTrue();

    // Exceder saldo bloqueia envio
    cmp.setLotQty(cmp.lots()[0], 10, 55);
    expect(cmp.hasNegativeBalance()).toBeTrue();
    expect(cmp.canSubmitLots()).toBeFalse();

    // Corrige e envia com dataAgendada e enderecoEntregaId
    cmp.setLotQty(cmp.lots()[0], 10, 40);
    expect(cmp.canSubmitLots()).toBeTrue();
    cmp.submitLots();
    expect(apiSpy.criarAgendamento).toHaveBeenCalledTimes(3);
    expect(apiSpy.criarAgendamento.calls.first().args[0]).toEqual(
      jasmine.objectContaining({
        vendaId: 50,
        modalidade: 'ENTREGA_DOMICILIO',
        dataAgendada: cmp.lots()[0]?.dataAgendada ?? jasmine.any(String),
        enderecoEntregaId: 7,
        destinatarioNome: 'Construtora Alfa'
      })
    );
    expect(toastSpy.success).toHaveBeenCalled();
  });
});
