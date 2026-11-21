import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  alertCircleOutline,
  checkmarkDoneOutline,
  returnDownBackOutline,
  shieldCheckmarkOutline,
  trashOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Cliente } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ClientFormPage } from './client-form.page';
import { saveClientsListState } from './clients.constants';

describe('ClientFormPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
  let activeRoles: ApexRole[];

  function setupForm(idParam?: string, roles: ApexRole[] = ['ROLE_DONO']) {
    activeRoles = roles;
    sessionStorage.clear();
    saveClientsListState(
      { q: 'Aurora', status: 'active', uf: 'DF', sortKey: 'nomeRazao', sortDir: 'asc', page: 3, pageSize: 20 },
      7
    );

    TestBed.configureTestingModule({
      imports: [ClientFormPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 7, login: 'gerente' }) } },
        {
          provide: SessionService,
          useValue: {
            hasAnyRole: (required?: readonly ApexRole[]) => !required || required.some((r) => activeRoles.includes(r))
          }
        },
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap(idParam ? { id: idParam } : {})
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ClientFormPage);
    fixture.detectChanges();
    return {
      fixture,
      component: fixture.componentInstance,
      el: fixture.nativeElement as HTMLElement,
      router: TestBed.inject(Router)
    };
  }

  beforeEach(() => {
    addIcons({
      'add-outline': addOutline,
      'alert-circle-outline': alertCircleOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'return-down-back-outline': returnDownBackOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline,
      'trash-outline': trashOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'create', 'update']);
    apiSpy.create.and.returnValue(of({ idCliente: 99, nomeRazao: 'Mercado Sol Ltda' } as Cliente));
    apiSpy.update.and.returnValue(of({ idCliente: 12, nomeRazao: 'Cliente Editado' } as Cliente));
    apiSpy.getById.and.returnValue(of({
      idCliente: 12,
      nomeRazao: 'Cliente Origem',
      tipoDocumento: 1,
      cpfCnpj: '***8900',
      telefone: '(**) ****-0000',
      email: 'c***@apex.local',
      status: 1,
      dadosMascarados: true,
      enderecos: [{ idEndereco: 4, cep: '70070100', cidade: 'Brasília', uf: 'DF' }]
    } as Cliente));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('valida campos obrigatorios, suporta multiplos enderecos, salva novo cliente e retorna a listagem', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();
    expect(component.errorMessage()).toContain('campos obrigatórios');

    component.form.patchValue({
      tipoDocumento: 2,
      nomeRazao: 'Mercado Sol Ltda',
      cpfCnpj: '12.345.678/0001-99',
      telefone: '(61) 3333-4444'
    });
    component.enderecosArray.at(0).patchValue({ cep: '70070-100', cidade: 'Brasília', uf: 'DF' });
    component.addAddress({ cep: '71000-000', cidade: 'Taguatinga', uf: 'DF' });

    component.save(false);
    expect(apiSpy.create).toHaveBeenCalled();
    const sentPayload = apiSpy.create.calls.mostRecent().args[1] as Partial<Cliente>;
    expect(sentPayload.enderecos?.length).toBe(2);
    expect(toastSpy.success).toHaveBeenCalled();
    expect(navSpy).toHaveBeenCalledWith(['/clients'], {
      queryParams: { q: 'Aurora', status: 'active', uf: 'DF' }
    });
  });

  it('suporta Salvar e continuar em criacao e preserva dados em caso de erro da API', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.form.patchValue({
      tipoDocumento: 1,
      nomeRazao: 'Ana Souza',
      cpfCnpj: '12345678901',
      telefone: '61999998888'
    });
    component.enderecosArray.at(0).patchValue({ cep: '70070100' });

    component.save(true);
    expect(navSpy).not.toHaveBeenCalled();
    expect(component.form.controls.nomeRazao.value).toBe('');
    expect(component.form.dirty).toBeFalse();

    component.form.patchValue({
      tipoDocumento: 1,
      nomeRazao: 'Erro Teste',
      cpfCnpj: '12345678901',
      telefone: '61999998888'
    });
    component.enderecosArray.at(0).patchValue({ cep: '70070100' });

    apiSpy.create.and.returnValue(throwError(() => ({
      status: 400,
      error: {
        detail: 'Revise os campos destacados e tente novamente.',
        traceId: 'tr-err-55',
        violations: ['enderecos[0].cep: CEP não encontrado']
      }
    })));

    component.save(false);
    expect(component.errorMessage()).toBe('Revise os campos destacados e tente novamente.');
    expect(component.errorTraceId()).toBe('tr-err-55');
    expect(component.enderecosArray.at(0).controls.cep.errors?.['server']).toBe('CEP não encontrado');
    expect(component.form.controls.nomeRazao.value).toBe('Erro Teste');
  });

  it('bloqueia campos pessoais e status em edicao mascarada de supervisor e exige CEP ao preencher endereco extra', async () => {
    const { component, el, router } = setupForm('12', ['ROLE_SUPERVISOR']);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/clientes', 12);
    expect(el.textContent).toContain('Campos pessoais e endereços protegidos');
    expect(component.form.controls.cpfCnpj.disabled).toBeTrue();
    expect(component.form.controls.telefone.disabled).toBeTrue();
    expect(component.enderecosArray.disabled).toBeTrue();
    expect(component.form.controls.status.disabled).toBeTrue();
    expect(el.querySelector('.add-address-row')).toBeNull();

    component.form.patchValue({ situacaoFiscal: 'Simples Nacional' });
    component.form.markAsDirty();

    dialogSpy.confirm.and.resolveTo(false);
    await component.cancel();
    expect(navSpy).not.toHaveBeenCalled();

    component.save(false);
    expect(apiSpy.update).toHaveBeenCalledWith('/api/clientes', 12, jasmine.any(Object));
    expect(navSpy).toHaveBeenCalledWith(['/clients'], {
      queryParams: { q: 'Aurora', status: 'active', uf: 'DF', page: '3' }
    });

    TestBed.resetTestingModule();
    const createView = setupForm(undefined, ['ROLE_DONO']);
    createView.component.form.patchValue({
      tipoDocumento: 1,
      nomeRazao: 'Teste Endereco Extra',
      cpfCnpj: '12345678901',
      telefone: '61999990000'
    });
    createView.component.enderecosArray.at(0).patchValue({ cep: '70070100' });
    createView.component.addAddress({ cidade: 'Goiânia' });
    createView.component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();
    expect(createView.component.enderecosArray.at(1).controls.cep.errors?.['requiredForAddress']).toBeDefined();
  });

  it('bloqueia edicao quando cliente esta anonimizado conforme LGPD', () => {
    apiSpy.getById.and.returnValue(of({
      idCliente: 15,
      nomeRazao: 'Titular Anonimizado #15',
      tipoDocumento: 1,
      cpfCnpj: '***',
      telefone: '***',
      status: 0,
      anonimizado: true,
      enderecos: [{ cep: '00000000' }]
    } as Cliente));

    const { component, el } = setupForm('15');
    expect(component.anonimizado()).toBeTrue();
    expect(component.form.disabled).toBeTrue();
    expect(el.textContent).toContain('Cliente anonimizado conforme LGPD');

    component.save(false);
    expect(apiSpy.update).not.toHaveBeenCalled();
  });
});
