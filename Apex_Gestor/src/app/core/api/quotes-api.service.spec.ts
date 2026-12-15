import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { AuthService } from '../auth.service';
import {
  CriarOrcamentoComercialRequest,
  OrcamentoComercial,
  OrcamentoConversaoVendaPayload
} from '../models/commercial.models';
import { QuotesApiService } from './quotes-api.service';

describe('QuotesApiService', () => {
  let service: QuotesApiService;
  let httpMock: HttpTestingController;

  const sampleQuote: OrcamentoComercial = {
    id: 42,
    numeroOrcamento: 'ORC-00000042',
    clienteId: 10,
    clienteNome: 'Empresa Cliente Ltda',
    clienteDocumento: '12.345.678/0001-99',
    clienteTelefone: '11999990000',
    validade: '2026-12-31',
    valorBruto: 250,
    valorDesconto: 12.5,
    valorFrete: 0,
    valorLiquido: 237.5,
    status: 'RASCUNHO',
    itens: [
      {
        id: 1,
        ordem: 1,
        produtoId: 5,
        descricaoItem: 'Cabo Flexivel 2.5mm',
        unidadeMedida: 'M',
        quantidade: 10.5,
        valorUnitario: 23.81,
        descontoPercentual: 5,
        valorDesconto: 12.5,
        valorTotal: 237.5
      }
    ]
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ApiConfigService,
          useValue: { apiUrl: (path: string) => `http://localhost:8080${path}` }
        },
        {
          provide: ApiReadinessService,
          useValue: { waitForApi: () => of(true) }
        },
        {
          provide: AuthService,
          useValue: { user: () => ({ usuarioId: 1 }) }
        }
      ]
    });
    service = TestBed.inject(QuotesApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('lists quotes with filters and normalizes paged responses', () => {
    service.list({ status: 'APROVADO', q: 'Cliente', page: 1, size: 10 }).subscribe((page) => {
      expect(page.content.length).toBe(1);
      expect(page.content[0].numeroOrcamento).toBe('ORC-00000042');
      expect(page.totalElements).toBe(1);
    });

    const req = httpMock.expectOne((r) => r.url === 'http://localhost:8080/api/v1/comercial/orcamentos');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('status')).toBe('APROVADO');
    expect(req.request.params.get('q')).toBe('Cliente');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('10');
    req.flush({
      content: [sampleQuote],
      totalElements: 1,
      totalPages: 1,
      number: 1,
      size: 10
    });
  });

  it('creates and updates quotes with Idempotency-Key and PUT /{id}', () => {
    const payload: CriarOrcamentoComercialRequest = {
      clienteId: 10,
      clienteNome: 'Empresa Cliente Ltda',
      validade: '2026-12-31',
      itens: [
        {
          produtoId: 5,
          descricaoItem: 'Cabo Flexivel 2.5mm',
          unidadeMedida: 'M',
          quantidade: 0.5,
          valorUnitario: 20
        }
      ]
    };

    service.create(payload, 'idem-quote-1').subscribe((created) => {
      expect(created.id).toBe(42);
    });
    const createReq = httpMock.expectOne('http://localhost:8080/api/v1/comercial/orcamentos');
    expect(createReq.request.method).toBe('POST');
    expect(createReq.request.headers.get('Idempotency-Key')).toBe('idem-quote-1');
    createReq.flush(sampleQuote);

    service.update(42, payload).subscribe((updated) => {
      expect(updated.id).toBe(42);
    });
    const updateReq = httpMock.expectOne('http://localhost:8080/api/v1/comercial/orcamentos/42');
    expect(updateReq.request.method).toBe('PUT');
    updateReq.flush(sampleQuote);
  });

  it('handles approve, reject, cancel, convertToSale, and downloadPdf endpoints', () => {
    service.approve(42).subscribe((res) => expect(res.status).toBe('APROVADO'));
    const appReq = httpMock.expectOne('http://localhost:8080/api/v1/comercial/orcamentos/42/aprovar');
    expect(appReq.request.method).toBe('POST');
    appReq.flush({ ...sampleQuote, status: 'APROVADO' });

    service.reject(42, 'Cliente desistiu').subscribe((res) => expect(res.status).toBe('RECUSADO'));
    const rejReq = httpMock.expectOne('http://localhost:8080/api/v1/comercial/orcamentos/42/recusar');
    expect(rejReq.request.method).toBe('POST');
    expect(rejReq.request.body).toEqual({ motivo: 'Cliente desistiu' });
    rejReq.flush({ ...sampleQuote, status: 'RECUSADO' });

    service.cancel(42).subscribe((res) => expect(res.status).toBe('CANCELADO'));
    const canReq = httpMock.expectOne('http://localhost:8080/api/v1/comercial/orcamentos/42/cancelar');
    expect(canReq.request.method).toBe('POST');
    canReq.flush({ ...sampleQuote, status: 'CANCELADO' });

    const convPayload: OrcamentoConversaoVendaPayload = {
      orcamentoId: 42,
      numeroOrcamento: 'ORC-00000042',
      vendaConvertidaId: 901,
      numeroVenda: 'V-1-00000901',
      valorBruto: 250,
      valorDesconto: 12.5,
      valorFrete: 0,
      valorLiquido: 237.5,
      status: 'CONVERTIDO',
      jaConvertidoIdempotente: false,
      itens: sampleQuote.itens
    };
    service.convertToSale(42, {}, 'idem-conv-1').subscribe((res) => {
      expect(res.vendaConvertidaId).toBe(901);
      expect(res.status).toBe('CONVERTIDO');
    });
    const convReq = httpMock.expectOne('http://localhost:8080/api/v1/comercial/orcamentos/42/converter-venda');
    expect(convReq.request.method).toBe('POST');
    expect(convReq.request.headers.get('Idempotency-Key')).toBe('idem-conv-1');
    convReq.flush(convPayload);

    service.downloadPdf(42, true).subscribe((blob) => {
      expect(blob.size).toBeGreaterThan(0);
    });
    const pdfReq = httpMock.expectOne(
      (r) => r.url === 'http://localhost:8080/api/v1/comercial/orcamentos/42/proposta.pdf'
    );
    expect(pdfReq.request.method).toBe('GET');
    expect(pdfReq.request.params.get('segundaVia')).toBe('true');
    expect(pdfReq.request.responseType).toBe('blob');
    pdfReq.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
  });
});
