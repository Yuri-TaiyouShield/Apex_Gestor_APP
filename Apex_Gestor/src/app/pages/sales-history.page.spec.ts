import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import { closeOutline, eyeOutline, receiptOutline, warningOutline } from 'ionicons/icons';
import { of } from 'rxjs';

import { ApexApiService } from '../core/apex-api.service';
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

    const apiSpy = jasmine.createSpyObj<ApexApiService>('ApexApiService', ['salesHistory']);
    apiSpy.salesHistory.and.returnValue(of([sale]));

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
    await cmp.reprintSaleReceipt(sale);

    expect(cmp.receiptPreview()).toContain('REIMPRESSAO V-1-00000301');
    expect(cmp.receiptPreview()).toContain('Cafe Especial');

    const printService = TestBed.inject(CommercialDocumentPrintService);
    cmp.openSalePrintPreview(sale);
    expect(printService.effectiveDocument()?.isSegundaVia).toBeTrue();
    expect(printService.effectiveDocument()?.documentNumber).toBe('V-1-00000301');
    printService.closePreview();
  });
});
