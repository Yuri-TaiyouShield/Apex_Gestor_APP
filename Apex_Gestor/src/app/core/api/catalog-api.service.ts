import { Injectable, inject } from '@angular/core';
import { Observable, tap } from 'rxjs';

import { Cliente, EstoqueMovimentacao, Fornecedor, Produto } from '../models/catalog.models';
import { PageQueryParams, PageResponse } from '../models/pagination.models';
import { ApiTransportService } from './api-transport.service';

@Injectable({ providedIn: 'root' })
export class CatalogApiService {
  private readonly transport = inject(ApiTransportService);

  products(): Observable<Produto[]> {
    return this.transport.list<Produto>('/api/produtos');
  }

  productsPage(query: PageQueryParams = {}): Observable<PageResponse<Produto>> {
    return this.transport.listPage<Produto>('/api/produtos', query);
  }

  clients(): Observable<Cliente[]> {
    return this.transport.list<Cliente>('/api/clientes');
  }

  clientsPage(query: PageQueryParams = {}): Observable<PageResponse<Cliente>> {
    return this.transport.listPage<Cliente>('/api/clientes', query);
  }

  suppliersPage(query: PageQueryParams = {}): Observable<PageResponse<Fornecedor>> {
    return this.transport.listPage<Fornecedor>('/api/fornecedores', query);
  }

  listEstoqueMovimentacoes(produtoId?: number): Observable<EstoqueMovimentacao[]> {
    const params = this.transport.buildParams({
      produtoId: produtoId !== undefined ? String(produtoId) : undefined
    });
    return this.transport.getWithOptionalParams<EstoqueMovimentacao[]>('/api/estoque/movimentacoes', params);
  }

  registrarMovimentacaoEstoque(payload: EstoqueMovimentacao): Observable<EstoqueMovimentacao> {
    return this.transport.create<EstoqueMovimentacao>('/api/estoque/movimentacoes', payload).pipe(
      tap(() => this.transport.invalidate('/api/produtos'))
    );
  }
}
