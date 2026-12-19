import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  alertCircleOutline,
  banOutline,
  businessOutline,
  checkmarkCircleOutline,
  chevronBackOutline,
  chevronDownOutline,
  chevronForwardOutline,
  chevronUpOutline,
  closeOutline,
  createOutline,
  ellipsisVerticalOutline,
  eyeOutline,
  filterOutline,
  searchOutline,
  swapVerticalOutline,
  syncOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Fornecedor } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { SuppliersListPage } from './suppliers-list.page';

describe('SuppliersListPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleSuppliers: Fornecedor[] = [
    {
      idFornecedor: 1,
      razaoSocial: 'Distribuidora Planalto Ltda',
      nomeFantasia: 'Planalto',
      cnpj: '11222333000181',
      telefone: '(61) 3344-5566',
      email: 'vendas@planalto.com.br',
      status: 1,
      endereco: { cep: '70070-100', cidade: 'Brasília', uf: 'DF' }
    },
    {
      idFornecedor: 2,
      razaoSocial: 'Indústria Paulista S.A.',
      nomeFantasia: 'Paulista',
      cnpj: '99888777000166',
      telefone: '(11) 4000-1000',
      email: 'fiscal@paulista.com.br',
      status: 0,
      endereco: { cep: '01001-000', cidade: 'São Paulo', uf: 'SP' }
    }
  ];

  function createListPage(roles: ApexRole[], queryParams: Record<string, string> = {}) {
    activeRoles = roles;
    sessionStorage.clear();
    const queryParams$ = new BehaviorSubject<Record<string, string>>(queryParams);

    TestBed.configureTestingModule({
      imports: [SuppliersListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 5, login: 'comprador' }) } },
        {
          provide: SessionService,
          useValue: {
            hasAnyRole: (required?: readonly ApexRole[]) => !required || required.some((r) => activeRoles.includes(r))
          }
        },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParams: queryParams$.asObservable(),
            snapshot: { queryParams, paramMap: convertToParamMap({}) }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(SuppliersListPage);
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
      'ban-outline': banOutline,
      'business-outline': businessOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'chevron-back-outline': chevronBackOutline,
      'chevron-down-outline': chevronDownOutline,
      'chevron-forward-outline': chevronForwardOutline,
      'chevron-up-outline': chevronUpOutline,
      'close-outline': closeOutline,
      'create-outline': createOutline,
      'ellipsis-vertical-outline': ellipsisVerticalOutline,
      'eye-outline': eyeOutline,
      'filter-outline': filterOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch']);
    apiSpy.list.and.returnValue(of(sampleSuppliers));
    apiSpy.patch.and.returnValue(of({ ...sampleSuppliers[0], status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('carrega fornecedores na abertura sem abrir formulario e aplica filtros locais', () => {
    const { component, el } = createListPage(['ROLE_DONO']);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/fornecedores', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(2);

    component.setSearch('11222333');
    expect(component.filteredRows().map((s) => s.idFornecedor)).toEqual([1]);

    component.setSearch('');
    component.setStatusFilter('inactive');
    expect(component.filteredRows().map((s) => s.idFornecedor)).toEqual([2]);

    component.setUfFilter({ target: { value: 'SP' } } as unknown as Event);
    expect(component.filteredRows().map((s) => s.idFornecedor)).toEqual([2]);

    component.resetFilters();
    expect(component.filteredRows().length).toBe(2);
  });

  it('navega para criacao, detalhe e edicao salvando filtros de origem', () => {
    const { component, router } = createListPage(['ROLE_GERENTE']);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.setSearch('Planalto');
    component.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/suppliers/new']);

    component.goToDetail(sampleSuppliers[0]);
    expect(navSpy).toHaveBeenCalledWith(['/suppliers', 1]);

    component.goToEdit(sampleSuppliers[0]);
    expect(navSpy).toHaveBeenCalledWith(['/suppliers', 1, 'edit']);
    expect(sessionStorage.getItem('apex.list.state.suppliers.5')).toContain('"q":"Planalto"');
  });

  it('desabilita criacao para perfil somente consulta e desativa somente apos confirmacao', async () => {
    const auditor = createListPage(['ROLE_AUDITOR']);
    expect(auditor.component.canWrite()).toBeFalse();
    const newBtn = auditor.el.querySelector('apex-page-header .apex-btn-gradient') as HTMLIonButtonElement | null;
    expect(newBtn?.disabled).toBeTrue();

    TestBed.resetTestingModule();
    const owner = createListPage(['ROLE_DONO']);
    dialogSpy.confirm.and.resolveTo(false);
    await owner.component.confirmDeactivate(sampleSuppliers[0]);
    expect(apiSpy.patch).not.toHaveBeenCalled();

    dialogSpy.confirm.and.resolveTo(true);
    await owner.component.confirmDeactivate(sampleSuppliers[0]);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/fornecedores/1/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Falha no servidor.' } })));
    const errView = createListPage(['ROLE_DONO']);
    expect(errView.component.loadErrorMessage()).toBe('Falha no servidor.');
  });

  it('recarrega fornecedores ao reentrar na rota via ionViewWillEnter sem duplicar carga inicial', () => {
    const { component } = createListPage(['ROLE_DONO']);
    expect(apiSpy.list).toHaveBeenCalledTimes(1);

    component.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(1);

    component.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(2);
  });

  it('cobre ordenacao por status/cnpj/razaoSocial, paginacao, formatCityUf e erro ao desativar', async () => {
    const { component } = createListPage(['ROLE_DONO'], {
      q: 'Planalto',
      status: 'active',
      uf: 'DF',
      sort: 'cnpj',
      dir: 'desc',
      page: '1',
      pageSize: '8'
    });
    expect(component.search()).toBe('Planalto');
    expect(component.ufFilter()).toBe('DF');
    component.resetFilters();

    for (const key of ['status', 'cnpj', 'razaoSocial']) {
      component.onSortChange({ key, direction: 'asc' });
      expect(component.filteredRows().length).toBe(2);
      component.onSortChange({ key, direction: 'desc' });
      expect(component.filteredRows().length).toBe(2);
    }

    component.setPageSize(1);
    component.setPage(2);
    expect(component.safePage()).toBe(2);
    expect(component.pagedRows().length).toBe(1);

    expect(component.formatCityUf({ razaoSocial: 'A', cnpj: '1' })).toBe('-');
    expect(component.formatCityUf({ razaoSocial: 'B', cnpj: '2', endereco: { cep: '1', cidade: 'Goiania' } })).toBe('Goiania');
    expect(component.formatCityUf(sampleSuppliers[0])).toBe('Brasília / DF');
    expect(component.formatDoc('11222333000181')).toContain('11.222.333');

    dialogSpy.confirm.and.resolveTo(true);
    apiSpy.patch.and.returnValue(throwError(() => ({ status: 409, error: { detail: 'Em uso fiscal' } })));
    await component.confirmDeactivate(sampleSuppliers[0]);
    expect(toastSpy.danger).toHaveBeenCalledWith('Em uso fiscal');

    await component.confirmDeactivate(sampleSuppliers[1]); // already inactive -> no-op
    component.goToDetail({ razaoSocial: 'Sem ID', cnpj: '1' });
    component.goToEdit({ razaoSocial: 'Sem ID', cnpj: '1' });
  });
});
