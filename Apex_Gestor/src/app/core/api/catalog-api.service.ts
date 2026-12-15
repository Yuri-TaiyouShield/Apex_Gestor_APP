import { Injectable, inject } from '@angular/core';
import { Observable, map, tap } from 'rxjs';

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
    return this.transport.listPage<Produto>('/api/produtos/paginado', query);
  }

  clients(): Observable<Cliente[]> {
    return this.transport.list<Cliente>('/api/clientes');
  }

  clientsPage(query: PageQueryParams = {}): Observable<PageResponse<Cliente>> {
    return this.transport.listPage<Cliente>('/api/clientes/paginado', query);
  }

  suppliersPage(query: PageQueryParams = {}): Observable<PageResponse<Fornecedor>> {
    return this.transport.listPage<Fornecedor>('/api/fornecedores/paginado', query);
  }

  listEstoqueMovimentacoes(produtoId?: number): Observable<EstoqueMovimentacao[]> {
    if (produtoId !== undefined && produtoId !== null) {
      return this.transport.getWithOptionalParams<EstoqueMovimentacao[]>(
        `/api/estoque/movimentacoes/produto/${produtoId}`
      );
    }
    return this.transport
      .listPage<EstoqueMovimentacao>('/api/estoque/movimentacoes/paginado', { size: 100 })
      .pipe(map((page) => page.content));
  }

  registrarMovimentacaoEstoque(payload: EstoqueMovimentacao): Observable<EstoqueMovimentacao> {
    return this.transport.create<EstoqueMovimentacao>('/api/estoque/movimentacoes', payload).pipe(
      tap(() => this.transport.invalidate('/api/produtos'))
    );
  }
}
