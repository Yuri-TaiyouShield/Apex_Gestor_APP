import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  alertCircleOutline,
  banOutline,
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
  peopleOutline,
  searchOutline,
  swapVerticalOutline,
  syncOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Cliente } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ClientsListPage } from './clients-list.page';

describe('ClientsListPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleClients: Cliente[] = [
    {
      idCliente: 1,
      nomeRazao: 'Mercado Aurora Ltda',
      nomeFantasia: 'Aurora',
      cpfCnpj: '12345678000199',
      telefone: '(61) 3333-0000',
      email: 'contato@aurora.com.br',
      status: 1,
      enderecos: [{ cep: '70070-100', cidade: 'Brasília', uf: 'DF' }]
    },
    {
      idCliente: 2,
      nomeRazao: 'João Silva',
      cpfCnpj: '12345678900',
      telefone: '(11) 99999-0000',
      email: 'joao@email.com',
      status: 0,
      enderecos: [{ cep: '01001-000', cidade: 'São Paulo', uf: 'SP' }]
    },
    {
      idCliente: 3,
      nomeRazao: 'Titular Anonimizado #3',
      cpfCnpj: '***',
      telefone: '***',
      status: 0,
      anonimizado: true,
      enderecos: [{ cep: '00000-000', cidade: 'Brasília', uf: 'DF' }]
    }
  ];

  function createListPage(roles: ApexRole[], queryParams: Record<string, string> = {}) {
    activeRoles = roles;
    sessionStorage.clear();
    const queryParams$ = new BehaviorSubject<Record<string, string>>(queryParams);

    TestBed.configureTestingModule({
      imports: [ClientsListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 7, login: 'operador' }) } },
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
            snapshot: {
              queryParams,
              paramMap: convertToParamMap({})
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ClientsListPage);
    fixture.detectChanges();
    return {
      fixture,
      component: fixture.componentInstance,
      el: fixture.nativeElement as HTMLElement,
      router: TestBed.inject(Router),
      queryParams$
    };
  }

  beforeEach(() => {
    addIcons({
      'add-outline': addOutline,
      'alert-circle-outline': alertCircleOutline,
      'ban-outline': banOutline,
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
      'people-outline': peopleOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch', 'reactivate']);
    apiSpy.list.and.returnValue(of(sampleClients));
    apiSpy.patch.and.returnValue(of({ ...sampleClients[0], status: 0 }));
    apiSpy.reactivate.and.returnValue(of({ ...sampleClients[1], status: 1 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('carrega listagem na abertura sem abrir formulario em drawer ou modal e filtra dinamicamente', () => {
    const { component, el } = createListPage(['ROLE_DONO']);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/clientes', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(3);

    component.setSearch('33330000');
    expect(component.filteredRows().map((c) => c.idCliente)).toEqual([1]);

    component.setSearch('');
    component.setStatusFilter('inactive');
    expect(component.filteredRows().map((c) => c.idCliente)).toEqual([2, 3]);

    component.setUfFilter({ target: { value: 'SP' } } as unknown as Event);
    expect(component.filteredRows().map((c) => c.idCliente)).toEqual([2]);

    component.resetFilters();
    expect(component.filteredRows().length).toBe(3);
  });

  it('navega para paginas proprias de criacao, detalhe e edicao salvando filtros de origem', () => {
    const { component, router } = createListPage(['ROLE_DONO']);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.setSearch('Aurora');
    component.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/clients/new']);

    component.goToDetail(sampleClients[0]);
    expect(navSpy).toHaveBeenCalledWith(['/clients', 1]);

    component.goToEdit(sampleClients[0]);
    expect(navSpy).toHaveBeenCalledWith(['/clients', 1, 'edit']);

    expect(sessionStorage.getItem('apex.list.state.clients.7')).toContain('"q":"Aurora"');
  });

  it('respeita RBAC entre VENDEDOR, SUPERVISOR e DONO e bloqueia acoes em cliente anonimizado', () => {
    const vendedor = createListPage(['ROLE_VENDEDOR']);
    expect(vendedor.component.canCreate()).toBeFalse();
    expect(vendedor.component.canEdit()).toBeFalse();
    expect(vendedor.component.canDisable()).toBeFalse();
    const newBtn = vendedor.el.querySelector('apex-page-header .apex-btn-gradient') as HTMLIonButtonElement | null;
    expect(newBtn?.disabled).toBeTrue();

    TestBed.resetTestingModule();
    const supervisor = createListPage(['ROLE_SUPERVISOR']);
    expect(supervisor.component.canCreate()).toBeTrue();
    expect(supervisor.component.canEdit()).toBeTrue();
    expect(supervisor.component.canDisable()).toBeFalse();
  });

  it('desativa e reativa cliente somente apos confirmacao do DialogService e exibe erro em falha de carregamento', async () => {
    const { component } = createListPage(['ROLE_DONO']);

    dialogSpy.confirm.and.resolveTo(false);
    await component.confirmToggleStatus(sampleClients[0]);
    expect(apiSpy.patch).not.toHaveBeenCalled();

    dialogSpy.confirm.and.resolveTo(true);
    await component.confirmToggleStatus(sampleClients[0]);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/clientes/1/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    await component.confirmToggleStatus(sampleClients[1]);
    expect(apiSpy.reactivate).toHaveBeenCalledWith('/api/clientes/2/reativar');

    await component.confirmToggleStatus(sampleClients[2]);
    expect(apiSpy.reactivate.calls.count()).toBe(1);

    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Falha ao consultar API', traceId: 'tr-1' } })));
    component.load({ refresh: true });
    expect(component.loadErrorMessage()).toBe('Falha ao consultar API');
    expect(component.loadErrorTraceId()).toBe('tr-1');
  });

  it('hidrata filtros iniciais a partir de queryParams e reage a navegacoes subsequentes', () => {
    const { component, queryParams$ } = createListPage(['ROLE_DONO'], {
      q: 'João',
      status: 'inactive',
      uf: 'sp',
      page: '2',
      size: '8'
    });

    expect(component.search()).toBe('João');
    expect(component.statusFilter()).toBe('inactive');
    expect(component.ufFilter()).toBe('SP');
    expect(component.page()).toBe(2);
    expect(component.pageSize()).toBe(8);

    queryParams$.next({ q: 'Aurora', status: 'active' });
    expect(component.search()).toBe('Aurora');
    expect(component.statusFilter()).toBe('active');
    expect(component.page()).toBe(1);
  });

  it('recarrega listagem ao reentrar na rota via ionViewWillEnter sem duplicar carga inicial', () => {
    const { component } = createListPage(['ROLE_DONO']);
    expect(apiSpy.list).toHaveBeenCalledTimes(1);

    component.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(1);

    component.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(2);
  });

  it('cobre ordenacao por status/cpfCnpj/nomeRazao, paginacao, storage, formatCityUf e erros de desativacao/permissao', async () => {
    const { component } = createListPage(['ROLE_DONO'], {
      q: 'Aurora',
      status: 'active',
      uf: 'DF',
      sort: 'cpfCnpj',
      dir: 'desc',
      page: '1',
      pageSize: '8'
    });
    expect(component.search()).toBe('Aurora');
    expect(component.ufFilter()).toBe('DF');
    component.resetFilters();

    for (const key of ['status', 'cpfCnpj', 'nomeRazao']) {
      component.onSortChange({ key, direction: 'asc' });
      expect(component.filteredRows().length).toBe(3);
      component.onSortChange({ key, direction: 'desc' });
      expect(component.filteredRows().length).toBe(3);
    }

    component.setPageSize(2);
    component.setPage(2);
    expect(component.safePage()).toBe(2);
    expect(component.pagedRows().length).toBe(1);

    // Search by digits >= 3
    component.setSearch('99999');
    expect(component.filteredRows().map((c) => c.idCliente)).toEqual([2]);
    component.setSearch('zzzzzz-inexistente');
    expect(component.filteredRows().length).toBe(0);
    component.resetFilters();

    expect(component.formatCityUf({ nomeRazao: 'Sem Endereco' })).toBe('-');
    expect(component.formatCityUf({ nomeRazao: 'So Cidade', enderecos: [{ cep: '70000-000', cidade: 'Goiânia' }] })).toBe('Goiânia');
    expect(component.formatCityUf({ nomeRazao: 'So UF', enderecos: [{ cep: '70000-000', estado: 'GO' }] })).toBe('GO');
    expect(component.formatCityUf({ nomeRazao: 'Vazio', enderecos: [{ cep: '70000-000' }] })).toBe('-');

    component.goToDetail({ nomeRazao: 'Sem ID' });
    component.goToEdit({ nomeRazao: 'Sem ID' });
    component.goToEdit(sampleClients[2]); // anonimizado -> bloqueado

    apiSpy.patch.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'Erro ao desativar' } })));
    await component.confirmToggleStatus(sampleClients[0]);
    expect(toastSpy.danger).toHaveBeenCalledWith('Erro ao desativar');

    TestBed.resetTestingModule();
    const vendedor = createListPage(['ROLE_VENDEDOR']);
    await vendedor.component.confirmToggleStatus(sampleClients[1]);
    expect(toastSpy.warning).toHaveBeenCalled();

    TestBed.resetTestingModule();
    const supervisor = createListPage(['ROLE_SUPERVISOR']);
    await supervisor.component.confirmToggleStatus(sampleClients[0]);
    expect(toastSpy.warning).toHaveBeenCalledTimes(2);
  });
});
