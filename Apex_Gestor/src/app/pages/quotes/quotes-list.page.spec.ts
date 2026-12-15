import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { addIcons } from 'ionicons';
import {
  addOutline,
  closeOutline,
  createOutline,
  documentTextOutline,
  downloadOutline,
  eyeOutline,
  receiptOutline,
  syncOutline,
  warningOutline
} from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { QuotesApiService } from '../../core/api/quotes-api.service';
import { OrcamentoComercial, OrcamentoConversaoVendaPayload } from '../../core/models/commercial.models';
import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { SessionService } from '../../core/session.service';
import { DialogService } from '../../core/ui/dialog.service';
import { ToastService } from '../../core/ui/toast.service';
import { QuotesListPage } from './quotes-list.page';

describe('QuotesListPage', () => {
  let quotesApiSpy: jasmine.SpyObj<QuotesApiService>;

  const sampleQuote: OrcamentoComercial = {
    id: 10,
    numeroOrcamento: 'ORC-00000010',
    clienteId: 3,
    clienteNome: 'Cliente Obra Ltda',
    clienteDocumento: '12345678000199',
    validade: '2026-12-31',
    valorBruto: 200,
    valorDesconto: 0,
    valorFrete: 0,
    valorLiquido: 200,
    status: 'RASCUNHO',
    itens: [
      {
        id: 1,
        produtoId: 7,
        descricaoItem: 'Areia Media',
        unidadeMedida: 'M2',
        quantidade: 2.5,
        valorUnitario: 80,
        valorTotal: 200
      }
    ]
  };

  beforeEach(() => {
    addIcons({
      'add-outline': addOutline,
      'close-outline': closeOutline,
      'create-outline': createOutline,
      'document-text-outline': documentTextOutline,
      'download-outline': downloadOutline,
      'eye-outline': eyeOutline,
      'receipt-outline': receiptOutline,
      'sync-outline': syncOutline,
      'warning-outline': warningOutline
    });

    quotesApiSpy = jasmine.createSpyObj<QuotesApiService>('QuotesApiService', [
      'list',
      'convertToSale',
      'downloadPdf'
    ]);
    quotesApiSpy.list.and.returnValue(
      of({ content: [sampleQuote], totalElements: 1, totalPages: 1, number: 0, size: 20 })
    );
    const convPayload: OrcamentoConversaoVendaPayload = {
      orcamentoId: 10,
      numeroOrcamento: 'ORC-00000010',
      vendaConvertidaId: 777,
      valorBruto: 200,
      valorDesconto: 0,
      valorFrete: 0,
      valorLiquido: 200,
      status: 'CONVERTIDO',
      jaConvertidoIdempotente: false,
      itens: sampleQuote.itens
    };
    quotesApiSpy.convertToSale.and.returnValue(of(convPayload));

    TestBed.configureTestingModule({
      imports: [QuotesListPage],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: QuotesApiService, useValue: quotesApiSpy },
        { provide: DialogService, useValue: { confirm: () => Promise.resolve(true), active: signal(null) } },
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } },
        SessionService
      ]
    });
    TestBed.inject(SessionService).setRoles(['ROLE_VENDEDOR']);
  });

  it('loads quotes, applies filters, and converts quote to sale navigating to cashier', async () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);

    const fixture = TestBed.createComponent(QuotesListPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.quotes().length).toBe(1);
    expect(cmp.quotes()[0].numeroOrcamento).toBe('ORC-00000010');

    cmp.query = 'Obra';
    cmp.statusFilter = 'RASCUNHO';
    cmp.applyFilters();
    expect(quotesApiSpy.list).toHaveBeenCalledWith(
      jasmine.objectContaining({ q: 'Obra', status: 'RASCUNHO', page: 0 })
    );

    await cmp.convertToSale(sampleQuote);
    expect(quotesApiSpy.convertToSale).toHaveBeenCalledWith(10);
    expect(navSpy).toHaveBeenCalledWith(['/cashier'], {
      queryParams: { vendaId: 777, orcamentoId: 10 }
    });
  });

  it('displays error banner with retry when list fails', () => {
    quotesApiSpy.list.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Erro no servidor' } })));
    const fixture = TestBed.createComponent(QuotesListPage);
    fixture.detectChanges();
    expect(fixture.componentInstance.errorMessage()).toBe('Erro no servidor');
  });

  it('covers pagination, navigation, preview, PDF download, and conversion error/cancel', async () => {
    const router = TestBed.inject(Router);
    const navSpy = spyOn(router, 'navigate').and.resolveTo(true);
    const printService = TestBed.inject(CommercialDocumentPrintService);
    const dialog = TestBed.inject(DialogService);
    const toast = TestBed.inject(ToastService);
    const dangerSpy = spyOn(toast, 'danger').and.callThrough();

    const fixture = TestBed.createComponent(QuotesListPage);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    cmp.ionViewWillEnter();
    cmp.onPageChange(2);
    expect(cmp.page()).toBe(1);
    cmp.onPageSizeChange(50);
    expect(cmp.pageSize()).toBe(50);
    expect(cmp.page()).toBe(0);

    cmp.goToNew();
    expect(navSpy).toHaveBeenCalledWith(['/quotes/new']);
    cmp.openDetail(10);
    expect(navSpy).toHaveBeenCalledWith(['/quotes', 10]);
    cmp.openEdit(10);
    expect(navSpy).toHaveBeenCalledWith(['/quotes', 10, 'edit']);

    cmp.previewQuote(sampleQuote);
    expect(printService.activeDocument()?.documentNumber).toBe('ORC-00000010');
    printService.closePreview();

    const dlSpy = spyOn(printService, 'downloadPdf').and.returnValue(of(new Blob(['%PDF'])));
    cmp.downloadQuotePdf(sampleQuote);
    dlSpy.and.returnValue(throwError(() => ({ error: { detail: 'Erro PDF' } })));
    cmp.downloadQuotePdf({ ...sampleQuote, status: 'CONVERTIDO' });
    expect(dangerSpy).toHaveBeenCalled();

    spyOn(dialog, 'confirm').and.resolveTo(false);
    await cmp.convertToSale(sampleQuote);
    expect(quotesApiSpy.convertToSale).not.toHaveBeenCalled();

    (dialog.confirm as jasmine.Spy).and.resolveTo(true);
    quotesApiSpy.convertToSale.and.returnValue(throwError(() => ({ error: { detail: 'Erro conversao' } })));
    await cmp.convertToSale(sampleQuote);
    expect(dangerSpy).toHaveBeenCalledTimes(2);
  });
});
