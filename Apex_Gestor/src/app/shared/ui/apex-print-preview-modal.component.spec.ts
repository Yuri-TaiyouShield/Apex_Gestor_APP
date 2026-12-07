import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { addIcons } from 'ionicons';
import { closeOutline, receiptOutline, warningOutline } from 'ionicons/icons';

import { CommercialDocumentPrintService } from '../../core/printing/commercial-document-print.service';
import { ToastService } from '../../core/ui/toast.service';
import { ApexPrintPreviewModalComponent } from './apex-print-preview-modal.component';

describe('ApexPrintPreviewModalComponent', () => {
  beforeEach(() => {
    addIcons({
      'close-outline': closeOutline,
      'receipt-outline': receiptOutline,
      'warning-outline': warningOutline
    });
    TestBed.configureTestingModule({
      imports: [ApexPrintPreviewModalComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ToastService, useValue: { success: () => undefined, danger: () => undefined } }
      ]
    });
  });

  afterEach(() => {
    TestBed.inject(CommercialDocumentPrintService).closePreview();
  });

  it('renders document preview, switches paper formats, toggles 2nd copy, and triggers ESC/POS', async () => {
    const printService = TestBed.inject(CommercialDocumentPrintService);
    const fixture = TestBed.createComponent(ApexPrintPreviewModalComponent);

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

    await fixture.componentInstance.printThermal();
    expect(printService.lastEscPosPreview()).toContain('Cimento CP-II');

    fixture.componentInstance.close();
    fixture.detectChanges();
    expect(el.querySelector('.apex-print-modal-backdrop')).toBeNull();
  });
});
