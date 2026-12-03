import { Injectable, inject } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';

import { Identifiable } from '../models/common.models';
import {
  CancelarDocumentoFiscalRequest,
  ConfiguracaoFiscalFilial,
  DocumentoFiscalEletronico,
  EmitirNfceRequest,
  InutilizarNumeracaoRequest,
  NfeXmlEfetivacaoRequest,
  NfeXmlPreview,
  NotaFiscalEntrada,
  ProdutoFornecedor
} from '../models/fiscal.models';
import { ApiTransportService } from './api-transport.service';

@Injectable({ providedIn: 'root' })
export class FiscalApiService {
  private readonly transport = inject(ApiTransportService);

  invoiceEntry(payload: Identifiable, idempotencyKey = this.transport.newIdempotencyKey()): Observable<Identifiable> {
    return this.transport.postWithIdempotency<Identifiable>('/api/nfs/entrada', payload, idempotencyKey).pipe(
      tap(() => this.transport.invalidateOperationalSaleData())
    );
  }

  preAnalisarNfeXmlFile(file: File): Observable<NfeXmlPreview> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<NfeXmlPreview>(this.transport.config.apiUrl('/api/nfs/xml/pre-analisar'), formData))
    );
  }

  preAnalisarNfeXmlTexto(xml: string): Observable<NfeXmlPreview> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<NfeXmlPreview>(this.transport.config.apiUrl('/api/nfs/xml/pre-analisar'), { xml }))
    );
  }

  efetivarNfeXml(
    payload: NfeXmlEfetivacaoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<NotaFiscalEntrada> {
    return this.transport.postWithIdempotency<NotaFiscalEntrada>('/api/nfs/xml/efetivar', payload, idempotencyKey).pipe(
      tap(() => {
        this.transport.invalidateOperationalSaleData();
        this.transport.invalidate('/api/nfs');
        this.transport.invalidate('/api/fornecedores');
      })
    );
  }

  listarNfsEntrada(refresh = false): Observable<NotaFiscalEntrada[]> {
    return this.transport.list<NotaFiscalEntrada>('/api/nfs/entrada', { refresh });
  }

  detalharNfEntrada(id: number): Observable<NotaFiscalEntrada> {
    return this.transport.getById<NotaFiscalEntrada>('/api/nfs/entrada', id);
  }

  listarDeParaFornecedor(refresh = false): Observable<ProdutoFornecedor[]> {
    return this.transport.list<ProdutoFornecedor>('/api/nfs/de-para', { refresh });
  }

  emitirNfce(
    payload: EmitirNfceRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<DocumentoFiscalEletronico> {
    return this.transport.postWithIdempotency<DocumentoFiscalEletronico>('/api/fiscal/nfce/emitir', payload, idempotencyKey).pipe(
      tap(() => this.transport.invalidate('/api/fiscal'))
    );
  }

  listarDocumentosFiscais(): Observable<DocumentoFiscalEletronico[]> {
    return this.transport.list<DocumentoFiscalEletronico>('/api/fiscal/documentos');
  }

  cancelarDocumentoFiscal(id: number, payload: CancelarDocumentoFiscalRequest): Observable<DocumentoFiscalEletronico> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<DocumentoFiscalEletronico>(
          this.transport.config.apiUrl(`/api/fiscal/documentos/${id}/cancelar`),
          payload
        )
      ),
      tap(() => this.transport.invalidate('/api/fiscal'))
    );
  }

  inutilizarNumeracaoFiscal(payload: InutilizarNumeracaoRequest): Observable<unknown> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post(this.transport.config.apiUrl('/api/fiscal/inutilizar'), payload)
      ),
      tap(() => this.transport.invalidate('/api/fiscal'))
    );
  }

  obterConfiguracaoFiscal(): Observable<ConfiguracaoFiscalFilial> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<ConfiguracaoFiscalFilial>(this.transport.config.apiUrl('/api/fiscal/configuracao'))
      )
    );
  }

  salvarConfiguracaoFiscal(payload: ConfiguracaoFiscalFilial): Observable<ConfiguracaoFiscalFilial> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<ConfiguracaoFiscalFilial>(this.transport.config.apiUrl('/api/fiscal/configuracao'), payload)
      ),
      tap(() => this.transport.invalidate('/api/fiscal'))
    );
  }
}
