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
import { ApexRole, Produto } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ProductFormPage } from './product-form.page';

describe('ProductFormPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  function setupForm(idParam?: string, roles: ApexRole[] = ['ROLE_DONO']) {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      'products',
      { q: 'Cimento', status: 'active', extra: { categoriaId: '1' }, sortKey: 'descricao', sortDir: 'asc', page: 2, pageSize: 20 },
      3
    );

    TestBed.configureTestingModule({
      imports: [ProductFormPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 3, login: 'gerente' }) } },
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
              paramMap: convertToParamMap(idParam ? { id: idParam } : {})
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ProductFormPage);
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
    apiSpy.list.and.callFake(((endpoint: string) => {
      if (endpoint === '/api/categorias') {
        return of([{ idCategoria: 1, descricao: 'Construção', status: 1 }]);
      }
      if (endpoint === '/api/fornecedores') {
        return of([{ idFornecedor: 10, razaoSocial: 'Planalto Ltda', cnpj: '11222333000181', status: 1 }]);
      }
      return of([{ idGrupoProduto: 5, nome: 'Basicos', status: 1 }]);
    }) as typeof apiSpy.list);
    apiSpy.create.and.returnValue(of({ idProduto: 77, descricao: 'Argamassa AC-III' } as Produto));
    apiSpy.update.and.returnValue(of({ idProduto: 9, descricao: 'Cimento Atualizado' } as Produto));
    apiSpy.getById.and.returnValue(of({
      idProduto: 9,
      descricao: 'Cimento CP-II 50kg',
      codigoBarras: '7890000001001',
      custo: 22.5,
      valorVenda: 35.9,
      quantidadeEstoque: 12,
      estoqueMinimo: 5,
      dataAquisicao: '2026-03-15T00:00:00',
      status: 1,
      categoria: { idCategoria: 1, descricao: 'Construção', status: 1 },
      fornecedor: { idFornecedor: 10, razaoSocial: 'Planalto Ltda', cnpj: '11222333000181', status: 1 }
    } as Produto));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('carrega selects reais de categoria/fornecedor, valida obrigatorios e envia payload completo na criacao', () => {
    const { component, router } = setupForm();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(component.categories().length).toBe(1);
    expect(component.suppliers().length).toBe(1);

    component.save(false);
    expect(apiSpy.create).not.toHaveBeenCalled();
    expect(component.errorMessage()).toContain('campos obrigatórios');

    component.form.patchValue({
      descricao: 'Argamassa AC-III',
      codigoBarras: '7899999999001',
      categoriaId: 1,
      fornecedorId: 10,
      quantidadeEstoque: 20,
      estoqueMinimo: 4,
      custo: 18.5,
      valorVenda: 32.9,
      dataAquisicao: '2026-04-10'
    });

    component.save(false);
    expect(apiSpy.create).toHaveBeenCalled();
    const payload = apiSpy.create.calls.mostRecent().args[1] as Partial<Produto>;
    expect(payload.categoria?.idCategoria).toBe(1);
    expect(payload.fornecedor?.idFornecedor).toBe(10);
    expect(payload.dataAquisicao).toBe('2026-04-10T00:00:00');
    expect(navSpy).toHaveBeenCalledWith(['/products'], {
      queryParams: { q: 'Cimento', status: 'active', categoriaId: '1' }
    });
  });

  it('preserva formulario em erro da API e protege valorVenda/status para ROLE_SUPERVISOR em edicao', async () => {
    const sup = setupForm('9', ['ROLE_SUPERVISOR']);
    const navSpy = spyOn(sup.router, 'navigate').and.resolveTo(true);

    expect(sup.el.textContent).toContain('Preço de venda protegido');
    expect(sup.component.form.controls.valorVenda.disabled).toBeTrue();
    expect(sup.component.form.controls.status.disabled).toBeTrue();

    sup.component.form.patchValue({ localizacao: 'Corredor C' });
    sup.component.form.markAsDirty();
    dialogSpy.confirm.and.resolveTo(false);
    await sup.component.cancel();
    expect(navSpy).not.toHaveBeenCalled();

    apiSpy.update.and.returnValue(throwError(() => ({
      status: 400,
      error: {
        detail: 'Código de barras já cadastrado.',
        traceId: 'tr-prod-400',
        violations: ['codigoBarras: Código duplicado']
      }
    })));
    sup.component.save(false);
    expect(sup.component.errorMessage()).toBe('Código de barras já cadastrado.');
    expect(sup.component.form.controls.codigoBarras.errors?.['server']).toBe('Código duplicado');
    expect(sup.component.form.controls.descricao.value).toBe('Cimento CP-II 50kg');
  });

  it('ativa fracionamento com 4 casas decimais ao informar unidade fracionada como KG', () => {
    const { component } = setupForm();

    expect(component.quantityStep()).toBe('1');
    component.form.patchValue({
      descricao: 'Queijo Minas Frescal',
      codigoBarras: '7890000004004',
      unidadeMedida: 'KG',
      categoriaId: 1,
      fornecedorId: 10,
      quantidadeEstoque: 12.375,
      estoqueMinimo: 2.5,
      custo: 28,
      valorVenda: 45
    });

    expect(component.fractionalMode()).toBeTrue();
    expect(component.quantityStep()).toBe('0.0001');
    expect(component.stockPreview()).toContain('12,375');

    component.save(false);
    const payload = apiSpy.create.calls.mostRecent().args[1] as Partial<Produto>;
    expect(payload.permiteVendaFracionada).toBeTrue();
    expect(payload.quantidadeEstoque).toBe(12.375);
    expect(payload.estoqueMinimo).toBe(2.5);
    expect(payload.casasDecimaisQuantidade).toBe(4);
  });
});
