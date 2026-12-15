import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { locationOutline, mapOutline, navigateOutline, syncOutline } from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { LogisticsApiService } from '../../core/api/logistics-api.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { LogisticsRoutesPage } from './logistics-routes.page';

describe('LogisticsRoutesPage', () => {
  let apiSpy: jasmine.SpyObj<LogisticsApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;

  beforeEach(() => {
    addIcons({
      'map-outline': mapOutline,
      'navigate-outline': navigateOutline,
      'location-outline': locationOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<LogisticsApiService>('LogisticsApiService', [
      'listRegioes',
      'createRegiao',
      'updateRegiao',
      'deleteRegiao',
      'listRotas',
      'createRota',
      'updateRota',
      'deleteRota',
      'listEnderecosEstoque',
      'createEnderecoEstoque',
      'updateEnderecoEstoque',
      'deleteEnderecoEstoque'
    ]);
    apiSpy.listRegioes.and.returnValue(
      of([
        {
          id: 1,
          codigo: 'ZS-01',
          nome: 'Zona Sul',
          cidade: 'Brasilia',
          uf: 'DF',
          valorFreteBase: 25,
          prazoPadraoDias: 1,
          capacidadePadraoPedidos: 20,
          capacidadePadraoPesoKg: 5000,
          capacidadePadraoVolumeM3: 30,
          ativo: true
        }
      ])
    );
    apiSpy.listRotas.and.returnValue(
      of([
        {
          id: 2,
          regiaoId: 1,
          codigo: 'RT-SUL',
          nome: 'Rota Sul',
          diasSemana: 'SEG,TER,QUA',
          turnoPadrao: 'MANHA',
          bairros: [{ id: 10, bairro: 'Asa Sul', cidade: 'Brasilia', uf: 'DF', ordemAtendimento: 1 }],
          ativo: true
        }
      ])
    );
    apiSpy.listEnderecosEstoque.and.returnValue(
      of([
        {
          id: 3,
          codigo: 'D1-R01',
          deposito: 'PRINCIPAL',
          rua: 'R01',
          predio: 'P01',
          nivel: 'N01',
          apartamento: 'A01',
          tipoArea: 'EXPEDICAO',
          ordemPicking: 10,
          ativo: true
        }
      ])
    );
    apiSpy.createRegiao.and.returnValue(of({ id: 10, codigo: 'ZN-01', nome: 'Norte' }) as never);
    apiSpy.updateRegiao.and.returnValue(of({ id: 1, codigo: 'ZS-01', nome: 'Sul' }) as never);
    apiSpy.deleteRegiao.and.returnValue(of({ id: 1, ativo: false }) as never);
    apiSpy.createRota.and.returnValue(of({ id: 11, codigo: 'RT-2', nome: 'Rota 2' }) as never);
    apiSpy.updateRota.and.returnValue(of({ id: 2, codigo: 'RT-SUL', nome: 'Rota Sul' }) as never);
    apiSpy.deleteRota.and.returnValue(of({ id: 2, ativo: false }) as never);
    apiSpy.createEnderecoEstoque.and.returnValue(of({ id: 12, codigo: 'D2' }) as never);
    apiSpy.updateEnderecoEstoque.and.returnValue(of({ id: 3, codigo: 'D1-R01' }) as never);
    apiSpy.deleteEnderecoEstoque.and.returnValue(of({ id: 3, ativo: false }) as never);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warning', 'danger']);
    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    TestBed.configureTestingModule({
      imports: [LogisticsRoutesPage],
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

  it('salva e desativa regioes, rotas com bairros estruturados e enderecos fisicos de picking', async () => {
    const fixture = TestBed.createComponent(LogisticsRoutesPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    // Regioes
    cmp.regForm.codigo = 'ZN-01';
    cmp.regForm.nome = 'Zona Norte';
    cmp.saveRegiao();
    expect(apiSpy.createRegiao).toHaveBeenCalledWith(
      jasmine.objectContaining({ codigo: 'ZN-01', nome: 'Zona Norte', valorFreteBase: 0 })
    );
    cmp.editRegiao(cmp.regioes()[0]);
    cmp.saveRegiao();
    expect(apiSpy.updateRegiao).toHaveBeenCalledWith(1, jasmine.any(Object));
    await cmp.deactivateRegiao(cmp.regioes()[0]);
    expect(apiSpy.deleteRegiao).toHaveBeenCalledWith(1);

    // Rotas com RotaBairroRequest[]
    cmp.tab.set('rotas');
    fixture.detectChanges();
    cmp.rotaForm.codigo = 'RT-NORTE';
    cmp.rotaForm.nome = 'Rota Norte';
    cmp.rotaForm.regiaoId = 1;
    cmp.addRotaBairro();
    cmp.rotaForm.bairros[0].bairro = 'Asa Norte';
    cmp.rotaForm.bairros[0].cidade = 'Brasilia';
    cmp.rotaForm.bairros[0].uf = 'df';
    cmp.saveRota();
    expect(apiSpy.createRota).toHaveBeenCalledWith(
      jasmine.objectContaining({
        codigo: 'RT-NORTE',
        bairros: [jasmine.objectContaining({ bairro: 'Asa Norte', cidade: 'Brasilia', uf: 'DF', ordemAtendimento: 1 })]
      })
    );
    cmp.editRota(cmp.rotas()[0]);
    cmp.saveRota();
    expect(apiSpy.updateRota).toHaveBeenCalledWith(2, jasmine.any(Object));
    await cmp.deactivateRota(cmp.rotas()[0]);
    expect(apiSpy.deleteRota).toHaveBeenCalledWith(2);

    // Enderecos fisicos
    cmp.tab.set('enderecos');
    fixture.detectChanges();
    cmp.endForm.codigo = 'CD-R02';
    cmp.endForm.rua = 'R02';
    cmp.saveEndereco();
    expect(apiSpy.createEnderecoEstoque).toHaveBeenCalledWith(
      jasmine.objectContaining({ codigo: 'CD-R02', rua: 'R02', tipoArea: 'EXPEDICAO', ordemPicking: 100 })
    );
    cmp.editEndereco(cmp.enderecosEstoque()[0]);
    cmp.saveEndereco();
    expect(apiSpy.updateEnderecoEstoque).toHaveBeenCalledWith(3, jasmine.any(Object));
    await cmp.deactivateEndereco(cmp.enderecosEstoque()[0]);
    expect(apiSpy.deleteEnderecoEstoque).toHaveBeenCalledWith(3);

    apiSpy.createRegiao.and.returnValue(
      throwError(() => new HttpErrorResponse({ status: 400, error: { detail: 'Erro regiao' } }))
    );
    cmp.resetRegiaoForm();
    cmp.regForm.codigo = 'ERR';
    cmp.regForm.nome = 'Falha';
    cmp.saveRegiao();
    expect(cmp.errorMessage()).toBe('Erro regiao');
  });
});
