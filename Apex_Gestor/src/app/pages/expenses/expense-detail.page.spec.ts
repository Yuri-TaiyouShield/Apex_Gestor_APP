import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  banOutline,
  checkmarkCircleOutline,
  createOutline,
  receiptOutline,
  returnDownBackOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { saveCrudListState } from '../../core/crud-list-state';
import { ApexRole, Despesa } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ExpenseDetailPage } from './expense-detail.page';

describe('ExpenseDetailPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleExpense: Despesa = {
    idDespesa: 12,
    descricao: 'Energia Mensal',
    valor: 650,
    dataVencimento: '2099-05-10',
    dataCompetencia: '2026-04-01',
    dataEmissao: '2026-04-02',
    status: 1,
    tipoDespesaId: 10,
    tipoDespesaNome: 'Utilidades',
    planoContaCodigo: '3.2.01',
    planoContaNome: 'Energia Elétrica',
    centroCustoCodigo: 'CC01',
    centroCustoNome: 'Loja Matriz'
  };

  function setupDetail(roles: ApexRole[] = ['ROLE_FINANCEIRO'], idParam = '12') {
    activeRoles = roles;
    sessionStorage.clear();
    saveCrudListState(
      'expenses',
      { q: 'Energia', status: 'open', extra: { tipoDespesaId: '10' }, sortKey: 'dataVencimento', sortDir: 'desc', page: 2, pageSize: 20 },
      4
    );

    TestBed.configureTestingModule({
      imports: [ExpenseDetailPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 4, login: 'financeiro' }) } },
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

    const fixture = TestBed.createComponent(ExpenseDetailPage);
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
      'checkmark-circle-outline': checkmarkCircleOutline,
      'create-outline': createOutline,
      'receipt-outline': receiptOutline,
      'return-down-back-outline': returnDownBackOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['getById', 'patch', 'pagarDespesa']);
    apiSpy.getById.and.returnValue(of(sampleExpense));
    apiSpy.patch.and.returnValue(of({ ...sampleExpense, status: 0 }));
    apiSpy.pagarDespesa.and.returnValue(of({ ...sampleExpense, dataPagamento: '2026-04-15' }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm', 'prompt']);
    dialogSpy.confirm.and.resolveTo(true);
    dialogSpy.prompt.and.resolveTo('2026-04-15');

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('exibe dados da despesa, quita via DialogService e volta preservando filtros', async () => {
    const { component, el, router } = setupDetail();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.getById).toHaveBeenCalledWith('/api/despesas', 12);
    expect(el.textContent).toContain('Energia Mensal');
    expect(el.textContent).toContain('3.2.01 · Energia Elétrica');

    component.goToEdit(sampleExpense);
    expect(navSpy).toHaveBeenCalledWith(['/expenses', 12, 'edit']);

    await component.promptSettle(sampleExpense);
    expect(apiSpy.pagarDespesa).toHaveBeenCalledWith(12, '2026-04-15');
    expect(toastSpy.success).toHaveBeenCalled();

    component.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/expenses'], {
      queryParams: { q: 'Energia', status: 'open', tipoDespesaId: '10', page: '2' }
    });
  });

  it('permite cancelar mediante confirmacao e exibe estado vazio em erro 404', async () => {
    const { component } = setupDetail();
    await component.confirmCancel(sampleExpense);
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/despesas/12/cancelar');
    expect(toastSpy.success).toHaveBeenCalled();

    TestBed.resetTestingModule();
    apiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Despesa não encontrada.' } })));
    const errView = setupDetail(['ROLE_CONTADOR'], '999');
    expect(errView.component.errorMessage()).toBe('Despesa não encontrada.');
    expect(errView.el.querySelector('apex-empty-state')).not.toBeNull();
  });
});
