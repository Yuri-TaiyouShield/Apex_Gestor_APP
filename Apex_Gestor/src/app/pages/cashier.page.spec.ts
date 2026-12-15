import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  alertCircleOutline,
  businessOutline,
  cashOutline,
  checkmarkCircleOutline,
  closeOutline,
  cloudOfflineOutline,
  eyeOutline,
  receiptOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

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
      'close-outline': closeOutline,
      'eye-outline': eyeOutline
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
      'receiveCashierSale',
      'abrirOperacaoCaixaFilial',
      'criarTerminalCaixa',
      'openCashier',
      'fecharOperacaoCaixaFilial',
      'cashierSupply',
      'cashierWithdraw',
      'closeCashier',
      'rejectCashierSale'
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
    apiSpy.abrirOperacaoCaixaFilial.and.returnValue(of({
      idCaixaOperacao: 10,
      status: 'ABERTA',
      quantidadeCaixasAbertos: 1,
      quantidadeCaixasFechados: 0,
      totalEsperadoDinheiro: 100,
      totalEsperadoPix: 0,
      totalEsperadoCartao: 0,
      totalEsperadoOutros: 0
    }) as never);
    apiSpy.criarTerminalCaixa.and.returnValue(of({ idCaixaTerminal: 2, codigo: 'CX-02', nome: 'Caixa 2' }) as never);
    apiSpy.openCashier.and.returnValue(of({
      idCaixaSessao: 5,
      operadorLogin: 'caixa1',
      terminalCodigo: 'CX-02',
      saldoInicial: 50,
      saldoAtual: 50,
      totalSuprimentos: 0,
      totalSangrias: 0,
      status: 'ABERTA'
    }) as never);
    apiSpy.fecharOperacaoCaixaFilial.and.returnValue(of({ idCaixaOperacao: 10, status: 'FECHADA' }) as never);
    apiSpy.cashierSupply.and.returnValue(of({ idCaixaSessao: 5, saldoAtual: 75 }) as never);
    apiSpy.cashierWithdraw.and.returnValue(of({ idCaixaSessao: 5, saldoAtual: 55 }) as never);
    apiSpy.closeCashier.and.returnValue(of({ idCaixaSessao: 5, diferencaFechamento: 0, status: 'FECHADA' }) as never);
    apiSpy.rejectCashierSale.and.returnValue(of({ ...sampleSale, status: 'CANCELADA' }));

    TestBed.configureTestingModule({
      imports: [CashierPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { queryParamMap: of(convertToParamMap({ vendaId: '88' })) } },
        { provide: ApexApiService, useValue: apiSpy },
        { provide: LocalStoreService, useValue: memoryAdapter },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true), prompt: () => Promise.resolve('motivo'), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
  });

  it('auto-seleciona venda via queryParam vendaId, suporta split F7 e recebimento offline em dinheiro', async () => {
    const fixture = TestBed.createComponent(CashierPage);
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 10));
    const cmp = fixture.componentInstance;

    expect(cmp.selectedSale()?.idVenda).toBe(88);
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

  it('exibe banner de erro e usa cache local de formas de pagamento quando API falha', async () => {
    const first = TestBed.createComponent(CashierPage);
    first.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 15));
    first.destroy();

    apiSpy.paymentMethods.and.returnValue(throwError(() => ({ status: 0 })));
    apiSpy.pendingCashierSales.and.returnValue(throwError(() => ({ status: 0 })));

    const second = TestBed.createComponent(CashierPage);
    second.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 25));

    expect(second.componentInstance.paymentMethods().length).toBe(2);
    expect(second.componentInstance.loadError()).toContain('Tentar novamente');
  });

  it('cobre abertura/fechamento de operacao da filial, terminais, sessao, suprimento e sangria', async () => {
    const session = TestBed.inject(SessionService);
    session.setRoles(['ROLE_DONO']);
    apiSpy.operacaoCaixaAtual.and.returnValue(of({
      idCaixaOperacao: 10,
      status: 'ABERTA',
      quantidadeCaixasAbertos: 1,
      quantidadeCaixasFechados: 0,
      totalEsperadoDinheiro: 100,
      totalEsperadoPix: 50,
      totalEsperadoCartao: 80,
      totalEsperadoOutros: 0
    } as never));
    apiSpy.currentCashier.and.returnValue(of({
      idCaixaSessao: 5,
      operadorLogin: 'caixa1',
      terminalCodigo: 'CX-02',
      saldoInicial: 50,
      saldoAtual: 120,
      totalSuprimentos: 20,
      totalSangrias: 0,
      status: 'ABERTA'
    } as never));
    apiSpy.listarTerminaisCaixa.and.returnValue(of([{ idCaixaTerminal: 2, codigo: 'CX-02', nome: 'Caixa 2' } as never]));

    const fixture = TestBed.createComponent(CashierPage);
    fixture.detectChanges();
    await new Promise((r) => setTimeout(r, 15));
    const cmp = fixture.componentInstance;

    cmp.opOpeningObs = 'Turno manha';
    cmp.openFilialOperation();
    expect(apiSpy.abrirOperacaoCaixaFilial).toHaveBeenCalledWith('Turno manha');

    cmp.criarTerminal();
    expect(cmp.feedbackError()).toBeTrue();

    cmp.newTerminalCodigo = 'CX-03';
    cmp.newTerminalNome = 'Caixa 3';
    cmp.criarTerminal();
    expect(apiSpy.criarTerminalCaixa).toHaveBeenCalledWith({ codigo: 'CX-03', nome: 'Caixa 3' });

    cmp.openingAmount = 100;
    cmp.operadorLoginForOpen = 'op3';
    cmp.openRegister();
    expect(apiSpy.openCashier).toHaveBeenCalled();

    cmp.movementAmount = 25;
    cmp.movementObs = 'Troco';
    cmp.supply();
    expect(apiSpy.cashierSupply).toHaveBeenCalledWith(5, 25, 'Troco');

    cmp.movementAmount = 10;
    cmp.withdraw();
    expect(apiSpy.cashierWithdraw).toHaveBeenCalledWith(5, 10, undefined);

    // Fechamento de sessao exige os 4 campos
    cmp.sessConferenciaConfirmada = true;
    cmp.closeRegister();
    expect(cmp.feedbackError()).toBeTrue();

    cmp.sessConfDinheiro = 120;
    cmp.sessConfPix = 50;
    cmp.sessConfCartao = 80;
    cmp.sessConfOutros = 0;
    cmp.closeRegister();
    expect(apiSpy.closeCashier).toHaveBeenCalled();

    // Fechamento de operacao da filial exige os 4 campos
    cmp.opConferenciaConfirmada = true;
    cmp.closeFilialOperation();
    expect(cmp.feedbackError()).toBeTrue();

    cmp.opConfDinheiro = 120;
    cmp.opConfPix = 50;
    cmp.opConfCartao = 80;
    cmp.opConfOutros = 0;
    cmp.closeFilialOperation();
    expect(apiSpy.fecharOperacaoCaixaFilial).toHaveBeenCalled();
  });

  it('cobre recebimento online, validacao de excesso/troco, saldo pendente, recusa, preview e atalhos', async () => {
    apiSpy.cashierCredits.and.returnValue(of([{ idCredito: 4, saldo: 30 } as never]));

    const fixture = TestBed.createComponent(CashierPage);
    fixture.detectChanges();
    await new Promise((r) => setTimeout(r, 15));
    const cmp = fixture.componentInstance;

    expect(cmp.availableCreditTotal()).toBe(30);

    // Excesso em PIX e invalido, mas em Dinheiro e permitido (troco)
    cmp.paymentLines[0].formaPagamentoId = 2; // PIX
    cmp.paymentLines[0].valor = 150;
    expect(cmp.hasInvalidExcess()).toBeTrue();
    expect(cmp.canConfirmReceipt()).toBeFalse();

    cmp.paymentLines[0].formaPagamentoId = 1; // Dinheiro
    expect(cmp.hasInvalidExcess()).toBeFalse();
    expect(cmp.excessAmount()).toBe(30);

    // Restante sem permitirSaldoPendente e invalido; com flag e valido
    cmp.paymentLines[0].valor = 80;
    expect(cmp.remainingToPay()).toBe(40);
    expect(cmp.canConfirmReceipt()).toBeFalse();
    cmp.permitirSaldoPendente = true;
    expect(cmp.canConfirmReceipt()).toBeTrue();

    cmp.addPaymentLine();
    cmp.fillRemainingOnLastLine();
    expect(cmp.remainingToPay()).toBe(0);

    cmp.paymentLines[1].creditoId = 4;
    cmp.onPaymentMethodChanged(cmp.paymentLines[1]);
    expect(cmp.paymentLines[1].creditoId).toBeUndefined();

    // Preview
    cmp.openSalePrintPreview(sampleSale);

    // Online confirmAndPay via F8
    await cmp.confirmAndPay();
    expect(apiSpy.receiveCashierSale).toHaveBeenCalled();

    // Error branch on receiveCashierSale
    cmp.selectSale(sampleSale);
    apiSpy.receiveCashierSale.and.returnValue(throwError(() => ({ error: { detail: 'Caixa fechado' } })));
    cmp.confirmPayment();
    expect(cmp.feedback()).toBe('Caixa fechado');

    // Reject sale: empty reason & valid reason
    cmp.rejectSale();
    expect(cmp.feedbackError()).toBeTrue();
    cmp.rejectReason = 'Cliente desistiu';
    cmp.rejectSale();
    expect(apiSpy.rejectCashierSale).toHaveBeenCalledWith(88, 'Cliente desistiu');

    // Shortcuts F1, F9, F10, Escape, apex-filial-changed
    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'F1' }));
    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'Escape' }));
    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'F9' }));
    cmp.handleShortcut(new KeyboardEvent('keydown', { key: 'F10' }));
    window.dispatchEvent(new Event('apex-filial-changed'));

    expect(cmp.deliveryBadgeLabel('ENTREGA_DOMICILIO')).toBe('Entrega Domicílio');
    expect(cmp.deliveryBadgeLabel('RETIRADA_EXPEDICAO')).toBe('Retira Expedição');
    expect(cmp.deliveryBadgeLabel(undefined)).toBe('No Ato');
    cmp.goToScheduleOrder(88);
  });
});
