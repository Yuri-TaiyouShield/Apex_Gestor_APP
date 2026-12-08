import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  banOutline,
  createOutline,
  personCircleOutline,
  returnDownBackOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { saveCrudListState } from '../../core/crud-list-state';
import { ApexRole, Usuario } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { UserDetailPage } from './user-detail.page';

describe('UserDetailPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleUser: Usuario = {
    idUsuario: 5,
    nome: 'Carlos Operador',
    login: 'carlos.caixa',
    dataNascimento: '1994-05-12',
    status: 1,
    perfil: { idPerfil: 2, nome: 'CAIXA', status: 1 }
  };

  function setupDetail(roles: ApexRole[] = ['ROLE_DONO'], idParam = '5') {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      'users',
      { q: 'Carlos', status: 'all', extra: { perfilId: '2' }, sortKey: 'nome', sortDir: 'asc', page: 2, pageSize: 20 },
      1
    );

    TestBed.configureTestingModule({
      imports: [UserDetailPage],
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
            snapshot: {
              paramMap: convertToParamMap({ id: idParam })
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(UserDetailPage);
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
      'create-outline': createOutline,
      'person-circle-outline': personCircleOutline,
      'return-down-back-outline': returnDownBackOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'patch']);
    apiSpy.getById.and.returnValue(of(sampleUser));
    apiSpy.patch.and.returnValue(of({ ...sampleUser, status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exibe dados do usuario e volta preservando filtros de origem', () => {
    const { component, el, router } = setupDetail();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/usuarios', 5);
    expect(el.textContent).toContain('Carlos Operador');
    expect(el.textContent).toContain('CAIXA');

    component.goToEdit(sampleUser);
    expect(navSpy).toHaveBeenCalledWith(['/users', 5, 'edit']);

    component.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/users'], {
      queryParams: { q: 'Carlos', perfilId: '2', page: '2' }
    });
  });

  it('desativa mediante confirmacao e trata erro na consulta', async () => {
    const { component } = setupDetail();
    await component.deactivate(sampleUser);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/usuarios/5/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Usuário não encontrado.' } })));
    const errView = setupDetail(['ROLE_GERENTE'], '999');
    expect(errView.component.errorMessage()).toBe('Usuário não encontrado.');
    expect(errView.el.querySelector('apex-empty-state')).not.toBeNull();
  });
});
