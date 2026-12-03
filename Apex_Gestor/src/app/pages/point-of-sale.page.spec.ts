import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { businessOutline, peopleOutline, warningOutline } from 'ionicons/icons';
import { of, Subject } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { Cliente, CondicaoPagamento, Produto } from '../core/models';
import { PdvDraftStateService } from '../core/pdv-draft-state.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { WorkspaceEntityMutationEvent, WorkspaceTabsService } from '../core/workspace-tabs.service';
import { PointOfSalePage } from './point-of-sale.page';

describe('PointOfSalePage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let workspaceSpy: jasmine.SpyObj<WorkspaceTabsService> & { entityMutated$: Subject<WorkspaceEntityMutationEvent> };

  const sampleProducts: Produto[] = [
    { idProduto: 10, descricao: 'Mouse Gamer RGB', valorVenda: 100, quantidadeEstoque: 15, status: 1 }
  ];
  const sampleClients: Cliente[] = [
    { idCliente: 1, nomeRazao: 'Cliente Padrao', telefone: '11999999999' }
  ];

  beforeEach(() => {
    addIcons({
      'business-outline': businessOutline,
      'people-outline': peopleOutline,
      'warning-outline': warningOutline
    });

    const entityMutated$ = new Subject<WorkspaceEntityMutationEvent>();
    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['list', 'checkoutVenda']);
    apiSpy.list.and.callFake((endpoint: string) => {
      if (endpoint === '/api/produtos') return of(sampleProducts) as never;
      if (endpoint === '/api/clientes') return of(sampleClients) as never;
      return of([] as CondicaoPagamento[]) as never;
    });
    apiSpy.checkoutVenda.and.returnValue(of({ idVenda: 500, numeroVenda: 'V-500' }));

    const spy = jasmine.createSpyObj<WorkspaceTabsService>('WorkspaceTabsService', [
      'openChildTab',
      'setTabDirtyByPath'
    ]);
    workspaceSpy = Object.assign(spy, { entityMutated$ });

    TestBed.configureTestingModule({
      imports: [PointOfSalePage],
      providers: [
        provideRouter([]),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 5, login: 'vendedor1' }) } },
        { provide: WorkspaceTabsService, useValue: workspaceSpy },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService,
        PdvDraftStateService
      ]
    });
  });

  it('preserva carrinho entre reconstrucoes e seleciona automaticamente cliente criado em aba filha', () => {
    const first = TestBed.createComponent(PointOfSalePage);
    first.detectChanges();

    first.componentInstance.addToCart(sampleProducts[0]);
    first.componentInstance.onSaleDiscountPercentChange(10);
    first.componentInstance.observacaoEntrega = 'Entregar no periodo da tarde';
    first.componentInstance.syncDraft();
    first.destroy();

    const second = TestBed.createComponent(PointOfSalePage);
    second.detectChanges();
    const cmp = second.componentInstance;

    expect(cmp.cart.length).toBe(1);
    expect(cmp.saleDiscountValue).toBe(10);
    expect(cmp.observacaoEntrega).toBe('Entregar no periodo da tarde');

    cmp.openNewClientTab();
    expect(workspaceSpy.openChildTab).toHaveBeenCalledWith('/clients/new', {}, jasmine.any(Object));

    const updatedClients: Cliente[] = [
      ...sampleClients,
      { idCliente: 99, nomeRazao: 'Yuri Novo', telefone: '11988887777' }
    ];
    apiSpy.list.and.returnValue(of(updatedClients) as never);
    workspaceSpy.entityMutated$.next({ entity: 'clients', detail: updatedClients[1] });
    expect(cmp.clientId).toBe(99);
  });
});
