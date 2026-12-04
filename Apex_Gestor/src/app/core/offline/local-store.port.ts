import {
  LocalDraftEnvelope,
  LocalStorageEngine,
  LocalStoreScope,
  LocalStoreStatus,
  OutboxStatus,
  SyncHistoryRecord,
  SyncOutboxEnqueueInput,
  SyncOutboxRecord
} from './offline.models';

export interface LocalStorePort {
  readonly engine: LocalStorageEngine;

  getStatus(scope?: Partial<LocalStoreScope>): Promise<LocalStoreStatus>;

  getDraft<T>(scope: LocalStoreScope): Promise<LocalDraftEnvelope<T> | null>;
  saveDraft<T>(scope: LocalStoreScope, draft: T): Promise<LocalDraftEnvelope<T>>;
  deleteDraft(scope: LocalStoreScope): Promise<boolean>;

  upsertCatalog<T extends Record<string, unknown>>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    items: T[],
    entityType?: string
  ): Promise<number>;

  listCatalog<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    options?: { entityType?: string; search?: string; limit?: number; offset?: number }
  ): Promise<T[]>;

  findByBarcode<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    barcode: string,
    entityType?: string
  ): Promise<T | null>;

  clearCatalog(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    entityType?: string
  ): Promise<number>;

  enqueueOutbox<T>(input: SyncOutboxEnqueueInput<T>): Promise<SyncOutboxRecord<T>>;

  listOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    statuses?: OutboxStatus[],
    limit?: number
  ): Promise<SyncOutboxRecord<T>[]>;

  claimNextOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    now?: number
  ): Promise<SyncOutboxRecord<T> | null>;

  markOutboxSynced<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    receipt: { httpStatus?: number; message?: string; vendaId?: number | null; numeroVenda?: string | null; receiptCode?: string | null }
  ): Promise<SyncOutboxRecord<T> | null>;

  markOutboxFailed<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    failure: {
      status?: 'FAILED' | 'CONFLICT';
      error: string;
      conflictCode?: string | null;
      serverOperacaoId?: number | null;
      nextRetryAt?: number;
      httpStatus?: number | null;
    }
  ): Promise<SyncOutboxRecord<T> | null>;

  removeOutboxItem(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string
  ): Promise<boolean>;

  listHistory(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    limit?: number
  ): Promise<SyncHistoryRecord[]>;
}
