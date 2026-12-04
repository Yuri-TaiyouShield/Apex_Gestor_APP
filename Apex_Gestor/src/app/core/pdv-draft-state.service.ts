import { Injectable, Injector, inject, signal } from '@angular/core';

import type { DescontoTipo } from './models/sales-pdv.models';
import type { PdvDraftRuntime } from './offline/pdv-draft-persistence';

export interface PdvCartDraftItem {
  produtoId: number;
  quantidade: number;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
}

export interface PdvDraftSplitPaymentLine {
  formaPagamentoId: number;
  valor: number;
  numeroParcelas: number;
  bandeira?: string;
  observacao?: string;
}

export interface PdvDraftState {
  transactionUuid: string;
  selectedClientId: number | null;
  clientSearch: string;
  productSearch: string;
  observacao: string;
  observacaoEntrega: string;
  observacaoFinanceira: string;
  condicaoPagamentoId: number | null;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
  motivoDesconto: string;
  items: PdvCartDraftItem[];
  splitPayments: PdvDraftSplitPaymentLine[];
  updatedAt: number;
}

@Injectable({ providedIn: 'root' })
export class PdvDraftStateService {
  private readonly i = inject(Injector);
  private readonly d = new Map<string, PdvDraftState>();
  private p?: Promise<unknown>;
  private r?: PdvDraftRuntime;
  readonly version = signal(0);
  private readonly b = () => this.version.update((v) => v + 1);

  constructor() {
    window?.addEventListener('apex-auth-cleared', () => {
      this.d.clear();
      this.b();
    });
  }

  useRuntime(rt: PdvDraftRuntime): void {
    this.r = rt;
  }

  currentScopeKey(): string {
    return this.k();
  }

  hydrateCurrentScope(): Promise<PdvDraftState> {
    return this.op('r');
  }

  getDraft(): PdvDraftState {
    return this.d.get(this.k()) ?? this.createEmptyDraft();
  }

  saveDraft(patch: Partial<PdvDraftState>): PdvDraftState {
    const k = this.k();
    const next = Object.assign(this.createEmptyDraft(), this.d.get(k), patch, { updatedAt: Date.now() });
    this.d.set(k, next);
    this.b();
    void this.op('w', next);
    return next;
  }

  clearDraft(): void {
    this.d.delete(this.k());
    this.b();
    void this.op('d');
  }

  flushPersistence(): Promise<unknown> {
    return this.p ?? Promise.resolve();
  }

  hasDirtyDraft(): boolean {
    const d = this.d.get(this.k());
    return Boolean(d && (this.r ? this.r.dirty(d) : d.items?.length || d.observacao));
  }

  createEmptyDraft(): PdvDraftState {
    return this.r?.empty() ?? ({
      transactionUuid: crypto.randomUUID(),
      items: [],
      updatedAt: Date.now()
    } as unknown as PdvDraftState);
  }

  private k(): string {
    return this.r ? this.r.key(this.i) : 'E1:F1:Uanon';
  }

  private op(m: 'r' | 'w' | 'd', draft?: PdvDraftState): Promise<PdvDraftState> {
    const task = import('./offline/pdv-draft-persistence')
      .then((x) => (this.r = x.draftRt).exec(this.i, m, this.d, this.b, draft))
      .catch(() => this.getDraft());
    this.p = task;
    return task;
  }
}
