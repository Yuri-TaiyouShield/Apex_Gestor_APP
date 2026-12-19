import { Injectable } from '@angular/core';
import { Capacitor } from '@capacitor/core';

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
import { LocalStorePort } from './local-store.port';

const IDB_NAME = 'ApexOfflineDB';
const IDB_VERSION = 1;
const STORE_DRAFTS = 'pdv_drafts';
const STORE_CATALOG = 'catalog_cache';
const STORE_OUTBOX = 'sync_outbox';
const STORE_HISTORY = 'sync_history';

interface StoredDraftRow {
  scopeKey: string;
  empresaId: number;
  filialId: number;
  userLogin: string;
  updatedAt: number;
  draft: unknown;
}

interface StoredCatalogRow {
  compositeKey: string;
  empresaId: number;
  filialId: number;
  entityType: string;
  entityId: string;
  barcode: string | null;
  internalCode: string | null;
  searchText: string;
  updatedAt: number;
  payload: Record<string, unknown>;
}

function buildScopeKey(scope: LocalStoreScope): string {
  const emp = Math.max(1, Math.trunc(Number(scope.empresaId) || 1));
  const fil = Math.max(1, Math.trunc(Number(scope.filialId) || 1));
  const user = String(scope.userLogin || 'anon').trim() || 'anon';
  return `E${emp}:F${fil}:U${user}`;
}

let localUuidSeq = 0;

function generateUuid(): string {
  const browserCrypto = globalThis.crypto as (Crypto & { randomUUID?: () => string }) | undefined;
  if (typeof browserCrypto?.randomUUID === 'function') {
    return browserCrypto.randomUUID();
  }
  if (typeof browserCrypto?.getRandomValues === 'function') {
    const bytes = new Uint8Array(16);
    browserCrypto.getRandomValues(bytes);
    return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  }
  localUuidSeq = (localUuidSeq + 1) >>> 0;
  return `local-${Date.now().toString(16)}-${localUuidSeq.toString(16).padStart(8, '0')}`;
}

function extractSearchText(item: Record<string, unknown>, barcode: string | null): string {
  return [
    item['nome'],
    item['descricao'],
    item['codigo'],
    item['codigoInterno'],
    item['sku'],
    item['cpfCnpj'],
    barcode
  ]
    .filter((part) => part !== null && part !== undefined && String(part).trim() !== '')
    .map((part) => String(part).trim())
    .join(' ')
    .toLowerCase();
}

export class ElectronLocalStoreAdapter implements LocalStorePort {
  readonly engine: LocalStorageEngine = 'electron-sqlite';

  private get bridge() {
    const db = window.apexDesktop?.localDb;
    if (!db) {
      throw new Error('Electron localDb IPC indisponivel.');
    }
    return db;
  }

  async getStatus(scope?: Partial<LocalStoreScope>): Promise<LocalStoreStatus> {
    const status = await this.bridge.status(scope);
    return {
      engine: 'electron-sqlite',
      dbPath: status.dbPath,
      schemaVersion: status.schemaVersion,
      counts: status.counts
    };
  }

  getDraft<T>(scope: LocalStoreScope): Promise<LocalDraftEnvelope<T> | null> {
    return this.bridge.getDraft<T>(scope);
  }

  saveDraft<T>(scope: LocalStoreScope, draft: T): Promise<LocalDraftEnvelope<T>> {
    return this.bridge.saveDraft<T>({ ...scope, draft });
  }

  deleteDraft(scope: LocalStoreScope): Promise<boolean> {
    return this.bridge.deleteDraft(scope);
  }

  upsertCatalog<T extends Record<string, unknown>>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    items: T[],
    entityType = 'product'
  ): Promise<number> {
    return this.bridge.upsertCatalog({ ...scope, entityType, items });
  }

  listCatalog<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    options: { entityType?: string; search?: string; limit?: number; offset?: number } = {}
  ): Promise<T[]> {
    return this.bridge.listCatalog<T>({ ...scope, ...options });
  }

  findByBarcode<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    barcode: string,
    entityType = 'product'
  ): Promise<T | null> {
    return this.bridge.findByBarcode<T>({ ...scope, entityType, barcode });
  }

  clearCatalog(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, entityType?: string): Promise<number> {
    return this.bridge.clearCatalog({ ...scope, entityType });
  }

  async enqueueOutbox<T>(input: SyncOutboxEnqueueInput<T>): Promise<SyncOutboxRecord<T>> {
    const item = await this.bridge.enqueueOutbox<T>({
      id: input.id,
      empresaId: input.empresaId,
      filialId: input.filialId,
      operationType: input.operationType,
      idempotencyKey: input.idempotencyKey,
      endpoint: input.endpoint,
      method: input.method,
      payload: input.payload
    });
    return {
      ...item,
      terminalCodigo: input.terminalCodigo,
      fiscalMode: input.fiscalMode
    };
  }

  listOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    statuses?: OutboxStatus[],
    limit = 100
  ): Promise<SyncOutboxRecord<T>[]> {
    return this.bridge.listOutbox<T>({ ...scope, statuses, limit });
  }

  claimNextOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    now = Date.now()
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.bridge.claimOutbox<T>({ ...scope, now });
  }

  markOutboxSynced<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    receipt: { httpStatus?: number; message?: string }
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.bridge.markSynced({ ...scope, id, httpStatus: receipt.httpStatus, message: receipt.message }) as Promise<SyncOutboxRecord<T> | null>;
  }

  markOutboxFailed<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    failure: { status?: 'FAILED' | 'CONFLICT'; error: string; nextRetryAt?: number; httpStatus?: number | null }
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.bridge.markFailed({
      ...scope,
      id,
      status: failure.status,
      error: failure.error,
      nextRetryAt: failure.nextRetryAt,
      httpStatus: failure.httpStatus
    }) as Promise<SyncOutboxRecord<T> | null>;
  }

  async removeOutboxItem(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, id: string): Promise<boolean> {
    const updated = await this.bridge.markSynced({
      ...scope,
      id,
      httpStatus: 200,
      message: 'Descartado pelo operador'
    });
    return Boolean(updated);
  }

  listHistory(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, limit = 100): Promise<SyncHistoryRecord[]> {
    return this.bridge.listHistory({ ...scope, limit });
  }
}

export class IndexedDbLocalStoreAdapter implements LocalStorePort {
  private dbPromise: Promise<IDBDatabase> | null = null;

  constructor(readonly engine: LocalStorageEngine = 'web-indexeddb') {}

  private openDb(): Promise<IDBDatabase> {
    if (this.dbPromise) {
      return this.dbPromise;
    }
    this.dbPromise = new Promise<IDBDatabase>((resolve, reject) => {
      const request = globalThis.indexedDB.open(IDB_NAME, IDB_VERSION);
      request.onupgradeneeded = () => {
        const db = request.result;
        if (!db.objectStoreNames.contains(STORE_DRAFTS)) {
          db.createObjectStore(STORE_DRAFTS, { keyPath: 'scopeKey' });
        }
        if (!db.objectStoreNames.contains(STORE_CATALOG)) {
          const catalog = db.createObjectStore(STORE_CATALOG, { keyPath: 'compositeKey' });
          catalog.createIndex('by_scope', ['empresaId', 'filialId', 'entityType'], { unique: false });
          catalog.createIndex('by_barcode', ['empresaId', 'filialId', 'entityType', 'barcode'], { unique: false });
        }
        if (!db.objectStoreNames.contains(STORE_OUTBOX)) {
          const outbox = db.createObjectStore(STORE_OUTBOX, { keyPath: 'id' });
          outbox.createIndex('by_scope', ['empresaId', 'filialId'], { unique: false });
          outbox.createIndex('by_idem', ['empresaId', 'filialId', 'idempotencyKey'], { unique: true });
        }
        if (!db.objectStoreNames.contains(STORE_HISTORY)) {
          const history = db.createObjectStore(STORE_HISTORY, { keyPath: 'id', autoIncrement: true });
          history.createIndex('by_scope', ['empresaId', 'filialId'], { unique: false });
        }
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => {
        this.dbPromise = null;
        reject(request.error ?? new Error('Falha ao abrir IndexedDB'));
      };
    });
    return this.dbPromise;
  }

  private async withStore<R>(
    storeName: string,
    mode: IDBTransactionMode,
    work: (store: IDBObjectStore) => Promise<R> | R
  ): Promise<R> {
    const db = await this.openDb();
    const tx = db.transaction(storeName, mode);
    const store = tx.objectStore(storeName);
    const result = await work(store);
    await new Promise<void>((resolve, reject) => {
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error ?? new Error(`Falha na transacao IndexedDB (${storeName})`));
      tx.onabort = () => reject(tx.error ?? new Error(`Transacao IndexedDB abortada (${storeName})`));
    });
    return result;
  }

  private req<T>(request: IDBRequest<T>): Promise<T> {
    return new Promise<T>((resolve, reject) => {
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error ?? new Error('Erro de leitura IndexedDB'));
    });
  }

  async getStatus(scope?: Partial<LocalStoreScope>): Promise<LocalStoreStatus> {
    const allDrafts = await this.withStore(STORE_DRAFTS, 'readonly', (s) => this.req<StoredDraftRow[]>(s.getAll()));
    const allCatalog = await this.withStore(STORE_CATALOG, 'readonly', (s) => this.req<StoredCatalogRow[]>(s.getAll()));
    const allOutbox = await this.withStore(STORE_OUTBOX, 'readonly', (s) => this.req<SyncOutboxRecord[]>(s.getAll()));
    const allHistory = await this.withStore(STORE_HISTORY, 'readonly', (s) => this.req<SyncHistoryRecord[]>(s.getAll()));

    const match = (rec: { empresaId: number; filialId: number }) =>
      !scope?.empresaId || !scope?.filialId
      || (rec.empresaId === scope.empresaId && rec.filialId === scope.filialId);

    return {
      engine: this.engine,
      dbPath: IDB_NAME,
      schemaVersion: IDB_VERSION,
      counts: {
        drafts: allDrafts.filter(match).length,
        catalogItems: allCatalog.filter(match).length,
        pendingOutbox: allOutbox.filter((item) => match(item) && ['PENDING', 'FAILED', 'SYNCING', 'CONFLICT'].includes(item.status)).length,
        history: allHistory.filter(match).length
      }
    };
  }

  async getDraft<T>(scope: LocalStoreScope): Promise<LocalDraftEnvelope<T> | null> {
    const scopeKey = buildScopeKey(scope);
    const row = await this.withStore(STORE_DRAFTS, 'readonly', (s) => this.req<StoredDraftRow | undefined>(s.get(scopeKey)));
    if (!row || row.empresaId !== scope.empresaId || row.filialId !== scope.filialId) {
      return null;
    }
    return {
      scopeKey: row.scopeKey,
      updatedAt: row.updatedAt,
      draft: row.draft as T
    };
  }

  async saveDraft<T>(scope: LocalStoreScope, draft: T): Promise<LocalDraftEnvelope<T>> {
    const scopeKey = buildScopeKey(scope);
    const now = Date.now();
    const row: StoredDraftRow = {
      scopeKey,
      empresaId: scope.empresaId,
      filialId: scope.filialId,
      userLogin: scope.userLogin ?? 'anon',
      updatedAt: now,
      draft
    };
    await this.withStore(STORE_DRAFTS, 'readwrite', (s) => this.req(s.put(row)));
    return { scopeKey, updatedAt: now, draft };
  }

  async deleteDraft(scope: LocalStoreScope): Promise<boolean> {
    const scopeKey = buildScopeKey(scope);
    const existing = await this.getDraft(scope);
    if (!existing) {
      return false;
    }
    await this.withStore(STORE_DRAFTS, 'readwrite', (s) => this.req(s.delete(scopeKey)));
    return true;
  }

  async upsertCatalog<T extends Record<string, unknown>>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    items: T[],
    entityType = 'product'
  ): Promise<number> {
    const now = Date.now();
    return this.withStore(STORE_CATALOG, 'readwrite', async (store) => {
      let count = 0;
      for (const item of items) {
        const entityId = String(item['idProduto'] ?? item['id'] ?? item['entityId'] ?? '');
        if (!entityId) {
          continue;
        }
        const rawBarcode = item['codigoBarras'] ?? item['ean'] ?? item['barcode'];
        const barcode = rawBarcode ? String(rawBarcode).trim() : null;
        const rawInternal = item['codigoInterno'] ?? item['codigo'];
        const internalCode = rawInternal ? String(rawInternal).trim() : null;
        const row: StoredCatalogRow = {
          compositeKey: `${scope.empresaId}:${scope.filialId}:${entityType}:${entityId}`,
          empresaId: scope.empresaId,
          filialId: scope.filialId,
          entityType,
          entityId,
          barcode,
          internalCode,
          searchText: extractSearchText(item, barcode),
          updatedAt: now,
          payload: item
        };
        await this.req(store.put(row));
        count++;
      }
      return count;
    });
  }

  async listCatalog<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    options: { entityType?: string; search?: string; limit?: number; offset?: number } = {}
  ): Promise<T[]> {
    const entityType = options.entityType ?? 'product';
    const term = String(options.search ?? '').trim().toLowerCase();
    const limit = Math.max(1, Math.min(options.limit ?? 250, 1000));
    const offset = Math.max(0, options.offset ?? 0);

    const rows = await this.withStore(STORE_CATALOG, 'readonly', (store) => {
      const idx = store.index('by_scope');
      return this.req<StoredCatalogRow[]>(idx.getAll([scope.empresaId, scope.filialId, entityType]));
    });

    return rows
      .filter((row) => !term || row.searchText.includes(term) || row.barcode === term || row.internalCode?.toLowerCase() === term)
      .sort((a, b) => b.updatedAt - a.updatedAt)
      .slice(offset, offset + limit)
      .map((row) => ({ ...row.payload, _cachedAt: row.updatedAt } as T));
  }

  async findByBarcode<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    barcode: string,
    entityType = 'product'
  ): Promise<T | null> {
    const code = String(barcode || '').trim();
    if (!code) {
      return null;
    }
    const rows = await this.withStore(STORE_CATALOG, 'readonly', (store) => {
      const idx = store.index('by_barcode');
      return this.req<StoredCatalogRow[]>(idx.getAll([scope.empresaId, scope.filialId, entityType, code]));
    });
    const match = rows[0];
    return match ? ({ ...match.payload, _cachedAt: match.updatedAt } as T) : null;
  }

  async clearCatalog(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, entityType = 'product'): Promise<number> {
    return this.withStore(STORE_CATALOG, 'readwrite', async (store) => {
      const idx = store.index('by_scope');
      const rows = await this.req<StoredCatalogRow[]>(idx.getAll([scope.empresaId, scope.filialId, entityType]));
      for (const row of rows) {
        await this.req(store.delete(row.compositeKey));
      }
      return rows.length;
    });
  }

  async enqueueOutbox<T>(input: SyncOutboxEnqueueInput<T>): Promise<SyncOutboxRecord<T>> {
    const idemKey = String(input.idempotencyKey || '').trim() || generateUuid();
    return this.withStore(STORE_OUTBOX, 'readwrite', async (store) => {
      const idx = store.index('by_idem');
      const existing = await this.req<SyncOutboxRecord<T> | undefined>(
        idx.get([input.empresaId, input.filialId, idemKey])
      );
      if (existing) {
        return existing;
      }
      const now = Date.now();
      const created: SyncOutboxRecord<T> = {
        id: input.id ?? generateUuid(),
        empresaId: input.empresaId,
        filialId: input.filialId,
        terminalCodigo: input.terminalCodigo,
        operationType: input.operationType,
        idempotencyKey: idemKey,
        endpoint: input.endpoint,
        method: (input.method ?? 'POST').toUpperCase(),
        payload: input.payload,
        status: 'PENDING',
        attempts: 0,
        nextRetryAt: 0,
        lastError: null,
        conflictCode: null,
        serverOperacaoId: null,
        receiptCode: null,
        vendaId: null,
        numeroVenda: null,
        fiscalMode: input.fiscalMode,
        createdAt: now,
        updatedAt: now
      };
      await this.req(store.put(created));
      return created;
    });
  }

  async listOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    statuses?: OutboxStatus[],
    limit = 100
  ): Promise<SyncOutboxRecord<T>[]> {
    const rows = await this.withStore(STORE_OUTBOX, 'readonly', (store) => {
      const idx = store.index('by_scope');
      return this.req<SyncOutboxRecord<T>[]>(idx.getAll([scope.empresaId, scope.filialId]));
    });
    return rows
      .filter((row) => !statuses || statuses.length === 0 || statuses.includes(row.status))
      .sort((a, b) => a.createdAt - b.createdAt)
      .slice(0, limit);
  }

  async claimNextOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    now = Date.now()
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.withStore(STORE_OUTBOX, 'readwrite', async (store) => {
      const idx = store.index('by_scope');
      const rows = await this.req<SyncOutboxRecord<T>[]>(idx.getAll([scope.empresaId, scope.filialId]));
      const candidate = rows
        .filter((row) => (row.status === 'PENDING' || row.status === 'FAILED') && row.nextRetryAt <= now)
        .sort((a, b) => a.createdAt - b.createdAt)[0];
      if (!candidate) {
        return null;
      }
      const claimed: SyncOutboxRecord<T> = { ...candidate, status: 'SYNCING', updatedAt: now };
      await this.req(store.put(claimed));
      return claimed;
    });
  }

  async markOutboxSynced<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    receipt: { httpStatus?: number; message?: string; vendaId?: number | null; numeroVenda?: string | null; receiptCode?: string | null }
  ): Promise<SyncOutboxRecord<T> | null> {
    const updated = await this.withStore(STORE_OUTBOX, 'readwrite', async (store) => {
      const row = await this.req<SyncOutboxRecord<T> | undefined>(store.get(id));
      if (!row || row.empresaId !== scope.empresaId || row.filialId !== scope.filialId) {
        return null;
      }
      const next: SyncOutboxRecord<T> = {
        ...row,
        status: 'SYNCED',
        lastError: null,
        conflictCode: null,
        vendaId: receipt.vendaId ?? row.vendaId ?? null,
        numeroVenda: receipt.numeroVenda ?? row.numeroVenda ?? null,
        receiptCode: receipt.receiptCode ?? row.receiptCode ?? null,
        updatedAt: Date.now()
      };
      await this.req(store.put(next));
      return next;
    });

    if (updated) {
      await this.appendHistory({
        outboxId: updated.id,
        empresaId: scope.empresaId,
        filialId: scope.filialId,
        operationType: updated.operationType,
        idempotencyKey: updated.idempotencyKey,
        status: 'SYNCED',
        httpStatus: receipt.httpStatus ?? 200,
        message: receipt.message ?? 'Sincronizado',
        syncedAt: Date.now()
      });
    }
    return updated;
  }

  async markOutboxFailed<T>(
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
  ): Promise<SyncOutboxRecord<T> | null> {
    const updated = await this.withStore(STORE_OUTBOX, 'readwrite', async (store) => {
      const row = await this.req<SyncOutboxRecord<T> | undefined>(store.get(id));
      if (!row || row.empresaId !== scope.empresaId || row.filialId !== scope.filialId) {
        return null;
      }
      const next: SyncOutboxRecord<T> = {
        ...row,
        status: failure.status === 'CONFLICT' ? 'CONFLICT' : 'FAILED',
        attempts: row.attempts + 1,
        nextRetryAt: failure.nextRetryAt ?? 0,
        lastError: failure.error,
        conflictCode: failure.conflictCode ?? null,
        serverOperacaoId: failure.serverOperacaoId ?? row.serverOperacaoId ?? null,
        updatedAt: Date.now()
      };
      await this.req(store.put(next));
      return next;
    });

    if (updated) {
      await this.appendHistory({
        outboxId: updated.id,
        empresaId: scope.empresaId,
        filialId: scope.filialId,
        operationType: updated.operationType,
        idempotencyKey: updated.idempotencyKey,
        status: updated.status,
        httpStatus: failure.httpStatus ?? null,
        message: failure.error,
        syncedAt: Date.now()
      });
    }
    return updated;
  }

  async removeOutboxItem(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, id: string): Promise<boolean> {
    return this.withStore(STORE_OUTBOX, 'readwrite', async (store) => {
      const row = await this.req<SyncOutboxRecord | undefined>(store.get(id));
      if (!row || row.empresaId !== scope.empresaId || row.filialId !== scope.filialId) {
        return false;
      }
      await this.req(store.delete(id));
      return true;
    });
  }

  async listHistory(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, limit = 100): Promise<SyncHistoryRecord[]> {
    const rows = await this.withStore(STORE_HISTORY, 'readonly', (store) => {
      const idx = store.index('by_scope');
      return this.req<SyncHistoryRecord[]>(idx.getAll([scope.empresaId, scope.filialId]));
    });
    return rows.sort((a, b) => b.syncedAt - a.syncedAt || b.id - a.id).slice(0, limit);
  }

  private async appendHistory(entry: Omit<SyncHistoryRecord, 'id'>): Promise<void> {
    await this.withStore(STORE_HISTORY, 'readwrite', (store) => this.req(store.add(entry as unknown as SyncHistoryRecord)));
  }
}

export class MemoryLocalStoreAdapter implements LocalStorePort {
  readonly engine: LocalStorageEngine = 'memory';
  private readonly drafts = new Map<string, LocalDraftEnvelope<unknown>>();
  private readonly catalog = new Map<string, { empresaId: number; filialId: number; entityType: string; barcode: string | null; internalCode: string | null; searchText: string; updatedAt: number; payload: Record<string, unknown> }>();
  private readonly outbox: SyncOutboxRecord[] = [];
  private readonly history: SyncHistoryRecord[] = [];
  private nextHistoryId = 1;

  async getStatus(scope?: Partial<LocalStoreScope>): Promise<LocalStoreStatus> {
    const match = (rec: { empresaId: number; filialId: number }) =>
      !scope?.empresaId || !scope?.filialId || (rec.empresaId === scope.empresaId && rec.filialId === scope.filialId);
    return {
      engine: 'memory',
      schemaVersion: 1,
      counts: {
        drafts: this.drafts.size,
        catalogItems: [...this.catalog.values()].filter(match).length,
        pendingOutbox: this.outbox.filter((i) => match(i) && i.status !== 'SYNCED').length,
        history: this.history.filter(match).length
      }
    };
  }

  async getDraft<T>(scope: LocalStoreScope): Promise<LocalDraftEnvelope<T> | null> {
    return (this.drafts.get(buildScopeKey(scope)) as LocalDraftEnvelope<T> | undefined) ?? null;
  }

  async saveDraft<T>(scope: LocalStoreScope, draft: T): Promise<LocalDraftEnvelope<T>> {
    const envelope: LocalDraftEnvelope<T> = { scopeKey: buildScopeKey(scope), updatedAt: Date.now(), draft };
    this.drafts.set(envelope.scopeKey, envelope);
    return envelope;
  }

  async deleteDraft(scope: LocalStoreScope): Promise<boolean> {
    return this.drafts.delete(buildScopeKey(scope));
  }

  async upsertCatalog<T extends Record<string, unknown>>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    items: T[],
    entityType = 'product'
  ): Promise<number> {
    const now = Date.now();
    let count = 0;
    for (const item of items) {
      const entityId = String(item['idProduto'] ?? item['id'] ?? '');
      if (!entityId) continue;
      const rawBarcode = item['codigoBarras'] ?? item['ean'] ?? item['barcode'];
      const barcode = rawBarcode ? String(rawBarcode).trim() : null;
      const rawInternal = item['codigoInterno'] ?? item['codigo'];
      const internalCode = rawInternal ? String(rawInternal).trim() : null;
      this.catalog.set(`${scope.empresaId}:${scope.filialId}:${entityType}:${entityId}`, {
        empresaId: scope.empresaId,
        filialId: scope.filialId,
        entityType,
        barcode,
        internalCode,
        searchText: extractSearchText(item, barcode),
        updatedAt: now,
        payload: item
      });
      count++;
    }
    return count;
  }

  async listCatalog<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    options: { entityType?: string; search?: string; limit?: number; offset?: number } = {}
  ): Promise<T[]> {
    const type = options.entityType ?? 'product';
    const term = String(options.search ?? '').trim().toLowerCase();
    return [...this.catalog.values()]
      .filter((r) => r.empresaId === scope.empresaId && r.filialId === scope.filialId && r.entityType === type)
      .filter((r) => !term || r.searchText.includes(term) || r.barcode === term || r.internalCode?.toLowerCase() === term)
      .slice(options.offset ?? 0, (options.offset ?? 0) + (options.limit ?? 250))
      .map((r) => ({ ...r.payload, _cachedAt: r.updatedAt } as T));
  }

  async findByBarcode<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    barcode: string,
    entityType = 'product'
  ): Promise<T | null> {
    const code = String(barcode || '').trim();
    const match = [...this.catalog.values()].find(
      (r) => r.empresaId === scope.empresaId && r.filialId === scope.filialId && r.entityType === entityType && r.barcode === code
    );
    return match ? ({ ...match.payload, _cachedAt: match.updatedAt } as T) : null;
  }

  async clearCatalog(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, entityType?: string): Promise<number> {
    let removed = 0;
    for (const [key, row] of this.catalog.entries()) {
      if (row.empresaId === scope.empresaId && row.filialId === scope.filialId && (!entityType || row.entityType === entityType)) {
        this.catalog.delete(key);
        removed++;
      }
    }
    return removed;
  }

  async enqueueOutbox<T>(input: SyncOutboxEnqueueInput<T>): Promise<SyncOutboxRecord<T>> {
    const idem = String(input.idempotencyKey || '').trim() || generateUuid();
    const existing = this.outbox.find(
      (i) => i.empresaId === input.empresaId && i.filialId === input.filialId && i.idempotencyKey === idem
    );
    if (existing) {
      return existing as SyncOutboxRecord<T>;
    }
    const now = Date.now();
    const record: SyncOutboxRecord<T> = {
      id: input.id ?? generateUuid(),
      empresaId: input.empresaId,
      filialId: input.filialId,
      terminalCodigo: input.terminalCodigo,
      operationType: input.operationType,
      idempotencyKey: idem,
      endpoint: input.endpoint,
      method: (input.method ?? 'POST').toUpperCase(),
      payload: input.payload,
      status: 'PENDING',
      attempts: 0,
      nextRetryAt: 0,
      lastError: null,
      conflictCode: null,
      serverOperacaoId: null,
      receiptCode: null,
      vendaId: null,
      numeroVenda: null,
      fiscalMode: input.fiscalMode,
      createdAt: now,
      updatedAt: now
    };
    this.outbox.push(record as SyncOutboxRecord);
    return record;
  }

  async listOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    statuses?: OutboxStatus[],
    limit = 100
  ): Promise<SyncOutboxRecord<T>[]> {
    return this.outbox
      .filter((i) => i.empresaId === scope.empresaId && i.filialId === scope.filialId)
      .filter((i) => !statuses || statuses.length === 0 || statuses.includes(i.status))
      .slice(0, limit) as SyncOutboxRecord<T>[];
  }

  async claimNextOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    now = Date.now()
  ): Promise<SyncOutboxRecord<T> | null> {
    const candidate = this.outbox.find(
      (i) => i.empresaId === scope.empresaId && i.filialId === scope.filialId
        && (i.status === 'PENDING' || i.status === 'FAILED') && i.nextRetryAt <= now
    );
    if (!candidate) return null;
    candidate.status = 'SYNCING';
    candidate.updatedAt = now;
    return { ...candidate } as SyncOutboxRecord<T>;
  }

  async markOutboxSynced<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    receipt: { httpStatus?: number; message?: string; vendaId?: number | null; numeroVenda?: string | null; receiptCode?: string | null }
  ): Promise<SyncOutboxRecord<T> | null> {
    const row = this.outbox.find((i) => i.id === id && i.empresaId === scope.empresaId && i.filialId === scope.filialId);
    if (!row) return null;
    row.status = 'SYNCED';
    row.lastError = null;
    row.conflictCode = null;
    row.vendaId = receipt.vendaId ?? row.vendaId ?? null;
    row.numeroVenda = receipt.numeroVenda ?? row.numeroVenda ?? null;
    row.receiptCode = receipt.receiptCode ?? row.receiptCode ?? null;
    row.updatedAt = Date.now();
    this.history.unshift({
      id: this.nextHistoryId++,
      outboxId: row.id,
      empresaId: scope.empresaId,
      filialId: scope.filialId,
      operationType: row.operationType,
      idempotencyKey: row.idempotencyKey,
      status: 'SYNCED',
      httpStatus: receipt.httpStatus ?? 200,
      message: receipt.message ?? 'Sincronizado',
      syncedAt: Date.now()
    });
    return { ...row } as SyncOutboxRecord<T>;
  }

  async markOutboxFailed<T>(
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
  ): Promise<SyncOutboxRecord<T> | null> {
    const row = this.outbox.find((i) => i.id === id && i.empresaId === scope.empresaId && i.filialId === scope.filialId);
    if (!row) return null;
    row.status = failure.status === 'CONFLICT' ? 'CONFLICT' : 'FAILED';
    row.attempts += 1;
    row.nextRetryAt = failure.nextRetryAt ?? 0;
    row.lastError = failure.error;
    row.conflictCode = failure.conflictCode ?? null;
    row.serverOperacaoId = failure.serverOperacaoId ?? row.serverOperacaoId ?? null;
    row.updatedAt = Date.now();
    this.history.unshift({
      id: this.nextHistoryId++,
      outboxId: row.id,
      empresaId: scope.empresaId,
      filialId: scope.filialId,
      operationType: row.operationType,
      idempotencyKey: row.idempotencyKey,
      status: row.status,
      httpStatus: failure.httpStatus ?? null,
      message: failure.error,
      syncedAt: Date.now()
    });
    return { ...row } as SyncOutboxRecord<T>;
  }

  async removeOutboxItem(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, id: string): Promise<boolean> {
    const idx = this.outbox.findIndex((i) => i.id === id && i.empresaId === scope.empresaId && i.filialId === scope.filialId);
    if (idx < 0) return false;
    this.outbox.splice(idx, 1);
    return true;
  }

  async listHistory(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, limit = 100): Promise<SyncHistoryRecord[]> {
    return this.history
      .filter((i) => i.empresaId === scope.empresaId && i.filialId === scope.filialId)
      .slice(0, limit);
  }
}

@Injectable({ providedIn: 'root' })
export class LocalStoreService implements LocalStorePort {
  private readonly adapter: LocalStorePort = this.selectAdapter();

  get engine(): LocalStorageEngine {
    return this.adapter.engine;
  }

  getStatus(scope?: Partial<LocalStoreScope>): Promise<LocalStoreStatus> {
    return this.adapter.getStatus(scope);
  }

  getDraft<T>(scope: LocalStoreScope): Promise<LocalDraftEnvelope<T> | null> {
    return this.adapter.getDraft<T>(scope);
  }

  saveDraft<T>(scope: LocalStoreScope, draft: T): Promise<LocalDraftEnvelope<T>> {
    return this.adapter.saveDraft<T>(scope, draft);
  }

  deleteDraft(scope: LocalStoreScope): Promise<boolean> {
    return this.adapter.deleteDraft(scope);
  }

  upsertCatalog<T extends Record<string, unknown>>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    items: T[],
    entityType = 'product'
  ): Promise<number> {
    return this.adapter.upsertCatalog<T>(scope, items, entityType);
  }

  listCatalog<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    options?: { entityType?: string; search?: string; limit?: number; offset?: number }
  ): Promise<T[]> {
    return this.adapter.listCatalog<T>(scope, options);
  }

  findByBarcode<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    barcode: string,
    entityType = 'product'
  ): Promise<T | null> {
    return this.adapter.findByBarcode<T>(scope, barcode, entityType);
  }

  clearCatalog(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, entityType?: string): Promise<number> {
    return this.adapter.clearCatalog(scope, entityType);
  }

  enqueueOutbox<T>(input: SyncOutboxEnqueueInput<T>): Promise<SyncOutboxRecord<T>> {
    return this.adapter.enqueueOutbox<T>(input);
  }

  listOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    statuses?: OutboxStatus[],
    limit?: number
  ): Promise<SyncOutboxRecord<T>[]> {
    return this.adapter.listOutbox<T>(scope, statuses, limit);
  }

  claimNextOutbox<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    now?: number
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.adapter.claimNextOutbox<T>(scope, now);
  }

  markOutboxSynced<T>(
    scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>,
    id: string,
    receipt: { httpStatus?: number; message?: string; vendaId?: number | null; numeroVenda?: string | null; receiptCode?: string | null }
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.adapter.markOutboxSynced<T>(scope, id, receipt);
  }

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
  ): Promise<SyncOutboxRecord<T> | null> {
    return this.adapter.markOutboxFailed<T>(scope, id, failure);
  }

  removeOutboxItem(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, id: string): Promise<boolean> {
    return this.adapter.removeOutboxItem(scope, id);
  }

  listHistory(scope: Pick<LocalStoreScope, 'empresaId' | 'filialId'>, limit?: number): Promise<SyncHistoryRecord[]> {
    return this.adapter.listHistory(scope, limit);
  }

  private selectAdapter(): LocalStorePort {
    if (typeof globalThis.window !== 'undefined' && globalThis.window.apexDesktop?.localDb) {
      return new ElectronLocalStoreAdapter();
    }
    const isCapacitorNative = Capacitor.isNativePlatform()
      || ['capacitor:', 'ionic:'].includes(globalThis.location?.protocol ?? '');
    if (typeof globalThis.indexedDB !== 'undefined') {
      return new IndexedDbLocalStoreAdapter(isCapacitorNative ? 'capacitor-indexeddb' : 'web-indexeddb');
    }
    return new MemoryLocalStoreAdapter();
  }
}
