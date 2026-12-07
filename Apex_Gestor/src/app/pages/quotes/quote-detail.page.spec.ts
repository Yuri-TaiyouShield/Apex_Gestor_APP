import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  banOutline,
  cartOutline,
  cashOutline,
  checkmarkDoneOutline,
  closeOutline,
  createOutline,
  documentTextOutline,
  receiptOutline,
  returnDownBackOutline,
  shieldCheckmarkOutline,
  warningOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { QuotesApiService } from '../../core/api/quotes-api.service';
import { OrcamentoComercial } from '../../core/models/commercial.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { QuoteDetailPage } from './quote-detail.page';

describe('QuoteDetailPage', () => {
  let quotesApiSpy: jasmine.SpyObj<QuotesApiService>;

  const sampleQuote: OrcamentoComercial = {
    id: 25,
    numeroOrcamento: 'ORC-00000025',
    clienteId: 5,
    clienteNome: 'Padaria Central',
    clienteDocumento: '11222333000181',
    validade: '2026-12-31',
    valorBruto: 150,
    valorDesconto: 15,
    valorFrete: 0,
    valorLiquido: 135,
    status: 'ENVIADO',
    itens: [
      {
        id: 1,
        ordem: 1,
        produtoId: 12,
        descricaoItem: 'Farinha Especial',
        unidadeMedida: 'KG',
        quantidade: 15.5,
        valorUnitario: 9.68,
        descontoPercentual: 10,
        valorDesconto: 15,
        valorTotal: 135
      }
    ]
  };

  beforeEach(() => {
    addIcons({
      'ban-outline': banOutline,
      'cart-outline': cartOutline,
      'cash-outline': cashOutline,
      'checkmark-done-outline': checkmarkDoneOutline,
      'close-outline': closeOutline,
      'create-outline': createOutline,
      'document-text-outline': documentTextOutline,
      'receipt-outline': receiptOutline,
      'return-down-back-outline': returnDownBackOutline,
      'shield-checkmark-outline': shieldCheckmarkOutline,
      'warning-outline': warningOutline
    });

    quotesApiSpy = jasmine.createSpyObj<QuotesApiService>('QuotesApiService', [
      'getById',
      'approve',
      'reject',
      'cancel',
      'convertToSale'
    ]);
    quotesApiSpy.getById.and.returnValue(of(sampleQuote));
    quotesApiSpy.approve.and.returnValue(of({ ...sampleQuote, status: 'APROVADO' }));
    quotesApiSpy.cancel.and.returnValue(of({ ...sampleQuote, status: 'CANCELADO' }));
    quotesApiSpy.convertToSale.and.returnValue(
      of({
        orcamentoId: 25,
        numeroOrcamento: 'ORC-00000025',
        vendaConvertidaId: 808,
        valorBruto: 150,
        valorDesconto: 15,
        valorFrete: 0,
        valorLiquido: 135,
        status: 'CONVERTIDO',
        jaConvertidoIdempotente: false,
        itens: sampleQuote.itens
      })
    );

    TestBed.configureTestingModule({
      imports: [QuoteDetailPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: '25' })) } },
        { provide: QuotesApiService, useValue: quotesApiSpy },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true), prompt: () => Promise.resolve('Caro'), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_GERENTE']);
  });

  it('renders frozen snapshot details, opens print preview, approves, and converts to sale', async () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);
    const printService = TestBed.inject(CommercialDocumentPrintService);

    const fixture = TestBed.createComponent(QuoteDetailPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.quote()?.numeroOrcamento).toBe('ORC-00000025');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Snapshot congelado');

    cmp.openPrintPreview(true);
    expect(printService.effectiveDocument()?.isSegundaVia).toBeTrue();
    printService.closePreview();

    await cmp.approve();
    expect(cmp.quote()?.status).toBe('APROVADO');

    await cmp.convertToSale();
    expect(quotesApiSpy.convertToSale).toHaveBeenCalledWith(25);
    expect(navSpy).toHaveBeenCalledWith(['/cashier'], {
      queryParams: { vendaId: 808, orcamentoId: 25 }
    });
  });

  it('handles reject, cancel, pdf download, navigation, error states, and invalid route id', async () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);
    const printService = TestBed.inject(CommercialDocumentPrintService);
    const toast = TestBed.inject(ToastService);
    const dangerSpy = spyOn(toast, 'danger').and.callThrough();

    quotesApiSpy.reject.and.returnValue(of({ ...sampleQuote, status: 'RECUSADO' }));
    const fixture = TestBed.createComponent(QuoteDetailPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.goBack();
    expect(navSpy).toHaveBeenCalledWith(['/quotes']);
    cmp.goToEdit(25);
    expect(navSpy).toHaveBeenCalledWith(['/quotes', 25, 'edit']);

    // PDF download success & error
    const dlSpy = spyOn(printService, 'downloadPdf').and.returnValue(of(new Blob(['%PDF'])));
    cmp.downloadPdf(false);
    dlSpy.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Erro PDF' } })));
    cmp.downloadPdf(true);
    expect(dangerSpy).toHaveBeenCalled();

    // Reject & Cancel
    await cmp.reject();
    expect(cmp.quote()?.status).toBe('RECUSADO');
    await cmp.cancel();
    expect(cmp.quote()?.status).toBe('CANCELADO');

    // Error branches on approve/reject/cancel/convertToSale
    quotesApiSpy.approve.and.returnValue(throwError(() => ({ error: { detail: 'Falha approve' } })));
    await cmp.approve();
    quotesApiSpy.reject.and.returnValue(throwError(() => ({ error: { detail: 'Falha reject' } })));
    await cmp.reject();
    quotesApiSpy.cancel.and.returnValue(throwError(() => ({ error: { detail: 'Falha cancel' } })));
    await cmp.cancel();
    quotesApiSpy.convertToSale.and.returnValue(throwError(() => ({ error: { detail: 'Falha convert' } })));
    await cmp.convertToSale();
    expect(dangerSpy).toHaveBeenCalledTimes(5);

    // Reload error
    quotesApiSpy.getById.and.returnValue(throwError(() => ({ status: 404, error: { detail: 'Sumiu' } })));
    cmp.reload();
    expect(cmp.errorMessage()).toBe('Sumiu');

    // Invalid route id
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [QuoteDetailPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ id: 'invalid' })) } },
        { provide: QuotesApiService, useValue: quotesApiSpy },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(false), prompt: () => Promise.resolve(null), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
    const invalidFixture = TestBed.createComponent(QuoteDetailPage);
    invalidFixture.detectChanges();
    expect(invalidFixture.componentInstance.errorMessage()).toBe('Identificador de orçamento inválido.');
  });
});
