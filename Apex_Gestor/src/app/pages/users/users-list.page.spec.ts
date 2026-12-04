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
  personCircleOutline,
  searchOutline,
  swapVerticalOutline,
  syncOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Usuario } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { UsersListPage } from './users-list.page';

describe('UsersListPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleUsers: Usuario[] = [
    {
      idUsuario: 1,
      nome: 'Carlos Operador',
      login: 'carlos.caixa',
      dataNascimento: '1994-05-12',
      status: 1,
      perfil: { idPerfil: 3, nome: 'CAIXA', status: 1 }
    },
    {
      idUsuario: 2,
      nome: 'Roberto Proprietário',
      login: 'roberto.dono',
      dataNascimento: '1985-01-20',
      status: 1,
      perfil: { idPerfil: 2, nome: 'DONO', status: 1 }
    },
    {
      idUsuario: 3,
      nome: 'Ana Antiga',
      login: 'ana.old',
      status: 0,
      perfil: { idPerfil: 4, nome: 'VENDEDOR', status: 1 }
    }
  ];

  function createListPage(roles: ApexRole[], queryParams: Record<string, string> = {}) {
    activeRoles = roles;
    sessionStorage.clear();
    const queryParams$ = new BehaviorSubject<Record<string, string>>(queryParams);

    TestBed.configureTestingModule({
      imports: [UsersListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 1, login: 'admin' }) } },
        {
          provide: SessionService,
          useValue: {
            roles: () => activeRoles,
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

    const fixture = TestBed.createComponent(UsersListPage);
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
      'person-circle-outline': personCircleOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch']);
    apiSpy.list.and.returnValue(of(sampleUsers));
    apiSpy.patch.and.returnValue(of({ ...sampleUsers[0], status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('carrega listagem na abertura e filtra por nome, status e perfil', () => {
    const { component, el } = createListPage(['ROLE_DONO']);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/usuarios', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(3);

    component.setSearch('carlos.caixa');
    expect(component.filteredRows().map((u) => u.idUsuario)).toEqual([1]);

    component.setSearch('');
    component.setStatusFilter('inactive');
    expect(component.filteredRows().map((u) => u.idUsuario)).toEqual([3]);

    component.setStatusFilter('all');
    component.setProfileFilter({ target: { value: '2' } } as unknown as Event);
    expect(component.filteredRows().map((u) => u.idUsuario)).toEqual([2]);

    component.resetFilters();
    expect(component.filteredRows().length).toBe(3);
  });

  it('aplica segregacao RBAC para GERENTE e protege contas DONO contra ADMIN_MASTER', () => {
    const gerente = createListPage(['ROLE_GERENTE']);
    expect(gerente.component.canManage()).toBeFalse();
    const newBtn = gerente.el.querySelector('apex-page-header .apex-btn-gradient') as HTMLIonButtonElement | null;
    expect(newBtn?.disabled).toBeTrue();

    TestBed.resetTestingModule();
    const adminMaster = createListPage(['ROLE_ADMIN_MASTER']);
    expect(adminMaster.component.canManage()).toBeTrue();
    expect(adminMaster.component.canManageRow(sampleUsers[0])).toBeTrue();
    expect(adminMaster.component.canManageRow(sampleUsers[1])).toBeFalse();
  });

  it('navega salvando filtros e desativa usuario somente com confirmacao', async () => {
    const { component, router } = createListPage(['ROLE_DONO']);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.setSearch('Carlos');
    component.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/users/new']);

    component.goToDetail(sampleUsers[0]);
    expect(navSpy).toHaveBeenCalledWith(['/users', 1]);

    component.goToEdit(sampleUsers[0]);
    expect(navSpy).toHaveBeenCalledWith(['/users', 1, 'edit']);
    expect(sessionStorage.getItem('apex.list.state.users.1')).toContain('"q":"Carlos"');

    await component.confirmDeactivate(sampleUsers[0]);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/usuarios/1/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Falha ao carregar usuarios' } })));
    const errView = createListPage(['ROLE_DONO']);
    expect(errView.component.loadErrorMessage()).toBe('Falha ao carregar usuarios');
  });

  it('cobre ordenacao por todas as colunas, active/inactive, paginacao, queryParams, storage e falha ao desativar', async () => {
    const queryParams$ = new BehaviorSubject<Record<string, string>>({});
    activeRoles = ['ROLE_DONO'];
    sessionStorage.clear();
    sessionStorage.setItem('apex.list.state.users.1', JSON.stringify({
      q: 'Carlos',
      status: 'active',
      extra: {},
      sortKey: 'login',
      sortDir: 'desc',
      page: 1,
      pageSize: 8
    }));

    TestBed.configureTestingModule({
      imports: [UsersListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 1, login: 'admin' }) } },
        {
          provide: SessionService,
          useValue: {
            roles: () => activeRoles,
            hasAnyRole: (required?: readonly ApexRole[]) => !required || required.some((r) => activeRoles.includes(r))
          }
        },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParams: queryParams$.asObservable(),
            snapshot: { queryParams: {}, paramMap: convertToParamMap({}) }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(UsersListPage);
    fixture.detectChanges();
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const cmp = fixture.componentInstance;

    expect(cmp.search()).toBe('Carlos');
    expect(cmp.sortKey()).toBe('login');

    cmp.resetFilters();
    cmp.setStatusFilter('active');
    expect(cmp.filteredRows().length).toBe(2);
    cmp.setStatusFilter('all');

    for (const key of ['status', 'login', 'perfil', 'nome']) {
      cmp.onSortChange({ key, direction: 'asc' });
      expect(cmp.filteredRows().length).toBe(3);
      cmp.onSortChange({ key, direction: 'desc' });
      expect(cmp.filteredRows().length).toBe(3);
    }

    cmp.setPageSize(2);
    cmp.setPage(2);
    expect(cmp.safePage()).toBe(2);
    expect(cmp.pagedRows().length).toBe(1);

    await new Promise((r) => setTimeout(r, 10));
    queryParams$.next({ q: 'Roberto', perfilId: '2' });
    expect(cmp.search()).toBe('Roberto');
    expect(cmp.profileFilter()).toBe('2');

    cmp.ionViewWillEnter();
    cmp.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(2);

    dialogSpy.confirm.and.resolveTo(false);
    await cmp.confirmDeactivate(sampleUsers[0]);
    expect(apiSpy.patch).not.toHaveBeenCalled();

    dialogSpy.confirm.and.resolveTo(true);
    apiSpy.patch.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'Não permitido' } })));
    await cmp.confirmDeactivate(sampleUsers[0]);
    expect(toastSpy.danger).toHaveBeenCalledWith('Não permitido');

    await cmp.confirmDeactivate(sampleUsers[2]);
    cmp.goToDetail({ nome: 'Sem ID' } as Usuario);
    cmp.goToEdit({ nome: 'Sem ID' } as Usuario);
  });
});
