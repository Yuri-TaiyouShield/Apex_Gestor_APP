import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { AuthService } from '../auth.service';
import { PdvDraftStateService } from '../pdv-draft-state.service';
import { SessionService } from '../session.service';
import { LocalStoreService, MemoryLocalStoreAdapter } from './local-store.service';

describe('PdvDraftStateService persistence', () => {
  it('persists cart, fractional quantities, split payments, and transactionUuid across simulated reload', async () => {
    const sharedAdapter = new MemoryLocalStoreAdapter();
    const authStub = { user: signal({ usuarioId: 12, login: 'operador1' }) };

    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: authStub },
        { provide: LocalStoreService, useValue: sharedAdapter },
        SessionService,
        PdvDraftStateService
      ]
    });

    const session = TestBed.inject(SessionService);
    session.setTenantBranchContext({ empresaId: 3, filialId: 7 });

    const firstInstance = TestBed.inject(PdvDraftStateService);
    const saved = firstInstance.saveDraft({
      selectedClientId: 44,
      observacao: 'Entrega rapida',
      descontoTipo: 'PERCENTUAL',
      descontoPercentual: 5,
      descontoValor: 12.5,
      items: [
        {
          produtoId: 901,
          quantidade: 2.375,
          descontoTipo: 'NENHUM',
          descontoPercentual: 0,
          descontoValor: 0
        }
      ],
      splitPayments: [{ formaPagamentoId: 1, valor: 50, numeroParcelas: 1 }]
    });
    await firstInstance.flushPersistence();

    // Simulate page reload with a fresh TestBed & fresh PdvDraftStateService reading the same LocalStoreService.
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: authStub },
        { provide: LocalStoreService, useValue: sharedAdapter },
        SessionService,
        PdvDraftStateService
      ]
    });
    const reloadedSession = TestBed.inject(SessionService);
    reloadedSession.setTenantBranchContext({ empresaId: 3, filialId: 7 });

    const reloadedDraftService = TestBed.inject(PdvDraftStateService);
    const restored = await reloadedDraftService.hydrateCurrentScope();

    expect(restored.transactionUuid).toBe(saved.transactionUuid);
    expect(restored.selectedClientId).toBe(44);
    expect(restored.observacao).toBe('Entrega rapida');
    expect(restored.items.length).toBe(1);
    expect(restored.items[0].quantidade).toBe(2.375);
    expect(restored.splitPayments.length).toBe(1);
    expect(reloadedDraftService.hasDirtyDraft()).toBeTrue();

    reloadedDraftService.clearDraft();
    await reloadedDraftService.flushPersistence();
    expect(reloadedDraftService.hasDirtyDraft()).toBeFalse();
  });
});
