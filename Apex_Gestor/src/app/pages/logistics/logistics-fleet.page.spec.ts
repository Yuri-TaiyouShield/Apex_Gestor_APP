import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { carOutline, peopleOutline, personCircleOutline, syncOutline } from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsFleetPage } from './logistics-fleet.page';

describe('LogisticsFleetPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;

  beforeEach(() => {
    addIcons({
      'car-outline': carOutline,
      'people-outline': peopleOutline,
      'person-circle-outline': personCircleOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listVeiculos',
      'createVeiculo',
      'updateVeiculo',
      'deleteVeiculo',
      'listMotoristas',
      'createMotorista',
      'updateMotorista',
      'deleteMotorista',
      'listAjudantes',
      'createAjudante',
      'updateAjudante',
      'deleteAjudante'
    ]);
    apiSpy.listVeiculos.and.returnValue(
      of([
        {
          id: 1,
          placa: 'ABC1D23',
          modelo: 'Caminhao 3/4',
          tipoVeiculo: 'CAMINHAO_TOCO',
          taraKg: 2500,
          capacidadePesoKg: 4000,
          capacidadeVolumeM3: 18,
          capacidadePaletes: 8,
          status: 'DISPONIVEL',
          ativo: true
        }
      ])
    );
    apiSpy.listMotoristas.and.returnValue(
      of([
        {
          id: 2,
          nome: 'Carlos Silva',
          cpf: '12345678901',
          cnh: '123456',
          categoriaCnh: 'C',
          validadeCnh: '2028-01-01',
          status: 'ATIVO',
          ativo: true
        }
      ])
    );
    apiSpy.listAjudantes.and.returnValue(
      of([{ id: 3, nome: 'Pedro Apoio', documento: '99988877766', status: 'ATIVO', ativo: true }])
    );
    apiSpy.createVeiculo.and.returnValue(of({ id: 10, placa: 'XYZ9K88', modelo: 'Fiorino' }) as never);
    apiSpy.updateVeiculo.and.returnValue(of({ id: 1, placa: 'ABC1D23', modelo: 'Caminhao 3/4' }) as never);
    apiSpy.deleteVeiculo.and.returnValue(of({ id: 1, ativo: false }) as never);
    apiSpy.createMotorista.and.returnValue(of({ id: 11, nome: 'Novo' }) as never);
    apiSpy.updateMotorista.and.returnValue(of({ id: 2, nome: 'Carlos' }) as never);
    apiSpy.deleteMotorista.and.returnValue(of({ id: 2, ativo: false }) as never);
    apiSpy.createAjudante.and.returnValue(of({ id: 12, nome: 'Ajudante' }) as never);
    apiSpy.updateAjudante.and.returnValue(of({ id: 3, nome: 'Pedro' }) as never);
    apiSpy.deleteAjudante.and.returnValue(of({ id: 3, ativo: false }) as never);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    TestBed.configureTestingModule({
      imports: [LogisticsFleetPage],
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

  it('carrega frota e executa cadastro, edicao e desativacao nas abas de Veiculos, Motoristas e Ajudantes', async () => {
    const fixture = TestBed.createComponent(LogisticsFleetPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.veiculos().length).toBe(1);
    expect(cmp.vehicleStatusTone('EM_ROTA')).toBe('info');
    expect(cmp.vehicleStatusTone('MANUTENCAO')).toBe('warning');

    // Veiculo create + edit + deactivate
    cmp.vehForm.placa = 'xyz9k88';
    cmp.vehForm.modelo = 'Fiorino';
    cmp.saveVeiculo();
    expect(apiSpy.createVeiculo).toHaveBeenCalledWith(
      jasmine.objectContaining({ placa: 'XYZ9K88', modelo: 'Fiorino', tipoVeiculo: 'UTILITARIO' })
    );

    cmp.editVeiculo(cmp.veiculos()[0]);
    cmp.saveVeiculo();
    expect(apiSpy.updateVeiculo).toHaveBeenCalledWith(1, jasmine.any(Object));
    await cmp.deleteVeiculo(cmp.veiculos()[0]);
    expect(apiSpy.deleteVeiculo).toHaveBeenCalledWith(1);

    // Motorista tab
    cmp.tab.set('motoristas');
    fixture.detectChanges();
    cmp.motForm.nome = 'Marcos';
    cmp.motForm.cpf = '123.456.789-01';
    cmp.motForm.cnh = '999888';
    cmp.saveMotorista();
    expect(apiSpy.createMotorista).toHaveBeenCalledWith(
      jasmine.objectContaining({ nome: 'Marcos', cpf: '12345678901', cnh: '999888', categoriaCnh: 'C' })
    );
    cmp.editMotorista(cmp.motoristas()[0]);
    cmp.saveMotorista();
    expect(apiSpy.updateMotorista).toHaveBeenCalledWith(2, jasmine.any(Object));
    await cmp.deleteMotorista(cmp.motoristas()[0]);
    expect(apiSpy.deleteMotorista).toHaveBeenCalledWith(2);

    // Ajudante tab
    cmp.tab.set('ajudantes');
    fixture.detectChanges();
    cmp.ajuForm.nome = 'Lucas';
    cmp.ajuForm.documento = '11122233344';
    cmp.saveAjudante();
    expect(apiSpy.createAjudante).toHaveBeenCalledWith(
      jasmine.objectContaining({ nome: 'Lucas', documento: '11122233344' })
    );
    cmp.editAjudante(cmp.ajudantes()[0]);
    cmp.saveAjudante();
    expect(apiSpy.updateAjudante).toHaveBeenCalledWith(3, jasmine.any(Object));
    await cmp.deleteAjudante(cmp.ajudantes()[0]);
    expect(apiSpy.deleteAjudante).toHaveBeenCalledWith(3);

    // Error handling on saveVeiculo
    apiSpy.createVeiculo.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 400, error: { detail: 'Placa duplicada' } }))
    );
    cmp.resetVeiculoForm();
    cmp.vehForm.placa = 'DUP1234';
    cmp.vehForm.modelo = 'Van';
    cmp.saveVeiculo();
    expect(cmp.errorMessage()).toBe('Placa duplicada');
  });
});
