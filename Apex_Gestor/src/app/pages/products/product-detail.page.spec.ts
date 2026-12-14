import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  banOutline,
  createOutline,
  cubeOutline,
  returnDownBackOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { saveCrudListState } from '../../core/crud-list-state';
import { ApexRole, Produto } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ProductDetailPage } from './product-detail.page';

describe('ProductDetailPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleProduct: Produto = {
    idProduto: 9,
    descricao: 'Cimento CP-II 50kg',
    codigoBarras: '7890000001001',
    codigoInterno: 'CIM50',
    marca: 'Votorantim',
    quantidadeEstoque: 2,
    estoqueMinimo: 5,
    custo: 22.5,
    valorVenda: 35.9,
    ncm: '25232910',
    cfop: '5102',
    status: 1,
    categoria: { idCategoria: 1, descricao: 'Construção' },
    fornecedor: { idFornecedor: 10, razaoSocial: 'Planalto Ltda', cnpj: '11222333000181' }
  };

  function setupDetail(roles: ApexRole[] = ['ROLE_DONO'], idParam = '9') {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      'products',
      { q: 'Cimento', status: 'all', extra: { categoriaId: '1' }, sortKey: 'descricao', sortDir: 'asc', page: 2, pageSize: 20 },
      3
    );

    TestBed.configureTestingModule({
      imports: [ProductDetailPage],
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
              paramMap: convertToParamMap({ id: idParam })
            }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ProductDetailPage);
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
      'cube-outline': cubeOutline,
      'return-down-back-outline': returnDownBackOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'patch']);
    apiSpy.getById.and.returnValue(of(sampleProduct));
    apiSpy.patch.and.returnValue(of({ ...sampleProduct, status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exibe dados completos, indicador de estoque baixo e volta preservando filtros', () => {
    const { component, el, router } = setupDetail();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/produtos', 9);
    expect(el.textContent).toContain('Cimento CP-II 50kg');
    expect(el.textContent).toContain('Estoque baixo');

    component.goToEdit(sampleProduct);
    expect(navSpy).toHaveBeenCalledWith(['/products', 9, 'edit']);

    component.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/products'], {
      queryParams: { q: 'Cimento', categoriaId: '1', page: '2' }
    });
  });

  it('desativa mediante confirmacao e trata erro na consulta', async () => {
    const { component } = setupDetail();
    await component.deactivate(sampleProduct);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/produtos/9/desativar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Produto não encontrado.' } })));
    const errView = setupDetail(['ROLE_VENDEDOR'], '999');
    expect(errView.component.errorMessage()).toBe('Produto não encontrado.');
    expect(errView.el.querySelector('apex-empty-state')).not.toBeNull();
  });

  it('calcula saldo disponivel descontando reservado e resume flags logisticas', () => {
    const { component } = setupDetail();
    expect(component.availableStock({ ...sampleProduct, quantidadeEstoque: 20, quantidadeReservada: 5 })).toBe(15);
    expect(component.logisticsFlagsSummary({
      ...sampleProduct,
      fragil: true,
      exigeExpedicao: true,
      controlaLote: true,
      controlaSerie: true,
      exigeValidade: true
    })).toContain('Frágil');
  });
});
