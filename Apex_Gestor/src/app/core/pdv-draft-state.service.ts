import { DestroyRef, Injectable, Injector, inject, signal } from '@angular/core';

import type { ModalidadeEntrega } from './models/logistics.models';
import type { DescontoTipo } from './models/sales-pdv.models';
import type { PdvDraftRuntime } from './offline/pdv-draft-persistence';

export interface PdvCartDraftItem {
  produtoId: number;
  quantidade: number;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
  modalidadeEntrega?: ModalidadeEntrega;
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
  tipoEntrega?: ModalidadeEntrega;
  enderecoEntregaId?: number | null;
  valorFrete?: number;
  dataEntregaPrevista?: string;
  janelaEntregaId?: number | null;
  items: PdvCartDraftItem[];
  splitPayments: PdvDraftSplitPaymentLine[];
  updatedAt: number;
}

@Injectable({ providedIn: 'root' })
export class PdvDraftStateService {
  private readonly i = inject(Injector);
  private readonly destroyRef = inject(DestroyRef);
  private readonly d = new Map<string, PdvDraftState>();
  private p?: Promise<unknown>;
  private r?: PdvDraftRuntime;
  private destroyed = false;
  readonly version = signal(0);
  private readonly b = () => this.version.update((v) => v + 1);

  constructor() {
    const onAuthCleared = () => {
      this.d.clear();
      this.b();
    };
    window?.addEventListener('apex-auth-cleared', onAuthCleared);
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      window?.removeEventListener('apex-auth-cleared', onAuthCleared);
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
    return this.r && !this.destroyed ? this.r.key(this.i) : 'E1:F1:Uanon';
  }

  private op(m: 'r' | 'w' | 'd', draft?: PdvDraftState): Promise<PdvDraftState> {
    if (this.destroyed) {
      return Promise.resolve(this.createEmptyDraft());
    }
    const task = import('./offline/pdv-draft-persistence')
      .then((x) => {
        if (this.destroyed) {
          return this.createEmptyDraft();
        }
        this.r = x.draftRt;
        return this.r.exec(this.i, m, this.d, this.b, draft);
      })
      .catch(() => (this.destroyed ? this.createEmptyDraft() : this.getDraft()));
    this.p = task;
    return task;
  }
}
