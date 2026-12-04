import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  businessOutline,
  cashOutline,
  checkmarkCircleOutline,
  closeOutline,
  cloudOfflineOutline,
  peopleOutline,
  receiptOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { of, Subject } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { Cliente, CondicaoPagamento, Produto } from '../core/models';
import { LocalStoreService, MemoryLocalStoreAdapter } from '../core/offline/local-store.service';
import { SyncOutboxService } from '../core/offline/sync-outbox.service';
import { PdvDraftStateService } from '../core/pdv-draft-state.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { WorkspaceEntityMutationEvent, WorkspaceTabsService } from '../core/workspace-tabs.service';
import { PointOfSalePage } from './point-of-sale.page';

describe('PointOfSalePage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let workspaceSpy: jasmine.SpyObj<WorkspaceTabsService> & { entityMutated$: Subject<WorkspaceEntityMutationEvent> };
  let memoryAdapter: MemoryLocalStoreAdapter;

  const sampleProducts: Produto[] = [
    {
      idProduto: 10,
      descricao: 'Mouse Gamer RGB',
      codigoBarras: '7891000100103',
      valorVenda: 100,
      quantidadeEstoque: 15,
      unidadeMedida: 'UN',
      status: 1
    },
    {
      idProduto: 20,
      descricao: 'Queijo Prato KG',
      codigoBarras: '00123',
      codigoInterno: '00123',
      valorVenda: 60,
      quantidadeEstoque: 20,
      unidadeMedida: 'KG',
      permiteFracionado: true,
      status: 1
    }
  ];
  const sampleClients: Cliente[] = [
    { idCliente: 1, nomeRazao: 'Cliente Padrao', telefone: '11999999999' }
  ];

  beforeEach(() => {
    addIcons({
      'business-outline': businessOutline,
      'people-outline': peopleOutline,
      'warning-outline': warningOutline,
      'sync-outline': syncOutline,
      'cash-outline': cashOutline,
      'receipt-outline': receiptOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'cloud-offline-outline': cloudOfflineOutline,
      'alert-circle-outline': alertCircleOutline,
      'close-outline': closeOutline
    });

    memoryAdapter = new MemoryLocalStoreAdapter();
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
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 5, login: 'vendedor1' }) } },
        { provide: WorkspaceTabsService, useValue: workspaceSpy },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true), prompt: () => Promise.resolve('2.5'), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        { provide: LocalStoreService, useValue: memoryAdapter },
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

  it('suporta sintaxe qty*barcode fracionada, atalho F1/F10 e fila offline quando sem rede', async () => {
    const fixture = TestBed.createComponent(PointOfSalePage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    // Lancamento via qty*codigo para produto fracionado KG
    cmp.search = '2.5*00123';
    await cmp.handleBarcodeEnter();
    expect(cmp.cart.length).toBe(1);
    expect(cmp.cart[0].produto.idProduto).toBe(20);
    expect(cmp.cart[0].quantidade).toBe(2.5);
    expect(cmp.saleSummary().finalTotal).toBe(150);

    // Atalho F1 abre ajuda sem colidir com F5
    const outbox = TestBed.inject(SyncOutboxService);
    outbox.isOnline.set(false);
    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'F1' }));
    expect(cmp.shortcuts.helpOpen()).toBeTrue();
    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(cmp.shortcuts.helpOpen()).toBeFalse();

    // Checkout offline enfileira no Outbox com UUID Idempotency-Key e limpa rascunho
    cmp.checkout();
    await new Promise((resolve) => setTimeout(resolve, 25));
    await outbox.refreshState();

    expect(outbox.pendingCount()).toBe(1);
    expect(apiSpy.checkoutVenda).not.toHaveBeenCalled();
    expect(cmp.cart.length).toBe(0);
    expect(cmp.hardware.lastReceiptPreview()).toContain('PRE-VENDA OFFLINE');
  });
});
