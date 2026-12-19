import { HttpClient, HttpHeaders } from '@angular/common/http';
import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { ApiTransportService } from '../api/api-transport.service';
import { ApiConfigService } from '../api-config.service';
import { SessionService } from '../session.service';
import { LocalStoreService } from './local-store.service';
import {
  OfflineCapability,
  OutboxOperationType,
  SyncHistoryRecord,
  SyncOutboxRecord,
  classifyOfflineOperation
} from './offline.models';

export interface OfflineSaleItemPayload {
  produtoId: number;
  quantidade: number;
  descontoTipo?: string;
  descontoValor?: number;
  descontoPercentual?: number;
}

export interface OfflineSalePayload {
  clienteId: number;
  usuarioId?: number;
  desconto: number;
  descontoTipo?: string;
  descontoPercentual?: number;
  motivoDesconto?: string;
  observacao?: string;
  observacaoEntrega?: string;
  observacaoFinanceira?: string;
  condicaoPagamentoId?: number;
  caixaSessaoId?: number;
  itens: OfflineSaleItemPayload[];
}

export interface OfflineCashierReceiptPayload {
  pagamentos: Array<{
    formaPagamentoId: number;
    valor: number;
    numeroParcelas?: number;
    creditoId?: number;
    taxaPercentual?: number;
    bandeira?: string;
    codigoAutorizacao?: string;
    nsu?: string;
    dataVencimento?: string;
    observacao?: string;
  }>;
  permitirSaldoPendente?: boolean;
  dataVencimentoSaldo?: string;
  parcelasSaldoPendente?: number;
  observacaoRecebimento?: string;
}

export interface OutboxOperationEnvelope extends Record<string, unknown> {
  idempotencyKey: string;
  operationType: string;
  offlineCreatedAt: string;
  fiscalMode: OfflineCapability;
  expectedCashierSessionId?: number | null;
  nfceContingenciaConfigurada?: boolean;
  targetVendaId?: number | null;
  venda?: OfflineSalePayload;
  recebimento?: OfflineCashierReceiptPayload;
}

export interface ServerSyncReceipt {
  operacaoId: number | null;
  idempotencyKey: string;
  operationType: string;
  outcome: 'SYNCED' | 'DUPLICATE_ALREADY_PROCESSED' | 'CONFLICT';
  status: string;
  fiscalMode: OfflineCapability;
  vendaId?: number | null;
  numeroVenda?: string | null;
  receiptCode?: string | null;
  conflictCode?: string | null;
  conflictReason?: string | null;
  processedAt: string;
}

export interface ServerBatchSyncResponse {
  terminalCodigo: string;
  totalReceived: number;
  syncedCount: number;
  duplicateCount: number;
  conflictCount: number;
  receipts: ServerSyncReceipt[];
}

export function computeExponentialBackoffMs(attempts: number, baseMs = 2000, maxMs = 300_000): number {
  const safeAttempts = Math.max(0, Math.min(attempts, 12));
  return Math.min(maxMs, baseMs * Math.pow(2, safeAttempts));
}

let outboxUuidSeq = 0;

function newUuid(): string {
  const browserCrypto = globalThis.crypto as (Crypto & { randomUUID?: () => string }) | undefined;
  if (typeof browserCrypto?.randomUUID === 'function') {
    return browserCrypto.randomUUID();
  }
  if (typeof browserCrypto?.getRandomValues === 'function') {
    const bytes = new Uint8Array(16);
    browserCrypto.getRandomValues(bytes);
    return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  }
  outboxUuidSeq = (outboxUuidSeq + 1) >>> 0;
  return `idem-${Date.now().toString(16)}-${outboxUuidSeq.toString(16).padStart(8, '0')}`;
}

@Injectable({ providedIn: 'root' })
export class SyncOutboxService {
  private readonly http = inject(HttpClient);
  private readonly apiConfig = inject(ApiConfigService);
  private readonly transport = inject(ApiTransportService);
  private readonly session = inject(SessionService);
  private readonly localStore = inject(LocalStoreService);
  private readonly destroyRef = inject(DestroyRef);

  private terminalCodigo = 'PDV-WEB';
  private flushInFlight: Promise<ServerSyncReceipt[]> | null = null;

  readonly isOnline = signal<boolean>(typeof globalThis.navigator !== 'undefined' ? globalThis.navigator.onLine : true);
  readonly syncing = signal(false);
  readonly lastSyncAt = signal<number | null>(null);
  readonly outboxItems = signal<SyncOutboxRecord<OutboxOperationEnvelope>[]>([]);
  readonly syncHistory = signal<SyncHistoryRecord[]>([]);

  readonly pendingCount = computed(
    () => this.outboxItems().filter((i) => i.status === 'PENDING' || i.status === 'FAILED' || i.status === 'SYNCING').length
  );
  readonly conflictCount = computed(
    () => this.outboxItems().filter((i) => i.status === 'CONFLICT').length
  );
  readonly failedCount = computed(
    () => this.outboxItems().filter((i) => i.status === 'FAILED').length
  );

  constructor() {
    if (typeof globalThis.window !== 'undefined') {
      const onOnline = () => {
        this.isOnline.set(true);
        void this.flushQueue();
      };
      const onOffline = () => {
        this.isOnline.set(false);
      };
      const onFilialChanged = () => {
        void this.refreshState();
      };
      globalThis.window.addEventListener('online', onOnline);
      globalThis.window.addEventListener('offline', onOffline);
      globalThis.window.addEventListener('apex-filial-changed', onFilialChanged);
      this.destroyRef.onDestroy(() => {
        globalThis.window.removeEventListener('online', onOnline);
        globalThis.window.removeEventListener('offline', onOffline);
        globalThis.window.removeEventListener('apex-filial-changed', onFilialChanged);
      });
    }
    void this.refreshState();
  }

  setTerminalCodigo(code: string): void {
    const normalized = String(code || '').trim();
    if (normalized) {
      this.terminalCodigo = normalized.slice(0, 60);
    }
  }

  getTerminalCodigo(): string {
    return this.terminalCodigo;
  }

  assertOperationAllowed(
    operationType: string,
    options: { nfceContingenciaConfigurada?: boolean } = {}
  ): OfflineCapability {
    const capability = classifyOfflineOperation(operationType);
    if (capability === 'ONLINE_ONLY') {
      throw new Error(`Operação ${operationType} exige conexão online e não pode ser executada offline.`);
    }
    if (capability === 'CONTINGENCY_CONDITIONAL' && !options.nfceContingenciaConfigurada) {
      throw new Error(
        'Emissão de NFC-e em contingência offline (tpEmis=9) permitida somente com certificado A1 e CSC da UF configurados.'
      );
    }
    return capability;
  }

  async enqueueSale(input: {
    operationType?: OutboxOperationType;
    idempotencyKey?: string;
    expectedCashierSessionId?: number | null;
    nfceContingenciaConfigurada?: boolean;
    venda: OfflineSalePayload;
    recebimento?: OfflineCashierReceiptPayload;
    autoFlush?: boolean;
  }): Promise<SyncOutboxRecord<OutboxOperationEnvelope>> {
    const opType = input.operationType ?? 'PDV_PRE_VENDA';
    const capability = this.assertOperationAllowed(opType, {
      nfceContingenciaConfigurada: input.nfceContingenciaConfigurada
    });
    const scope = this.currentScope();
    const idempotencyKey = input.idempotencyKey?.trim() || newUuid();
    const envelope: OutboxOperationEnvelope = {
      idempotencyKey,
      operationType: opType,
      offlineCreatedAt: new Date().toISOString().slice(0, 19),
      fiscalMode: capability,
      expectedCashierSessionId: input.expectedCashierSessionId ?? null,
      nfceContingenciaConfigurada: Boolean(input.nfceContingenciaConfigurada),
      venda: input.venda,
      recebimento: input.recebimento
    };

    const record = await this.localStore.enqueueOutbox<OutboxOperationEnvelope>({
      empresaId: scope.empresaId,
      filialId: scope.filialId,
      terminalCodigo: this.terminalCodigo,
      operationType: opType,
      idempotencyKey,
      endpoint: '/api/v1/pdv/sync/batch',
      method: 'POST',
      fiscalMode: capability,
      payload: envelope
    });

    await this.refreshState();
    if (input.autoFlush !== false && this.isOnline()) {
      void this.flushQueue();
    }
    return record;
  }

  async enqueueCashierReceipt(input: {
    targetVendaId: number;
    expectedCashierSessionId?: number | null;
    recebimento: OfflineCashierReceiptPayload;
    idempotencyKey?: string;
    cashOnly?: boolean;
    autoFlush?: boolean;
  }): Promise<SyncOutboxRecord<OutboxOperationEnvelope>> {
    const opType: OutboxOperationType = input.cashOnly ? 'CAIXA_RECEBIMENTO_DINHEIRO' : 'CAIXA_RECEBIMENTO';
    const capability = this.assertOperationAllowed(opType);
    const scope = this.currentScope();
    const idempotencyKey = input.idempotencyKey?.trim() || newUuid();
    const envelope: OutboxOperationEnvelope = {
      idempotencyKey,
      operationType: opType,
      offlineCreatedAt: new Date().toISOString().slice(0, 19),
      fiscalMode: capability,
      expectedCashierSessionId: input.expectedCashierSessionId ?? null,
      targetVendaId: input.targetVendaId,
      recebimento: input.recebimento
    };

    const record = await this.localStore.enqueueOutbox<OutboxOperationEnvelope>({
      empresaId: scope.empresaId,
      filialId: scope.filialId,
      terminalCodigo: this.terminalCodigo,
      operationType: opType,
      idempotencyKey,
      endpoint: '/api/v1/pdv/sync/batch',
      method: 'POST',
      fiscalMode: capability,
      payload: envelope
    });

    await this.refreshState();
    if (input.autoFlush !== false && this.isOnline()) {
      void this.flushQueue();
    }
    return record;
  }

  async flushQueue(now = Date.now()): Promise<ServerSyncReceipt[]> {
    if (this.flushInFlight) {
      return this.flushInFlight;
    }
    if (!this.isOnline()) {
      return [];
    }

    this.flushInFlight = this.executeFlushLoop(now).finally(() => {
      this.flushInFlight = null;
      this.syncing.set(false);
    });
    return this.flushInFlight;
  }

  async resolveConflict(
    localOutboxId: string,
    action: 'RETRY' | 'DISCARD' | 'ACK_MANUAL',
    reason = '',
    updatedEnvelope?: Partial<OutboxOperationEnvelope>
  ): Promise<void> {
    const scope = this.currentScope();
    const item = this.outboxItems().find((entry) => entry.id === localOutboxId);
    if (!item) {
      return;
    }

    if (item.serverOperacaoId && this.isOnline()) {
      const receipt = await firstValueFrom(
        this.http.post<ServerSyncReceipt>(
          this.apiConfig.apiUrl(`/api/v1/pdv/sync/operations/${item.serverOperacaoId}/resolve`),
          {
            action,
            reason: reason.trim() || undefined,
            expectedCashierSessionId: updatedEnvelope?.expectedCashierSessionId ?? item.payload.expectedCashierSessionId,
            updatedVenda: updatedEnvelope?.venda ?? undefined,
            updatedRecebimento: updatedEnvelope?.recebimento ?? undefined
          }
        )
      );

      if (receipt.outcome === 'CONFLICT') {
        await this.localStore.markOutboxFailed(scope, item.id, {
          status: 'CONFLICT',
          error: receipt.conflictReason || 'Conflito persiste após tentativa de resolução.',
          conflictCode: receipt.conflictCode ?? item.conflictCode,
          serverOperacaoId: item.serverOperacaoId
        });
      } else if (action === 'DISCARD') {
        await this.localStore.removeOutboxItem(scope, item.id);
      } else {
        await this.localStore.markOutboxSynced(scope, item.id, {
          httpStatus: 200,
          message: `Resolvido (${action}) · Recibo ${receipt.receiptCode || '-'}`,
          vendaId: receipt.vendaId,
          numeroVenda: receipt.numeroVenda,
          receiptCode: receipt.receiptCode
        });
        this.transport.invalidateOperationalSaleData();
      }
      await this.refreshState();
      return;
    }

    if (action === 'DISCARD') {
      await this.localStore.removeOutboxItem(scope, item.id);
      await this.refreshState();
      return;
    }

    if (action === 'ACK_MANUAL') {
      await this.localStore.markOutboxSynced(scope, item.id, {
        httpStatus: 200,
        message: reason.trim() || 'Resolvido manualmente pelo operador'
      });
      await this.refreshState();
      return;
    }

    // Local RETRY without serverOperacaoId: reset backoff and re-flush.
    await this.localStore.removeOutboxItem(scope, item.id);
    const mergedPayload: OutboxOperationEnvelope = {
      ...item.payload,
      ...updatedEnvelope
    };
    await this.localStore.enqueueOutbox<OutboxOperationEnvelope>({
      empresaId: scope.empresaId,
      filialId: scope.filialId,
      terminalCodigo: item.terminalCodigo ?? this.terminalCodigo,
      operationType: item.operationType,
      idempotencyKey: item.idempotencyKey,
      endpoint: item.endpoint,
      method: item.method,
      fiscalMode: item.fiscalMode,
      payload: mergedPayload
    });
    await this.refreshState();
    if (this.isOnline()) {
      await this.flushQueue();
    }
  }

  async refreshState(): Promise<void> {
    const scope = this.currentScope();
    try {
      const [items, history] = await Promise.all([
        this.localStore.listOutbox<OutboxOperationEnvelope>(scope, undefined, 200),
        this.localStore.listHistory(scope, 100)
      ]);
      this.outboxItems.set(items);
      this.syncHistory.set(history);
    } catch {
      // Keep previous signal values if local storage temporarily unavailable.
    }
  }

  private async executeFlushLoop(initialNow: number): Promise<ServerSyncReceipt[]> {
    this.syncing.set(true);
    const scope = this.currentScope();
    const receipts: ServerSyncReceipt[] = [];
    let guard = 0;

    while (this.isOnline() && guard < 100) {
      guard++;
      const now = guard === 1 ? initialNow : Date.now();
      const claimed = await this.localStore.claimNextOutbox<OutboxOperationEnvelope>(scope, now);
      if (!claimed) {
        break;
      }

      try {
        const body = {
          terminalCodigo: claimed.terminalCodigo || this.terminalCodigo,
          operations: [claimed.payload]
        };
        const headers = new HttpHeaders({ 'Idempotency-Key': claimed.idempotencyKey });
        const response = await firstValueFrom(
          this.http.post<ServerBatchSyncResponse>(
            this.apiConfig.apiUrl('/api/v1/pdv/sync/batch'),
            body,
            { headers }
          )
        );

        const receipt = response.receipts?.[0];
        if (!receipt) {
          await this.localStore.markOutboxFailed(scope, claimed.id, {
            status: 'FAILED',
            error: 'Resposta de sincronização sem recibo.',
            nextRetryAt: now + computeExponentialBackoffMs(claimed.attempts)
          });
          continue;
        }

        receipts.push(receipt);

        if (receipt.outcome === 'SYNCED' || receipt.outcome === 'DUPLICATE_ALREADY_PROCESSED') {
          const message =
            receipt.outcome === 'DUPLICATE_ALREADY_PROCESSED'
              ? `Já processado anteriormente · Recibo ${receipt.receiptCode || '-'}`
              : `Sincronizado · Recibo ${receipt.receiptCode || '-'}`;
          await this.localStore.markOutboxSynced(scope, claimed.id, {
            httpStatus: 200,
            message,
            vendaId: receipt.vendaId,
            numeroVenda: receipt.numeroVenda,
            receiptCode: receipt.receiptCode
          });
          this.lastSyncAt.set(Date.now());
          this.transport.invalidateOperationalSaleData();
        } else {
          await this.localStore.markOutboxFailed(scope, claimed.id, {
            status: 'CONFLICT',
            error: receipt.conflictReason || receipt.conflictCode || 'Conflito de domínio na sincronização.',
            conflictCode: receipt.conflictCode,
            serverOperacaoId: receipt.operacaoId,
            httpStatus: 409
          });
        }
      } catch (err: unknown) {
        const httpErr = err as { status?: number; error?: { detail?: string; message?: string }; message?: string };
        const httpStatus = typeof httpErr?.status === 'number' ? httpErr.status : null;
        const message = httpErr?.error?.detail || httpErr?.error?.message || httpErr?.message || 'Erro de rede ao sincronizar.';
        const isDomainConflict = httpStatus !== null && httpStatus >= 400 && httpStatus < 500 && httpStatus !== 408 && httpStatus !== 429;
        if (isDomainConflict) {
          await this.localStore.markOutboxFailed(scope, claimed.id, {
            status: 'CONFLICT',
            error: message,
            conflictCode: `HTTP_${httpStatus}`,
            httpStatus
          });
        } else {
          const delayMs = computeExponentialBackoffMs(claimed.attempts);
          await this.localStore.markOutboxFailed(scope, claimed.id, {
            status: 'FAILED',
            error: message,
            nextRetryAt: now + delayMs,
            httpStatus
          });
          // Stop loop on transient connectivity failure to avoid hammering offline network.
          break;
        }
      }
    }

    await this.refreshState();
    return receipts;
  }

  private currentScope(): { empresaId: number; filialId: number } {
    return {
      empresaId: this.session.activeEmpresaId() ?? 1,
      filialId: this.session.activeFilialId() ?? 1
    };
  }
}
