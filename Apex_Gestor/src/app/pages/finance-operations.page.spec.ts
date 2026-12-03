import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { CaixaSessao, ContaPagar, ContaReceber, FormaPagamento } from '../core/models';
import { FinanceOperationsPage } from './finance-operations.page';

describe('FinanceOperationsPage', () => {
  let fixture: ComponentFixture<FinanceOperationsPage>;
  let component: FinanceOperationsPage;
  let apiSpy: jasmine.SpyObj<ApexApiService>;

  const mockReceivable: ContaReceber[] = [
    {
      idContaReceber: 1,
      empresaId: 1,
      filialId: 1,
      clienteId: 10,
      clienteNome: 'Cliente Teste',
      vendaId: 100,
      numeroVenda: 'V-100',
      valorBruto: 500,
      desconto: 0,
      valorLiquido: 500,
      valorPago: 100,
      saldo: 400,
      vencimento: '2026-11-30',
      formaPagamentoNome: 'PIX',
      status: 'ABERTO'
    }
  ];

  const mockPayable: ContaPagar[] = [
    {
      idContaPagar: 2,
      empresaId: 1,
      filialId: 1,
      fornecedorNome: 'Fornecedor Alpha',
      categoriaNome: 'Energia',
      descricao: 'Conta de luz',
      valor: 250,
      vencimento: '2026-11-28',
      formaPagamentoPrevistaNome: 'Boleto',
      status: 'VENCIDO'
    },
    {
      idContaPagar: 3,
      empresaId: 1,
      filialId: 1,
      fornecedorNome: 'Fornecedor Beta',
      categoriaNome: 'Internet',
      descricao: 'Link dedicado',
      valor: 150,
      vencimento: '2026-11-20',
      formaPagamentoPrevistaNome: 'PIX',
      status: 'PAGO'
    }
  ];

  const mockCashiers: CaixaSessao[] = [
    {
      idCaixaSessao: 5,
      empresaId: 1,
      filialId: 1,
      operadorLogin: 'caixa1',
      abertoEm: '2026-11-25T08:00:00',
      fechadoEm: '2026-11-25T18:00:00',
      saldoAtual: 1200,
      saldoFinal: 1200,
      saldoInformado: 1200,
      diferencaFechamento: 0,
      totalVendas: 1200,
      totalSuprimentos: 0,
      totalSangrias: 0,
      status: 'FECHADO',
      resumoPagamentos: [],
      movimentacoes: []
    } as unknown as CaixaSessao
  ];

  const mockPaymentMethods: FormaPagamento[] = [
    { idFormaPagamento: 1, nome: 'PIX' } as FormaPagamento
  ];

  beforeEach(async () => {
    apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'accountsReceivable',
      'accountsPayable',
      'cashierHistory',
      'list',
      'paymentMethods',
      'createAccountPayable'
    ]);

    apiSpy.accountsReceivable.and.returnValue(of(mockReceivable));
    apiSpy.accountsPayable.and.returnValue(of(mockPayable));
    apiSpy.cashierHistory.and.returnValue(of(mockCashiers));
    apiSpy.list.and.returnValue(of([]));
    apiSpy.paymentMethods.and.returnValue(of(mockPaymentMethods));

    await TestBed.configureTestingModule({
      imports: [FinanceOperationsPage],
      providers: [{ provide: ApexApiService, useValue: apiSpy }]
    }).compileComponents();

    fixture = TestBed.createComponent(FinanceOperationsPage);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('deve criar o componente e carregar os dados iniciais', () => {
    expect(component).toBeTruthy();
    expect(component.receivable().length).toBe(1);
    expect(component.payable().length).toBe(2);
    expect(component.cashiers().length).toBe(1);
    expect(component.receivableOpen()).toBe(400);
    expect(component.payableOpen()).toBe(250);
    expect(component.closedCashiers()).toBe(1);
  });

  it('deve alternar entre as abas receber, pagar e caixas', () => {
    expect(component.tab()).toBe('receber');
    expect(fixture.nativeElement.textContent).toContain('Cliente Teste');

    component.tab.set('pagar');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Fornecedor Alpha');

    component.tab.set('caixas');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Caixa #5');
  });

  it('deve mapear corretamente as classes em statusPillClass()', () => {
    expect(component.statusPillClass('PAGO')).toBe('status-pill active');
    expect(component.statusPillClass('RECEBIDO')).toBe('status-pill active');
    expect(component.statusPillClass('QUITADO')).toBe('status-pill active');
    expect(component.statusPillClass('CANCELADO')).toBe('status-pill danger');
    expect(component.statusPillClass('VENCIDO')).toBe('status-pill danger');
    expect(component.statusPillClass('ATRASADO')).toBe('status-pill danger');
    expect(component.statusPillClass('ABERTO')).toBe('status-pill warning');
    expect(component.statusPillClass('PARCIAL')).toBe('status-pill warning');
    expect(component.statusPillClass(undefined)).toBe('status-pill warning');
  });
});
