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
  cubeOutline,
  ellipsisVerticalOutline,
  eyeOutline,
  filterOutline,
  searchOutline,
  swapVerticalOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Produto } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ProductsListPage } from './products-list.page';

describe('ProductsListPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleProducts: Produto[] = [
    {
      idProduto: 1,
      descricao: 'Cimento CP-II 50kg',
      codigoBarras: '7890000001001',
      codigoInterno: 'CIM50',
      marca: 'Votorantim',
      quantidadeEstoque: 35,
      estoqueMinimo: 10,
      custo: 24,
      valorVenda: 36.9,
      status: 1,
      categoria: { idCategoria: 1, descricao: 'Construção' },
      fornecedor: { idFornecedor: 10, razaoSocial: 'Distribuidora Planalto Ltda', cnpj: '11222333000181' }
    },
    {
      idProduto: 2,
      descricao: 'Tinta Acrílica 18L',
      codigoBarras: '7890000002002',
      marca: 'Coral',
      quantidadeEstoque: 0,
      estoqueMinimo: 3,
      custo: 180,
      valorVenda: 299.9,
      status: 1,
      categoria: { idCategoria: 2, descricao: 'Tintas' },
      fornecedor: { idFornecedor: 10, razaoSocial: 'Distribuidora Planalto Ltda', cnpj: '11222333000181' }
    },
    {
      idProduto: 3,
      descricao: 'Parafuso Descontinuado',
      codigoBarras: '7890000003003',
      quantidadeEstoque: 8,
      estoqueMinimo: 5,
      custo: 0.2,
      valorVenda: 0.5,
      status: 0,
      categoria: { idCategoria: 1, descricao: 'Construção' }
    }
  ];

  function createListPage(roles: ApexRole[], queryParams: Record<string, string> = {}) {
    activeRoles = roles;
    sessionStorage.clear();
    const queryParams$ = new BehaviorSubject<Record<string, string>>(queryParams);

    TestBed.configureTestingModule({
      imports: [ProductsListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 3, login: 'caixa' }) } },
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

    const fixture = TestBed.createComponent(ProductsListPage);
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
      'cube-outline': cubeOutline,
      'ellipsis-vertical-outline': ellipsisVerticalOutline,
      'eye-outline': eyeOutline,
      'filter-outline': filterOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline,
      'warning-outline': warningOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch']);
    apiSpy.list.and.returnValue(of(sampleProducts));
    apiSpy.patch.and.returnValue(of({ ...sampleProducts[0], status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('abre em modo listagem, filtra por busca, categoria, status e estoque em alerta', () => {
    const { component, el } = createListPage(['ROLE_DONO']);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/produtos', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(3);

    component.setSearch('7890000001001');
    expect(component.filteredRows().map((p) => p.idProduto)).toEqual([1]);

    component.setSearch('');
    component.setCategoryFilter({ target: { value: '2' } } as unknown as Event);
    expect(component.filteredRows().map((p) => p.idProduto)).toEqual([2]);

    component.setCategoryFilter({ target: { value: '' } } as unknown as Event);
    component.setStockStateFilter({ target: { value: 'empty' } } as unknown as Event);
    expect(component.filteredRows().map((p) => p.idProduto)).toEqual([2]);

    component.resetFilters();
    expect(component.filteredRows().length).toBe(3);
  });

  it('mantem botao Novo produto desabilitado para ROLE_CAIXA e aplica segregacao para SUPERVISOR', () => {
    const caixa = createListPage(['ROLE_CAIXA']);
    expect(caixa.component.canCreate()).toBeFalse();
    expect(caixa.component.canEdit()).toBeFalse();
    const newBtn = caixa.el.querySelector('apex-page-header .apex-btn-gradient') as HTMLIonButtonElement | null;
    expect(newBtn?.disabled).toBeTrue();

    TestBed.resetTestingModule();
    const sup = createListPage(['ROLE_SUPERVISOR']);
    expect(sup.component.canCreate()).toBeFalse();
    expect(sup.component.canEdit()).toBeTrue();
    expect(sup.component.canDisable()).toBeFalse();
  });

  it('navega para criacao/edicao/detalhe salvando estado e desativa mediante confirmacao', async () => {
    const { component, router } = createListPage(['ROLE_GERENTE']);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    component.setSearch('Cimento');
    component.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/products/new']);

    component.goToDetail(sampleProducts[0]);
    expect(navSpy).toHaveBeenCalledWith(['/products', 1]);

    component.goToEdit(sampleProducts[0]);
    expect(navSpy).toHaveBeenCalledWith(['/products', 1, 'edit']);
    expect(sessionStorage.getItem('apex.list.state.products.3')).toContain('"q":"Cimento"');

    await component.confirmDeactivate(sampleProducts[0]);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/produtos/1/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Erro ao listar produtos' } })));
    const errView = createListPage(['ROLE_DONO']);
    expect(errView.component.loadErrorMessage()).toBe('Erro ao listar produtos');
  });
});
