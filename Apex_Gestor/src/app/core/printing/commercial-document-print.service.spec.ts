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
});
