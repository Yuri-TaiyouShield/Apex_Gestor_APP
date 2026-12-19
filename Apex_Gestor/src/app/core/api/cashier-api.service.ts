import { Injectable, inject } from '@angular/core';
import { Observable, catchError, of, switchMap, tap, throwError } from 'rxjs';

import {
  CaixaFecharOperacaoPayload,
  CaixaFecharSessaoPayload,
  CaixaOperacaoConferencia,
  CaixaSessao,
  CaixaTerminal,
  CreditoCliente,
  RecebimentoPagamento,
  RecebimentoVendaPayload,
  Venda
} from '../models/sales-pdv.models';
import { ApiTransportService } from './api-transport.service';

@Injectable({ providedIn: 'root' })
export class CashierApiService {
  private readonly transport = inject(ApiTransportService);

  currentCashier(): Observable<CaixaSessao | null> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<CaixaSessao>(this.transport.config.apiUrl('/api/caixa/atual'))),
      catchError((error) => {
        if (error?.status === 204 || error?.status === 404) {
          return of(null);
        }
        return throwError(() => error);
      })
    );
  }

  openCashier(payload: number | {
    valor?: number;
    valorTrocoInicial?: number;
    terminalId?: number | null;
    operadorLogin?: string;
    observacao?: string;
  }): Observable<CaixaSessao> {
    const body = typeof payload === 'number'
      ? { valor: payload, observacao: 'Abertura de caixa pelo Apex Gestor' }
      : {
          valor: payload.valor ?? payload.valorTrocoInicial ?? 0,
          valorTrocoInicial: payload.valorTrocoInicial ?? payload.valor ?? 0,
          terminalId: payload.terminalId ?? undefined,
          operadorLogin: payload.operadorLogin || undefined,
          observacao: payload.observacao || 'Abertura de caixa pelo Apex Gestor'
        };
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<CaixaSessao>(this.transport.config.apiUrl('/api/caixa/abrir'), body)),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  operacaoCaixaAtual(): Observable<CaixaOperacaoConferencia | null> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<CaixaOperacaoConferencia>(this.transport.config.apiUrl('/api/caixa/operacao/atual'))
      ),
      catchError((error) => {
        if (error?.status === 204 || error?.status === 404) {
          return of(null);
        }
        return throwError(() => error);
      })
    );
  }

  abrirOperacaoCaixaFilial(observacao?: string): Observable<CaixaOperacaoConferencia> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CaixaOperacaoConferencia>(
          this.transport.config.apiUrl('/api/caixa/operacao/abrir'),
          observacao ? { observacao } : {}
        )
      ),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  conferenciaOperacaoCaixa(id: number): Observable<CaixaOperacaoConferencia> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<CaixaOperacaoConferencia>(
          this.transport.config.apiUrl(`/api/caixa/operacao/${id}/conferencia`)
        )
      )
    );
  }

  fecharOperacaoCaixaFilial(id: number, payload: CaixaFecharOperacaoPayload): Observable<CaixaOperacaoConferencia> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CaixaOperacaoConferencia>(
          this.transport.config.apiUrl(`/api/caixa/operacao/${id}/fechar`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  listarTerminaisCaixa(): Observable<CaixaTerminal[]> {
    return this.transport.list<CaixaTerminal>('/api/caixa/terminais');
  }

  criarTerminalCaixa(payload: { codigo: string; nome: string }): Observable<CaixaTerminal> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<CaixaTerminal>(this.transport.config.apiUrl('/api/caixa/terminais'), payload)),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  sessoesCaixaAbertas(): Observable<CaixaSessao[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<CaixaSessao[]>(this.transport.config.apiUrl('/api/caixa/sessoes-abertas')))
    );
  }

  cashierSupply(id: number, valor: number, observacao = 'Suprimento operacional'): Observable<CaixaSessao> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CaixaSessao>(
          this.transport.config.apiUrl(`/api/caixa/${id}/suprimento`),
          { valor, observacao }
        )
      ),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  cashierWithdraw(id: number, valor: number, observacao = 'Sangria operacional'): Observable<CaixaSessao> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CaixaSessao>(
          this.transport.config.apiUrl(`/api/caixa/${id}/sangria`),
          { valor, observacao }
        )
      ),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  closeCashier(id: number, payload?: number | CaixaFecharSessaoPayload): Observable<CaixaSessao> {
    const body: CaixaFecharSessaoPayload = typeof payload === 'number'
      ? { valor: payload }
      : (payload ?? {});
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<CaixaSessao>(this.transport.config.apiUrl(`/api/caixa/${id}/fechar`), body)),
      tap(() => this.transport.invalidate('/api/caixa'))
    );
  }

  pendingCashierSales(): Observable<Venda[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<Venda[]>(this.transport.config.apiUrl('/api/caixa/vendas-pendentes')))
    );
  }

  receiveCashierSale(
    id: number,
    payload: RecebimentoPagamento[] | RecebimentoVendaPayload,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<Venda> {
    const body = Array.isArray(payload) ? { pagamentos: payload } : payload;
    return this.transport.postWithIdempotency<Venda>(`/api/caixa/vendas/${id}/receber`, body, idempotencyKey).pipe(
      tap(() => this.transport.invalidateOperationalSaleData())
    );
  }

  cashierCredits(clienteId: number): Observable<CreditoCliente[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<CreditoCliente[]>(this.transport.config.apiUrl(`/api/caixa/clientes/${clienteId}/creditos`))
      )
    );
  }

  cashierHistory(): Observable<CaixaSessao[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.get<CaixaSessao[]>(this.transport.config.apiUrl('/api/caixa/historico')))
    );
  }

  rejectCashierSale(id: number, motivo: string): Observable<Venda> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<Venda>(this.transport.config.apiUrl(`/api/caixa/vendas/${id}/recusar`), { motivo })
      ),
      tap(() => this.transport.invalidateOperationalSaleData())
    );
  }
}
