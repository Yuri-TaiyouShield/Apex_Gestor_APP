import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { addIcons } from 'ionicons';
import { closeOutline, downloadOutline, printOutline, receiptOutline, warningOutline } from 'ionicons/icons';
import { of, throwError } from 'rxjs';

import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { ToastService } from '../../core/ui/toast.service';
import { ApexPrintPreviewModalComponent } from './apex-print-preview-modal.component';

describe('ApexPrintPreviewModalComponent', () => {
  let toastSpy: jasmine.SpyObj<ToastService>;

  beforeEach(() => {
    addIcons({
      'close-outline': closeOutline,
      'download-outline': downloadOutline,
      'print-outline': printOutline,
      'receipt-outline': receiptOutline,
      'warning-outline': warningOutline
    });
    toastSpy = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'danger']);
    TestBed.configureTestingModule({
      imports: [ApexPrintPreviewModalComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ToastService, useValue: toastSpy }
      ]
    });
  });

  afterEach(() => {
    TestBed.inject(CommercialDocumentPrintService).closePreview();
  });

  it('renders document preview, switches paper formats, toggles 2nd copy, triggers ESC/POS, PDF, browser print, and Escape', async () => {
    const printService = TestBed.inject(CommercialDocumentPrintService);
    const fixture = TestBed.createComponent(ApexPrintPreviewModalComponent);
    const cmp = fixture.componentInstance;

    // Escape / thermal / downloadPdf when no document is active are safe no-ops
    cmp.onEscape();
    await cmp.printThermal();
    cmp.downloadPdf();

    const draftDoc = printService.fromPosDraft({
      companyName: 'Apex Loja 01',
      companyCnpj: '12.345.678/0001-99',
      sellerName: 'Joao',
      clientName: 'Consumidor Final',
      items: [
        { name: 'Cimento CP-II', quantity: 2.5, unit: 'KG', unitPrice: 10, subtotal: 25 }
      ],
      subtotal: 25,
      discount: 0,
      total: 25
    });

    printService.openPreview(draftDoc, '80MM');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Apex Loja 01');
    expect(el.textContent).toContain('Cimento CP-II');
    expect(el.textContent).toContain('2,500 KG');
    expect(el.querySelector('.apex-print-sheet--80MM')).not.toBeNull();

    printService.setFormat('A4');
    printService.setSecondCopy(true);
    fixture.detectChanges();
    expect(el.querySelector('.apex-print-sheet--A4')).not.toBeNull();
    expect(el.textContent).toContain('2ª VIA');

    const browserSpy = spyOn(printService, 'printBrowser').and.stub();
    cmp.printBrowser();
    expect(browserSpy).toHaveBeenCalled();

    await cmp.printThermal();
    expect(printService.lastEscPosPreview()).toContain('Cimento CP-II');

    // Download PDF with pdfSource: success & error
    const pdfDoc = { ...draftDoc, pdfSource: { kind: 'quote' as const, id: 15 } };
    printService.openPreview(pdfDoc, 'A4');
    const dlSpy = spyOn(printService, 'downloadPdf').and.returnValue(of(new Blob(['%PDF'])));
    cmp.downloadPdf();
    expect(toastSpy.success).toHaveBeenCalledWith('Download do PDF iniciado.');

    dlSpy.and.returnValue(throwError(() => ({ status: 500, error: { detail: 'Falha PDF' } })));
    cmp.downloadPdf();
    expect(printService.pdfError()).toBe('Falha PDF');

    // Escape closes active modal
    cmp.onEscape();
    fixture.detectChanges();
    expect(el.querySelector('.apex-print-modal-backdrop')).toBeNull();
  });
});
