import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  businessOutline,
  cashOutline,
  checkmarkCircleOutline,
  closeOutline,
  cloudOfflineOutline,
  documentTextOutline,
  eyeOutline,
  peopleOutline,
  receiptOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { of, Subject, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { QuotesApiService } from '../core/api/quotes-api.service';
import { AuthService } from '../core/auth.service';
import { Cliente, CondicaoPagamento, Produto } from '../core/models';
import { OrcamentoComercial } from '../core/models/commercial.models';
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
  let quotesApiSpy: jasmine.SpyObj<QuotesApiService>;
  let toastSpy: jasmine.SpyObj<ToastService>;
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
    },
    {
      idProduto: 30,
      descricao: 'Acafrao Fracionado',
      codigoBarras: '00333',
      valorVenda: 120,
      quantidadeEstoque: 0.5,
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
      'document-text-outline': documentTextOutline,
      'eye-outline': eyeOutline,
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

    quotesApiSpy = jasmine.createSpyObj<QuotesApiService>('QuotesApiService', ['create']);
    const savedQuote: OrcamentoComercial = {
      id: 77,
      numeroOrcamento: 'ORC-00000077',
      clienteId: 1,
      clienteNome: 'Cliente Padrao',
      validade: '2026-12-31',
      valorBruto: 100,
      valorDesconto: 0,
      valorFrete: 0,
      valorLiquido: 100,
      status: 'RASCUNHO',
      itens: []
    };
    quotesApiSpy.create.and.returnValue(of(savedQuote));

    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger']);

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
        { provide: QuotesApiService, useValue: quotesApiSpy },
        { provide: AuthService, useValue: { user: signal({ usuarioId: 5, login: 'vendedor1' }) } },
        { provide: WorkspaceTabsService, useValue: workspaceSpy },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true), prompt: () => Promise.resolve('2.5'), active: signal(null) } },
        { provide: ToastService, useValue: toastSpy },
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

  it('limita addToCart ao estoque disponivel e preserva quantidade fracionada < 1 na restauracao do rascunho', () => {
    const first = TestBed.createComponent(PointOfSalePage);
    first.detectChanges();

    // Tenta adicionar 2kg quando ha apenas 0.5kg em estoque -> deve limitar em 0.5
    first.componentInstance.addToCart(sampleProducts[2], 2);
    expect(first.componentInstance.cart[0].quantidade).toBe(0.5);
    expect(toastSpy.danger).toHaveBeenCalled();

    // Ajusta para 0.250 kg e reconstroi componente
    first.componentInstance.setItemQuantity(first.componentInstance.cart[0], 0.25);
    first.destroy();

    const second = TestBed.createComponent(PointOfSalePage);
    second.detectChanges();
    expect(second.componentInstance.cart.length).toBe(1);
    expect(second.componentInstance.cart[0].quantidade).toBe(0.25);
  });

  it('fornece fallback Consumidor Final e banner de erro quando offline sem cache de clientes', async () => {
    apiSpy.list.and.returnValue(throwError(() => ({ status: 0 })) as never);

    const fixture = TestBed.createComponent(PointOfSalePage);
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 20));

    const cmp = fixture.componentInstance;
    expect(cmp.clients().length).toBe(1);
    expect(cmp.clients()[0].nomeRazao).toBe('Consumidor Final');
    expect(cmp.clientId).toBe(1);
    expect(cmp.catalogError()).toContain('cache local');
  });

  it('salva rascunho do PDV como Orcamento Comercial sem chamar checkoutVenda e navega para /quotes/:id', () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    const fixture = TestBed.createComponent(PointOfSalePage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.addToCart(sampleProducts[0], 1);
    cmp.saveAsQuote();

    expect(quotesApiSpy.create).toHaveBeenCalled();
    expect(apiSpy.checkoutVenda).not.toHaveBeenCalled();
    expect(cmp.cart.length).toBe(0);
    expect(navSpy).toHaveBeenCalledWith(['/quotes', 77]);
  });

  it('cobre descontos de item/venda, balanca, leitor EAN-13 de balanca, filtros e erros de checkout/orcamento', async () => {
    const fixture = TestBed.createComponent(PointOfSalePage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    // Produto sem estoque dispara toast.danger
    cmp.addToCart({ idProduto: 999, descricao: 'Zerado', valorVenda: 10, quantidadeEstoque: 0, status: 1 });
    expect(toastSpy.danger).toHaveBeenCalled();

    // Adiciona item existente e testa clamp no estoque + updateQty + balanca
    cmp.addToCart(sampleProducts[2], 0.2);
    cmp.addToCart(sampleProducts[2], 1.0); // excede 0.5
    expect(cmp.cart[0].quantidade).toBe(0.5);

    cmp.applyScaleWeightToLastItem(0.35);
    expect(cmp.cart[0].quantidade).toBe(0.35);

    cmp.updateQty(cmp.cart[0], -1); // <= 0 remove item
    expect(cmp.cart.length).toBe(0);

    // Leitura de etiqueta de balanca EAN-13 (PLU 00123 = 1.250 kg)
    const base12 = '200123001250';
    let sum = 0;
    for (let i = 0; i < 12; i++) sum += Number(base12[i]) * (i % 2 === 0 ? 1 : 3);
    const check = (10 - (sum % 10)) % 10;
    cmp.search = `${base12}${check}`;
    await cmp.handleBarcodeEnter();
    expect(cmp.cart.length).toBe(1);
    expect(cmp.cart[0].quantidade).toBe(1.25);

    // Codigo inexistente dispara toast.danger
    cmp.search = '999999999';
    await cmp.handleBarcodeEnter();
    expect(toastSpy.danger).toHaveBeenCalled();

    // Descontos de item e venda
    cmp.onItemDiscountPercentChange(cmp.cart[0], 10);
    expect(cmp.cart[0].descontoTipo).toBe('PERCENTUAL');
    cmp.onItemDiscountValueChange(cmp.cart[0], 5);
    expect(cmp.cart[0].descontoTipo).toBe('VALOR');
    cmp.onSaleDiscountValueChange(5);
    expect(cmp.saleDiscountType).toBe('VALOR');

    // Filtros
    cmp.search = 'Mouse';
    expect(cmp.filteredProducts().length).toBe(1);
    cmp.clientSearch = '11999';
    expect(cmp.filteredClients().length).toBe(1);

    // Print preview & ESC/POS draft receipt
    cmp.openPrintPreview();
    await cmp.printDraftReceipt();

    // Atalhos F2, F3, F6, F7, F9, F10, Escape
    for (const key of ['F2', 'F3', 'F6', 'F7', 'F9', 'F10', 'Escape']) {
      cmp.handleShortcut(new KeyboardEvent('keydown', { key }));
    }

    // Erro 400 no checkout online exibe feedback de erro
    const outbox = TestBed.inject(SyncOutboxService);
    outbox.isOnline.set(true);
    apiSpy.checkoutVenda.and.returnValue(throwError(() => ({ status: 400, error: { detail: 'Cliente bloqueado' } })));
    cmp.checkout();
    expect(cmp.feedbackError()).toBeTrue();
    expect(cmp.feedback()).toBe('Cliente bloqueado');

    // Erro 500 no checkout cai para outbox offline
    apiSpy.checkoutVenda.and.returnValue(throwError(() => ({ status: 500 })));
    cmp.checkout();
    await new Promise((r) => setTimeout(r, 20));
    expect(cmp.cart.length).toBe(0);

    // Erro ao salvar orcamento dispara toast.danger
    cmp.addToCart(sampleProducts[0], 1);
    quotesApiSpy.create.and.returnValue(throwError(() => ({ status: 422, error: { detail: 'Desconto excedido' } })));
    cmp.saveAsQuote();
    expect(cmp.feedbackError()).toBeTrue();

    // Limpar rascunho + checkout online bem-sucedido
    await cmp.confirmClearDraft();
    expect(cmp.cart.length).toBe(0);

    cmp.addToCart(sampleProducts[0], 1);
    apiSpy.checkoutVenda.and.returnValue(of({ idVenda: 501, numeroVenda: 'V-501' }));
    await cmp.confirmAndCheckout();
    expect(apiSpy.checkoutVenda).toHaveBeenCalled();
  });

  it('aplica acoes 1-clique, ajuste por item, inclui frete no modal de confirmacao e classifica 3 fluxos logisticos no PDV', async () => {
    const dialogSpy = jasmine.createSpy('confirm').and.resolveTo(true);
    TestBed.overrideProvider(DialogService, {
      useValue: { confirm: dialogSpy, prompt: () => Promise.resolve('2.5'), active: signal(null) }
    });
    Object.assign(apiSpy, {
      classificarModalidade: jasmine.createSpy('classificarModalidade').and.returnValue(
        of({
          modalidadeDominante: 'RETIRADA_EXPEDICAO',
          pedidoHibrido: false,
          pesoTotalKg: 45,
          volumeTotalM3: 0.4,
          itens: [
            {
              produtoId: 10,
              descricao: 'Mouse Gamer RGB',
              quantidade: 2,
              modalidadeSugerida: 'RETIRADA_EXPEDICAO',
              modalidadesPermitidas: ['RETIRADA_EXPEDICAO', 'ENTREGA_DOMICILIO'],
              motivo: 'Excede limite balcao',
              pesoTotalKg: 45,
              volumeTotalM3: 0.4,
              saldoVendavel: 15,
              exigeExpedicao: true,
              disponivelAreaVenda: false
            }
          ]
        })
      ),
      consultarDisponibilidadeLogistica: jasmine.createSpy('consultarDisponibilidadeLogistica').and.returnValue(
        of([
          {
            dataEntrega: '2026-12-10',
            janelaId: 1,
            janelaCodigo: 'MANHA',
            janelaNome: 'Manha',
            horaInicio: '08:00',
            horaFim: '12:00',
            modalidade: 'ENTREGA_DOMICILIO',
            regiaoId: 1,
            capacidadePedidos: 10,
            pedidosAlocados: 2,
            vagasRestantes: 8,
            capacidadePesoKg: 2000,
            pesoAlocadoKg: 500,
            capacidadeVolumeM3: 10,
            volumeAlocadoM3: 2,
            bloqueado: false,
            motivoBloqueio: null
          }
        ])
      )
    });

    const fixture = TestBed.createComponent(PointOfSalePage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.addToCart(sampleProducts[0], 2);
    expect(cmp.classificacaoGlobal()?.modalidadeDominante).toBe('RETIRADA_EXPEDICAO');

    cmp.applyGlobalModalidade('ENTREGA_DOMICILIO');
    expect(cmp.requiresDeliveryDetails()).toBeTrue();
    expect(cmp.availableWindows().length).toBe(1);
    expect(cmp.availableWindows()[0].vagasRestantes).toBe(8);

    cmp.valorFrete = 30;
    await cmp.confirmAndCheckout();
    expect(dialogSpy).toHaveBeenCalledWith(
      jasmine.objectContaining({
        message: jasmine.stringMatching(/230,00.*frete.*30,00/)
      })
    );

    cmp.addToCart(sampleProducts[0], 1);
    cmp.onItemModalidadeChange(cmp.cart[0], 'RETIRADA_EXPEDICAO');
    expect(cmp.tipoEntrega).toBe('RETIRADA_EXPEDICAO');
    expect(cmp.modalidadeLabel('ENTREGA_DOMICILIO')).toBe('Entrega Domicílio');
    expect(cmp.roundMoneyValue(10.125)).toBe(10.13);
  });
});
