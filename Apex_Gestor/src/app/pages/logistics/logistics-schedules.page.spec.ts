import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  calendarOutline,
  clipboardOutline,
  gridOutline,
  listOutline,
  syncOutline,
  todayOutline
} from 'ionicons/icons';
import { of } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsSchedulesPage } from './logistics-schedules.page';

describe('LogisticsSchedulesPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;

  beforeEach(() => {
    addIcons({
      'calendar-outline': calendarOutline,
      'clipboard-outline': clipboardOutline,
      'grid-outline': gridOutline,
      'list-outline': listOutline,
      'sync-outline': syncOutline,
      'today-outline': todayOutline
    });

    const today = new Date().toISOString().slice(0, 10);
    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listarAgendamentos',
      'consultarDisponibilidade',
      'listRegioes',
      'listJanelas',
      'reagendarAgendamento',
      'cancelarAgendamento'
    ]);
    apiSpy.listarAgendamentos.and.returnValue(
      of([
        {
          id: 101,
          codigoAgendamento: 'AG-101',
          vendaId: 50,
          numeroVenda: 'V-50',
          clienteId: 1,
          destinatarioNome: 'Obra Central',
          dataAgendada: today,
          janelaNome: 'Manha',
          regiaoNome: 'Zona Sul',
          modalidade: 'ENTREGA_DOMICILIO',
          status: 'AGENDADO',
          pesoTotalKg: 120,
          itens: [{ produtoId: 10, descricaoProduto: 'Cimento', quantidadeSolicitada: 5, quantidadeAtendida: 0 }]
        }
      ])
    );
    apiSpy.consultarDisponibilidade.and.returnValue(
      of([
        {
          dataEntrega: today,
          janelaId: 1,
          janelaCodigo: 'MANHA',
          janelaNome: 'Manha',
          horaInicio: '08:00',
          horaFim: '12:00',
          modalidade: 'ENTREGA_DOMICILIO',
          regiaoId: 1,
          capacidadePedidos: 10,
          pedidosAlocados: 1,
          vagasRestantes: 9,
          capacidadePesoKg: 2000,
          pesoAlocadoKg: 200,
          capacidadeVolumeM3: 10,
          volumeAlocadoM3: 1,
          bloqueado: false,
          motivoBloqueio: null
        }
      ])
    );
    apiSpy.listRegioes.and.returnValue(of([]));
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
    apiSpy.reagendarAgendamento.and.returnValue(of({ id: 101, status: 'REAGENDADO' }) as never);
    apiSpy.cancelarAgendamento.and.returnValue(of({ id: 101, status: 'CANCELADO' }) as never);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['prompt']);
    dialogSpy.prompt.and.resolveTo('Cliente remarcou');
    Object.assign(dialogSpy, { active: signal(null) });

    TestBed.configureTestingModule({
      imports: [LogisticsSchedulesPage],
      providers: [
        provideRouter([]),
        { provide: LogisticsApiService, useValue: apiSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: DialogService, useValue: dialogSpy },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
  });

  it('alterna entre Lista, Diaria, Semanal e Mensal, agrupa disponibilidade plana, reagenda e cancela entrega', async () => {
    const fixture = TestBed.createComponent(LogisticsSchedulesPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.agendamentos().length).toBe(1);
    expect(cmp.disponibilidadeDia()?.disponivel).toBeTrue();
    expect(cmp.disponibilidadeDia()?.slots.length).toBe(1);
    expect(cmp.remainingWeightKg(cmp.disponibilidadeDia()!.slots[0])).toBe(1800);
    expect(cmp.remainingVolumeM3(cmp.disponibilidadeDia()!.slots[0])).toBe(9);

    cmp.viewMode.set('diaria');
    fixture.detectChanges();
    expect(cmp.dailyGroupedSchedules()[0].items.length).toBe(1);

    cmp.viewMode.set('semanal');
    fixture.detectChanges();
    expect(cmp.weekCells().length).toBe(7);

    cmp.viewMode.set('mensal');
    fixture.detectChanges();
    expect(cmp.monthCells().length).toBe(42);

    // Reagendar com novaDataAgendada
    cmp.openReschedule(cmp.agendamentos()[0]);
    cmp.reagendarMotivo = 'Ajuste de rota';
    cmp.confirmReschedule();
    expect(apiSpy.reagendarAgendamento).toHaveBeenCalledWith(
      101,
      jasmine.objectContaining({ novaDataAgendada: cmp.baseDate, motivo: 'Ajuste de rota' })
    );

    // Cancelar
    await cmp.cancelSchedule(cmp.agendamentos()[0]);
    expect(apiSpy.cancelarAgendamento).toHaveBeenCalledWith(101, { motivo: 'Cliente remarcou' });
  });
});
