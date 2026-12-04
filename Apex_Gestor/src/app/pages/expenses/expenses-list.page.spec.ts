import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  alertCircleOutline,
  banOutline,
  cashOutline,
  checkmarkCircleOutline,
  chevronBackOutline,
  chevronDownOutline,
  chevronForwardOutline,
  chevronUpOutline,
  closeOutline,
  createOutline,
  ellipsisVerticalOutline,
  eyeOutline,
  receiptOutline,
  searchOutline,
  swapVerticalOutline,
  syncOutline,
  timeOutline,
  warningOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../../core/apex-api.service';
import { AuthService } from '../../core/auth.service';
import { ApexRole, Despesa } from '../../core/models';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { ExpensesListPage } from './expenses-list.page';

describe('ExpensesListPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleExpenses: Despesa[] = [
    {
      idDespesa: 1,
      descricao: 'Aluguel Galpão Central',
      valor: 4500,
      dataVencimento: '2099-12-20',
      status: 1,
      tipoDespesaId: 10,
      tipoDespesa: { idTipoDespesa: 10, nome: 'Ocupação' },
      planoContaNome: 'Aluguel e Condomínio',
      centroCustoNome: 'Operacional'
    },
    {
      idDespesa: 2,
      descricao: 'Energia Elétrica Vencida',
      valor: 890,
      dataVencimento: '2020-01-10',
      status: 1,
      tipoDespesaId: 11,
      tipoDespesa: { idTipoDespesa: 11, nome: 'Utilidades' }
    },
    {
      idDespesa: 3,
      descricao: 'Internet Fibra Quitada',
      valor: 199.9,
      dataVencimento: '2026-02-05',
      dataPagamento: '2026-02-04',
      status: 1,
      tipoDespesaId: 11,
      tipoDespesa: { idTipoDespesa: 11, nome: 'Utilidades' }
    },
    {
      idDespesa: 4,
      descricao: 'Taxa Cancelada',
      valor: 50,
      dataVencimento: '2026-01-15',
      status: 0
    }
  ];

  function createListPage(roles: ApexRole[], queryParams: Record<string, string> = {}) {
    activeRoles = roles;
    sessionStorage.clear();
    const queryParams$ = new BehaviorSubject<Record<string, string>>(queryParams);

    TestBed.configureTestingModule({
      imports: [ExpensesListPage],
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
            queryParams: queryParams$.asObservable(),
            snapshot: { queryParams, paramMap: convertToParamMap({}) }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ExpensesListPage);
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
      'cash-outline': cashOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'chevron-back-outline': chevronBackOutline,
      'chevron-down-outline': chevronDownOutline,
      'chevron-forward-outline': chevronForwardOutline,
      'chevron-up-outline': chevronUpOutline,
      'close-outline': closeOutline,
      'create-outline': createOutline,
      'ellipsis-vertical-outline': ellipsisVerticalOutline,
      'eye-outline': eyeOutline,
      'receipt-outline': receiptOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline,
      'time-outline': timeOutline,
      'warning-outline': warningOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch', 'pagarDespesa']);
    apiSpy.list.and.returnValue(of(sampleExpenses));
    apiSpy.patch.and.returnValue(of({ ...sampleExpenses[0], status: 0 }));
    apiSpy.pagarDespesa.and.returnValue(of({ ...sampleExpenses[0], dataPagamento: '2026-04-15' }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm', 'prompt']);
    dialogSpy.confirm.and.resolveTo(true);
    dialogSpy.prompt.and.resolveTo('2026-04-15');

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('abre listagem, classifica estados open/overdue/paid/cancelled e filtra por tipo e busca', () => {
    const { component, el } = createListPage(['ROLE_FINANCEIRO']);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/despesas', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(4);

    component.setStatusFilter('overdue');
    expect(component.filteredRows().map((d) => d.idDespesa)).toEqual([2]);

    component.setStatusFilter('paid');
    expect(component.filteredRows().map((d) => d.idDespesa)).toEqual([3]);

    component.setStatusFilter('cancelled');
    expect(component.filteredRows().map((d) => d.idDespesa)).toEqual([4]);

    component.setStatusFilter('all');
    component.setTipoDespesaFilter({ target: { value: '10' } } as unknown as Event);
    expect(component.filteredRows().map((d) => d.idDespesa)).toEqual([1]);

    component.setSearch('Operacional');
    expect(component.filteredRows().map((d) => d.idDespesa)).toEqual([1]);

    component.resetFilters();
    expect(component.filteredRows().length).toBe(4);
  });

  it('bloqueia acoes financeiras em perfil de leitura e exige dialogos ao quitar ou cancelar', async () => {
    const auditor = createListPage(['ROLE_AUDITOR']);
    expect(auditor.component.canManage()).toBeFalse();
    expect(auditor.component.canSettle()).toBeFalse();
    expect(auditor.component.extraActionsFor(sampleExpenses[0])).toEqual([]);

    TestBed.resetTestingModule();
    const fin = createListPage(['ROLE_FINANCEIRO']);
    expect(fin.component.canModifyExpense(sampleExpenses[0])).toBeTrue();
    expect(fin.component.canModifyExpense(sampleExpenses[2])).toBeFalse();
    expect(fin.component.canModifyExpense(sampleExpenses[3])).toBeFalse();

    await fin.component.promptSettle(sampleExpenses[0]);
    expect(dialogSpy.prompt).toHaveBeenCalled();
    expect(apiSpy.pagarDespesa).toHaveBeenCalledWith(1, '2026-04-15');

    await fin.component.confirmCancel(sampleExpenses[0]);
    expect(dialogSpy.confirm).toHaveBeenCalled();
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/despesas/1/cancelar');

    TestBed.resetTestingModule();
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Falha ao carregar despesas' } })));
    const errView = createListPage(['ROLE_DONO']);
    expect(errView.component.loadErrorMessage()).toBe('Falha ao carregar despesas');
  });

  it('cobre ordenacao por todas colunas, filtro open, extraActions, paginacao, queryParams, storage e erros de quitacao/cancelamento', async () => {
    const queryParams$ = new BehaviorSubject<Record<string, string>>({});
    activeRoles = ['ROLE_DONO'];
    sessionStorage.clear();
    sessionStorage.setItem('apex.list.state.expenses.4', JSON.stringify({
      q: 'Aluguel',
      status: 'open',
      extra: {},
      sortKey: 'valor',
      sortDir: 'desc',
      page: 1,
      pageSize: 8
    }));

    TestBed.configureTestingModule({
      imports: [ExpensesListPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 4, login: 'dono' }) } },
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
            snapshot: { queryParams: {}, paramMap: convertToParamMap({}) }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(ExpensesListPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(cmp.search()).toBe('Aluguel');
    expect(cmp.statusFilter()).toBe('open');
    cmp.resetFilters();

    cmp.setStatusFilter('open');
    expect(cmp.filteredRows().map((d) => d.idDespesa)).toEqual([1, 2]);
    cmp.setStatusFilter('all');

    for (const key of ['valor', 'status', 'dataVencimento', 'tipoDespesa', 'descricao']) {
      cmp.onSortChange({ key, direction: 'asc' });
      expect(cmp.filteredRows().length).toBe(4);
      cmp.onSortChange({ key, direction: 'desc' });
      expect(cmp.filteredRows().length).toBe(4);
    }

    cmp.setPageSize(2);
    cmp.setPage(2);
    expect(cmp.safePage()).toBe(2);
    expect(cmp.pagedRows().length).toBe(2);

    await Promise.resolve();
    queryParams$.next({ q: 'Energia', tipoDespesaId: '11' });
    expect(cmp.search()).toBe('Energia');
    expect(cmp.tipoDespesaFilter()).toBe('11');

    cmp.ionViewWillEnter();
    cmp.ionViewWillEnter();
    expect(apiSpy.list).toHaveBeenCalledTimes(2);

    cmp.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/expenses/new']);
    cmp.goToDetail(sampleExpenses[0]);
    expect(navSpy).toHaveBeenCalledWith(['/expenses', 1]);
    cmp.goToEdit(sampleExpenses[0]);
    expect(navSpy).toHaveBeenCalledWith(['/expenses', 1, 'edit']);
    cmp.goToDetail({ descricao: 'Sem ID', valor: 10 });
    cmp.goToEdit(sampleExpenses[2]); // paid -> cannot modify

    expect(cmp.extraActionsFor(sampleExpenses[3])).toEqual([]); // cancelled
    expect(cmp.extraActionsFor(sampleExpenses[0]).length).toBe(2);

    cmp.handleExtraAction('pay', sampleExpenses[0]);
    await Promise.resolve();
    cmp.handleExtraAction('cancel', sampleExpenses[0]);
    await Promise.resolve();

    // Data invalida no promptSettle
    dialogSpy.prompt.and.resolveTo('15/04/2026');
    await cmp.promptSettle(sampleExpenses[0]);
    expect(toastSpy.danger).toHaveBeenCalledWith('Data inválida. Use o formato AAAA-MM-DD.');

    // Cancelado no promptSettle e erro na API
    dialogSpy.prompt.and.resolveTo(null);
    await cmp.promptSettle(sampleExpenses[0]);

    dialogSpy.prompt.and.resolveTo('2026-04-15');
    apiSpy.pagarDespesa.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'Erro ao quitar' } })));
    await cmp.promptSettle(sampleExpenses[0]);
    expect(toastSpy.danger).toHaveBeenCalledWith('Erro ao quitar');

    dialogSpy.confirm.and.resolveTo(false);
    await cmp.confirmCancel(sampleExpenses[0]);

    dialogSpy.confirm.and.resolveTo(true);
    apiSpy.patch.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'Erro ao cancelar' } })));
    await cmp.confirmCancel(sampleExpenses[0]);
    expect(toastSpy.danger).toHaveBeenCalledWith('Erro ao cancelar');
  });
});
