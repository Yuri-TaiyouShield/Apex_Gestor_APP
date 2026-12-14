import { HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';

import { B2cCartMergeRequest, B2cCartMergeResponse } from '../models/auth.models';
import { Identifiable } from '../models/common.models';
import type { ModalidadeEntrega } from '../models/logistics.models';
import {
  CheckoutPayment,
  CondicaoPagamento,
  DashboardVendedor,
  DescontoTipo,
  FormaPagamento,
  Venda,
  VendaDevolucaoRequest
} from '../models/sales-pdv.models';
import { ApiTransportService } from './api-transport.service';

export interface CheckoutVendaPayload {
  clienteId: number;
  usuarioId: number;
  desconto: number;
  descontoTipo?: DescontoTipo;
  descontoPercentual?: number;
  motivoDesconto?: string;
  itens: Array<{
    produtoId: number;
    quantidade: number;
    descontoTipo?: DescontoTipo;
    descontoValor?: number;
    descontoPercentual?: number;
    modalidadeEntrega?: ModalidadeEntrega;
  }>;
  pagamentos?: CheckoutPayment[];
  observacao?: string;
  observacaoEntrega?: string;
  observacaoFinanceira?: string;
  tipoEntrega?: ModalidadeEntrega;
  enderecoEntregaId?: number | null;
  valorFrete?: number;
  dataEntregaPrevista?: string;
  janelaEntregaId?: number | null;
  caixaSessaoId?: number;
  condicaoPagamentoId?: number;
  idempotencyKey?: string;
}

@Injectable({ providedIn: 'root' })
export class SalesApiService {
  private readonly transport = inject(ApiTransportService);

  paymentMethods(): Observable<FormaPagamento[]> {
    return this.transport.list<FormaPagamento>('/api/formaspagamento');
  }

  paymentConditions(): Observable<CondicaoPagamento[]> {
    return this.transport.list<CondicaoPagamento>('/api/condicoes-pagamento');
  }

  sellerDashboard(): Observable<DashboardVendedor> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<DashboardVendedor>(this.transport.config.apiUrl('/api/dashboard/vendedor')))
    );
  }

  salesHistory(q = '', status = ''): Observable<Venda[]> {
    let params = new HttpParams();
    if (q.trim()) params = params.set('q', q.trim());
    if (status) params = params.set('status', status);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<Venda[]>(this.transport.config.apiUrl('/api/vendas/historico'), { params }))
    );
  }

  returnSale(id: number, payload: VendaDevolucaoRequest): Observable<unknown> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post(this.transport.config.apiUrl(`/api/vendas/${id}/devolucoes`), payload)),
      tap(() => this.transport.invalidateOperationalSaleData())
    );
  }

  mergeB2cCart(payload: B2cCartMergeRequest): Observable<B2cCartMergeResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<B2cCartMergeResponse>(this.transport.config.apiUrl('/api/b2c/cart/merge'), payload)
      )
    );
  }

  checkoutVenda(payload: CheckoutVendaPayload): Observable<Identifiable> {
    const body = {
      clienteId: payload.clienteId,
      usuarioId: this.transport.auth.user()?.usuarioId ?? payload.usuarioId,
      desconto: payload.desconto,
      descontoTipo: payload.descontoTipo,
      descontoPercentual: payload.descontoPercentual,
      motivoDesconto: payload.motivoDesconto,
      observacao: payload.observacao,
      observacaoEntrega: payload.observacaoEntrega,
      observacaoFinanceira: payload.observacaoFinanceira,
      ...(payload.tipoEntrega ? { tipoEntrega: payload.tipoEntrega } : {}),
      ...(payload.enderecoEntregaId != null ? { enderecoEntregaId: payload.enderecoEntregaId } : {}),
      ...(payload.valorFrete !== undefined && payload.valorFrete > 0 ? { valorFrete: payload.valorFrete } : {}),
      ...(payload.dataEntregaPrevista ? { dataEntregaPrevista: payload.dataEntregaPrevista } : {}),
      ...(payload.janelaEntregaId != null ? { janelaEntregaId: payload.janelaEntregaId } : {}),
      caixaSessaoId: payload.caixaSessaoId,
      condicaoPagamentoId: payload.condicaoPagamentoId,
      itens: payload.itens.map((item) => ({
        produtoId: item.produtoId,
        quantidade: item.quantidade,
        descontoTipo: item.descontoTipo,
        descontoValor: item.descontoValor,
        descontoPercentual: item.descontoPercentual,
        ...(item.modalidadeEntrega ? { modalidadeEntrega: item.modalidadeEntrega } : {})
      })),
      pagamentos: (payload.pagamentos ?? []).map((payment) => ({
        formaPagamentoId: payment.formaPagamentoId,
        valorPago: payment.valorPago
      }))
    };
    const idempotencyKey = payload.idempotencyKey ?? this.transport.newIdempotencyKey();
    return this.transport.postWithIdempotency<Identifiable>('/api/vendas', body, idempotencyKey).pipe(
      tap(() => {
        this.transport.invalidate('/api/vendas');
        this.transport.invalidate('/api/caixa');
        this.transport.invalidate('/api/despesas');
      })
    );
  }

  updateVendaObservacoes(
    id: number,
    payload: { observacao?: string; observacaoEntrega?: string; observacaoFinanceira?: string }
  ): Observable<Venda> {
    return this.transport.patch<Venda>(`/api/vendas/${id}/observacoes`, payload);
  }
}
