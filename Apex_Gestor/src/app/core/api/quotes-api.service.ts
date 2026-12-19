import { Injectable, inject } from '@angular/core';
import { Observable, map, switchMap, tap } from 'rxjs';

import {
  AtualizarOrcamentoComercialRequest,
  CriarOrcamentoComercialRequest,
  OrcamentoComercial,
  OrcamentoConversaoVendaPayload,
  OrcamentoListQuery
} from '../models/commercial.models';
import { PageResponse, normalizePageResponse } from '../models/pagination.models';
import { ApiTransportService } from './api-transport.service';

const QUOTES_ENDPOINT = '/api/v1/comercial/orcamentos';

@Injectable({ providedIn: 'root' })
export class QuotesApiService {
  private readonly transport = inject(ApiTransportService);

  list(query: OrcamentoListQuery = {}): Observable<PageResponse<OrcamentoComercial>> {
    const params = this.transport.buildParams({
      status: query.status || undefined,
      q: query.q,
      clienteId: query.clienteId !== undefined ? String(query.clienteId) : undefined,
      dataInicio: query.dataInicio,
      dataFim: query.dataFim,
      page: query.page !== undefined ? String(query.page) : undefined,
      size: query.size !== undefined ? String(query.size) : undefined,
      sort: query.sort
    });
    return this.transport
      .getWithOptionalParams<OrcamentoComercial[] | PageResponse<OrcamentoComercial>>(QUOTES_ENDPOINT, params)
      .pipe(map((response) => normalizePageResponse<OrcamentoComercial>(response, query.page ?? 0, query.size ?? 20)));
  }

  getById(id: number): Observable<OrcamentoComercial> {
    return this.transport.getById<OrcamentoComercial>(QUOTES_ENDPOINT, id);
  }

  create(
    payload: CriarOrcamentoComercialRequest,
    idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey()
  ): Observable<OrcamentoComercial> {
    return this.transport
      .postWithIdempotency<OrcamentoComercial>(QUOTES_ENDPOINT, { ...payload, idempotencyKey }, idempotencyKey)
      .pipe(tap(() => this.transport.invalidate(QUOTES_ENDPOINT)));
  }

  update(id: number, payload: AtualizarOrcamentoComercialRequest): Observable<OrcamentoComercial> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<OrcamentoComercial>(this.transport.config.apiUrl(`${QUOTES_ENDPOINT}/${id}`), payload)
      ),
      tap(() => this.transport.invalidate(QUOTES_ENDPOINT))
    );
  }

  approve(id: number): Observable<OrcamentoComercial> {
    return this.transport.postWithOptionalParams<OrcamentoComercial>(`${QUOTES_ENDPOINT}/${id}/aprovar`, {}).pipe(
      tap(() => this.transport.invalidate(QUOTES_ENDPOINT))
    );
  }

  reject(id: number, motivo?: string): Observable<OrcamentoComercial> {
    const body = motivo?.trim() ? { motivo: motivo.trim() } : {};
    return this.transport.postWithOptionalParams<OrcamentoComercial>(`${QUOTES_ENDPOINT}/${id}/recusar`, body).pipe(
      tap(() => this.transport.invalidate(QUOTES_ENDPOINT))
    );
  }

  cancel(id: number): Observable<OrcamentoComercial> {
    return this.transport.postWithOptionalParams<OrcamentoComercial>(`${QUOTES_ENDPOINT}/${id}/cancelar`, {}).pipe(
      tap(() => this.transport.invalidate(QUOTES_ENDPOINT))
    );
  }

  convertToSale(
    id: number,
    body: Record<string, unknown> = {},
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<OrcamentoConversaoVendaPayload> {
    return this.transport
      .postWithIdempotency<OrcamentoConversaoVendaPayload>(
        `${QUOTES_ENDPOINT}/${id}/converter-venda`,
        body,
        idempotencyKey
      )
      .pipe(
        tap(() => {
          this.transport.invalidate(QUOTES_ENDPOINT);
          this.transport.invalidateOperationalSaleData();
        })
      );
  }

  downloadPdf(id: number, segundaVia = false): Observable<Blob> {
    const params = this.transport.buildParams({
      segundaVia: segundaVia ? 'true' : undefined
    });
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${QUOTES_ENDPOINT}/${id}/proposta.pdf`), {
          params,
          responseType: 'blob'
        })
      )
    );
  }
}
