import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { AuthService } from '../auth.service';
import { HardwareManagerService } from '../hardware/hardware-manager.service';
import { OrcamentoComercial } from '../models/commercial.models';
import { Venda } from '../models/sales-pdv.models';
import { CommercialDocumentPrintService } from './commercial-document-print.service';

describe('CommercialDocumentPrintService', () => {
  let service: CommercialDocumentPrintService;
  let httpMock: HttpTestingController;

  const sampleQuote: OrcamentoComercial = {
    id: 15,
    numeroOrcamento: 'ORC-00000015',
    clienteId: 2,
    clienteNome: 'Construtora Alfa Ltda',
    clienteDocumento: '12345678000199',
    clienteTelefone: '11988887777',
    vendedorUsuarioId: 4,
    vendedorNome: 'Carlos Silva',
    validade: '2026-12-31',
    valorBruto: 100,
    valorDesconto: 10,
    valorFrete: 5,
    valorLiquido: 95,
    status: 'APROVADO',
    condicaoPagamentoDescricao: '30 dias',
    observacoes: 'Entregar na obra',
    criadoEm: '2026-12-06T10:30:00',
    itens: [
      {
        id: 1,
        produtoId: 9,
        codigoItem: 'CAB-25',
        descricaoItem: 'Cabo 2.5mm',
        unidadeMedida: 'M',
        quantidade: 10.5,
        valorUnitario: 10,
        descontoPercentual: 10,
        valorDesconto: 10,
        valorTotal: 90
      }
    ]
  };

  const sampleSale: Venda = {
    idVenda: 91,
    numeroVenda: 'V-1-00000091',
    clienteId: 2,
    clienteNome: 'Construtora Alfa Ltda',
    usuarioId: 4,
    usuarioNome: 'Carlos Silva',
    status: 'FINALIZADA',
    valorBruto: 100,
    valorTotal: 95,
    desconto: 5,
    troco: 5,
    empresaId: 1,
    filialId: 1,
    filialCnpj: '99888777000166',
    dataVenda: '2026-12-06T11:00:00',
    itens: [
      { produtoId: 9, descricao: 'Cabo 2.5mm', quantidade: 2.5, precoUnitario: 40, precoTotal: 95 }
    ],
    pagamentos: [
      { formaPagamentoId: 1, nome: 'Dinheiro', valorPago: 100, numeroParcelas: 1 }
    ]
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => `http://localhost:8080${p}` } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(true) } },
        { provide: AuthService, useValue: { user: () => ({ usuarioId: 4 }) } },
        HardwareManagerService,
        CommercialDocumentPrintService
      ]
    });
    service = TestBed.inject(CommercialDocumentPrintService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    service.closePreview();
    httpMock.verify();
  });

  it('builds quote and sale documents with all mandatory commercial fields and opens preview', () => {
    const quoteDoc = service.fromQuote(sampleQuote, {
      companyName: 'Apex Matriz',
      companyCnpj: '11.222.333/0001-44'
    });
    expect(quoteDoc.kind).toBe('ORCAMENTO');
    expect(quoteDoc.fiscalNotice).toContain('SEM VALOR FISCAL');
    expect(quoteDoc.client.document).toBe('12.345.678/0001-99');
    expect(quoteDoc.items[0].unit).toBe('M');
    expect(quoteDoc.items[0].quantity).toBe(10.5);

    service.openPreview(quoteDoc);
    expect(service.selectedFormat()).toBe('A4');
    expect(document.body.classList.contains('apex-printing-modal')).toBeTrue();

    service.setFormat('58MM');
    service.setSecondCopy(true);
    expect(service.effectiveDocument()?.isSegundaVia).toBeTrue();
    expect(service.effectiveDocument()?.title).toContain('2ª VIA');
    expect(document.documentElement.getAttribute('data-print-format')).toBe('58MM');

    const saleDoc = service.fromSale(sampleSale, { companyName: 'Apex Matriz', isSegundaVia: true });
    expect(saleDoc.documentNumber).toBe('V-1-00000091');
    expect(saleDoc.payments[0].method).toBe('Dinheiro');
    expect(saleDoc.change).toBe(5);
  });

  it('prints ESC/POS via HardwareManagerService and downloads backend PDFs', async () => {
    const quoteDoc = service.fromQuote(sampleQuote, { companyName: 'Apex Matriz', isSegundaVia: true });
    const result = await service.printEscPos(quoteDoc, { format: '80MM', openDrawer: false });
    expect(result.ok).toBeTrue();
    expect(result.previewText).toContain('*** 2a VIA ***');
    expect(result.previewText).toContain('ORC-00000015');
    expect(result.previewText).toContain('10,500 M');
    expect(result.previewText).toContain('Carlos Silva');

    service.downloadPdf(quoteDoc).subscribe((blob) => {
      expect(blob).not.toBeNull();
    });
    const req = httpMock.expectOne(
      (r) => r.url === 'http://localhost:8080/api/v1/comercial/orcamentos/15/proposta.pdf'
    );
    expect(req.request.params.get('segundaVia')).toBe('true');
    req.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    const saleDoc = service.fromSale(sampleSale, { companyName: 'Apex Matriz' });
    service.downloadPdf(saleDoc, '58MM').subscribe();
    const saleReq = httpMock.expectOne(
      (r) => r.url === 'http://localhost:8080/api/v1/vendas/91/comprovante.pdf'
    );
    expect(saleReq.request.params.get('formato')).toBe('58MM');
    saleReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
  });

  it('covers fallback mappings for minimal quote, sale, pos draft, browser print, and formatters', () => {
    const minQuoteDoc = service.fromQuote({
      id: 0,
      numeroOrcamento: '',
      clienteNome: '',
      cliente: { idCliente: 9, nomeRazao: 'Mercado Sol' },
      vendedorUsuarioId: 8,
      validade: '',
      valorBruto: 50,
      valorDesconto: 0,
      valorFrete: 0,
      valorLiquido: 50,
      status: 'RASCUNHO',
      itens: [
        { produtoId: 3, descricaoItem: 'Produto X', quantidade: 1, valorUnitario: 50, valorTotal: 50 }
      ]
    });
    expect(minQuoteDoc.client.name).toBe('Mercado Sol');
    expect(minQuoteDoc.sellerName).toBe('Vendedor #8');
    expect(minQuoteDoc.pdfSource).toBeUndefined();

    const saleWaitingDoc = service.fromSale({
      idVenda: 0,
      clienteId: 1,
      clienteNome: '',
      usuarioId: 1,
      usuarioNome: '',
      status: 'AGUARDANDO_CAIXA',
      valorTotal: 40,
      desconto: 0,
      empresaId: 1,
      filialId: 1,
      dataVenda: '2026-12-06T11:00:00',
      finalizadoEm: '2026-12-06T11:05:00',
      observacao: 'Geral',
      observacaoEntrega: 'Entrega',
      observacaoFinanceira: 'Fin',
      itens: [{ produtoId: 1, descricao: 'Item', quantidade: 1, precoUnitario: 40, precoTotal: 40 }],
      pagamentos: []
    });
    expect(saleWaitingDoc.client.name).toBe('Consumidor Final');
    expect(saleWaitingDoc.observations).toContain('Geral: Geral');
    expect(saleWaitingDoc.payments[0].method).toBe('A definir no Caixa');

    const quoteDraftDoc = service.fromPosDraft({
      isQuote: true,
      clientName: 'Consumidor',
      items: [{ name: 'Item', quantity: 1, unit: 'UN', unitPrice: 10, subtotal: 10 }],
      subtotal: 10,
      discount: 0,
      total: 10
    });
    expect(quoteDraftDoc.kind).toBe('ORCAMENTO');
    expect(quoteDraftDoc.title).toContain('ORÇAMENTO');

    let emptyBlob: Blob | null = new Blob();
    service.downloadPdf(quoteDraftDoc).subscribe((b) => (emptyBlob = b));
    expect(emptyBlob).toBeNull();

    const printSpy = spyOn(window, 'print').and.stub();
    service.printBrowser('58MM');
    expect(printSpy).toHaveBeenCalled();

    expect(service.formatMoney(12.5)).toContain('12,50');
    expect(service.formatItemQty(2, 'UN')).toContain('2');
    expect(service.formatItemQty(1.25, 'KG')).toContain('1,250');
  });

  it('builds picking list document from SeparacaoLoteResponse and downloads backend picking PDF', () => {
    const doc = service.fromSeparacaoLote(
      {
        id: 33,
        codigoLote: 'SEP-0033',
        tipoLote: 'AGRUPADA',
        modalidadeCanal: 'RETIRADA_EXPEDICAO',
        status: 'EM_SEPARACAO',
        prioridade: 1,
        separadorNome: 'Marcos',
        codigoRetirada: 'RET-9988',
        observacoes: 'Cliente aguardando',
        totalItens: 1,
        totalDivergenciasAbertas: 0,
        itens: [
          {
            id: 501,
            loteId: 33,
            produtoId: 9,
            codigoBarras: '7891000',
            descricaoProduto: 'Porcelanato 60x60',
            unidadeMedida: 'CX',
            localizacaoCodigo: 'RUA-A-02',
            ordemPicking: 1,
            quantidadeSolicitada: 10,
            quantidadeSeparada: 10,
            quantidadeFaltante: 0,
            fragil: true,
            cuidadosEspeciais: 'Manuseio vertical',
            status: 'SEPARADO',
            rateios: [
              { id: 1, agendamentoId: 4, agendamentoItemId: 8, numeroVenda: 'V-44', clienteNome: 'Obra Alpha', quantidadeRateada: 6 },
              { id: 2, agendamentoId: 5, agendamentoItemId: 9, numeroVenda: 'V-45', clienteNome: 'Obra Beta', quantidadeRateada: 4 }
            ]
          }
        ],
        divergencias: []
      },
      { companyName: 'Apex Matriz', companyCnpj: '11.222.333/0001-44' }
    );

    expect(doc.kind).toBe('LISTA_SEPARACAO');
    expect(doc.client.name).toContain('2 clientes');
    expect(doc.qrCodeData).toBe('APEX-SEP|33|SEP-0033');
    expect(doc.observations).not.toContain('RET-9988');
    expect(doc.items[0].name).toContain('[RUA-A-02]');
    expect(doc.items[0].code).toContain('FRÁGIL');
    expect(doc.items[0].code).toContain('Rateio:');

    service.openPreview(doc);
    expect(service.selectedFormat()).toBe('A4');

    service.downloadPdf(doc).subscribe((blob) => expect(blob).not.toBeNull());
    const req = httpMock.expectOne('http://localhost:8080/api/logistica/separacoes/33/pdf');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
  });

  it('builds ORDEM_ENTREGA (sem valores financeiros), ROMANEIO (FIFO e consolidado) e RELATORIO_CARREGAMENTO LIFO com download PDF', () => {
    const ordemDoc = service.fromOrdemEntrega(
      {
        id: 501,
        numeroOrdem: 'OE-000501',
        qrToken: 'QR-OE-501',
        vendaIds: [10, 11],
        clienteNome: 'Construtora Alfa',
        clienteDocumento: '12345678000199',
        destinatarioNome: 'Eng. Roberto',
        destinatarioTelefone: '11999998888',
        enderecoEntregaResumo: 'Av. Brasil, 500',
        enderecoReferencia: 'Portao 2',
        janelaNome: 'Manha',
        status: 'AGUARDANDO_CARREGAMENTO',
        pesoTotalKg: 120.5,
        volumeTotalM3: 1.25,
        quantidadeVolumes: 4,
        valorFrete: 999.99,
        dataProgramada: '2026-12-18',
        reimpressoesCount: 1,
        emitidaPor: 'Despachante',
        itens: [
          {
            id: 1,
            produtoId: 9,
            numeroVenda: 'V-10',
            descricaoProduto: 'Cimento CP-II',
            unidadeMedida: 'SC',
            quantidadeProgramada: 10,
            quantidadeCarregada: 0,
            quantidadeEntregue: 0,
            quantidadeRetornada: 0,
            fragil: true
          }
        ],
        volumes: [],
        documentos: [{ id: 1, tipoDocumento: 'NFE', numeroDocumento: 'NF-888' }]
      },
      { companyName: 'Apex Log' }
    );

    expect(ordemDoc.kind).toBe('ORDEM_ENTREGA');
    expect(ordemDoc.hideFinancialValues).toBeTrue();
    expect(ordemDoc.isSegundaVia).toBeTrue();
    expect(ordemDoc.total).toBe(0);
    expect(ordemDoc.qrCodeData).toBe('QR-OE-501');
    expect(ordemDoc.observations).not.toContain('999');

    service.openPreview(ordemDoc);
    expect(service.selectedFormat()).toBe('A4');

    service.downloadPdf(ordemDoc).subscribe((blob) => expect(blob).not.toBeNull());
    const ordPdfReq = httpMock.expectOne('http://localhost:8080/api/logistica/ordens-entrega/501/pdf');
    expect(ordPdfReq.request.responseType).toBe('blob');
    ordPdfReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    const sampleCarga = {
      id: 701,
      numeroRomaneio: 'ROM-000701',
      codigoManifesto: 'MAN-701',
      status: 'PLANEJADA' as const,
      veiculoPlaca: 'ABC1D23',
      veiculoModelo: 'HR Hyundai',
      motoristaNome: 'Carlos Motorista',
      motoristaCnh: '12345678900',
      rotaNome: 'Rota Sul',
      regiaoNome: 'Zona Sul',
      dataProgramada: '2026-12-18',
      capacidade: {
        pesoTotalKg: 800,
        capacidadePesoUtilKg: 1500,
        ocupacaoPesoPct: 53.3,
        volumeTotalM3: 4.5,
        capacidadeVolumeM3: 10,
        ocupacaoVolumePct: 45,
        volumesTotais: 12,
        capacidadeVolumesMax: 30,
        sobrecargaDetectada: false,
        sobrecargaAutorizada: false
      },
      reimpressoesCount: 2,
      ajudantes: [{ id: 1, ajudanteId: 5, nome: 'Pedro Ajudante' }],
      paradas: [
        {
          id: 1,
          ordemEntregaId: 501,
          numeroOrdem: 'OE-000501',
          statusOrdem: 'AGUARDANDO_CARREGAMENTO' as const,
          sequenciaEntregaFifo: 1,
          ordemCarregamentoLifo: 2,
          clienteNome: 'Cliente A',
          enderecoResumo: 'Rua 1',
          prioridade: 1,
          statusParada: 'PENDENTE' as const,
          carregada: false,
          pesoTotalKg: 300,
          volumeTotalM3: 1.5,
          quantidadeVolumes: 5,
          vendaIds: [10]
        },
        {
          id: 2,
          ordemEntregaId: 502,
          numeroOrdem: 'OE-000502',
          statusOrdem: 'AGUARDANDO_CARREGAMENTO' as const,
          sequenciaEntregaFifo: 2,
          ordemCarregamentoLifo: 1,
          clienteNome: 'Cliente B',
          enderecoResumo: 'Rua 2',
          prioridade: 2,
          statusParada: 'PENDENTE' as const,
          carregada: false,
          pesoTotalKg: 500,
          volumeTotalM3: 3,
          quantidadeVolumes: 7,
          vendaIds: [11]
        }
      ],
      registrosCarregamento: []
    };

    const romaneioFifo = service.fromRomaneio(sampleCarga);
    expect(romaneioFifo.kind).toBe('ROMANEIO');
    expect(romaneioFifo.hideFinancialValues).toBeTrue();
    expect(romaneioFifo.items[0].name).toBe('Cliente A');

    const romaneioClientes = service.fromRomaneio(sampleCarga, {
      agruparPorCliente: true,
      consolidado: {
        cargaId: 701,
        numeroRomaneio: 'ROM-000701',
        codigoManifesto: 'MAN-701',
        dataProgramada: '2026-12-18',
        totalClientes: 1,
        totalOrdens: 2,
        totalPedidos: 2,
        pesoTotalKg: 800,
        volumeTotalM3: 4.5,
        volumesTotais: 12,
        clientes: [
          {
            clienteId: 1,
            clienteNome: 'Cliente Consolidado',
            primeiraSequenciaFifo: 1,
            ordemEntregaIds: [501],
            numerosOrdem: ['OE-000501'],
            vendaIds: [10],
            numerosVenda: ['V-10'],
            documentosFiscais: ['NF-888'],
            pesoTotalKg: 800,
            volumeTotalM3: 4.5,
            volumesTotais: 12,
            itensConsolidados: [
              {
                produtoId: 9,
                descricaoProduto: 'Cimento',
                unidadeMedida: 'SC',
                quantidadeTotal: 20,
                vendaIds: [10],
                numerosVenda: ['V-10'],
                fragil: false
              }
            ]
          }
        ]
      }
    });
    expect(romaneioClientes.title).toContain('CONSOLIDADO POR CLIENTE');
    service.downloadPdf(romaneioClientes).subscribe((blob) => expect(blob).not.toBeNull());
    const romReq = httpMock.expectOne(
      (r) => r.url === 'http://localhost:8080/api/logistica/cargas/701/romaneio/pdf'
    );
    expect(romReq.request.params.get('agruparPorCliente')).toBe('true');
    romReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));

    const lifoDoc = service.fromRelatorioCarregamento(sampleCarga);
    expect(lifoDoc.kind).toBe('RELATORIO_CARREGAMENTO');
    expect(lifoDoc.items[0].code).toContain('CARREGAR #1');
    expect(lifoDoc.items[0].name).toContain('Cliente B');

    service.downloadPdf(lifoDoc).subscribe((blob) => expect(blob).not.toBeNull());
    const lifoReq = httpMock.expectOne('http://localhost:8080/api/logistica/cargas/701/carregamento/pdf');
    expect(lifoReq.request.responseType).toBe('blob');
    lifoReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
  });
});
