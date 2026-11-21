import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  checkmarkDoneOutline,
  returnDownBackOutline,
  shieldCheckmarkOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { saveCrudListState } from '../../core/crud-list-state';
import { ApexRole, Perfil, Usuario } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { UserFormPage } from './user-form.page';

describe('UserFormPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleProfiles: Perfil[] = [
    { idPerfil: 1, nome: 'DONO', status: 1 },
    { idPerfil: 2, nome: 'CAIXA', status: 1 },
    { idPerfil: 3, nome: 'VENDEDOR', status: 1 }
  ];

  function setupForm(idParam?: string, roles: ApexRole[] = ['ROLE_DONO']) {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      'users',
      { q: 'Carlos', status: 'active', extra: { perfilId: '2' }, sortKey: 'nome', sortDir: 'asc', page: 2, pageSize: 20 },
      1
    );

    TestBed.configureTestingModule({
      imports: [UserFormPage],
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
              paramMap: convertToParamMap(idParam ? { id: idParam } : {})
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(UserFormPage);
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
      'checkmark-done-outline': checkmarkDoneOutline,
      'return-down-back-outline': returnDownBackOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'getById', 'create', 'update']);
    apiSpy.list.and.returnValue(of(sampleProfiles));
    apiSpy.create.and.returnValue(of({ idUsuario: 22, nome: 'Joana Operadora', login: 'joana' } as Usuario));
    apiSpy.update.and.returnValue(of({ idUsuario: 5, nome: 'Carlos Editado', login: 'carlos' } as Usuario));
    apiSpy.getById.and.returnValue(of({
      idUsuario: 5,
      nome: 'Carlos Caixa',
      login: 'carlos',
      dataNascimento: '1994-05-12',
      status: 1,
      perfil: { idPerfil: 2, nome: 'CAIXA', status: 1 }
    } as Usuario));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exige senha forte e perfil carregado dinamicamente na criacao', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(component.profiles().length).toBe(3);

    component.form.patchValue({ nome: 'Joana', login: 'joana', senha: '123', perfilId: 3 });
    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();
    expect(component.form.controls.senha.errors?.['weakPassword']).toBeDefined();

    component.form.patchValue({ senha: 'Apex@2026!', dataNascimento: '1995-07-08' });
    component.save(false);
    expect(apiSpy.create).toHaveBeenCalled();
    const payload = apiSpy.create.calls.mostRecent().args[1] as Partial<Usuario>;
    expect(payload.perfil?.idPerfil).toBe(3);
    expect(navSpy).toHaveBeenCalledWith(['/users'], {
      queryParams: { q: 'Carlos', status: 'active', perfilId: '2' }
    });
  });

  it('permite edicao sem alterar senha e bloqueia conta DONO para ADMIN_MASTER', () => {
    const editView = setupForm('5', ['ROLE_ADMIN_MASTER']);
    expect(editView.component.targetProtected()).toBeFalse();

    editView.component.form.patchValue({ nome: 'Carlos Atualizado' });
    editView.component.save(false);
    const payload = apiSpy.update.calls.mostRecent().args[2] as Partial<Usuario>;
    expect(payload.senha).toBeUndefined();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(of({
      idUsuario: 2,
      nome: 'Dono Loja',
      login: 'dono',
      status: 1,
      perfil: { idPerfil: 1, nome: 'DONO', status: 1 }
    } as Usuario));
    const protectedView = setupForm('2', ['ROLE_ADMIN_MASTER']);
    expect(protectedView.component.targetProtected()).toBeTrue();
    expect(protectedView.el.textContent).toContain('Perfil protegido por hierarquia RBAC');

    TestBed.resetTestingModule();
    apiSpy.update.and.returnValue(throwError(() => ({
      status: 400,
      error: { detail: 'Login já em uso.', traceId: 'tr-usr-400', violations: ['login: Login duplicado'] }
    })));
    apiSpy.getById.and.returnValue(of({
      idUsuario: 5,
      nome: 'Carlos Caixa',
      login: 'carlos',
      status: 1,
      perfil: { idPerfil: 2, nome: 'CAIXA', status: 1 }
    } as Usuario));
    const errEdit = setupForm('5', ['ROLE_DONO']);
    errEdit.component.save(false);
    expect(errEdit.component.form.controls.login.errors?.['server']).toBe('Login duplicado');
  });
});
