import {
  ReceiptPrintDocument,
  formatReceiptLineMoney,
  formatReceiptQty,
  sanitizeEscPosText
} from './hardware.ports';

const ESC = 0x1b;
const GS = 0x1d;
const LF = 0x0a;

export class EscPosEncoder {
  private readonly chunks: number[] = [];
  private readonly previewLines: string[] = [];

  initialize(): this {
    this.chunks.push(ESC, 0x40);
    return this;
  }

  align(mode: 'left' | 'center' | 'right'): this {
    const code = mode === 'center' ? 0x01 : mode === 'right' ? 0x02 : 0x00;
    this.chunks.push(ESC, 0x61, code);
    return this;
  }

  bold(enabled: boolean): this {
    this.chunks.push(ESC, 0x45, enabled ? 0x01 : 0x00);
    return this;
  }

  doubleHeight(enabled: boolean): this {
    this.chunks.push(GS, 0x21, enabled ? 0x10 : 0x00);
    return this;
  }

  line(text = ''): this {
    const clean = sanitizeEscPosText(text);
    for (let i = 0; i < clean.length; i++) {
      this.chunks.push(clean.charCodeAt(i) & 0x7f);
    }
    this.chunks.push(LF);
    this.previewLines.push(clean);
    return this;
  }

  columns(left: string, right: string, width = 42): this {
    const l = sanitizeEscPosText(left);
    const r = sanitizeEscPosText(right);
    const safeWidth = Math.max(24, Math.min(width, 48));
    const maxLeft = Math.max(1, safeWidth - r.length - 1);
    const truncatedLeft = l.slice(0, maxLeft);
    const gap = Math.max(1, safeWidth - truncatedLeft.length - r.length);
    return this.line(`${truncatedLeft}${' '.repeat(gap)}${r}`);
  }

  qrCode(data: string, moduleSize = 5): this {
    const clean = sanitizeEscPosText(data).trim();
    if (!clean) {
      return this;
    }
    const payload = Array.from(clean, (ch) => ch.charCodeAt(0) & 0x7f);
    const storeLen = payload.length + 3;
    const pL = storeLen & 0xff;
    const pH = (storeLen >> 8) & 0xff;

    // Model 2, module size, ECC M (49), store data, print QR.
    this.chunks.push(GS, 0x28, 0x6b, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00);
    this.chunks.push(GS, 0x28, 0x6b, 0x03, 0x00, 0x31, 0x43, Math.max(2, Math.min(moduleSize, 8)));
    this.chunks.push(GS, 0x28, 0x6b, 0x03, 0x00, 0x31, 0x45, 0x31);
    this.chunks.push(GS, 0x28, 0x6b, pL, pH, 0x31, 0x50, 0x30, ...payload);
    this.chunks.push(GS, 0x28, 0x6b, 0x03, 0x00, 0x31, 0x51, 0x30);
    this.previewLines.push(`[QR: ${clean}]`);
    return this;
  }

  feed(lines = 3): this {
    for (let i = 0; i < Math.max(0, lines); i++) {
      this.chunks.push(LF);
    }
    return this;
  }

  partialCut(): this {
    this.chunks.push(GS, 0x56, 0x42, 0x00);
    return this;
  }

  drawerPulse(pin = 0, onTime = 0x19, offTime = 0xfa): this {
    this.chunks.push(ESC, 0x70, pin ? 1 : 0, onTime & 0xff, offTime & 0xff);
    return this;
  }

  encode(): { bytes: Uint8Array; previewText: string } {
    return {
      bytes: new Uint8Array(this.chunks),
      previewText: this.previewLines.join('\n')
    };
  }

  static buildReceipt(doc: ReceiptPrintDocument): { bytes: Uint8Array; previewText: string } {
    const width = Math.max(32, Math.min(doc.columns ?? 42, 48));
    const divider = '-'.repeat(width);
    const encoder = new EscPosEncoder().initialize();

    encoder.align('center').bold(true).doubleHeight(true).line(doc.header.companyName).doubleHeight(false).bold(false);
    if (doc.header.cnpj) {
      encoder.line(`CNPJ: ${doc.header.cnpj}`);
    }
    if (doc.header.address) {
      encoder.line(doc.header.address);
    }
    if (doc.secondCopy) {
      encoder.bold(true).line('*** 2a VIA ***').bold(false);
    }
    encoder.bold(true).line(doc.header.title).bold(false);
    if (doc.fiscalNotice) {
      encoder.line(doc.fiscalNotice);
    }
    encoder.align('left').line(divider);

    if (doc.header.documentNumber || doc.header.issuedAt) {
      encoder.columns(
        doc.header.documentNumber ? `Doc: ${doc.header.documentNumber}` : 'Documento',
        doc.header.issuedAt ?? '',
        width
      );
    }
    if (doc.header.sellerName) {
      encoder.line(`Vendedor: ${doc.header.sellerName}`);
    }
    if (doc.clientName) {
      encoder.line(`Cliente: ${doc.clientName}`);
    }
    if (doc.clientDocument) {
      encoder.line(`CPF/CNPJ: ${doc.clientDocument}`);
    }
    if (doc.validUntil) {
      encoder.line(`Validade: ${doc.validUntil}`);
    }
    if (doc.header.documentNumber || doc.header.issuedAt || doc.header.sellerName || doc.clientName || doc.validUntil) {
      encoder.line(divider);
    }

    for (const item of doc.items) {
      encoder.line(item.name);
      const qtyLabel = formatReceiptQty(item.quantity, item.unit);
      encoder.columns(`  ${qtyLabel} x ${formatReceiptLineMoney(item.unitPrice)}`, formatReceiptLineMoney(item.total), width);
      if ((item.discount ?? 0) > 0) {
        encoder.columns('  Desconto item', `-${formatReceiptLineMoney(item.discount ?? 0)}`, width);
      }
    }

    encoder.line(divider);
    if (doc.subtotal !== undefined) {
      encoder.columns('SUBTOTAL', formatReceiptLineMoney(doc.subtotal), width);
    }
    if ((doc.discount ?? 0) > 0) {
      encoder.columns('DESCONTO', `-${formatReceiptLineMoney(doc.discount ?? 0)}`, width);
    }
    if ((doc.freight ?? 0) > 0) {
      encoder.columns('FRETE', formatReceiptLineMoney(doc.freight ?? 0), width);
    }
    encoder.bold(true).doubleHeight(true).columns('TOTAL', formatReceiptLineMoney(doc.total), width).doubleHeight(false).bold(false);

    for (const pay of doc.payments) {
      encoder.columns(pay.method, formatReceiptLineMoney(pay.amount), width);
    }
    if ((doc.change ?? 0) > 0) {
      encoder.columns('TROCO', formatReceiptLineMoney(doc.change ?? 0), width);
    }
    if (doc.observations) {
      encoder.line(divider).line(`Obs: ${doc.observations}`);
    }
    if (doc.qrCodeData) {
      encoder.line(divider).align('center').qrCode(doc.qrCodeData).align('left');
    }
    if (doc.footer) {
      encoder.line(divider).align('center');
      for (const line of doc.footer.split(/\r?\n/)) {
        encoder.line(line);
      }
      encoder.align('left');
    }

    encoder.feed(3);
    if (doc.cut !== false) {
      encoder.partialCut();
    }
    if (doc.openDrawer) {
      encoder.drawerPulse(0);
    }

    return encoder.encode();
  }
}
