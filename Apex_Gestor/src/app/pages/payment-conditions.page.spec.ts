import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  alertCircleOutline,
  banOutline,
  cardOutline,
  checkmarkCircleOutline,
  chevronBackOutline,
  chevronDownOutline,
  chevronForwardOutline,
  chevronUpOutline,
  closeOutline,
  createOutline,
  ellipsisVerticalOutline,
  filterOutline,
  searchOutline,
  swapVerticalOutline,
  syncOutline
} from 'ionicons/icons';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { ApexRole, CondicaoPagamento } from '../core/models';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { PaymentConditionsPage } from './payment-conditions.page';

describe('PaymentConditionsPage', () => {
  let activeRoles: ApexRole[];
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let dialogSpy: jasmine.SpyObj<DialogService>;
  let toastSpy: jasmine.SpyObj<ToastService>;

  const sampleConditions: CondicaoPagamento[] = [
    {
      idCondicaoPagamento: 1,
      nome: 'PIX À Vista',
      tipoPagamento: 'PIX',
      quantidadeParcelas: 1,
      prazoDias: 0,
      percentual: 100,
      status: 1
    },
    {
      idCondicaoPagamento: 2,
      nome: 'Cartão 3x',
      tipoPagamento: 'CARTAO',
      quantidadeParcelas: 3,
      prazoDias: 30,
      percentual: 100,
      status: 0
    }
  ];

  function createPage(roles: ApexRole[] = ['ROLE_FINANCEIRO']) {
    activeRoles = roles;
    sessionStorage.clear();

    TestBed.configureTestingModule({
      imports: [PaymentConditionsPage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 4, login: 'fin' }) } },
        {
          provide: SessionService,
          useValue: {
            hasAnyRole: (required?: readonly ApexRole[]) => !required || required.some((r) => activeRoles.includes(r))
          }
        },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParams: new BehaviorSubject({}).asObservable(),
            snapshot: { queryParams: {}, paramMap: convertToParamMap({}) }
          }
        }
      ]
    });

    const fixture = TestBed.createComponent(PaymentConditionsPage);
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
      'card-outline': cardOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'chevron-back-outline': chevronBackOutline,
      'chevron-down-outline': chevronDownOutline,
      'chevron-forward-outline': chevronForwardOutline,
      'chevron-up-outline': chevronUpOutline,
      'close-outline': closeOutline,
      'create-outline': createOutline,
      'ellipsis-vertical-outline': ellipsisVerticalOutline,
      'filter-outline': filterOutline,
      'search-outline': searchOutline,
      'swap-vertical-outline': swapVerticalOutline,
      'sync-outline': syncOutline
    });

    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'patch']);
    apiSpy.list.and.returnValue(of(sampleConditions));
    apiSpy.patch.and.returnValue(of({ ...sampleConditions[0], status: 0 }));

    dialogSpy = jasmine.createSpyObj<DialogService>('DialogService', ['confirm']);
    dialogSpy.confirm.and.resolveTo(true);

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger', 'warning', 'info']);
  });

  it('abre apenas com listagem sem formulario inline, filtra e navega para criacao/edicao', () => {
    const { component, el, router } = createPage();
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    expect(apiSpy.list).toHaveBeenCalledWith('/api/condicoes-pagamento', { refresh: true });
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelectorAll('tbody tr').length).toBe(2);

    component.setTypeFilter({ target: { value: 'PIX' } } as unknown as Event);
    expect(component.filteredRows().map((c) => c.idCondicaoPagamento)).toEqual([1]);

    component.resetFilters();
    component.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/payment-conditions/new']);

    component.goToEdit(sampleConditions[0]);
    expect(navSpy).toHaveBeenCalledWith(['/payment-conditions', 1, 'edit']);
  });

  it('inativa mediante DialogService e respeita leitura para ROLE_AUDITOR', async () => {
    const auditor = createPage(['ROLE_AUDITOR']);
    expect(auditor.component.canManage()).toBeFalse();

    TestBed.resetTestingModule();
    const fin = createPage(['ROLE_FINANCEIRO']);
    await fin.component.confirmDeactivate(sampleConditions[0]);
    expect(dialogSpy.confirm).toHaveBeenCalled();
    expect(apiSpy.patch).toHaveBeenCalledWith('/api/condicoes-pagamento/1/inativar');

    TestBed.resetTestingModule();
    apiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Falha ao listar' } })));
    const errView = createPage(['ROLE_DONO']);
    expect(errView.component.loadErrorMessage()).toBe('Falha ao listar');
  });

  it('cobre ordenacao, paginacao, busca, filtro de status e cancelamento/erro ao inativar', async () => {
    const query$ = new BehaviorSubject<Record<string, string>>({});
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [PaymentConditionsPage],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { queryParams: { q: 'pix', status: 'active', tipo: 'PIX', sort: 'prazoDias', dir: 'desc', page: '1', pageSize: '10' } },
            queryParams: query$.asObservable()
          }
        },
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: dialogSpy },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: () => ({ id: 1, login: 'admin', nome: 'Admin', roles: ['ROLE_DONO'] }) } },
        {
          provide: SessionService,
          useValue: {
            hasAnyRole: (allowed: string[]) => allowed.includes('ROLE_DONO')
          }
        }
      ]
    });
    const fix = TestBed.createComponent(PaymentConditionsPage);
    fix.detectChanges();
    const cmp = fix.componentInstance;

    expect(cmp.search()).toBe('pix');
    expect(cmp.statusFilter()).toBe('active');
    expect(cmp.typeFilter()).toBe('PIX');

    await Promise.resolve();
    // Update queryParams stream after skip(1)
    query$.next({ q: 'cartao', status: 'all', tipo: '' });
    query$.next({ q: 'prazo', status: 'inactive', tipo: 'CARTAO', sort: 'quantidadeParcelas', dir: 'asc', page: '1', pageSize: '25' });
    expect(cmp.typeFilter()).toBe('CARTAO');

    cmp.resetFilters();
    cmp.setSearch('cart');
    expect(cmp.filteredRows().length).toBe(1);
    cmp.setSearch('');
    cmp.setStatusFilter('inactive');
    expect(cmp.filteredRows().map((r) => r.idCondicaoPagamento)).toEqual([2]);
    cmp.setStatusFilter('all');

    // All sort branches
    cmp.onSortChange({ key: 'quantidadeParcelas', direction: 'desc' });
    expect(cmp.filteredRows().length).toBe(2);
    cmp.onSortChange({ key: 'prazoDias', direction: 'asc' });
    expect(cmp.filteredRows().length).toBe(2);
    cmp.onSortChange({ key: 'status', direction: 'desc' });
    expect(cmp.filteredRows()[0].idCondicaoPagamento).toBe(1);
    cmp.onSortChange({ key: 'tipoPagamento', direction: 'asc' });
    expect(cmp.filteredRows().length).toBe(2);
    cmp.onSortChange({ key: 'nome', direction: 'asc' });
    expect(cmp.filteredRows().length).toBe(2);

    cmp.setPage(2);
    expect(cmp.safePage()).toBe(1);
    cmp.setPageSize(25);
    expect(cmp.pageSize()).toBe(25);
    expect(cmp.formatTypeLabel('UNKNOWN_TYPE')).toBe('UNKNOWN_TYPE');
    expect(cmp.formatTypeLabel(undefined)).toBe('-');

    // ionViewWillEnter initial skip vs second call reload
    const callsBefore = apiSpy.list.calls.count();
    cmp.ionViewWillEnter();
    expect(apiSpy.list.calls.count()).toBe(callsBefore);
    cmp.ionViewWillEnter();
    expect(apiSpy.list.calls.count()).toBeGreaterThan(callsBefore);

    // confirmDeactivate when dialog cancelled or already inactive
    dialogSpy.confirm.and.resolveTo(false);
    await cmp.confirmDeactivate(sampleConditions[0]);
    expect(apiSpy.patch).not.toHaveBeenCalled();

    await cmp.confirmDeactivate(sampleConditions[1]); // already inactive (status === 0)
    expect(apiSpy.patch).not.toHaveBeenCalled();

    // confirmDeactivate when API throws
    dialogSpy.confirm.and.resolveTo(true);
    apiSpy.patch.and.returnValue(throwError(() => ({ status: 409, error: { detail: 'Condicao em uso' } })));
    await cmp.confirmDeactivate(sampleConditions[0]);
    expect(toastSpy.danger).toHaveBeenCalled();
  });
});
