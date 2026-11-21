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

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { saveCrudListState } from '../core/crud-list-state';
import { ApexRole } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { EntityFormPage } from './entity-form.page';

describe('EntityFormPage (Tier B)', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function setupForm(entity: string, idParam?: string, roles: ApexRole[] = ['ROLE_DONO']) {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      entity,
      {
        q: 'Busca',
        status: 'active',
        extra: {},
        sortKey: entity === 'categories' ? 'descricao' : 'nome',
        sortDir: 'asc',
        page: 2,
        pageSize: 20
      },
      10
    );

    TestBed.configureTestingModule({
      imports: [EntityFormPage],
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
            snapshot: {
              data: { entity },
              paramMap: convertToParamMap(idParam ? { id: idParam } : {})
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(EntityFormPage);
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

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'list',
      'listPlanoContas',
      'listCentrosCusto',
      'getById',
      'create',
      'update'
    ]);
    apiSpy.listPlanoContas.and.returnValue(of([]));
    apiSpy.listCentrosCusto.and.returnValue(of([]));
    apiSpy.list.and.returnValue(of([
      { idTipoDespesa: 1, nome: 'Global Padrão', status: 1, empresaId: null },
      { idTipoDespesa: 2, nome: 'Frota Própria', status: 1, empresaId: 1, naturezaDespesa: 'CUSTO_FIXO' }
    ]));
    apiSpy.getById.and.returnValue(of({ idCategoria: 3, descricao: 'Ferragens', status: 1 }));
    apiSpy.create.and.returnValue(of({ idCategoria: 9, descricao: 'Hidráulica', status: 1 }));
    apiSpy.update.and.returnValue(of({ idCategoria: 3, descricao: 'Ferragens Pro', status: 1 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('valida obrigatorios em criacao de Categoria e retorna preservando filtros', () => {
    const { component, router } = setupForm('categories');
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();

    component.form().patchValue({ descricao: 'Hidráulica' });
    component.save(false);
    expect(apiSpy.create).toHaveBeenCalledWith('/api/categorias', jasmine.objectContaining({ descricao: 'Hidráulica' }));
    expect(navSpy).toHaveBeenCalledWith(['/categories'], { queryParams: { q: 'Busca', status: 'active' } });
  });

  it('bloqueia edicao de tipo de despesa global e aplica erros de validacao do servidor', () => {
    const globalView = setupForm('expenseTypes', '1', ['ROLE_DONO']);
    expect(globalView.component.lockedReason()).toContain('catálogo global');
    expect(globalView.component.form().disabled).toBeTrue();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(of({ idGrupoProduto: 7, nome: 'Grupo Global', status: 1, empresaId: null }));
    const globalGroupView = setupForm('productGroups', '7', ['ROLE_DONO']);
    expect(globalGroupView.component.lockedReason()).toContain('catálogo global');
    expect(globalGroupView.component.form().disabled).toBeTrue();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(of({ idCategoria: 3, descricao: 'Ferragens', status: 1, empresaId: 1 }));
    const editCat = setupForm('categories', '3', ['ROLE_DONO']);
    expect(editCat.component.form().get('status')?.disabled).toBeTrue();
    apiSpy.update.and.returnValue(throwError(() => ({
      status: 400,
      error: { detail: 'Descrição inválida.', violations: ['descricao: já existente'] }
    })));
    editCat.component.form().patchValue({ descricao: 'Duplicada' });
    editCat.component.save(false);
    expect(editCat.component.form().get('descricao')?.errors?.['server']).toBe('já existente');

    TestBed.resetTestingModule();
    const editExp = setupForm('expenseTypes', '2', ['ROLE_DONO']);
    expect(editExp.component.form().get('status')?.disabled).toBeFalse();
  });
});
