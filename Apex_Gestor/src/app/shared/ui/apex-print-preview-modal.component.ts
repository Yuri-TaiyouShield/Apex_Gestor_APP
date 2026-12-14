import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, HostListener, ViewEncapsulation, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IonButton, IonIcon } from '@ionic/angular/standalone';
import { addIcons } from 'ionicons';
import { downloadOutline, printOutline } from 'ionicons/icons';
import { catchError, finalize, of } from 'rxjs';

import { parseApiError } from '../../core/api-error';
import {
  CommercialDocumentPrintService,
  PrintPaperFormat
} from '../../core/printing/commercial-document-print.service';
import { ToastService } from '../../core/ui/toast.service';

@Component({
  selector: 'apex-print-preview-modal',
  standalone: true,
  imports: [CommonModule, FormsModule, IonButton, IonIcon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  template: `
    @if (printService.effectiveDocument(); as doc) {
      <div class="apex-print-modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="apex-print-modal-title">
        <button
          type="button"
          class="apex-print-scrim apex-print-no-print"
          tabindex="-1"
          aria-label="Fechar pré-visualização de impressão"
          (click)="close()"
        ></button>

        <section class="apex-print-modal-card">
          <header class="apex-print-toolbar apex-print-no-print">
            <div class="toolbar-title">
              <strong id="apex-print-modal-title">Visualização de Impressão · {{ doc.documentNumber }}</strong>
              <span>{{ doc.fiscalNotice }}</span>
            </div>

            <div class="toolbar-controls">
              <div class="format-switch" role="group" aria-label="Formato de papel">
                @for (fmt of formats; track fmt.value) {
                  <button
                    type="button"
                    class="fmt-btn"
                    [class.is-active]="printService.selectedFormat() === fmt.value"
                    (click)="printService.setFormat(fmt.value)"
                  >
                    {{ fmt.label }}
                  </button>
                }
              </div>

              <label class="second-copy-toggle">
                <input
                  type="checkbox"
                  [ngModel]="printService.secondCopy()"
                  (ngModelChange)="printService.setSecondCopy($event)"
                />
                <span>2ª Via</span>
              </label>

              <ion-button size="small" fill="outline" (click)="printThermal()" [disabled]="printingEscPos()">
                <ion-icon slot="start" name="receipt-outline" aria-hidden="true"></ion-icon>
                {{ printingEscPos() ? 'Enviando...' : 'ESC/POS' }}
              </ion-button>

              @if (doc.pdfSource) {
                <ion-button size="small" fill="outline" (click)="downloadPdf()" [disabled]="printService.downloadingPdf()">
                  <ion-icon slot="start" name="download-outline" aria-hidden="true"></ion-icon>
                  {{ printService.downloadingPdf() ? 'Gerando PDF...' : 'Baixar PDF' }}
                </ion-button>
              }

              <ion-button size="small" class="apex-btn-gradient" (click)="printBrowser()">
                <ion-icon slot="start" name="print-outline" aria-hidden="true"></ion-icon>
                Imprimir
              </ion-button>

              <ion-button size="small" fill="clear" (click)="close()" aria-label="Fechar">
                <ion-icon slot="icon-only" name="close-outline" aria-hidden="true"></ion-icon>
              </ion-button>
            </div>
          </header>

          @if (printService.pdfError()) {
            <div class="apex-banner is-warning apex-print-no-print" role="alert">
              <ion-icon name="warning-outline" aria-hidden="true"></ion-icon>
              <span>{{ printService.pdfError() }}</span>
            </div>
          }

          <div class="apex-print-viewport">
            <article
              class="apex-print-sheet"
              [class.apex-print-sheet--A4]="printService.selectedFormat() === 'A4'"
              [class.apex-print-sheet--80MM]="printService.selectedFormat() === '80MM'"
              [class.apex-print-sheet--58MM]="printService.selectedFormat() === '58MM'"
            >
              <header class="sheet-header">
                <strong>{{ doc.company.razaoSocial || doc.company.name }}</strong>
                @if (doc.company.cnpj) {
                  <span>CNPJ: {{ doc.company.cnpj }}</span>
                }
                @if (doc.company.address) {
                  <span>{{ doc.company.address }}</span>
                }
                @if (doc.isSegundaVia) {
                  <div class="second-copy-stamp">2ª VIA</div>
                }
                <h1>{{ doc.title }}</h1>
                <div class="fiscal-tag" [class.is-danfe]="doc.isFiscalDanfe">{{ doc.fiscalNotice }}</div>
              </header>

              <section class="sheet-meta">
                <div><span>Documento:</span><strong>{{ doc.documentNumber }}</strong></div>
                <div><span>Emissão:</span><strong>{{ doc.issuedAt }}</strong></div>
                @if (doc.sellerName) {
                  <div><span>Vendedor:</span><strong>{{ doc.sellerName }}</strong></div>
                }
                @if (doc.validUntil) {
                  <div><span>Validade:</span><strong>{{ doc.validUntil }}</strong></div>
                }
                @if (doc.statusLabel) {
                  <div><span>Status:</span><strong>{{ doc.statusLabel }}</strong></div>
                }
                <div>
                  <span>Cliente:</span>
                  <strong>
                    {{ doc.client.name }}
                    @if (doc.client.document) { · {{ doc.client.document }} }
                    @if (doc.client.phone) { · {{ doc.client.phone }} }
                  </strong>
                </div>
              </section>

              <table class="sheet-items">
                <thead>
                  <tr>
                    <th>Item</th>
                    <th class="num">Qtd/UN</th>
                    @if (!doc.hideFinancialValues) {
                      <th class="num">Unit.</th>
                      <th class="num">Desc.</th>
                      <th class="num">Subtotal</th>
                    }
                  </tr>
                </thead>
                <tbody>
                  @for (item of doc.items; track $index) {
                    <tr>
                      <td>
                        <strong>{{ item.name }}</strong>
                        @if (item.code) { <small>{{ item.code }}</small> }
                      </td>
                      <td class="num">{{ printService.formatItemQty(item.quantity, item.unit) }}</td>
                      @if (!doc.hideFinancialValues) {
                        <td class="num">{{ printService.formatMoney(item.unitPrice) }}</td>
                        <td class="num">{{ (item.discountValue ?? 0) > 0 ? '-' + printService.formatMoney(item.discountValue!) : '-' }}</td>
                        <td class="num"><strong>{{ printService.formatMoney(item.subtotal) }}</strong></td>
                      }
                    </tr>
                  }
                </tbody>
              </table>

              @if (doc.hideFinancialValues) {
                @if (doc.operationalSummary) {
                  <section class="sheet-totals">
                    <div><span>Resumo Operacional</span><strong>{{ doc.operationalSummary }}</strong></div>
                  </section>
                }
              } @else {
                <section class="sheet-totals">
                  <div><span>Subtotal</span><strong>{{ printService.formatMoney(doc.subtotal) }}</strong></div>
                  @if (doc.discount > 0) {
                    <div><span>Descontos</span><strong>-{{ printService.formatMoney(doc.discount) }}</strong></div>
                  }
                  @if ((doc.freight ?? 0) > 0) {
                    <div><span>Frete</span><strong>{{ printService.formatMoney(doc.freight!) }}</strong></div>
                  }
                  <div class="grand-total"><span>Total Líquido</span><strong>{{ printService.formatMoney(doc.total) }}</strong></div>
                </section>
              }

              @if (doc.payments.length > 0 || doc.paymentCondition) {
                <section class="sheet-payments">
                  <strong>Pagamento / Condição</strong>
                  @if (doc.paymentCondition) {
                    <div><span>Condição comercial</span><strong>{{ doc.paymentCondition }}</strong></div>
                  }
                  @for (pay of doc.payments; track $index) {
                    <div>
                      <span>{{ pay.method }} @if (pay.installments && pay.installments > 1) { ({{ pay.installments }}x) }</span>
                      <strong>{{ printService.formatMoney(pay.amount) }}</strong>
                    </div>
                  }
                  @if ((doc.change ?? 0) > 0) {
                    <div><span>Troco</span><strong>{{ printService.formatMoney(doc.change!) }}</strong></div>
                  }
                </section>
              }

              @if (doc.observations) {
                <section class="sheet-obs">
                  <strong>Observações</strong>
                  <p>{{ doc.observations }}</p>
                </section>
              }

              @if (doc.qrCodeData) {
                <section class="sheet-qr">
                  <small>QR / Consulta: {{ doc.qrCodeData }}</small>
                </section>
              }

              <footer class="sheet-footer">
                <span>{{ doc.footer || doc.fiscalNotice }}</span>
              </footer>
            </article>
          </div>
        </section>
      </div>
    }
  `,
  styles: [`
    .apex-print-modal-backdrop {
      align-items: center;
      display: flex;
      inset: 0;
      justify-content: center;
      padding: 16px;
      position: fixed;
      z-index: var(--apex-z-modal, 1000);
    }

    .apex-print-scrim {
      backdrop-filter: blur(4px);
      background: rgba(7, 11, 20, 0.65);
      border: 0;
      inset: 0;
      position: fixed;
    }

    .apex-print-modal-card {
      background: var(--apex-bg-surface);
      border: 1px solid var(--apex-border-strong);
      border-radius: var(--apex-radius-lg);
      box-shadow: var(--apex-shadow-lg);
      display: grid;
      gap: 12px;
      grid-template-rows: auto auto 1fr;
      max-height: 92vh;
      max-width: 960px;
      padding: 16px;
      position: relative;
      width: 100%;
      z-index: 1;
    }

    .apex-print-toolbar {
      align-items: center;
      border-bottom: 1px solid var(--apex-border-subtle);
      display: flex;
      flex-wrap: wrap;
      gap: 12px;
      justify-content: space-between;
      padding-bottom: 10px;
    }

    .toolbar-title strong { display: block; color: var(--apex-text-primary); }
    .toolbar-title span { color: var(--apex-text-muted); font-size: 0.78rem; }

    .toolbar-controls {
      align-items: center;
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }

    .format-switch {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-default);
      border-radius: 8px;
      display: inline-flex;
      padding: 2px;
    }

    .fmt-btn {
      background: transparent;
      border: 0;
      border-radius: 6px;
      color: var(--apex-text-secondary);
      cursor: pointer;
      font-size: 0.78rem;
      font-weight: 700;
      padding: 5px 10px;
    }

    .fmt-btn.is-active {
      background: var(--apex-brand-primary);
      color: #ffffff;
    }

    .second-copy-toggle {
      align-items: center;
      color: var(--apex-text-secondary);
      cursor: pointer;
      display: inline-flex;
      font-size: 0.8rem;
      font-weight: 600;
      gap: 6px;
    }

    .apex-print-viewport {
      background: var(--apex-bg-surface-muted);
      border: 1px solid var(--apex-border-subtle);
      border-radius: 10px;
      display: flex;
      justify-content: center;
      overflow: auto;
      padding: 16px;
    }

    .apex-print-sheet {
      background: #ffffff;
      border: 1px solid #d1d5db;
      color: #111827;
      display: grid;
      gap: 10px;
      height: fit-content;
      padding: 16px;
    }

    .apex-print-sheet--A4 {
      font-size: 0.86rem;
      max-width: 794px;
      width: 100%;
    }

    .apex-print-sheet--80MM {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 0.76rem;
      max-width: 302px;
      padding: 12px;
      width: 302px;
    }

    .apex-print-sheet--58MM {
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
      font-size: 0.7rem;
      max-width: 220px;
      padding: 10px;
      width: 220px;
    }

    .sheet-header {
      border-bottom: 1px dashed #9ca3af;
      display: grid;
      gap: 3px;
      padding-bottom: 8px;
      text-align: center;
    }

    .sheet-header h1 {
      font-size: 1.05em;
      font-weight: 800;
      margin: 4px 0 0;
    }

    .second-copy-stamp {
      border: 1px solid #111827;
      display: inline-block;
      font-weight: 800;
      margin: 2px auto;
      padding: 1px 8px;
    }

    .fiscal-tag {
      background: #f3f4f6;
      border: 1px solid #d1d5db;
      font-size: 0.75em;
      font-weight: 700;
      padding: 3px 6px;
    }

    .fiscal-tag.is-danfe {
      background: #ecfdf5;
      border-color: #10b981;
    }

    .sheet-meta, .sheet-totals, .sheet-payments, .sheet-obs {
      border-bottom: 1px dashed #9ca3af;
      display: grid;
      gap: 4px;
      padding-bottom: 8px;
    }

    .sheet-meta > div, .sheet-totals > div, .sheet-payments > div {
      display: flex;
      gap: 8px;
      justify-content: space-between;
    }

    .grand-total {
      border-top: 1px solid #111827;
      font-size: 1.12em;
      padding-top: 4px;
    }

    .sheet-items {
      border-collapse: collapse;
      min-width: 0;
      width: 100%;
    }

    .sheet-items th, .sheet-items td {
      background: transparent;
      border-bottom: 1px solid #e5e7eb;
      color: #111827;
      font-size: 0.92em;
      padding: 4px;
      position: static;
      text-align: left;
    }

    .sheet-items td small { display: block; color: #4b5563; font-size: 0.85em; }
    .sheet-items .num { text-align: right; white-space: nowrap; }
    .sheet-obs p { margin: 0; white-space: pre-wrap; }
    .sheet-qr, .sheet-footer { text-align: center; font-size: 0.85em; color: #374151; }
    @media print {
      body.apex-printing-modal .page > :not(apex-print-preview-modal) { display: none !important; }
      .apex-print-modal-backdrop { background: #fff !important; display: block !important; padding: 0 !important; position: static !important; }
      .apex-print-modal-card, .apex-print-viewport { background: #fff !important; border: 0 !important; box-shadow: none !important; display: block !important; max-height: none !important; max-width: none !important; overflow: visible !important; padding: 0 !important; width: 100% !important; }
      .apex-print-sheet { border: 0 !important; margin: 0 !important; padding: 0 !important; }
      .apex-print-sheet--A4 { max-width: 100% !important; width: 100% !important; }
      .apex-print-sheet--80MM { max-width: 80mm !important; width: 80mm !important; }
      .apex-print-sheet--58MM { max-width: 58mm !important; width: 58mm !important; }
    }
  `]
})
export class ApexPrintPreviewModalComponent {
  readonly printService = inject(CommercialDocumentPrintService);
  private readonly toast = inject(ToastService);

  readonly printingEscPos = signal(false);
  readonly formats: ReadonlyArray<{ value: PrintPaperFormat; label: string }> = [
    { value: 'A4', label: 'A4' },
    { value: '80MM', label: '80mm' },
    { value: '58MM', label: '58mm' }
  ];

  constructor() {
    addIcons({
      'download-outline': downloadOutline,
      'print-outline': printOutline
    });
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.printService.effectiveDocument()) {
      this.close();
    }
  }

  close(): void {
    this.printService.closePreview();
  }

  printBrowser(): void {
    this.printService.printBrowser();
  }

  async printThermal(): Promise<void> {
    const doc = this.printService.effectiveDocument();
    if (!doc || this.printingEscPos()) {
      return;
    }
    this.printingEscPos.set(true);
    try {
      const result = await this.printService.printEscPos(doc);
      this.toast.success(
        result.simulated
          ? 'Impressão ESC/POS gerada no simulador.'
          : 'Documento enviado para a impressora térmica.'
      );
    } finally {
      this.printingEscPos.set(false);
    }
  }

  downloadPdf(): void {
    const doc = this.printService.effectiveDocument();
    if (!doc?.pdfSource) {
      return;
    }
    this.printService.downloadPdf(doc)
      .pipe(
        catchError((err) => {
          const parsed = parseApiError(err, 'Não foi possível gerar o PDF do documento.');
          this.printService.pdfError.set(parsed.message);
          return of(null);
        }),
        finalize(() => this.printService.downloadingPdf.set(false))
      )
      .subscribe((blob) => {
        if (blob) {
          this.toast.success('Download do PDF iniciado.');
        }
      });
  }
}
