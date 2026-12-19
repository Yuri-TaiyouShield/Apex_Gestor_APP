import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { ApiTransportService } from './api-transport.service';
import { CashierApiService } from './cashier-api.service';

describe('CashierApiService', () => {
  let service: CashierApiService;
  let httpMock: HttpTestingController;
  let transport: ApiTransportService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => `http://localhost:8080${p}` } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(true) } },
        ApiTransportService,
        CashierApiService
      ]
    });
    service = TestBed.inject(CashierApiService);
    httpMock = TestBed.inject(HttpTestingController);
    transport = TestBed.inject(ApiTransportService);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('handles currentCashier and operacaoCaixaAtual 200, 204, 404, and 500 responses', () => {
    let currentRes: unknown;
    service.currentCashier().subscribe((r) => (currentRes = r));
    httpMock.expectOne('http://localhost:8080/api/caixa/atual').flush(null, { status: 204, statusText: 'No Content' });
    expect(currentRes).toBeNull();

    service.currentCashier().subscribe((r) => (currentRes = r));
    httpMock.expectOne('http://localhost:8080/api/caixa/atual').flush(null, { status: 404, statusText: 'Not Found' });
    expect(currentRes).toBeNull();

    let currentErr: unknown;
    service.currentCashier().subscribe({ error: (e) => (currentErr = e) });
    httpMock.expectOne('http://localhost:8080/api/caixa/atual').flush('fail', { status: 500, statusText: 'Server Error' });
    expect(currentErr).toBeDefined();

    let opRes: unknown;
    service.operacaoCaixaAtual().subscribe((r) => (opRes = r));
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/atual').flush({ idCaixaOperacao: 1, status: 'ABERTA' });
    expect((opRes as { idCaixaOperacao: number }).idCaixaOperacao).toBe(1);

    service.operacaoCaixaAtual().subscribe((r) => (opRes = r));
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/atual').flush(null, { status: 204, statusText: 'No Content' });
    expect(opRes).toBeNull();

    service.operacaoCaixaAtual().subscribe((r) => (opRes = r));
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/atual').flush(null, { status: 404, statusText: 'Not Found' });
    expect(opRes).toBeNull();

    let opErr: unknown;
    service.operacaoCaixaAtual().subscribe({ error: (e) => (opErr = e) });
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/atual').flush('err', { status: 500, statusText: 'Error' });
    expect(opErr).toBeDefined();
  });

  it('covers filial operations, terminals, session lifecycle, sales receipt, credits, history, and rejection', () => {
    const invSpy = spyOn(transport, 'invalidate').and.callThrough();
    const invSalesSpy = spyOn(transport, 'invalidateOperationalSaleData').and.callThrough();

    service.openCashier(100).subscribe();
    const rOpen1 = httpMock.expectOne('http://localhost:8080/api/caixa/abrir');
    expect(rOpen1.request.body).toEqual({ valor: 100, observacao: 'Abertura de caixa pelo Apex Gestor' });
    rOpen1.flush({ idCaixaSessao: 1 });

    service.openCashier({ valorTrocoInicial: 50, terminalId: 2, operadorLogin: 'op1', observacao: 'Turno 1' }).subscribe();
    const rOpen2 = httpMock.expectOne('http://localhost:8080/api/caixa/abrir');
    expect(rOpen2.request.body.terminalId).toBe(2);
    rOpen2.flush({ idCaixaSessao: 2 });

    service.abrirOperacaoCaixaFilial('Turno manha').subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/abrir').flush({ idCaixaOperacao: 10 });

    service.abrirOperacaoCaixaFilial().subscribe();
    const rOpEmpty = httpMock.expectOne('http://localhost:8080/api/caixa/operacao/abrir');
    expect(rOpEmpty.request.body).toEqual({});
    rOpEmpty.flush({ idCaixaOperacao: 11 });

    service.conferenciaOperacaoCaixa(10).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/10/conferencia').flush({ idCaixaOperacao: 10 });

    service.fecharOperacaoCaixaFilial(10, {
      totalConferidoDinheiro: 100,
      totalConferidoPix: 50,
      totalConferidoCartao: 200,
      totalConferidoOutros: 0,
      conferenciaConfirmada: true
    }).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/operacao/10/fechar').flush({ idCaixaOperacao: 10, status: 'FECHADA' });

    service.listarTerminaisCaixa().subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/terminais').flush([]);

    service.criarTerminalCaixa({ codigo: 'CX-1', nome: 'Caixa 1' }).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/terminais').flush({ idCaixaTerminal: 1 });

    service.sessoesCaixaAbertas().subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/sessoes-abertas').flush([]);

    service.cashierSupply(1, 50).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/1/suprimento').flush({ idCaixaSessao: 1 });

    service.cashierWithdraw(1, 20).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/1/sangria').flush({ idCaixaSessao: 1 });

    service.closeCashier(1, 130).subscribe();
    const rClose1 = httpMock.expectOne('http://localhost:8080/api/caixa/1/fechar');
    expect(rClose1.request.body).toEqual({ valor: 130 });
    rClose1.flush({ idCaixaSessao: 1 });

    service.closeCashier(1).subscribe();
    const rClose2 = httpMock.expectOne('http://localhost:8080/api/caixa/1/fechar');
    expect(rClose2.request.body).toEqual({});
    rClose2.flush({ idCaixaSessao: 1 });

    service.pendingCashierSales().subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/vendas-pendentes').flush([]);

    service.receiveCashierSale(99, [{ formaPagamentoId: 1, valor: 100 }], 'idem-99').subscribe();
    const rRec1 = httpMock.expectOne('http://localhost:8080/api/caixa/vendas/99/receber');
    expect(rRec1.request.body).toEqual({ pagamentos: [{ formaPagamentoId: 1, valor: 100 }] });
    rRec1.flush({ idVenda: 99, status: 'FINALIZADA' });

    service.receiveCashierSale(100, { pagamentos: [{ formaPagamentoId: 1, valor: 50 }], permitirSaldoPendente: true }).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/vendas/100/receber').flush({ idVenda: 100, status: 'EM_PAGAMENTO' });

    service.cashierCredits(7).subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/clientes/7/creditos').flush([]);

    service.cashierHistory().subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/historico').flush([]);

    service.rejectCashierSale(99, 'Cliente desistiu').subscribe();
    httpMock.expectOne('http://localhost:8080/api/caixa/vendas/99/recusar').flush({ idVenda: 99, status: 'CANCELADA' });

    expect(invSpy).toHaveBeenCalledWith('/api/caixa');
    expect(invSalesSpy).toHaveBeenCalledTimes(3);
  });
});
