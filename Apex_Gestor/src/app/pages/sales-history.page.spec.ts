import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { closeOutline, downloadOutline, eyeOutline, receiptOutline, warningOutline } from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
import { AuthService } from '../core/auth.service';
import { Venda } from '../core/models';
import { CommercialDocumentPrintService } from '../core/printing/commercial-document-print.service';
import { SessionService } from '../core/session.service';
import { DialogService } from '../core/ui/dialog.service';
import { ToastService } from '../core/ui/toast.service';
import { SalesHistoryPage } from './sales-history.page';

describe('SalesHistoryPage', () => {
  beforeAll(() => {
    addIcons({
      'close-outline': closeOutline,
      'download-outline': downloadOutline,
      'eye-outline': eyeOutline,
      'receipt-outline': receiptOutline,
      'warning-outline': warningOutline
    });
  });

  it('reimprime comprovante ESC/POS e abre preview unificado da venda selecionada', async () => {
    const sale: Venda = {
      idVenda: 301,
      numeroVenda: 'V-1-00000301',
      clienteId: 1,
      clienteNome: 'Maria Silva',
      usuarioId: 2,
      usuarioNome: 'Caixa 1',
      status: 'FINALIZADA',
      valorBruto: 100,
      valorTotal: 95,
      desconto: 5,
      empresaId: 1,
      filialId: 1,
      dataVenda: '2026-12-04T01:00:00',
      itens: [{ produtoId: 1, descricao: 'Cafe Especial', quantidade: 1, precoUnitario: 100, precoTotal: 95 }],
      pagamentos: [{ formaPagamentoId: 1, nome: 'Dinheiro', valorPago: 95, numeroParcelas: 1 }]
    };

    const apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'salesHistory',
      'listarAgendamentosPorVenda'
    ]);
    apiSpy.salesHistory.and.returnValue(of([sale]));
    apiSpy.listarAgendamentosPorVenda.and.returnValue(
      of([
        {
          id: 901,
          codigoAgendamento: 'AG-901',
          vendaId: 301,
          clienteId: 1,
          modalidade: 'RETIRADA_EXPEDICAO',
          status: 'PRONTO_RETIRADA',
          dataAgendada: '2026-12-05',
          janelaNome: 'Manha',
          itens: [{ produtoId: 1, descricaoProduto: 'Cafe Especial', quantidadeSolicitada: 1 }]
        }
      ])
    );

    TestBed.configureTestingModule({
      imports: [SalesHistoryPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: { prompt: () => Promise.resolve(null), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });

    const fixture = TestBed.createComponent(SalesHistoryPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.select(sale);
    fixture.detectChanges();
    expect(cmp.saleSchedules().length).toBe(1);
    expect(cmp.scheduleStatusLabel('PRONTO_RETIRADA')).toBe('Pronto p/ Retirada');
    await cmp.reprintSaleReceipt(sale);

    expect(cmp.receiptPreview()).toContain('REIMPRESSAO V-1-00000301');
    expect(cmp.receiptPreview()).toContain('Cafe Especial');

    const printService = TestBed.inject(CommercialDocumentPrintService);
    cmp.openSalePrintPreview(sale);
    expect(printService.effectiveDocument()?.isSegundaVia).toBeTrue();
    expect(printService.effectiveDocument()?.documentNumber).toBe('V-1-00000301');
    printService.closePreview();
  });

  it('cobre erro de consulta, download PDF, edicao de observacoes e devolucao/troca', async () => {
    const sale: Venda = {
      idVenda: 302,
      numeroVenda: 'V-1-00000302',
      clienteId: 1,
      clienteNome: 'Joao Pedro',
      usuarioId: 2,
      usuarioNome: 'Caixa 1',
      status: 'FINALIZADA',
      valorBruto: 200,
      valorTotal: 200,
      desconto: 0,
      empresaId: 1,
      filialId: 1,
      dataVenda: '2026-12-04T01:00:00',
      itens: [{ produtoId: 10, descricao: 'Teclado', quantidade: 2, precoUnitario: 100, precoTotal: 200 }],
      pagamentos: []
    };

    const apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', [
      'salesHistory',
      'updateVendaObservacoes',
      'returnSale'
    ]);
    apiSpy.salesHistory.and.returnValue(of([sale]));
    apiSpy.updateVendaObservacoes.and.returnValue(of({ ...sale, observacao: 'Atualizada' }));
    apiSpy.returnSale.and.returnValue(of({ ok: true } as never));

    const promptSpy = jasmine.createSpy('prompt');
    const toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger']);

    TestBed.configureTestingModule({
      imports: [SalesHistoryPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApexApiService, useValue: apiSpy },
        { provide: DialogService, useValue: { prompt: promptSpy, active: signal(null) } },
        { provide: ToastService, useValue: toastSpy },
        { provide: AuthService, useValue: { user: () => ({ usuarioId: 1 }) } },
        SessionService
      ]
    });

    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
    const printService = TestBed.inject(CommercialDocumentPrintService);
    const pdfSpy = spyOn(printService, 'downloadPdf').and.returnValue(of(new Blob(['%PDF'])));

    const fixture = TestBed.createComponent(SalesHistoryPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.canReturn()).toBeTrue();
    cmp.select(sale);

    // Download PDF sucesso e erro
    cmp.downloadSalePdf(sale);
    expect(toastSpy.success).toHaveBeenCalledWith('Comprovante PDF baixado.');

    pdfSpy.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'PDF falhou' } })));
    cmp.downloadSalePdf(sale);
    expect(toastSpy.danger).toHaveBeenCalled();

    // Save observations sucesso e erro
    cmp.editObservacao = 'Atualizada';
    cmp.saveObservations(sale);
    expect(cmp.selected()?.observacao).toBe('Atualizada');

    apiSpy.updateVendaObservacoes.and.returnValue(throwError(() => ({ error: { detail: 'Erro ao salvar obs' } })));
    cmp.saveObservations(sale);
    expect(cmp.error()).toBeTrue();

    // Devolucao sem motivo
    promptSpy.and.resolveTo(null);
    await cmp.operateReturn(sale, 'TOTAL');
    expect(cmp.message()).toBe('Motivo obrigatório.');

    // Devolucao TOTAL
    promptSpy.and.resolveTo('Produto com defeito');
    await cmp.operateReturn(sale, 'TOTAL');
    expect(apiSpy.returnSale).toHaveBeenCalledWith(302, {
      tipo: 'TOTAL',
      motivo: 'Produto com defeito',
      itens: [{ produtoOriginalId: 10, quantidade: 2 }]
    });

    // TROCA com prompts sequenciais
    promptSpy.and.returnValues('Trocar tamanho', '10', '1', '22');
    await cmp.operateReturn(sale, 'TROCA');
    expect(apiSpy.returnSale).toHaveBeenCalledWith(302, {
      tipo: 'TROCA',
      motivo: 'Trocar tamanho',
      itens: [{ produtoOriginalId: 10, produtoNovoId: 22, quantidade: 1 }]
    });

    // Erro em operateReturn e em load()
    apiSpy.returnSale.and.returnValue(throwError(() => ({ error: { detail: 'Erro na devolucao' } })));
    promptSpy.and.resolveTo('Motivo');
    await cmp.operateReturn(sale, 'TOTAL');
    expect(cmp.error()).toBeTrue();

    apiSpy.salesHistory.and.returnValue(throwError(() => ({ error: { detail: 'Falha de rede' } })));
    cmp.ionViewWillEnter();
    expect(cmp.error()).toBeTrue();
    expect(cmp.message()).toBe('Falha de rede');

    expect(cmp.deliveryBadgeLabel('ENTREGA_DOMICILIO')).toBe('Entrega Domicílio');
    cmp.goToScheduleOrder(302);
  });
});
