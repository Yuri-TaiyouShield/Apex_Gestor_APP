import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  albumsOutline,
  alertCircleOutline,
  banOutline,
  createOutline,
  returnDownBackOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { saveCrudListState } from '../core/crud-list-state';
import { ApexRole } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { EntityDetailPage } from './entity-detail.page';

describe('EntityDetailPage (Tier B)', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function setupDetail(entity: string, idParam = '5', roles: ApexRole[] = ['ROLE_DONO']) {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      entity,
      { q: 'Busca', status: 'all', extra: {}, sortKey: 'nome', sortDir: 'asc', page: 2, pageSize: 20 },
      10
    );

    TestBed.configureTestingModule({
      imports: [EntityDetailPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 10, login: 'admin' }) } },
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
            snapshot: {
              data: { entity },
              paramMap: convertToParamMap({ id: idParam })
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(EntityDetailPage);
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
      'create-outline': createOutline,
      'return-down-back-outline': returnDownBackOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'list', 'patch', 'create', 'delete']);
    apiSpy.getById.and.returnValue(of({
      idPerfil: 5,
      nome: 'SUPERVISOR',
      status: 1,
      menus: [{ idMenu: 1, nome: 'Produtos', link: '/products' }]
    }));
    apiSpy.list.and.returnValue(of([
      { idMenu: 1, nome: 'Produtos', link: '/products' },
      { idMenu: 2, nome: 'Clientes', link: '/clients' }
    ]));
    apiSpy.create.and.returnValue(of({
      idPerfil: 5,
      nome: 'SUPERVISOR',
      status: 1,
      menus: [
        { idMenu: 1, nome: 'Produtos', link: '/products' },
        { idMenu: 2, nome: 'Clientes', link: '/clients' }
      ]
    }));
    apiSpy.delete.and.returnValue(of({
      idPerfil: 5,
      nome: 'SUPERVISOR',
      status: 1,
      menus: [{ idMenu: 2, nome: 'Clientes', link: '/clients' }]
    }));
    apiSpy.patch.and.returnValue(of({ idPerfil: 5, status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exibe perfil, vincula/desvincula menus e volta preservando filtros', () => {
    const { component, el, router } = setupDetail('profiles', '5');
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/perfis', 5);
    expect(el.textContent).toContain('SUPERVISOR');
    expect(component.linkedMenus().length).toBe(1);
    expect(component.availableMenus().map((m) => m.idMenu)).toEqual([2]);

    component.selectedMenuId = 2;
    component.linkMenu();
    expect(apiSpy.create).toHaveBeenCalledWith('/api/perfis/5/menus/2', {});
    expect(component.linkedMenus().length).toBe(2);

    component.unlinkMenu(1);
    expect(apiSpy.delete).toHaveBeenCalledWith('/api/perfis/5/menus/1');
    expect(toastSpy.success).toHaveBeenCalled();

    component.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/profiles'], { queryParams: { q: 'Busca', page: '2' } });
  });

  it('trata erro de carregamento com empty state', () => {
    apiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Perfil não encontrado.' } })));
    const { component, el } = setupDetail('profiles', '999');
    expect(component.errorMessage()).toBe('Perfil não encontrado.');
    expect(el.querySelector('apex-empty-state')).not.toBeNull();
  });
});
