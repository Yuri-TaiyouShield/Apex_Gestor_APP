import { Injectable, inject, signal } from '@angular/core';

import { AuthService } from './auth.service';
import { DescontoTipo } from './models';
import { SessionService } from './session.service';

export interface PdvCartDraftItem {
  produtoId: number;
  quantidade: number;
  descontoTipo: DescontoTipo;
  descontoPercentual: number;
  descontoValor: number;
}

export interface PdvDraftState {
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
  updatedAt: number;
}

@Injectable({ providedIn: 'root' })
export class PdvDraftStateService {
  private readonly auth = inject(AuthService);
  private readonly session = inject(SessionService);
  private readonly drafts = new Map<string, PdvDraftState>();
  readonly version = signal(0);

  constructor() {
    window.addEventListener('apex-auth-cleared', () => {
      this.drafts.clear();
      this.version.update((v) => v + 1);
    });
  }

  currentScopeKey(): string {
    const empresa = this.session.activeEmpresaId() ?? 1;
    const filial = this.session.activeFilialId() ?? 1;
    const user = this.auth.user()?.login ?? 'anon';
    return `E${empresa}:F${filial}:U${user}`;
  }

  getDraft(): PdvDraftState {
    const key = this.currentScopeKey();
    return this.drafts.get(key) ?? this.createEmptyDraft();
  }

  saveDraft(patch: Partial<PdvDraftState>): PdvDraftState {
    const key = this.currentScopeKey();
    const current = this.drafts.get(key) ?? this.createEmptyDraft();
    const next: PdvDraftState = {
      ...current,
      ...patch,
      updatedAt: Date.now()
    };
    this.drafts.set(key, next);
    this.version.update((v) => v + 1);
    return next;
  }

  clearDraft(): void {
    this.drafts.delete(this.currentScopeKey());
    this.version.update((v) => v + 1);
  }

  hasDirtyDraft(): boolean {
    const draft = this.drafts.get(this.currentScopeKey());
    if (!draft) {
      return false;
    }
    return Boolean(
      draft.items.length > 0 ||
      draft.selectedClientId !== null ||
      draft.observacao.trim() ||
      draft.observacaoEntrega.trim() ||
      draft.observacaoFinanceira.trim() ||
      draft.descontoValor > 0 ||
      draft.descontoPercentual > 0
    );
  }

  createEmptyDraft(): PdvDraftState {
    return {
      selectedClientId: null,
      clientSearch: '',
      productSearch: '',
      observacao: '',
      observacaoEntrega: '',
      observacaoFinanceira: '',
      condicaoPagamentoId: null,
      descontoTipo: 'NENHUM',
      descontoPercentual: 0,
      descontoValor: 0,
      motivoDesconto: '',
      items: [],
      updatedAt: Date.now()
    };
  }
}
