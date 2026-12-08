import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  banOutline,
  businessOutline,
  createOutline,
  returnDownBackOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { saveCrudListState } from '../../core/crud-list-state';
import { ApexRole, Fornecedor } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { SupplierDetailPage } from './supplier-detail.page';

describe('SupplierDetailPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleSupplier: Fornecedor = {
    idFornecedor: 10,
    razaoSocial: 'Distribuidora Planalto Ltda',
    nomeFantasia: 'Planalto',
    cnpj: '11222333000181',
    inscricaoEstadual: '07.999.111/001-20',
    situacaoFiscal: 'Lucro Real',
    telefone: '(61) 3344-5566',
    celular: '(61) 99988-7766',
    email: 'vendas@planalto.com.br',
    condicoesPagamento: '28/56 dias',
    dadosBancarios: 'Banco 001 Ag 1234 CC 9988-1',
    observacoes: 'Entrega programada terça e quinta.',
    status: 1,
    dataCadastro: '2026-02-10T10:00:00Z',
    endereco: {
      idEndereco: 8,
      cep: '70070-100',
      logradouro: 'SIA Trecho 2',
      numero: '150',
      cidade: 'Brasília',
      uf: 'DF'
    }
  };

  function setupDetail(roles: ApexRole[] = ['ROLE_DONO'], idParam = '10') {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      'suppliers',
      { q: 'Planalto', status: 'all', extra: { uf: 'DF' }, sortKey: 'razaoSocial', sortDir: 'asc', page: 2, pageSize: 20 },
      5
    );

    TestBed.configureTestingModule({
      imports: [SupplierDetailPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 5, login: 'admin' }) } },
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

    const fixture = TestBed.createComponent(SupplierDetailPage);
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
      'business-outline': businessOutline,
      'create-outline': createOutline,
      'return-down-back-outline': returnDownBackOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'patch']);
    apiSpy.getById.and.returnValue(of(sampleSupplier));
    apiSpy.patch.and.returnValue(of({ ...sampleSupplier, status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exibe dados completos do fornecedor e volta preservando filtros', () => {
    const { component, el, router } = setupDetail();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/fornecedores', 10);
    expect(el.textContent).toContain('Distribuidora Planalto Ltda');
    expect(el.textContent).toContain('11.222.333/0001-81');
    expect(el.textContent).toContain('28/56 dias');

    component.goToEdit(sampleSupplier);
    expect(navSpy).toHaveBeenCalledWith(['/suppliers', 10, 'edit']);

    component.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/suppliers'], {
      queryParams: { q: 'Planalto', uf: 'DF', page: '2' }
    });
  });

  it('desativa mediante confirmacao e trata erro 404 na consulta', async () => {
    const { component } = setupDetail();
    await component.deactivate(sampleSupplier);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/fornecedores/10/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Fornecedor não encontrado.' } })));
    const errView = setupDetail(['ROLE_CONTADOR'], '999');
    expect(errView.component.errorMessage()).toBe('Fornecedor não encontrado.');
    expect(errView.el.querySelector('apex-empty-state')).not.toBeNull();
  });
});
