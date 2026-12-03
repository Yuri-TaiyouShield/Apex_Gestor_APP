import { TestBed } from '@angular/core/testing';
import { addIcons } from 'ionicons';
import { businessOutline, checkmarkCircleOutline, syncOutline, warningOutline } from 'ionicons/icons';
import { of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { CaixaOperacaoConferencia, CaixaSessao, FormaPagamento, Venda } from '../core/models';
import { SessionService } from '../core/session.service';
import { ToastService } from '../core/ui/toast.service';
import { CashierPage } from './cashier.page';

describe('CashierPage', () => {
  let apiSpy: jasmine.SpyObj<ApexApiService>;
  let session: SessionService;

  const sampleOp: CaixaOperacaoConferencia = {
    idCaixaOperacao: 1,
    empresaId: 1,
    filialId: 1,
    filialCnpj: '11222333000181',
    status: 'ABERTA',
    abertoPor: 'gerente1',
    abertoEm: '2026-11-26T08:00:00',
    quantidadeCaixasAbertos: 1,
    quantidadeCaixasFechados: 0,
    totalEsperadoDinheiro: 100,
    totalEsperadoPix: 50,
    totalEsperadoCartao: 0,
    totalEsperadoOutros: 0,
    sessoes: []
  };

  const sampleSessao: CaixaSessao = {
    idCaixaSessao: 9,
    operadorLogin: 'caixa1',
    status: 'ABERTO',
    saldoInicial: 100,
    totalVendas: 0,
    totalSuprimentos: 0,
    totalSangrias: 0,
    saldoAtual: 100,
    abertoEm: '2026-11-26T08:05:00',
    movimentacoes: [],
    resumoPagamentos: []
  };

  const sampleMethods: FormaPagamento[] = [
    { idFormaPagamento: 1, nome: 'Dinheiro', status: 1, aceitaTroco: true, modalidadePadrao: 'DINHEIRO' },
    { idFormaPagamento: 2, nome: 'PIX', status: 1, aceitaTroco: false, modalidadePadrao: 'PIX' },
    { idFormaPagamento: 3, nome: 'Cartão Crédito', status: 1, aceitaTroco: false, permiteParcelamento: true, modalidadePadrao: 'CARTAO_CREDITO' }
  ];

  const sampleSale: Venda = {
    idVenda: 40,
    numeroVenda: 'V-040',
    clienteId: 1,
    clienteNome: 'Yuri',
    usuarioId: 5,
    usuarioNome: 'Vendedor',
    status: 'AGUARDANDO_CAIXA',
    valorTotal: 500,
    desconto: 0,
    observacaoEntrega: 'Entregar na portaria',
    empresaId: 1,
    filialId: 1,
    dataVenda: '2026-11-26T10:00:00',
    itens: [],
    pagamentos: []
  };

  beforeEach(() => {
    localStorage.clear();
    addIcons({
      'business-outline': businessOutline,
      'checkmark-circle-outline': checkmarkCircleOutline,
      'sync-outline': syncOutline,
      'warning-outline': warningOutline
    });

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
    apiSpy.operacaoCaixaAtual.and.returnValue(of(sampleOp));
    apiSpy.currentCashier.and.returnValue(of(sampleSessao));
    apiSpy.sessoesCaixaAbertas.and.returnValue(of([sampleSessao]));
    apiSpy.listarTerminaisCaixa.and.returnValue(of([]));
    apiSpy.pendingCashierSales.and.returnValue(of([sampleSale]));
    apiSpy.paymentMethods.and.returnValue(of(sampleMethods));
    apiSpy.cashierHistory.and.returnValue(of([sampleSessao]));
    apiSpy.cashierCredits.and.returnValue(of([]));
    apiSpy.receiveCashierSale.and.returnValue(of({ ...sampleSale, status: 'FINALIZADA' }));

    TestBed.configureTestingModule({
      imports: [CashierPage],
      providers: [
        { provide: ApexApiService, useValue: apiSpy },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
    session = TestBed.inject(SessionService);
  });

  it('oculta fechamento de caixa para ROLE_CAIXA e calcula split e pagamento parcial', () => {
    session.setRoles(['ROLE_CAIXA']);
    const fixture = TestBed.createComponent(CashierPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.canManageCashier()).toBeFalse();
    expect(cmp.sessConfDinheiro).toBeNull();

    cmp.selectSale(sampleSale);
    expect(cmp.paymentLines.length).toBe(1);
    cmp.paymentLines[0].formaPagamentoId = 2; // PIX
    cmp.paymentLines[0].valor = 200;
    cmp.addPaymentLine();
    cmp.paymentLines[1].formaPagamentoId = 3; // Credito
    cmp.paymentLines[1].valor = 150;

    expect(cmp.distributedTotal()).toBe(350);
    expect(cmp.remainingToPay()).toBe(150);
    expect(cmp.canConfirmReceipt()).toBeFalse();

    cmp.permitirSaldoPendente = true;
    expect(cmp.canConfirmReceipt()).toBeTrue();

    // Excesso nao em dinheiro deve bloquear confirmacao
    cmp.paymentLines[1].valor = 400;
    expect(cmp.hasInvalidExcess()).toBeTrue();
    expect(cmp.canConfirmReceipt()).toBeFalse();
  });
});
