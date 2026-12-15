import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  constructOutline,
  lockClosedOutline,
  syncOutline,
  timeOutline,
  warningOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsSettingsPage } from './logistics-settings.page';

describe('LogisticsSettingsPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;

  beforeEach(() => {
    addIcons({
      'construct-outline': constructOutline,
      'time-outline': timeOutline,
      'lock-closed-outline': lockClosedOutline,
      'warning-outline': warningOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'getParametros',
      'saveParametros',
      'listJanelas',
      'createJanela',
      'updateJanela',
      'deleteJanela',
      'listBloqueios',
      'createBloqueio',
      'updateBloqueio',
      'deleteBloqueio',
      'listMotivosOcorrencia',
      'createMotivoOcorrencia',
      'updateMotivoOcorrencia',
      'deleteMotivoOcorrencia',
      'listRegioes'
    ]);
    apiSpy.getParametros.and.returnValue(
      of({
        politicaEstoque: 'BAIXA_CAIXA_COM_CUSTODIA',
        reservarPreCaixa: true,
        exigirConferenciaCega: false,
        bloquearSobrecargaVeiculo: true,
        toleranciaSobrecargaPct: 0,
        permitirAgendamentoParcial: true,
        prazoMinimoHorasAgendamento: 2,
        prazoValidadeRetiradaDias: 7,
        slaSeparacaoMinutos: 120,
        slaExpedicaoMinutos: 60,
        pesoLimiteRetiradaImediataKg: 30,
        volumeLimiteRetiradaImediataM3: 0.15
      })
    );
    apiSpy.saveParametros.and.returnValue(of({ pesoLimiteRetiradaImediataKg: 50 }) as never);
    apiSpy.listJanelas.and.returnValue(
      of([
        {
          id: 1,
          codigo: 'MANHA',
          nome: 'Manha',
          horaInicio: '08:00',
          horaFim: '12:00',
          modalidade: 'ENTREGA_DOMICILIO',
          capacidadePedidos: 10,
          capacidadePesoKg: 2000,
          capacidadeVolumeM3: 10,
          ativo: true
        }
      ])
    );
    apiSpy.createJanela.and.returnValue(of({ id: 10, codigo: 'TARDE', nome: 'Tarde' }) as never);
    apiSpy.updateJanela.and.returnValue(of({ id: 1, codigo: 'MANHA', nome: 'Manha' }) as never);
    apiSpy.deleteJanela.and.returnValue(of({ id: 1, ativo: false }) as never);
    apiSpy.listBloqueios.and.returnValue(
      of([{ id: 2, dataBloqueio: '2026-12-25', motivo: 'Natal', tipoBloqueio: 'FERIADO', ativo: true }])
    );
    apiSpy.createBloqueio.and.returnValue(of({ id: 11, motivo: 'Ano Novo' }) as never);
    apiSpy.updateBloqueio.and.returnValue(of({ id: 2, motivo: 'Natal' }) as never);
    apiSpy.deleteBloqueio.and.returnValue(of(null));
    apiSpy.listMotivosOcorrencia.and.returnValue(
      of([
        {
          id: 3,
          codigo: 'AUS',
          descricao: 'Ausente',
          categoria: 'CLIENTE_AUSENTE',
          exigeFoto: true,
          permiteReagendamento: true,
          geraEstornoEstoque: false,
          ativo: true
        }
      ])
    );
    apiSpy.createMotivoOcorrencia.and.returnValue(of({ id: 12, codigo: 'REC' }) as never);
    apiSpy.updateMotivoOcorrencia.and.returnValue(of({ id: 3, codigo: 'AUS' }) as never);
    apiSpy.deleteMotivoOcorrencia.and.returnValue(of({ id: 3, ativo: false }) as never);
    apiSpy.listRegioes.and.returnValue(of([]));

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    TestBed.configureTestingModule({
      imports: [LogisticsSettingsPage],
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

  it('salva e desativa parametros da filial, janelas, bloqueios e motivos de ocorrencia', async () => {
    const fixture = TestBed.createComponent(LogisticsSettingsPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.paramForm.pesoLimiteRetiradaImediataKg = 50;
    cmp.saveParametros();
    expect(apiSpy.saveParametros).toHaveBeenCalledWith(
      jasmine.objectContaining({
        pesoLimiteRetiradaImediataKg: 50,
        reservarPreCaixa: true,
        permitirAgendamentoParcial: true
      })
    );

    cmp.tab.set('janelas');
    fixture.detectChanges();
    cmp.janForm.codigo = 'TARDE';
    cmp.janForm.nome = 'Tarde';
    cmp.saveJanela();
    expect(apiSpy.createJanela).toHaveBeenCalledWith(
      jasmine.objectContaining({ codigo: 'TARDE', nome: 'Tarde', capacidadePedidos: 15 })
    );
    cmp.editJanela(cmp.janelas()[0]);
    cmp.saveJanela();
    expect(apiSpy.updateJanela).toHaveBeenCalledWith(1, jasmine.any(Object));
    await cmp.deactivateJanela(cmp.janelas()[0]);
    expect(apiSpy.deleteJanela).toHaveBeenCalledWith(1);

    cmp.tab.set('bloqueios');
    fixture.detectChanges();
    cmp.blqForm.dataBloqueio = '2027-01-01';
    cmp.blqForm.motivo = 'Ano Novo';
    cmp.saveBloqueio();
    expect(apiSpy.createBloqueio).toHaveBeenCalledWith(
      jasmine.objectContaining({ dataBloqueio: '2027-01-01', motivo: 'Ano Novo', tipoBloqueio: 'FERIADO' })
    );
    cmp.editBloqueio(cmp.bloqueios()[0]);
    cmp.saveBloqueio();
    expect(apiSpy.updateBloqueio).toHaveBeenCalledWith(2, jasmine.any(Object));
    await cmp.removeBloqueio(cmp.bloqueios()[0]);
    expect(apiSpy.deleteBloqueio).toHaveBeenCalledWith(2);

    cmp.tab.set('motivos');
    fixture.detectChanges();
    cmp.motvForm.codigo = 'REC';
    cmp.motvForm.descricao = 'Recusado';
    cmp.motvForm.geraEstornoEstoque = true;
    cmp.saveMotivo();
    expect(apiSpy.createMotivoOcorrencia).toHaveBeenCalledWith(
      jasmine.objectContaining({ codigo: 'REC', permiteReagendamento: true, geraEstornoEstoque: true })
    );
    cmp.editMotivo(cmp.motivos()[0]);
    cmp.saveMotivo();
    expect(apiSpy.updateMotivoOcorrencia).toHaveBeenCalledWith(3, jasmine.any(Object));
    await cmp.deactivateMotivo(cmp.motivos()[0]);
    expect(apiSpy.deleteMotivoOcorrencia).toHaveBeenCalledWith(3);

    apiSpy.saveParametros.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 400, error: { detail: 'Falha config' } }))
    );
    cmp.saveParametros();
    expect(cmp.errorMessage()).toBe('Falha config');
  });
});
