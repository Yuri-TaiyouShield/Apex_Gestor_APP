import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, computed, inject, signal } from '@angular/core';
import { Observable, of, switchMap, tap } from 'rxjs';

import { ApiTransportService } from '../api/api-transport.service';
import { formatCpfCnpj, formatCurrencyBrl, formatDateBr, formatDateTimeBr, formatPhoneBr, formatQuantity } from '../formatters';
import { HardwareManagerService } from '../hardware/hardware-manager.service';
import { PrintExecutionResult, ReceiptPrintDocument } from '../hardware/hardware.ports';
import { OrcamentoComercial } from '../models/commercial.models';
import {
  CargaResponse,
  OrdemEntregaResponse,
  RomaneioConsolidadoClientesResponse,
  SeparacaoLoteResponse
} from '../models/logistics.models';
import { Venda } from '../models/sales-pdv.models';

export type PrintPaperFormat = 'A4' | '80MM' | '58MM';

export type CommercialPrintDocumentKind =
  | 'ORCAMENTO'
  | 'PROPOSTA'
  | 'COMPROVANTE_VENDA'
  | 'COMPROVANTE_PAGAMENTO'
  | 'RECIBO'
  | 'LISTA_SEPARACAO'
  | 'ORDEM_ENTREGA'
  | 'ROMANEIO'
  | 'RELATORIO_CARREGAMENTO';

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
  hideFinancialValues?: boolean;
  operationalSummary?: string;
  pdfSource?: {
    kind: 'quote' | 'sale' | 'separacao' | 'ordem_entrega' | 'romaneio' | 'carregamento_lifo';
    id: number;
    agruparPorCliente?: boolean;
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
  RECIBO: 'RECIBO COMERCIAL',
  LISTA_SEPARACAO: 'LISTA DE SEPARAÇÃO (PICKING)',
  ORDEM_ENTREGA: 'ORDEM DE ENTREGA',
  ROMANEIO: 'ROMANEIO DE CARGA',
  RELATORIO_CARREGAMENTO: 'RELATÓRIO DE CARREGAMENTO (LIFO)'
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
    const a4Kinds: CommercialPrintDocumentKind[] = [
      'ORCAMENTO',
      'PROPOSTA',
      'LISTA_SEPARACAO',
      'ORDEM_ENTREGA',
      'ROMANEIO',
      'RELATORIO_CARREGAMENTO'
    ];
    const resolvedFormat = defaultFormat ?? (a4Kinds.includes(doc.kind) ? 'A4' : '80MM');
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

  fromSeparacaoLote(
    lote: SeparacaoLoteResponse,
    options: { companyName?: string; companyCnpj?: string } = {}
  ): CommercialPrintDocument {
    const orderedItems = [...(lote.itens ?? [])].sort(
      (a, b) => a.ordemPicking - b.ordemPicking || a.id - b.id
    );
    const rateioClients = Array.from(
      new Set(
        orderedItems
          .flatMap((it) => it.rateios ?? [])
          .map((r) => r.clienteNome)
          .filter((name): name is string => Boolean(name && name.trim()))
      )
    );
    const items: CommercialPrintItem[] = orderedItems.map((it) => {
      const loc = it.localizacaoCodigo ? `[${it.localizacaoCodigo}] ` : '';
      const flags = [
        it.fragil ? 'FRÁGIL' : '',
        it.cuidadosEspeciais ? it.cuidadosEspeciais : '',
        it.loteProduto ? `Lote ${it.loteProduto}` : '',
        it.numeroSerie ? `NS ${it.numeroSerie}` : ''
      ].filter(Boolean);
      const rateioTxt = (it.rateios ?? [])
        .map((r) => `${r.numeroVenda || r.codigoAgendamento || '#' + r.agendamentoId}: ${r.quantidadeRateada ?? 0}`)
        .join(' | ');
      const codeParts = [
        it.codigoBarras || it.codigoInterno || `#${it.produtoId}`,
        flags.join(' · '),
        rateioTxt ? `Rateio: ${rateioTxt}` : ''
      ].filter(Boolean);
      return {
        code: codeParts.join(' — '),
        name: `${loc}${it.descricaoProduto}`,
        quantity: Number(it.quantidadeSolicitada ?? 0),
        unit: (it.unidadeMedida || 'UN').trim().toUpperCase(),
        unitPrice: Number(it.quantidadeSeparada ?? 0),
        subtotal: Number(it.quantidadeFaltante ?? 0)
      };
    });

    const canalLabel =
      lote.modalidadeCanal === 'RETIRADA_EXPEDICAO'
        ? 'RETIRA EXPEDIÇÃO (EXPRESSO)'
        : lote.modalidadeCanal === 'ENTREGA_DOMICILIO'
          ? 'ENTREGA EM DOMICÍLIO'
          : String(lote.modalidadeCanal || 'LOGÍSTICA');
    const obsLines = [
      `Canal: ${canalLabel} · Tipo: ${lote.tipoLote} · Prioridade: P${lote.prioridade}`,
      lote.observacoes ? `Obs.: ${lote.observacoes}` : ''
    ].filter(Boolean);

    return {
      kind: 'LISTA_SEPARACAO',
      title: `LISTA DE SEPARAÇÃO · ${lote.codigoLote}`,
      isSegundaVia: false,
      isFiscalDanfe: false,
      fiscalNotice: 'DOCUMENTO OPERACIONAL DE EXPEDIÇÃO · QR CODE ISO-18004 NO PDF',
      company: {
        name: options.companyName || 'Apex Gestor Logística',
        cnpj: options.companyCnpj || undefined
      },
      client: {
        name:
          rateioClients.length === 1
            ? rateioClients[0]
            : rateioClients.length > 1
              ? `Lote Consolidado (${rateioClients.length} clientes)`
              : 'Expedição Interna'
      },
      documentNumber: lote.codigoLote,
      issuedAt: lote.criadoEm ? formatDateTimeBr(lote.criadoEm) : formatDateTimeBr(new Date()),
      sellerName: lote.separadorNome || (lote.separadorUsuarioId ? `Separador #${lote.separadorUsuarioId}` : undefined),
      statusLabel: lote.status,
      items,
      subtotal: items.reduce((acc, it) => acc + it.quantity, 0),
      discount: 0,
      total: items.length,
      payments: [],
      observations: obsLines.join('\n'),
      qrCodeData: `APEX-SEP|${lote.id}|${lote.codigoLote}`,
      footer: 'Baixe o PDF oficial para imprimir o QR Code ISO-18004 e quadro de rateio completo.',
      pdfSource: lote.id > 0 ? { kind: 'separacao', id: lote.id } : undefined
    };
  }

  fromOrdemEntrega(
    ordem: OrdemEntregaResponse,
    options: { companyName?: string; companyCnpj?: string } = {}
  ): CommercialPrintDocument {
    const items: CommercialPrintItem[] = (ordem.itens ?? []).map((it) => {
      const details = [
        it.codigoBarras || `#${it.produtoId}`,
        it.numeroVenda ? `Pedido ${it.numeroVenda}` : '',
        it.loteProduto ? `Lote ${it.loteProduto}` : '',
        it.numeroSerie ? `NS ${it.numeroSerie}` : '',
        it.fragil ? 'FRÁGIL' : ''
      ].filter(Boolean);
      return {
        code: details.join(' · '),
        name: it.descricaoProduto,
        quantity: Number(it.quantidadeProgramada || 0),
        unit: (it.unidadeMedida || 'UN').trim().toUpperCase(),
        unitPrice: 0,
        subtotal: 0
      };
    });

    const docsText = (ordem.documentos ?? [])
      .map((d) => `${d.tipoDocumento} ${d.numeroDocumento}`)
      .join(', ');
    const obsLines = [
      ordem.enderecoEntregaResumo ? `Endereço: ${ordem.enderecoEntregaResumo}` : '',
      ordem.enderecoReferencia ? `Ref.: ${ordem.enderecoReferencia}` : '',
      ordem.enderecoInstrucoesAcesso ? `Acesso: ${ordem.enderecoInstrucoesAcesso}` : '',
      ordem.janelaNome ? `Janela: ${ordem.janelaNome}` : '',
      ordem.dataProgramada ? `Data Programada: ${formatDateBr(ordem.dataProgramada)}` : '',
      docsText ? `Documentos vinculados: ${docsText}` : '',
      ordem.instrucoesManuseio ? `Manuseio: ${ordem.instrucoesManuseio}` : '',
      ordem.observacaoMotorista ? `Obs. Motorista: ${ordem.observacaoMotorista}` : ''
    ].filter(Boolean);

    return {
      kind: 'ORDEM_ENTREGA',
      title: `ORDEM DE ENTREGA · ${ordem.numeroOrdem}`,
      isSegundaVia: (ordem.reimpressoesCount ?? 0) > 0,
      isFiscalDanfe: false,
      hideFinancialValues: true,
      fiscalNotice: 'DOCUMENTO OPERACIONAL SEM VALORES FINANCEIROS · QR CODE NO PDF',
      company: {
        name: options.companyName || 'Apex Gestor Logística',
        cnpj: options.companyCnpj || undefined
      },
      client: {
        name: ordem.destinatarioNome || ordem.clienteNome || 'Destinatário',
        document: ordem.clienteDocumento ? formatCpfCnpj(ordem.clienteDocumento) : undefined,
        phone: ordem.destinatarioTelefone ? formatPhoneBr(ordem.destinatarioTelefone) : undefined,
        address: ordem.enderecoEntregaResumo || undefined
      },
      documentNumber: ordem.numeroOrdem,
      issuedAt: ordem.emitidaEm ? formatDateTimeBr(ordem.emitidaEm) : formatDateTimeBr(new Date()),
      sellerName: ordem.emitidaPor || undefined,
      statusLabel: ordem.status,
      items,
      subtotal: 0,
      discount: 0,
      total: 0,
      payments: [],
      operationalSummary: `${ordem.quantidadeVolumes} vol. · ${Number(ordem.pesoTotalKg || 0).toFixed(2)} kg · ${Number(ordem.volumeTotalM3 || 0).toFixed(3)} m³ · Reimpressões: ${ordem.reimpressoesCount ?? 0}`,
      observations: obsLines.join('\n') || undefined,
      qrCodeData: ordem.qrToken,
      footer: 'Sem valores financeiros · Baixe o PDF oficial para imprimir o QR Code de rastreio.',
      pdfSource: ordem.id > 0 ? { kind: 'ordem_entrega', id: ordem.id } : undefined
    };
  }

  fromRomaneio(
    carga: CargaResponse,
    options: {
      companyName?: string;
      companyCnpj?: string;
      agruparPorCliente?: boolean;
      consolidado?: RomaneioConsolidadoClientesResponse | null;
    } = {}
  ): CommercialPrintDocument {
    const agrupar = Boolean(options.agruparPorCliente);
    const items: CommercialPrintItem[] = agrupar && options.consolidado
      ? options.consolidado.clientes.flatMap((cli) =>
          (cli.itensConsolidados ?? []).map((it) => ({
            code: `FIFO #${cli.primeiraSequenciaFifo} · ${cli.clienteNome || 'Cliente'} · Pedidos: ${(it.numerosVenda ?? []).join(', ') || '-'}${it.fragil ? ' · FRÁGIL' : ''}`,
            name: it.descricaoProduto,
            quantity: Number(it.quantidadeTotal || 0),
            unit: (it.unidadeMedida || 'UN').trim().toUpperCase(),
            unitPrice: 0,
            subtotal: 0
          }))
        )
      : [...(carga.paradas ?? [])]
          .sort((a, b) => a.sequenciaEntregaFifo - b.sequenciaEntregaFifo)
          .map((p) => ({
            code: `FIFO #${p.sequenciaEntregaFifo} · LIFO #${p.ordemCarregamentoLifo} · ${p.numeroOrdem} · ${Number(p.pesoTotalKg || 0).toFixed(1)} kg · ${p.enderecoResumo || ''}`,
            name: p.clienteNome || `Ordem ${p.numeroOrdem}`,
            quantity: Number(p.quantidadeVolumes || 0),
            unit: 'VOL',
            unitPrice: 0,
            subtotal: 0
          }));

    const ajudantesText = (carga.ajudantes ?? []).map((a) => a.nome).join(', ');
    const obsLines = [
      `Veículo: ${carga.veiculoPlaca || '-'} ${carga.veiculoModelo || ''}`.trim(),
      `Motorista: ${carga.motoristaNome || '-'}${carga.motoristaCnh ? ` (CNH ${carga.motoristaCnh})` : ''}`,
      ajudantesText ? `Ajudantes: ${ajudantesText}` : '',
      carga.rotaNome ? `Rota: ${carga.rotaNome}` : '',
      carga.regiaoNome ? `Região: ${carga.regiaoNome}` : '',
      carga.observacoes ? `Obs.: ${carga.observacoes}` : ''
    ].filter(Boolean);

    return {
      kind: 'ROMANEIO',
      title: `${agrupar ? 'ROMANEIO CONSOLIDADO POR CLIENTE' : 'ROMANEIO DE CARGA (FIFO)'} · ${carga.numeroRomaneio}`,
      isSegundaVia: (carga.reimpressoesCount ?? 0) > 0,
      isFiscalDanfe: false,
      hideFinancialValues: true,
      fiscalNotice: 'DOCUMENTO OPERACIONAL DE EXPEDIÇÃO · SEM VALORES FINANCEIROS',
      company: {
        name: options.companyName || 'Apex Gestor Logística',
        cnpj: options.companyCnpj || undefined
      },
      client: {
        name: carga.rotaNome || carga.regiaoNome || `Carga ${carga.numeroRomaneio}`
      },
      documentNumber: carga.numeroRomaneio,
      issuedAt: carga.dataProgramada ? formatDateBr(carga.dataProgramada) : formatDateTimeBr(new Date()),
      sellerName: carga.motoristaNome || undefined,
      statusLabel: carga.status,
      items,
      subtotal: 0,
      discount: 0,
      total: 0,
      payments: [],
      operationalSummary: `${carga.paradas?.length ?? 0} paradas · ${carga.capacidade?.volumesTotais ?? 0} vol. · ${Number(carga.capacidade?.pesoTotalKg ?? 0).toFixed(2)} kg · ${Number(carga.capacidade?.volumeTotalM3 ?? 0).toFixed(3)} m³ · Reimpressões: ${carga.reimpressoesCount ?? 0}`,
      observations: obsLines.join('\n') || undefined,
      qrCodeData: carga.codigoManifesto || carga.numeroRomaneio,
      footer: 'Baixe o PDF oficial para imprimir o romaneio completo com QR Code e auditoria de reimpressão.',
      pdfSource: carga.id > 0 ? { kind: 'romaneio', id: carga.id, agruparPorCliente: agrupar } : undefined
    };
  }

  fromRelatorioCarregamento(
    carga: CargaResponse,
    options: { companyName?: string; companyCnpj?: string } = {}
  ): CommercialPrintDocument {
    const items: CommercialPrintItem[] = [...(carga.paradas ?? [])]
      .sort((a, b) => a.ordemCarregamentoLifo - b.ordemCarregamentoLifo)
      .map((p) => ({
        code: `CARREGAR #${p.ordemCarregamentoLifo} (Entrega FIFO #${p.sequenciaEntregaFifo}) · ${p.numeroOrdem} · ${Number(p.pesoTotalKg || 0).toFixed(1)} kg · ${p.carregada ? 'CARREGADA' : 'PENDENTE'}`,
        name: `${p.clienteNome || 'Cliente'} · ${p.enderecoResumo || ''}`.trim(),
        quantity: Number(p.quantidadeVolumes || 0),
        unit: 'VOL',
        unitPrice: 0,
        subtotal: 0
      }));

    return {
      kind: 'RELATORIO_CARREGAMENTO',
      title: `PLANO DE CARREGAMENTO LIFO · ${carga.numeroRomaneio}`,
      isSegundaVia: (carga.reimpressoesCount ?? 0) > 0,
      isFiscalDanfe: false,
      hideFinancialValues: true,
      fiscalNotice: 'SEQUÊNCIA LIFO: ÚLTIMA ENTREGA ENTRA PRIMEIRO NO VEÍCULO',
      company: {
        name: options.companyName || 'Apex Gestor Logística',
        cnpj: options.companyCnpj || undefined
      },
      client: {
        name: `${carga.veiculoPlaca || 'Veículo'} · ${carga.motoristaNome || 'Motorista'}`
      },
      documentNumber: carga.numeroRomaneio,
      issuedAt: carga.dataProgramada ? formatDateBr(carga.dataProgramada) : formatDateTimeBr(new Date()),
      sellerName: carga.motoristaNome || undefined,
      statusLabel: carga.status,
      items,
      subtotal: 0,
      discount: 0,
      total: 0,
      payments: [],
      operationalSummary: `${carga.paradas?.length ?? 0} paradas LIFO · ${carga.capacidade?.volumesTotais ?? 0} vol. · ${Number(carga.capacidade?.pesoTotalKg ?? 0).toFixed(2)} kg · Reimpressões: ${carga.reimpressoesCount ?? 0}`,
      observations: carga.observacoes || undefined,
      qrCodeData: carga.codigoManifesto || carga.numeroRomaneio,
      footer: 'Plano de carregamento LIFO · Baixe o PDF oficial com QR Code de expedição.',
      pdfSource: carga.id > 0 ? { kind: 'carregamento_lifo', id: carga.id } : undefined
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
    const { kind, id, agruparPorCliente } = doc.pdfSource;
    let path: string;
    let params = undefined;
    let filename: string;
    const docSlug = doc.documentNumber || String(id);

    switch (kind) {
      case 'quote':
        path = `/api/v1/comercial/orcamentos/${id}/proposta.pdf`;
        params = this.transport.buildParams({ segundaVia: doc.isSegundaVia ? 'true' : undefined });
        filename = `orcamento-${docSlug}.pdf`;
        break;
      case 'separacao':
        path = `/api/logistica/separacoes/${id}/pdf`;
        filename = `separacao-${docSlug}.pdf`;
        break;
      case 'ordem_entrega':
        path = `/api/logistica/ordens-entrega/${id}/pdf`;
        filename = `ordem-entrega-${docSlug}.pdf`;
        break;
      case 'romaneio':
        path = `/api/logistica/cargas/${id}/romaneio/pdf`;
        params = this.transport.buildParams({ agruparPorCliente: Boolean(agruparPorCliente) });
        filename = agruparPorCliente ? `romaneio-clientes-${docSlug}.pdf` : `romaneio-${docSlug}.pdf`;
        break;
      case 'carregamento_lifo':
        path = `/api/logistica/cargas/${id}/carregamento/pdf`;
        filename = `carregamento-lifo-${docSlug}.pdf`;
        break;
      default:
        path = `/api/v1/vendas/${id}/comprovante.pdf`;
        params = this.transport.buildParams({
          formato: resolvedFormat,
          segundaVia: doc.isSegundaVia ? 'true' : undefined
        });
        filename = `comprovante-${docSlug}-${resolvedFormat.toLowerCase()}.pdf`;
        break;
    }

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
