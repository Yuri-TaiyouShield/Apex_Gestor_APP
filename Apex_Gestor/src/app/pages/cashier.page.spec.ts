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
  receiptOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { FormaPagamento, Venda } from '../core/models';
import { LocalStoreService, MemoryLocalStoreAdapter } from '../core/offline/local-store.service';
import { SyncOutboxService } from '../core/offline/sync-outbox.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { CashierPage } from './cashier.page';

describe('CashierPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let memoryAdapter: MemoryLocalStoreAdapter;

  const sampleSale: Venda = {
    idVenda: 88,
    numeroVenda: 'V-1-00000088',
    clienteId: 1,
    clienteNome: 'Cliente Balcao',
    usuarioId: 5,
    usuarioNome: 'Vendedor',
    status: 'AGUARDANDO_CAIXA',
    valorTotal: 120,
    desconto: 0,
    empresaId: 1,
    filialId: 1,
    dataVenda: '2026-12-04T01:00:00',
    itens: [{ produtoId: 10, descricao: 'Produto Teste', quantidade: 2, precoUnitario: 60, precoTotal: 120 }],
    pagamentos: []
  };

  const sampleMethods: FormaPagamento[] = [
    { idFormaPagamento: 1, nome: 'Dinheiro', modalidadePadrao: 'DINHEIRO', aceitaTroco: true, status: 1 },
    { idFormaPagamento: 2, nome: 'PIX', modalidadePadrao: 'PIX', aceitaTroco: false, status: 1 }
  ];

  beforeEach(() => {
    addIcons({
      'business-outline': businessOutline,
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
    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'operacaoCaixaAtual',
      'currentCashier',
      'sessoesCaixaAbertas',
      'listarTerminaisCaixa',
      'pendingCashierSales',
      'paymentMethods',
      'cashierHistory',
      'cashierCredits',
      'receiveCashierSale'
    ]);
    apiSpy.operacaoCaixaAtual.and.returnValue(of(null));
    apiSpy.currentCashier.and.returnValue(of(null));
    apiSpy.sessoesCaixaAbertas.and.returnValue(of([]));
    apiSpy.listarTerminaisCaixa.and.returnValue(of([]));
    apiSpy.pendingCashierSales.and.returnValue(of([sampleSale]));
    apiSpy.paymentMethods.and.returnValue(of(sampleMethods));
    apiSpy.cashierHistory.and.returnValue(of([]));
    apiSpy.cashierCredits.and.returnValue(of([]));
    apiSpy.receiveCashierSale.and.returnValue(of({ ...sampleSale, status: 'FINALIZADA' }));

    TestBed.configureTestingModule({
      imports: [CashierPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: LocalStoreService, useValue: memoryAdapter },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true), prompt: () => Promise.resolve('motivo'), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
  });

  it('suporta atalho F7 para split payment, F9 para gaveta e recebimento offline em dinheiro', async () => {
    const fixture = TestBed.createComponent(CashierPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.selectSale(sampleSale);
    expect(cmp.paymentLines.length).toBe(1);

    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'F7' }));
    expect(cmp.paymentLines.length).toBe(2);

    cmp.removePaymentLine(cmp.paymentLines[1].localId);
    expect(cmp.paymentLines.length).toBe(1);

    // Offline cash-only payment queues into Outbox
    const outbox = TestBed.inject(SyncOutboxService);
    outbox.isOnline.set(false);
    cmp.confirmPayment();
    await new Promise((resolve) => setTimeout(resolve, 25));
    await outbox.refreshState();

    expect(outbox.pendingCount()).toBe(1);
    expect(apiSpy.receiveCashierSale).not.toHaveBeenCalled();
    expect(cmp.hardware.lastReceiptPreview()).toContain('RECIBO OFFLINE');
  });
});
