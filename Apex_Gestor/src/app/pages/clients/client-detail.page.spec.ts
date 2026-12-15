import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  banOutline,
  checkmarkCircleOutline,
  createOutline,
  peopleOutline,
  returnDownBackOutline,
  shieldCheckmarkOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Cliente } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ClientDetailPage } from './client-detail.page';
import { saveClientsListState } from './clients.constants';

describe('ClientDetailPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleClient: Cliente = {
    idCliente: 12,
    nomeRazao: 'Mercado Aurora Ltda',
    nomeFantasia: 'Aurora',
    tipoDocumento: 2,
    cpfCnpj: '12345678000199',
    rgIe: '07.123.456/001-00',
    situacaoFiscal: 'Regular',
    telefone: '(61) 3333-0000',
    celular: '(61) 99999-0000',
    email: 'contato@aurora.com.br',
    observacoes: 'Entrega pela doca lateral.',
    status: 1,
    dataCadastro: '2026-01-15T10:00:00Z',
    enderecos: [
      { idEndereco: 1, cep: '70070-100', logradouro: 'SCS Qd 2', numero: '10', cidade: 'Brasília', uf: 'DF' },
      { idEndereco: 2, cep: '71000-000', logradouro: 'Av Comercial', numero: '45', cidade: 'Taguatinga', uf: 'DF' }
    ]
  };

  function setupDetail(roles: ApexRole[] = ['ROLE_DONO'], idParam = '12') {
    activeRoles = roles;
    sessionStorage.clear();
    saveClientsListState(
      { q: 'Aurora', status: 'all', uf: 'DF', sortKey: 'nomeRazao', sortDir: 'asc', page: 2, pageSize: 20 },
      7
    );

    TestBed.configureTestingModule({
      imports: [ClientDetailPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 7, login: 'admin' }) } },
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
              paramMap: convertToParamMap({ id: idParam })
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ClientDetailPage);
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
      'alert-circle-outline': alertCircleOutline,
      'ban-outline': banOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'create-outline': createOutline,
      'people-outline': peopleOutline,
      'return-down-back-outline': returnDownBackOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'patch', 'reactivate']);
    apiSpy.getById.and.returnValue(of(sampleClient));
    apiSpy.patch.and.returnValue(of({ ...sampleClient, status: 0 }));
    apiSpy.reactivate.and.returnValue(of({ ...sampleClient, status: 1 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exibe dados completos, multiplos enderecos e volta preservando filtros de origem', () => {
    const { component, el, router } = setupDetail();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/clientes', 12);
    expect(el.textContent).toContain('Mercado Aurora Ltda');
    expect(el.textContent).toContain('12.345.678/0001-99');
    expect(el.querySelectorAll('.address-card').length).toBe(2);

    component.goToEdit();
    expect(navSpy).toHaveBeenCalledWith(['/clients', 12, 'edit']);

    component.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/clients'], {
      queryParams: { q: 'Aurora', uf: 'DF', page: '2' }
    });
  });

  it('permite desativar com confirmacao e trata cliente nao encontrado', async () => {
    const { component } = setupDetail();
    await component.toggleStatus(sampleClient);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/clientes/12/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Cliente nao encontrado.' } })));
    const errView = setupDetail(['ROLE_VENDEDOR'], '999');
    expect(errView.component.errorMessage()).toBe('Cliente nao encontrado.');
    expect(errView.el.querySelector('apex-empty-state')).not.toBeNull();
  });
});
