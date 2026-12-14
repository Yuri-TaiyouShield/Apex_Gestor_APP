import { Injector } from '@angular/core';

import { AuthService } from '../auth.service';
import type { PdvDraftState } from '../pdv-draft-state.service';
import { SessionService } from '../session.service';
import { LocalStoreService } from './local-store.service';
import type { LocalStoreScope } from './offline.models';

export interface PdvDraftRuntime {
  key(injector: Injector): string;
  empty(): PdvDraftState;
  dirty(draft: PdvDraftState): boolean;
  exec(
    injector: Injector,
    op: 'r' | 'w' | 'd',
    drafts: Map<string, PdvDraftState>,
    bumpVersion: () => void,
    draft?: PdvDraftState
  ): Promise<PdvDraftState>;
}

function getScope(injector: Injector): LocalStoreScope {
  const session = injector.get(SessionService, null);
  const auth = injector.get(AuthService, null);
  return {
    empresaId: session?.activeEmpresaId() ?? 1,
    filialId: session?.activeFilialId() ?? 1,
    userLogin: auth?.user()?.login ?? 'anon'
  };
}

function scopeKeyFrom(scope: LocalStoreScope): string {
  return `E${scope.empresaId}:F${scope.filialId}:U${scope.userLogin}`;
}

function createEmptyFullDraft(): PdvDraftState {
  return {
    transactionUuid: globalThis.crypto?.randomUUID?.() ?? `pdv-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`,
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
    tipoEntrega: 'RETIRADA_IMEDIATA',
    enderecoEntregaId: null,
    valorFrete: 0,
    dataEntregaPrevista: '',
    janelaEntregaId: null,
    items: [],
    splitPayments: [],
    updatedAt: Date.now()
  };
}

function isFullDraftDirty(draft: PdvDraftState): boolean {
  return Boolean(
    draft.items.length > 0 ||
    draft.splitPayments.length > 0 ||
    draft.selectedClientId !== null ||
    draft.observacao.trim() ||
    draft.observacaoEntrega.trim() ||
    draft.observacaoFinanceira.trim() ||
    draft.descontoValor > 0 ||
    draft.descontoPercentual > 0 ||
    (draft.valorFrete ?? 0) > 0
  );
}

export const draftRt: PdvDraftRuntime = {
  key: (injector) => scopeKeyFrom(getScope(injector)),
  empty: () => createEmptyFullDraft(),
  dirty: (draft) => isFullDraftDirty(draft),
  exec: async (injector, op, drafts, bumpVersion, draft) => {
    const store = injector.get(LocalStoreService);
    const scope = getScope(injector);
    const scopeKey = scopeKeyFrom(scope);
    if (op === 'w' && draft) {
      const normalized = { ...createEmptyFullDraft(), ...draft };
      if (drafts.get('E1:F1:Uanon') === draft && scopeKey !== 'E1:F1:Uanon') {
        drafts.delete('E1:F1:Uanon');
        drafts.set(scopeKey, normalized);
      }
      await store.saveDraft(scope, normalized);
      return normalized;
    }
    if (op === 'd') {
      drafts.delete(scopeKey);
      await store.deleteDraft(scope);
      return createEmptyFullDraft();
    }
    const persisted = await store.getDraft<Partial<PdvDraftState>>(scope);
    if (!persisted?.draft) {
      return drafts.get(scopeKey) ?? createEmptyFullDraft();
    }
    const base = createEmptyFullDraft();
    const raw = persisted.draft;
    const restored: PdvDraftState = {
      ...base,
      ...raw,
      transactionUuid: raw.transactionUuid?.trim() || base.transactionUuid,
      items: Array.isArray(raw.items) ? raw.items : [],
      splitPayments: Array.isArray(raw.splitPayments) ? raw.splitPayments : [],
      updatedAt: Number(persisted.updatedAt || Date.now())
    };
    const current = drafts.get(scopeKey);
    if (!current || restored.updatedAt >= current.updatedAt) {
      drafts.set(scopeKey, restored);
      bumpVersion();
      return restored;
    }
    return current;
  }
};
