import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { Observable, of, switchMap, tap } from 'rxjs';

import { ApiTransportService } from '../api/api-transport.service';
import { formatCpfCnpj, formatCurrencyBrl, formatDateBr, formatDateTimeBr, formatPhoneBr, formatQuantity } from '../formatters';
import { HardwareManagerService } from '../hardware/hardware-manager.service';
import { PrintExecutionResult, ReceiptPrintDocument } from '../hardware/hardware.ports';
import { OrcamentoComercial } from '../models/commercial.models';
import { Venda } from '../models/sales-pdv.models';

export type PrintPaperFormat = 'A4' | '80MM' | '58MM';

export type CommercialPrintDocumentKind =
  | 'ORCAMENTO'
  | 'PROPOSTA'
  | 'COMPROVANTE_VENDA'
  | 'COMPROVANTE_PAGAMENTO'
  | 'RECIBO';

export interface CommercialPrintItem {
  code?: string;
  name: string;
  quantity: number;
  unit: string;
  unitPrice: number;
  discountValue?: number;
  discountPercent?: number;
  subtotal: number;
}

export interface CommercialPrintPayment {
  method: string;
  amount: number;
  installments?: number;
  detail?: string;
}

export interface CommercialPrintDocument {
  kind: CommercialPrintDocumentKind;
  title: string;
  isSegundaVia: boolean;
  isFiscalDanfe: boolean;
  fiscalNotice: string;
  company: {
    name: string;
    razaoSocial?: string;
    cnpj?: string;
    address?: string;
    phone?: string;
  };
  client: {
    name: string;
    document?: string;
    phone?: string;
    address?: string;
  };
  documentNumber: string;
  issuedAt: string;
  sellerName?: string;
  validUntil?: string;
  statusLabel?: string;
  paymentCondition?: string;
  items: CommercialPrintItem[];
  subtotal: number;
  discount: number;
  freight?: number;
  total: number;
  payments: CommercialPrintPayment[];
  change?: number;
  observations?: string;
  qrCodeData?: string;
  footer?: string;
  openDrawer?: boolean;
  pdfSource?: {
    kind: 'quote' | 'sale';
    id: number;
  };
}

export interface QuotePrintOptions {
  companyName?: string;
  companyCnpj?: string;
  companyAddress?: string;
  sellerName?: string;
  isSegundaVia?: boolean;
  kind?: 'ORCAMENTO' | 'PROPOSTA';
}

export interface SalePrintOptions {
  companyName?: string;
  companyCnpj?: string;
  companyAddress?: string;
  clientDocument?: string;
  kind?: CommercialPrintDocumentKind;
  isSegundaVia?: boolean;
  titleOverride?: string;
  openDrawer?: boolean;
  offlinePending?: boolean;
  customPayments?: CommercialPrintPayment[];
  customChange?: number;
}

export interface PosDraftPrintInput {
  documentNumber?: string;
  title?: string;
  companyName?: string;
  companyCnpj?: string;
  companyAddress?: string;
  sellerName?: string;
  clientName: string;
  clientDocument?: string;
  clientPhone?: string;
  paymentCondition?: string;
  observations?: string;
  isQuote?: boolean;
  validUntil?: string;
  items: CommercialPrintItem[];
  subtotal: number;
  discount: number;
  total: number;
}

const KIND_TITLES: Record<CommercialPrintDocumentKind, string> = {
  ORCAMENTO: 'ORÇAMENTO COMERCIAL',
  PROPOSTA: 'PROPOSTA COMERCIAL',
  COMPROVANTE_VENDA: 'COMPROVANTE DE VENDA',
  COMPROVANTE_PAGAMENTO: 'COMPROVANTE DE PAGAMENTO',
  RECIBO: 'RECIBO COMERCIAL'
};

@Injectable({ providedIn: 'root' })
export class CommercialDocumentPrintService {
  private readonly document = inject(DOCUMENT);
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly hardware = inject(HardwareManagerService);
  private readonly transport = inject(ApiTransportService, { optional: true });

  readonly activeDocument = signal<CommercialPrintDocument | null>(null);
  readonly selectedFormat = signal<PrintPaperFormat>('80MM');
  readonly secondCopy = signal<boolean>(false);
  readonly lastEscPosPreview = signal<string>('');
  readonly downloadingPdf = signal<boolean>(false);
  readonly pdfError = signal<string>('');

  readonly effectiveDocument = computed<CommercialPrintDocument | null>(() => {
    const doc = this.activeDocument();
    if (!doc) {
      return null;
    }
    const isSegundaVia = this.secondCopy();
    return {
      ...doc,
      isSegundaVia,
      title: isSegundaVia && !doc.title.includes('2ª VIA') ? `${doc.title} · 2ª VIA` : doc.title
    };
  });

  openPreview(doc: CommercialPrintDocument, defaultFormat?: PrintPaperFormat): void {
    const resolvedFormat = defaultFormat ?? (doc.kind === 'ORCAMENTO' || doc.kind === 'PROPOSTA' ? 'A4' : '80MM');
    this.activeDocument.set(doc);
    this.selectedFormat.set(resolvedFormat);
    this.secondCopy.set(Boolean(doc.isSegundaVia));
    this.pdfError.set('');
    this.syncBodyPrintState(true, resolvedFormat);
  }

  closePreview(): void {
    this.activeDocument.set(null);
    this.pdfError.set('');
    this.syncBodyPrintState(false, this.selectedFormat());
  }

  setFormat(format: PrintPaperFormat): void {
    this.selectedFormat.set(format);
    if (this.activeDocument()) {
      this.syncBodyPrintState(true, format);
    }
  }

  setSecondCopy(value: boolean): void {
    this.secondCopy.set(value);
  }

  fromQuote(quote: OrcamentoComercial, options: QuotePrintOptions = {}): CommercialPrintDocument {
    const kind = options.kind ?? 'ORCAMENTO';
    const isSegundaVia = Boolean(options.isSegundaVia);
    const issuedAt = quote.criadoEm ? formatDateTimeBr(quote.criadoEm) : formatDateTimeBr(new Date());
    const validUntil = quote.validade ? formatDateBr(quote.validade) : undefined;
    const items: CommercialPrintItem[] = (quote.itens ?? []).map((item) => ({
      code: item.codigoItem ?? (item.produtoId ? `#${item.produtoId}` : undefined),
      name: item.descricaoItem || item.descricao || 'Item',
      quantity: Number(item.quantidade || 0),
      unit: (item.unidadeMedida || 'UN').trim().toUpperCase(),
      unitPrice: Number(item.valorUnitario || 0),
      discountValue: Number(item.valorDesconto || 0),
      discountPercent: Number(item.descontoPercentual || 0),
      subtotal: Number(item.valorTotal ?? item.subtotal ?? 0)
    }));

    return {
      kind,
      title: `${KIND_TITLES[kind]} ${quote.numeroOrcamento || '#' + quote.id}`,
      isSegundaVia,
      isFiscalDanfe: false,
      fiscalNotice: 'DOCUMENTO COMERCIAL SEM VALOR FISCAL',
      company: {
        name: options.companyName || 'Apex Gestor',
        cnpj: options.companyCnpj || undefined,
        address: options.companyAddress || undefined
      },
      client: {
        name: quote.clienteNome || quote.cliente?.nomeRazao || 'Consumidor Final',
        document: quote.clienteDocumento ? formatCpfCnpj(quote.clienteDocumento) : undefined,
        phone: quote.clienteTelefone ? formatPhoneBr(quote.clienteTelefone) : undefined
      },
      documentNumber: quote.numeroOrcamento || `#${quote.id}`,
      issuedAt,
      sellerName: options.sellerName || quote.vendedorNome || (quote.vendedorUsuarioId ? `Vendedor #${quote.vendedorUsuarioId}` : undefined),
      validUntil,
      statusLabel: quote.status,
      paymentCondition: quote.condicaoPagamentoDescricao || 'A combinar',
      items,
      subtotal: Number(quote.valorBruto || 0),
      discount: Number(quote.valorDesconto || 0),
      freight: Number(quote.valorFrete || 0),
      total: Number(quote.valorLiquido || 0),
      payments: [],
      observations: quote.observacoes || undefined,
      footer: 'Orçamento sem reserva de estoque · Documento sem valor fiscal',
      pdfSource: quote.id > 0 ? { kind: 'quote', id: quote.id } : undefined
    };
  }

  fromSale(sale: Venda, options: SalePrintOptions = {}): CommercialPrintDocument {
    const kind = options.kind ?? 'COMPROVANTE_VENDA';
    const isSegundaVia = Boolean(options.isSegundaVia);
    const docNum = sale.numeroVenda || `#${sale.idVenda}`;
    const issuedAt = sale.finalizadoEm
      ? formatDateTimeBr(sale.finalizadoEm)
      : sale.recebidoCaixaEm
        ? formatDateTimeBr(sale.recebidoCaixaEm)
        : formatDateTimeBr(sale.dataVenda);
    const obsParts = [
      sale.observacao ? `Geral: ${sale.observacao}` : '',
      sale.observacaoEntrega ? `Entrega: ${sale.observacaoEntrega}` : '',
      sale.observacaoFinanceira ? `Comercial: ${sale.observacaoFinanceira}` : ''
    ].filter(Boolean);

    const items: CommercialPrintItem[] = (sale.itens ?? []).map((item) => ({
      code: `#${item.produtoId}`,
      name: item.descricao,
      quantity: Number(item.quantidade || 0),
      unit: 'UN',
      unitPrice: Number(item.precoUnitario || 0),
      discountValue: Number(item.descontoValor || 0),
      discountPercent: Number(item.descontoPercentual || 0),
      subtotal: Number(item.precoTotal || 0)
    }));

    const payments: CommercialPrintPayment[] = options.customPayments
      ?? (sale.pagamentos && sale.pagamentos.length > 0
        ? sale.pagamentos.map((p) => ({
            method: p.nome,
            amount: Number(p.valorPago || 0),
            installments: p.numeroParcelas,
            detail: p.bandeira || p.statusPagamento
          }))
        : [{ method: sale.status === 'AGUARDANDO_CAIXA' ? 'A definir no Caixa' : sale.status, amount: Number(sale.valorTotal || 0) }]);

    return {
      kind,
      title: options.titleOverride ?? `${KIND_TITLES[kind]} ${docNum}`,
      isSegundaVia,
      isFiscalDanfe: false,
      fiscalNotice: options.offlinePending
        ? 'SEM VALOR FISCAL · SINCRONIZAÇÃO OFFLINE PENDENTE'
        : 'COMPROVANTE COMERCIAL SEM VALOR FISCAL',
      company: {
        name: options.companyName || 'Apex Gestor PDV',
        cnpj: sale.filialCnpj || options.companyCnpj || undefined,
        address: options.companyAddress || undefined
      },
      client: {
        name: sale.clienteNome || 'Consumidor Final',
        document: options.clientDocument ? formatCpfCnpj(options.clientDocument) : undefined
      },
      documentNumber: docNum,
      issuedAt,
      sellerName: sale.usuarioNome || undefined,
      statusLabel: sale.status,
      items,
      subtotal: Number(sale.valorBruto ?? (sale.valorTotal + sale.desconto)),
      discount: Number(sale.desconto || 0),
      total: Number(sale.valorTotal || 0),
      payments,
      change: options.customChange ?? Number(sale.troco || 0),
      observations: obsParts.length > 0 ? obsParts.join(' | ') : undefined,
      openDrawer: options.openDrawer,
      footer: isSegundaVia
        ? '2ª VIA · Comprovante comercial sem valor fiscal'
        : 'Comprovante comercial sem valor fiscal',
      pdfSource: sale.idVenda > 0 ? { kind: 'sale', id: sale.idVenda } : undefined
    };
  }

  fromPosDraft(input: PosDraftPrintInput): CommercialPrintDocument {
    const kind: CommercialPrintDocumentKind = input.isQuote ? 'ORCAMENTO' : 'COMPROVANTE_VENDA';
    return {
      kind,
      title: input.title ?? (input.isQuote ? 'ORÇAMENTO DE BALCÃO' : 'COMPROVANTE DE PRÉ-VENDA'),
      isSegundaVia: false,
      isFiscalDanfe: false,
      fiscalNotice: 'DOCUMENTO NÃO FISCAL · CONFERÊNCIA INTERNA',
      company: {
        name: input.companyName || 'Apex Gestor PDV',
        cnpj: input.companyCnpj || undefined,
        address: input.companyAddress || undefined
      },
      client: {
        name: input.clientName || 'Consumidor Final',
        document: input.clientDocument ? formatCpfCnpj(input.clientDocument) : undefined,
        phone: input.clientPhone ? formatPhoneBr(input.clientPhone) : undefined
      },
      documentNumber: input.documentNumber || 'RASCUNHO-PDV',
      issuedAt: formatDateTimeBr(new Date()),
      sellerName: input.sellerName || undefined,
      validUntil: input.validUntil ? formatDateBr(input.validUntil) : undefined,
      paymentCondition: input.paymentCondition || 'A definir no Caixa',
      items: input.items,
      subtotal: input.subtotal,
      discount: input.discount,
      total: input.total,
      payments: [{ method: input.paymentCondition || 'A definir no Caixa', amount: input.total }],
      observations: input.observations || undefined,
      footer: 'Documento não fiscal · Conferência interna'
    };
  }

  toEscPosDocument(
    doc: CommercialPrintDocument,
    options: { columns?: number; openDrawer?: boolean } = {}
  ): ReceiptPrintDocument {
    const columns = options.columns ?? (this.selectedFormat() === '58MM' ? 32 : 42);
    return {
      header: {
        companyName: doc.company.name,
        cnpj: doc.company.cnpj,
        address: doc.company.address,
        title: doc.title,
        documentNumber: doc.documentNumber,
        issuedAt: doc.issuedAt,
        sellerName: doc.sellerName
      },
      clientName: doc.client.name,
      clientDocument: doc.client.document,
      validUntil: doc.validUntil,
      items: doc.items.map((item) => ({
        name: item.name,
        quantity: item.quantity,
        unit: item.unit || 'UN',
        unitPrice: item.unitPrice,
        discount: item.discountValue,
        total: item.subtotal
      })),
      subtotal: doc.subtotal,
      discount: doc.discount,
      freight: doc.freight,
      total: doc.total,
      payments: doc.payments.length > 0
        ? doc.payments.map((p) => ({ method: p.method, amount: p.amount }))
        : [{ method: doc.paymentCondition || 'A combinar', amount: doc.total }],
      change: doc.change,
      observations: doc.observations,
      secondCopy: doc.isSegundaVia,
      fiscalNotice: doc.fiscalNotice,
      qrCodeData: doc.qrCodeData,
      footer: doc.footer,
      columns,
      cut: true,
      openDrawer: options.openDrawer ?? doc.openDrawer
    };
  }

  async printEscPos(
    doc: CommercialPrintDocument,
    options: { format?: PrintPaperFormat; openDrawer?: boolean } = {}
  ): Promise<PrintExecutionResult> {
    const format = options.format ?? this.selectedFormat();
    const columns = format === '58MM' ? 32 : 42;
    const escPosDoc = this.toEscPosDocument(doc, { columns, openDrawer: options.openDrawer });
    const result = await this.hardware.printReceipt(escPosDoc);
    this.lastEscPosPreview.set(result.previewText);
    return result;
  }

  printBrowser(format?: PrintPaperFormat): void {
    if (!this.isBrowser) {
      return;
    }
    const resolved = format ?? this.selectedFormat();
    this.syncBodyPrintState(true, resolved);
    if (typeof globalThis.window?.print === 'function') {
      globalThis.window.print();
    }
  }

  downloadPdf(doc: CommercialPrintDocument, format?: PrintPaperFormat): Observable<Blob | null> {
    if (!doc.pdfSource || !this.transport) {
      return of(null);
    }
    const resolvedFormat = format ?? this.selectedFormat();
    const path = doc.pdfSource.kind === 'quote'
      ? `/api/v1/comercial/orcamentos/${doc.pdfSource.id}/proposta.pdf`
      : `/api/v1/vendas/${doc.pdfSource.id}/comprovante.pdf`;
    const params = this.transport.buildParams({
      formato: doc.pdfSource.kind === 'sale' ? resolvedFormat : undefined,
      segundaVia: doc.isSegundaVia ? 'true' : undefined
    });

    this.downloadingPdf.set(true);
    this.pdfError.set('');
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport!.http.get(this.transport!.config.apiUrl(path), {
          params,
          responseType: 'blob'
        })
      ),
      tap((blob) => {
        this.downloadingPdf.set(false);
        const filename = doc.pdfSource?.kind === 'quote'
          ? `orcamento-${doc.documentNumber || doc.pdfSource.id}.pdf`
          : `comprovante-${doc.documentNumber || doc.pdfSource?.id}-${resolvedFormat.toLowerCase()}.pdf`;
        this.triggerBlobDownload(blob, filename);
      })
    );
  }

  formatMoney(value: number): string {
    return formatCurrencyBrl(value);
  }

  formatItemQty(qty: number, unit: string): string {
    const decimals = Number.isInteger(qty) ? 0 : 3;
    return formatQuantity(qty, { minDecimals: decimals, maxDecimals: 3, unit });
  }

  private triggerBlobDownload(blob: Blob, filename: string): void {
    if (!this.isBrowser || typeof URL.createObjectURL !== 'function') {
      return;
    }
    const url = URL.createObjectURL(blob);
    const link = this.document.createElement('a');
    link.href = url;
    link.download = filename;
    link.rel = 'noopener';
    this.document.body?.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  private syncBodyPrintState(active: boolean, format: PrintPaperFormat): void {
    const body = this.document?.body;
    const root = this.document?.documentElement;
    if (body) {
      body.classList.toggle('apex-printing-modal', active);
    }
    if (root) {
      if (active) {
        root.setAttribute('data-print-format', format);
      } else {
        root.removeAttribute('data-print-format');
      }
    }
  }
}
