import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  albumsOutline,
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
  searchOutline,
  swapVerticalOutline,
  syncOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { ApexRole } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { EntityListPage } from './entity-list.page';

describe('EntityListPage (Tier B)', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function createPage(entity: string, roles: ApexRole[], rows: Array<Record<string, unknown>> = []) {
    activeRoles = roles;
    sessionStorage.clear();
    apiSpy.list.and.returnValue(of(rows));

    TestBed.configureTestingModule({
      imports: [EntityListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 10, login: 'gestor' }) } },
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
            data: new BehaviorSubject({ entity }).asObservable(),
            queryParams: new BehaviorSubject({}).asObservable(),
            snapshot: { queryParams: {}, paramMap: convertToParamMap({}) }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(EntityListPage);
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
      'albums-outline': albumsOutline,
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
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch']);
    apiSpy.patch.and.returnValue(of({ status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('abre em modo listagem pura sem formulario embutido e navega para /new, /edit e /:id', () => {
    const rows = [
      { idCategoria: 1, descricao: 'Construção Pesada', status: 1 },
      { idCategoria: 2, descricao: 'Elétrica Desativada', status: 0 }
    ];
    const { component, el, router } = createPage('categories', ['ROLE_DONO'], rows);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/categorias', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(2);

    component.setSearch('Pesada');
    expect(component.filteredRows().length).toBe(1);

    component.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/categories', 'new']);

    component.goToDetail(rows[0]);
    expect(navSpy).toHaveBeenCalledWith(['/categories', 1]);

    component.goToEdit(rows[0]);
    expect(navSpy).toHaveBeenCalledWith(['/categories', 1, 'edit']);
  });

  it('carrega expenseTypes com somenteAtivos=false e protege tipos globais e perfis superiores', async () => {
    const expenseTypes = [
      { idTipoDespesa: 1, nome: 'Despesas Gerais', status: 1, empresaId: null },
      { idTipoDespesa: 2, nome: 'Manutenção Frota', status: 1, empresaId: 1 }
    ];
    const contador = createPage('expenseTypes', ['ROLE_CONTADOR'], expenseTypes);
    expect(apiSpy.list).toHaveBeenCalledWith('/api/despesas/tipos?somenteAtivos=false', { refresh: true });
    expect(apiSpy.list).toHaveBeenCalledTimes(1);
    contador.component.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(1);
    contador.component.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(2);
    expect(contador.component.canCreate()).toBeTrue();
    expect(contador.component.canEditRow(expenseTypes[0])).toBeFalse();
    expect(contador.component.canEditRow(expenseTypes[1])).toBeTrue();

    TestBed.resetTestingModule();
    const productGroups = [
      { idGrupoProduto: 1, nome: 'Grupo Global', status: 1, empresaId: null },
      { idGrupoProduto: 2, nome: 'Grupo Unidade', status: 1, empresaId: 1 }
    ];
    const pgView = createPage('productGroups', ['ROLE_DONO'], productGroups);
    expect(pgView.component.isGlobalRow(productGroups[0])).toBeTrue();
    expect(pgView.component.canEditRow(productGroups[0])).toBeFalse();
    expect(pgView.component.canDisableRow(productGroups[0])).toBeFalse();
    expect(pgView.component.canEditRow(productGroups[1])).toBeTrue();
    expect(pgView.component.canDisableRow(productGroups[1])).toBeTrue();

    TestBed.resetTestingModule();
    const auditor = createPage('expenseTypes', ['ROLE_AUDITOR'], expenseTypes);
    expect(auditor.component.canCreate()).toBeFalse();

    TestBed.resetTestingModule();
    const profiles = [
      { idPerfil: 1, nome: 'DONO', status: 1 },
      { idPerfil: 2, nome: 'CAIXA', status: 1 }
    ];
    const adminMaster = createPage('profiles', ['ROLE_ADMIN_MASTER'], profiles);
    expect(adminMaster.component.canEditRow(profiles[0])).toBeFalse();
    expect(adminMaster.component.canEditRow(profiles[1])).toBeTrue();

    await adminMaster.component.confirmDeactivate(profiles[1]);
    expect(dialogSpy.confirm).toHaveBeenCalled();
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/perfis/2/desativar');

    TestBed.resetTestingModule();
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Erro na listagem' } })));
    const errView = createPage('categories', ['ROLE_DONO'], []);
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Erro na listagem' } })));
    errView.component.load({ refresh: true });
    expect(errView.component.loadErrorMessage()).toBe('Erro na listagem');
  });
});
