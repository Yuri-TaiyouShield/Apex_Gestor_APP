import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { ApiConfigService } from '../api-config.service';
import { ApiReadinessService } from '../api-readiness.service';
import { ApiTransportService } from './api-transport.service';
import { CatalogApiService } from './catalog-api.service';

describe('CatalogApiService', () => {
  let service: CatalogApiService;
  let httpMock: HttpTestingController;
  let transport: ApiTransportService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ApiConfigService, useValue: { apiUrl: (p: string) => `http://localhost:8080${p}` } },
        { provide: ApiReadinessService, useValue: { waitForApi: () => of(true) } },
        ApiTransportService,
        CatalogApiService
      ]
    });
    service = TestBed.inject(CatalogApiService);
    httpMock = TestBed.inject(HttpTestingController);
    transport = TestBed.inject(ApiTransportService);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('wires productsPage, clientsPage, and suppliersPage to /paginado endpoints', () => {
    let prodPage: unknown;
    service.productsPage({ page: 1, size: 15, q: 'cabo', status: '1' }).subscribe((res) => (prodPage = res));
    const reqProd = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/produtos/paginado'
        && req.params.get('page') === '1'
        && req.params.get('size') === '15'
        && req.params.get('q') === 'cabo'
        && req.params.get('status') === '1'
    );
    expect(reqProd.request.method).toBe('GET');
    reqProd.flush({ content: [{ idProduto: 1 }], totalElements: 1, totalPages: 1, number: 1, size: 15 });
    expect((prodPage as { content: unknown[] }).content.length).toBe(1);

    let cliPage: unknown;
    service.clientsPage({ page: 0, size: 20, sort: 'nomeRazao,asc' }).subscribe((res) => (cliPage = res));
    const reqCli = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/clientes/paginado'
        && req.params.get('page') === '0'
        && req.params.get('size') === '20'
        && req.params.get('sort') === 'nomeRazao,asc'
    );
    expect(reqCli.request.method).toBe('GET');
    reqCli.flush({ content: [{ idCliente: 2 }], totalElements: 1, totalPages: 1, number: 0, size: 20 });
    expect((cliPage as { content: unknown[] }).content.length).toBe(1);

    let supPage: unknown;
    service.suppliersPage({ q: 'forn' }).subscribe((res) => (supPage = res));
    const reqSup = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/fornecedores/paginado'
        && req.params.get('q') === 'forn'
    );
    expect(reqSup.request.method).toBe('GET');
    reqSup.flush({ content: [{ idFornecedor: 3 }], totalElements: 1, totalPages: 1, number: 0, size: 20 });
    expect((supPage as { content: unknown[] }).content.length).toBe(1);
  });

  it('calls real GET endpoints in EstoqueMovimentacaoController and invalidates products on stock adjustment', () => {
    const invSpy = spyOn(transport, 'invalidate').and.callThrough();

    let byProduct: unknown[] = [];
    service.listEstoqueMovimentacoes(42).subscribe((res) => (byProduct = res));
    const reqByProduct = httpMock.expectOne('http://localhost:8080/api/estoque/movimentacoes/produto/42');
    expect(reqByProduct.request.method).toBe('GET');
    reqByProduct.flush([{ idMovimentacao: 10, produtoId: 42 }]);
    expect(byProduct.length).toBe(1);

    let allMovs: unknown[] = [];
    service.listEstoqueMovimentacoes().subscribe((res) => (allMovs = res));
    const reqPaginado = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/estoque/movimentacoes/paginado'
        && req.params.get('size') === '100'
    );
    expect(reqPaginado.request.method).toBe('GET');
    reqPaginado.flush({ content: [{ idMovimentacao: 11 }], totalElements: 1, totalPages: 1, number: 0, size: 100 });
    expect(allMovs.length).toBe(1);

    service.products().subscribe();
    httpMock.expectOne('http://localhost:8080/api/produtos').flush([]);
    service.clients().subscribe();
    httpMock.expectOne('http://localhost:8080/api/clientes').flush([]);

    service.registrarMovimentacaoEstoque({ produtoId: 42, tipo: 'ENTRADA', quantidade: 5 }).subscribe();
    const reqCreate = httpMock.expectOne('http://localhost:8080/api/estoque/movimentacoes');
    expect(reqCreate.request.method).toBe('POST');
    reqCreate.flush({ idMovimentacao: 12 });
    expect(invSpy).toHaveBeenCalledWith('/api/produtos');
  });
});
