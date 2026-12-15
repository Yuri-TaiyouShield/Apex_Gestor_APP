import { Injectable, inject } from '@angular/core';
import { Observable, switchMap } from 'rxjs';

import { FilialInfo, FilialRequest, Usuario } from '../models/common.models';
import {
  FinancialAuditEvent,
  FinancialDocument,
  FinancialDocumentRequest,
  SignFinancialDocumentRequest
} from '../models/finance-core.models';
import { ApiTransportService } from './api-transport.service';

@Injectable({ providedIn: 'root' })
export class AdminApiService {
  private readonly transport = inject(ApiTransportService);

  minhasFiliais(): Observable<FilialInfo[]> {
    return this.transport.list<FilialInfo>('/api/filiais/minhas');
  }

  filiais(options: { refresh?: boolean } = {}): Observable<FilialInfo[]> {
    return this.transport.list<FilialInfo>('/api/filiais', options);
  }

  createFilial(payload: FilialRequest): Observable<FilialInfo> {
    return this.transport.create<FilialInfo>('/api/filiais', payload);
  }

  updateFilial(id: number, payload: Partial<FilialRequest>): Observable<FilialInfo> {
    return this.transport.update<FilialInfo>('/api/filiais', id, payload);
  }

  users(): Observable<Usuario[]> {
    return this.transport.list<Usuario>('/api/usuarios');
  }

  financialDocuments(): Observable<FinancialDocument[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<FinancialDocument[]>(this.transport.config.apiUrl('/api/financeiro/documentos'))
      )
    );
  }

  createFinancialDocument(payload: FinancialDocumentRequest): Observable<FinancialDocument> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<FinancialDocument>(
          this.transport.config.apiUrl('/api/financeiro/documentos'),
          payload
        )
      )
    );
  }

  signFinancialDocument(id: number, payload: SignFinancialDocumentRequest): Observable<FinancialDocument> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<FinancialDocument>(
          this.transport.config.apiUrl(`/api/financeiro/documentos/${id}/assinaturas`),
          payload
        )
      )
    );
  }

  financialAudit(): Observable<FinancialAuditEvent[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<FinancialAuditEvent[]>(this.transport.config.apiUrl('/api/financeiro/auditoria'))
      )
    );
  }
}
