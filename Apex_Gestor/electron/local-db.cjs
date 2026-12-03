const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

let sqliteModule = null;
try {
  sqliteModule = require('node:sqlite');
} catch {
  sqliteModule = null;
}

function normalizeScope({ empresaId = 1, filialId = 1, userLogin = 'anon' } = {}) {
  const emp = Number(empresaId);
  const fil = Number(filialId);
  if (!Number.isInteger(emp) || emp <= 0) {
    throw new Error('empresaId invalido para local-db');
  }
  if (!Number.isInteger(fil) || fil <= 0) {
    throw new Error('filialId invalido para local-db');
  }
  return {
    empresaId: emp,
    filialId: fil,
    userLogin: String(userLogin || 'anon').trim() || 'anon'
  };
}

function buildScopeKey(scope) {
  const { empresaId, filialId, userLogin } = normalizeScope(scope);
  return `E${empresaId}:F${filialId}:U${userLogin}`;
}

function createSqliteBackend(dbPath) {
  const { DatabaseSync } = sqliteModule;
  if (dbPath !== ':memory:') {
    fs.mkdirSync(path.dirname(dbPath), { recursive: true });
  }
  const db = new DatabaseSync(dbPath);
  db.exec(`
    PRAGMA journal_mode = WAL;
    PRAGMA synchronous = NORMAL;
    PRAGMA foreign_keys = ON;
    PRAGMA busy_timeout = 5000;

    CREATE TABLE IF NOT EXISTS pdv_drafts (
      scope_key TEXT PRIMARY KEY,
      empresa_id INTEGER NOT NULL,
      filial_id INTEGER NOT NULL,
      user_login TEXT NOT NULL,
      payload_json TEXT NOT NULL,
      updated_at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS idx_pdv_drafts_scope
      ON pdv_drafts (empresa_id, filial_id, updated_at DESC);

    CREATE TABLE IF NOT EXISTS catalog_cache (
      empresa_id INTEGER NOT NULL,
      filial_id INTEGER NOT NULL,
      entity_type TEXT NOT NULL,
      entity_id TEXT NOT NULL,
      barcode TEXT,
      search_text TEXT,
      payload_json TEXT NOT NULL,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (empresa_id, filial_id, entity_type, entity_id)
    );
    CREATE INDEX IF NOT EXISTS idx_catalog_barcode
      ON catalog_cache (empresa_id, filial_id, entity_type, barcode);
    CREATE INDEX IF NOT EXISTS idx_catalog_search
      ON catalog_cache (empresa_id, filial_id, entity_type, search_text);

    CREATE TABLE IF NOT EXISTS sync_outbox (
      id TEXT PRIMARY KEY,
      empresa_id INTEGER NOT NULL,
      filial_id INTEGER NOT NULL,
      operation_type TEXT NOT NULL,
      idempotency_key TEXT NOT NULL,
      endpoint TEXT NOT NULL,
      method TEXT NOT NULL,
      payload_json TEXT NOT NULL,
      status TEXT NOT NULL DEFAULT 'PENDING',
      attempts INTEGER NOT NULL DEFAULT 0,
      next_retry_at INTEGER NOT NULL DEFAULT 0,
      last_error TEXT,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL,
      UNIQUE (empresa_id, filial_id, idempotency_key)
    );
    CREATE INDEX IF NOT EXISTS idx_sync_outbox_queue
      ON sync_outbox (empresa_id, filial_id, status, next_retry_at, created_at);

    CREATE TABLE IF NOT EXISTS sync_history (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      outbox_id TEXT NOT NULL,
      empresa_id INTEGER NOT NULL,
      filial_id INTEGER NOT NULL,
      operation_type TEXT NOT NULL,
      idempotency_key TEXT NOT NULL,
      status TEXT NOT NULL,
      http_status INTEGER,
      message TEXT,
      synced_at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS idx_sync_history_scope
      ON sync_history (empresa_id, filial_id, synced_at DESC);
  `);

  function runInTransaction(work) {
    db.exec('BEGIN IMMEDIATE');
    try {
      const result = work();
      db.exec('COMMIT');
      return result;
    } catch (error) {
      try {
        db.exec('ROLLBACK');
      } catch {
        // Ignore rollback failure when transaction already closed.
      }
      throw error;
    }
  }

  return {
    engine: 'sqlite',
    dbPath,

    getStatus(scope) {
      if (scope?.empresaId && scope?.filialId) {
        const { empresaId, filialId } = normalizeScope(scope);
        const drafts = db.prepare('SELECT COUNT(*) AS count FROM pdv_drafts WHERE empresa_id = ? AND filial_id = ?').get(empresaId, filialId).count;
        const catalogItems = db.prepare('SELECT COUNT(*) AS count FROM catalog_cache WHERE empresa_id = ? AND filial_id = ?').get(empresaId, filialId).count;
        const pendingOutbox = db.prepare("SELECT COUNT(*) AS count FROM sync_outbox WHERE empresa_id = ? AND filial_id = ? AND status IN ('PENDING', 'FAILED', 'SYNCING')").get(empresaId, filialId).count;
        const history = db.prepare('SELECT COUNT(*) AS count FROM sync_history WHERE empresa_id = ? AND filial_id = ?').get(empresaId, filialId).count;
        return { engine: 'sqlite', dbPath, schemaVersion: 1, counts: { drafts, catalogItems, pendingOutbox, history } };
      }
      const drafts = db.prepare('SELECT COUNT(*) AS count FROM pdv_drafts').get().count;
      const catalogItems = db.prepare('SELECT COUNT(*) AS count FROM catalog_cache').get().count;
      const pendingOutbox = db.prepare("SELECT COUNT(*) AS count FROM sync_outbox WHERE status IN ('PENDING', 'FAILED', 'SYNCING')").get().count;
      const history = db.prepare('SELECT COUNT(*) AS count FROM sync_history').get().count;
      return { engine: 'sqlite', dbPath, schemaVersion: 1, counts: { drafts, catalogItems, pendingOutbox, history } };
    },

    getDraft(scope) {
      const { empresaId, filialId, userLogin } = normalizeScope(scope);
      const scopeKey = buildScopeKey({ empresaId, filialId, userLogin });
      const row = db
        .prepare('SELECT scope_key, payload_json, updated_at FROM pdv_drafts WHERE scope_key = ? AND empresa_id = ? AND filial_id = ?')
        .get(scopeKey, empresaId, filialId);
      if (!row) {
        return null;
      }
      return {
        scopeKey: row.scope_key,
        updatedAt: row.updated_at,
        draft: JSON.parse(row.payload_json)
      };
    },

    saveDraft({ empresaId, filialId, userLogin, draft }) {
      const scope = normalizeScope({ empresaId, filialId, userLogin });
      const scopeKey = buildScopeKey(scope);
      const now = Date.now();
      const payloadJson = JSON.stringify(draft ?? {});
      runInTransaction(() => {
        db.prepare(`
          INSERT INTO pdv_drafts (scope_key, empresa_id, filial_id, user_login, payload_json, updated_at)
          VALUES (?, ?, ?, ?, ?, ?)
          ON CONFLICT(scope_key) DO UPDATE SET
            payload_json = excluded.payload_json,
            updated_at = excluded.updated_at
        `).run(scopeKey, scope.empresaId, scope.filialId, scope.userLogin, payloadJson, now);
      });
      return { scopeKey, updatedAt: now, draft };
    },

    deleteDraft(scope) {
      const { empresaId, filialId, userLogin } = normalizeScope(scope);
      const scopeKey = buildScopeKey({ empresaId, filialId, userLogin });
      const info = db
        .prepare('DELETE FROM pdv_drafts WHERE scope_key = ? AND empresa_id = ? AND filial_id = ?')
        .run(scopeKey, empresaId, filialId);
      return info.changes > 0;
    },

    upsertCatalogItems({ empresaId, filialId, entityType = 'product', items = [] }) {
      const scope = normalizeScope({ empresaId, filialId });
      const type = String(entityType || 'product').trim() || 'product';
      const now = Date.now();
      const stmt = db.prepare(`
        INSERT INTO catalog_cache (empresa_id, filial_id, entity_type, entity_id, barcode, search_text, payload_json, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(empresa_id, filial_id, entity_type, entity_id) DO UPDATE SET
          barcode = excluded.barcode,
          search_text = excluded.search_text,
          payload_json = excluded.payload_json,
          updated_at = excluded.updated_at
      `);
      return runInTransaction(() => {
        let count = 0;
        for (const item of items) {
          const entityId = String(item?.id ?? item?.entityId ?? '');
          if (!entityId) {
            continue;
          }
          const barcode = item?.codigoBarras ?? item?.ean ?? item?.barcode ?? null;
          const searchText = [
            item?.nome,
            item?.descricao,
            item?.codigo,
            item?.sku,
            item?.cpfCnpj,
            barcode
          ]
            .filter(Boolean)
            .join(' ')
            .toLowerCase();
          stmt.run(
            scope.empresaId,
            scope.filialId,
            type,
            entityId,
            barcode ? String(barcode).trim() : null,
            searchText,
            JSON.stringify(item),
            now
          );
          count++;
        }
        return count;
      });
    },

    listCatalogItems({ empresaId, filialId, entityType = 'product', search = '', limit = 100, offset = 0 }) {
      const scope = normalizeScope({ empresaId, filialId });
      const type = String(entityType || 'product').trim() || 'product';
      const safeLimit = Math.max(1, Math.min(Number(limit) || 100, 1000));
      const safeOffset = Math.max(0, Number(offset) || 0);
      const term = String(search || '').trim().toLowerCase();

      const rows = term
        ? db.prepare(`
            SELECT payload_json, updated_at
            FROM catalog_cache
            WHERE empresa_id = ? AND filial_id = ? AND entity_type = ?
              AND (search_text LIKE ? OR barcode = ?)
            ORDER BY updated_at DESC
            LIMIT ? OFFSET ?
          `).all(scope.empresaId, scope.filialId, type, `%${term}%`, term, safeLimit, safeOffset)
        : db.prepare(`
            SELECT payload_json, updated_at
            FROM catalog_cache
            WHERE empresa_id = ? AND filial_id = ? AND entity_type = ?
            ORDER BY updated_at DESC
            LIMIT ? OFFSET ?
          `).all(scope.empresaId, scope.filialId, type, safeLimit, safeOffset);

      return rows.map((row) => ({ ...JSON.parse(row.payload_json), _cachedAt: row.updated_at }));
    },

    findCatalogByBarcode({ empresaId, filialId, entityType = 'product', barcode }) {
      const scope = normalizeScope({ empresaId, filialId });
      const code = String(barcode || '').trim();
      if (!code) {
        return null;
      }
      const row = db.prepare(`
        SELECT payload_json, updated_at
        FROM catalog_cache
        WHERE empresa_id = ? AND filial_id = ? AND entity_type = ? AND barcode = ?
        LIMIT 1
      `).get(scope.empresaId, scope.filialId, String(entityType || 'product'), code);
      return row ? { ...JSON.parse(row.payload_json), _cachedAt: row.updated_at } : null;
    },

    clearCatalog({ empresaId, filialId, entityType }) {
      const scope = normalizeScope({ empresaId, filialId });
      if (entityType) {
        const info = db
          .prepare('DELETE FROM catalog_cache WHERE empresa_id = ? AND filial_id = ? AND entity_type = ?')
          .run(scope.empresaId, scope.filialId, String(entityType));
        return info.changes;
      }
      const info = db
        .prepare('DELETE FROM catalog_cache WHERE empresa_id = ? AND filial_id = ?')
        .run(scope.empresaId, scope.filialId);
      return info.changes;
    },

    enqueueOutbox({ id, empresaId, filialId, operationType, idempotencyKey, endpoint, method = 'POST', payload }) {
      const scope = normalizeScope({ empresaId, filialId });
      const op = String(operationType || '').trim();
      const idemKey = String(idempotencyKey || '').trim() || crypto.randomUUID();
      if (!op || !endpoint) {
        throw new Error('operationType e endpoint sao obrigatorios para enqueueOutbox');
      }
      const itemId = String(id || crypto.randomUUID());
      const now = Date.now();
      return runInTransaction(() => {
        const existing = db.prepare(`
          SELECT * FROM sync_outbox
          WHERE empresa_id = ? AND filial_id = ? AND idempotency_key = ?
        `).get(scope.empresaId, scope.filialId, idemKey);
        if (existing) {
          return mapOutboxRow(existing);
        }
        db.prepare(`
          INSERT INTO sync_outbox (
            id, empresa_id, filial_id, operation_type, idempotency_key,
            endpoint, method, payload_json, status, attempts, next_retry_at,
            last_error, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, 0, NULL, ?, ?)
        `).run(
          itemId,
          scope.empresaId,
          scope.filialId,
          op,
          idemKey,
          String(endpoint),
          String(method || 'POST').toUpperCase(),
          JSON.stringify(payload ?? {}),
          now,
          now
        );
        const created = db.prepare('SELECT * FROM sync_outbox WHERE id = ?').get(itemId);
        return mapOutboxRow(created);
      });
    },

    listOutbox({ empresaId, filialId, statuses = null, limit = 100 }) {
      const scope = normalizeScope({ empresaId, filialId });
      const safeLimit = Math.max(1, Math.min(Number(limit) || 100, 500));
      if (Array.isArray(statuses) && statuses.length > 0) {
        const placeholders = statuses.map(() => '?').join(', ');
        const rows = db.prepare(`
          SELECT * FROM sync_outbox
          WHERE empresa_id = ? AND filial_id = ? AND status IN (${placeholders})
          ORDER BY created_at ASC
          LIMIT ?
        `).all(scope.empresaId, scope.filialId, ...statuses, safeLimit);
        return rows.map(mapOutboxRow);
      }
      const rows = db.prepare(`
        SELECT * FROM sync_outbox
        WHERE empresa_id = ? AND filial_id = ?
        ORDER BY created_at ASC
        LIMIT ?
      `).all(scope.empresaId, scope.filialId, safeLimit);
      return rows.map(mapOutboxRow);
    },

    claimNextOutbox({ empresaId, filialId, now = Date.now() }) {
      const scope = normalizeScope({ empresaId, filialId });
      return runInTransaction(() => {
        const candidate = db.prepare(`
          SELECT * FROM sync_outbox
          WHERE empresa_id = ? AND filial_id = ?
            AND status IN ('PENDING', 'FAILED')
            AND next_retry_at <= ?
          ORDER BY created_at ASC
          LIMIT 1
        `).get(scope.empresaId, scope.filialId, now);
        if (!candidate) {
          return null;
        }
        db.prepare(`
          UPDATE sync_outbox
          SET status = 'SYNCING', updated_at = ?
          WHERE id = ? AND empresa_id = ? AND filial_id = ?
        `).run(now, candidate.id, scope.empresaId, scope.filialId);
        return mapOutboxRow({ ...candidate, status: 'SYNCING', updated_at: now });
      });
    },

    markOutboxSynced({ id, empresaId, filialId, httpStatus = 200, message = 'Sincronizado' }) {
      const scope = normalizeScope({ empresaId, filialId });
      const now = Date.now();
      return runInTransaction(() => {
        const row = db
          .prepare('SELECT * FROM sync_outbox WHERE id = ? AND empresa_id = ? AND filial_id = ?')
          .get(String(id), scope.empresaId, scope.filialId);
        if (!row) {
          return null;
        }
        db.prepare(`
          UPDATE sync_outbox
          SET status = 'SYNCED', last_error = NULL, updated_at = ?
          WHERE id = ? AND empresa_id = ? AND filial_id = ?
        `).run(now, row.id, scope.empresaId, scope.filialId);

        db.prepare(`
          INSERT INTO sync_history (
            outbox_id, empresa_id, filial_id, operation_type, idempotency_key,
            status, http_status, message, synced_at
          ) VALUES (?, ?, ?, ?, ?, 'SYNCED', ?, ?, ?)
        `).run(
          row.id,
          scope.empresaId,
          scope.filialId,
          row.operation_type,
          row.idempotency_key,
          httpStatus,
          String(message || 'Sincronizado'),
          now
        );

        return mapOutboxRow({ ...row, status: 'SYNCED', last_error: null, updated_at: now });
      });
    },

    markOutboxFailed({ id, empresaId, filialId, status = 'FAILED', error, nextRetryAt = 0, httpStatus = null }) {
      const scope = normalizeScope({ empresaId, filialId });
      const normalizedStatus = status === 'CONFLICT' ? 'CONFLICT' : 'FAILED';
      const now = Date.now();
      return runInTransaction(() => {
        const row = db
          .prepare('SELECT * FROM sync_outbox WHERE id = ? AND empresa_id = ? AND filial_id = ?')
          .get(String(id), scope.empresaId, scope.filialId);
        if (!row) {
          return null;
        }
        const attempts = Number(row.attempts || 0) + 1;
        const lastError = String(error || 'Falha de sincronizacao');
        db.prepare(`
          UPDATE sync_outbox
          SET status = ?, attempts = ?, next_retry_at = ?, last_error = ?, updated_at = ?
          WHERE id = ? AND empresa_id = ? AND filial_id = ?
        `).run(normalizedStatus, attempts, Number(nextRetryAt) || 0, lastError, now, row.id, scope.empresaId, scope.filialId);

        db.prepare(`
          INSERT INTO sync_history (
            outbox_id, empresa_id, filial_id, operation_type, idempotency_key,
            status, http_status, message, synced_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        `).run(
          row.id,
          scope.empresaId,
          scope.filialId,
          row.operation_type,
          row.idempotency_key,
          normalizedStatus,
          httpStatus,
          lastError,
          now
        );

        return mapOutboxRow({
          ...row,
          status: normalizedStatus,
          attempts,
          next_retry_at: Number(nextRetryAt) || 0,
          last_error: lastError,
          updated_at: now
        });
      });
    },

    listSyncHistory({ empresaId, filialId, limit = 100 }) {
      const scope = normalizeScope({ empresaId, filialId });
      const safeLimit = Math.max(1, Math.min(Number(limit) || 100, 500));
      const rows = db.prepare(`
        SELECT * FROM sync_history
        WHERE empresa_id = ? AND filial_id = ?
        ORDER BY synced_at DESC, id DESC
        LIMIT ?
      `).all(scope.empresaId, scope.filialId, safeLimit);
      return rows.map((row) => ({
        id: row.id,
        outboxId: row.outbox_id,
        empresaId: row.empresa_id,
        filialId: row.filial_id,
        operationType: row.operation_type,
        idempotencyKey: row.idempotency_key,
        status: row.status,
        httpStatus: row.http_status,
        message: row.message,
        syncedAt: row.synced_at
      }));
    },

    pruneSyncedOutbox({ empresaId, filialId, olderThanMs = 7 * 24 * 60 * 60 * 1000 }) {
      const scope = normalizeScope({ empresaId, filialId });
      const cutoff = Date.now() - Math.max(0, Number(olderThanMs) || 0);
      const info = db.prepare(`
        DELETE FROM sync_outbox
        WHERE empresa_id = ? AND filial_id = ? AND status = 'SYNCED' AND updated_at <= ?
      `).run(scope.empresaId, scope.filialId, cutoff);
      return info.changes;
    },

    close() {
      db.close();
    }
  };
}

function mapOutboxRow(row) {
  return {
    id: row.id,
    empresaId: row.empresa_id,
    filialId: row.filial_id,
    operationType: row.operation_type,
    idempotencyKey: row.idempotency_key,
    endpoint: row.endpoint,
    method: row.method,
    payload: JSON.parse(row.payload_json),
    status: row.status,
    attempts: row.attempts,
    nextRetryAt: row.next_retry_at,
    lastError: row.last_error ?? null,
    createdAt: row.created_at,
    updatedAt: row.updated_at
  };
}

function createJsonWalBackend(dbPath) {
  const jsonPath = dbPath === ':memory:' ? null : `${dbPath}.json`;
  let state = { pdv_drafts: {}, catalog_cache: {}, sync_outbox: [], sync_history: [], nextHistoryId: 1 };

  if (jsonPath && fs.existsSync(jsonPath)) {
    try {
      state = { ...state, ...JSON.parse(fs.readFileSync(jsonPath, 'utf8')) };
    } catch {
      state = { pdv_drafts: {}, catalog_cache: {}, sync_outbox: [], sync_history: [], nextHistoryId: 1 };
    }
  }

  function flushAtomic() {
    if (!jsonPath) {
      return;
    }
    fs.mkdirSync(path.dirname(jsonPath), { recursive: true });
    const tmpPath = `${jsonPath}.${process.pid}.${Date.now()}.tmp`;
    fs.writeFileSync(tmpPath, JSON.stringify(state), { encoding: 'utf8', mode: 0o600 });
    fs.renameSync(tmpPath, jsonPath);
  }

  return {
    engine: 'json-wal',
    dbPath: jsonPath || ':memory:',

    getStatus(scope) {
      const hasScope = Boolean(scope?.empresaId && scope?.filialId);
      const { empresaId, filialId } = hasScope ? normalizeScope(scope) : {};
      const match = (rec) => !hasScope || (rec.empresaId === empresaId && rec.filialId === filialId);
      return {
        engine: 'json-wal',
        dbPath: jsonPath || ':memory:',
        schemaVersion: 1,
        counts: {
          drafts: Object.values(state.pdv_drafts).filter(match).length,
          catalogItems: Object.values(state.catalog_cache).filter(match).length,
          pendingOutbox: state.sync_outbox.filter((item) => match(item) && ['PENDING', 'FAILED', 'SYNCING'].includes(item.status)).length,
          history: state.sync_history.filter(match).length
        }
      };
    },

    getDraft(scope) {
      const normalized = normalizeScope(scope);
      const scopeKey = buildScopeKey(normalized);
      const entry = state.pdv_drafts[scopeKey];
      if (!entry || entry.empresaId !== normalized.empresaId || entry.filialId !== normalized.filialId) {
        return null;
      }
      return { scopeKey, updatedAt: entry.updatedAt, draft: entry.draft };
    },

    saveDraft({ empresaId, filialId, userLogin, draft }) {
      const normalized = normalizeScope({ empresaId, filialId, userLogin });
      const scopeKey = buildScopeKey(normalized);
      const now = Date.now();
      state.pdv_drafts[scopeKey] = { ...normalized, scopeKey, draft: draft ?? {}, updatedAt: now };
      flushAtomic();
      return { scopeKey, updatedAt: now, draft };
    },

    deleteDraft(scope) {
      const normalized = normalizeScope(scope);
      const scopeKey = buildScopeKey(normalized);
      if (!state.pdv_drafts[scopeKey]) {
        return false;
      }
      delete state.pdv_drafts[scopeKey];
      flushAtomic();
      return true;
    },

    upsertCatalogItems({ empresaId, filialId, entityType = 'product', items = [] }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const type = String(entityType || 'product').trim() || 'product';
      const now = Date.now();
      let count = 0;
      for (const item of items) {
        const entityId = String(item?.id ?? item?.entityId ?? '');
        if (!entityId) {
          continue;
        }
        const barcode = item?.codigoBarras ?? item?.ean ?? item?.barcode ?? null;
        const searchText = [item?.nome, item?.descricao, item?.codigo, item?.sku, item?.cpfCnpj, barcode]
          .filter(Boolean)
          .join(' ')
          .toLowerCase();
        const key = `${normalized.empresaId}:${normalized.filialId}:${type}:${entityId}`;
        state.catalog_cache[key] = {
          empresaId: normalized.empresaId,
          filialId: normalized.filialId,
          entityType: type,
          entityId,
          barcode: barcode ? String(barcode).trim() : null,
          searchText,
          payload: item,
          updatedAt: now
        };
        count++;
      }
      flushAtomic();
      return count;
    },

    listCatalogItems({ empresaId, filialId, entityType = 'product', search = '', limit = 100, offset = 0 }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const type = String(entityType || 'product').trim() || 'product';
      const term = String(search || '').trim().toLowerCase();
      return Object.values(state.catalog_cache)
        .filter((item) => item.empresaId === normalized.empresaId && item.filialId === normalized.filialId && item.entityType === type)
        .filter((item) => !term || item.searchText.includes(term) || item.barcode === term)
        .sort((a, b) => b.updatedAt - a.updatedAt)
        .slice(Math.max(0, Number(offset) || 0), Math.max(0, Number(offset) || 0) + Math.max(1, Math.min(Number(limit) || 100, 1000)))
        .map((item) => ({ ...item.payload, _cachedAt: item.updatedAt }));
    },

    findCatalogByBarcode({ empresaId, filialId, entityType = 'product', barcode }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const code = String(barcode || '').trim();
      if (!code) {
        return null;
      }
      const match = Object.values(state.catalog_cache).find(
        (item) => item.empresaId === normalized.empresaId
          && item.filialId === normalized.filialId
          && item.entityType === String(entityType || 'product')
          && item.barcode === code
      );
      return match ? { ...match.payload, _cachedAt: match.updatedAt } : null;
    },

    clearCatalog({ empresaId, filialId, entityType }) {
      const normalized = normalizeScope({ empresaId, filialId });
      let removed = 0;
      for (const [key, item] of Object.entries(state.catalog_cache)) {
        if (item.empresaId === normalized.empresaId && item.filialId === normalized.filialId && (!entityType || item.entityType === entityType)) {
          delete state.catalog_cache[key];
          removed++;
        }
      }
      flushAtomic();
      return removed;
    },

    enqueueOutbox({ id, empresaId, filialId, operationType, idempotencyKey, endpoint, method = 'POST', payload }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const op = String(operationType || '').trim();
      const idemKey = String(idempotencyKey || '').trim() || crypto.randomUUID();
      if (!op || !endpoint) {
        throw new Error('operationType e endpoint sao obrigatorios para enqueueOutbox');
      }
      const existing = state.sync_outbox.find(
        (item) => item.empresaId === normalized.empresaId && item.filialId === normalized.filialId && item.idempotencyKey === idemKey
      );
      if (existing) {
        return existing;
      }
      const now = Date.now();
      const created = {
        id: String(id || crypto.randomUUID()),
        empresaId: normalized.empresaId,
        filialId: normalized.filialId,
        operationType: op,
        idempotencyKey: idemKey,
        endpoint: String(endpoint),
        method: String(method || 'POST').toUpperCase(),
        payload: payload ?? {},
        status: 'PENDING',
        attempts: 0,
        nextRetryAt: 0,
        lastError: null,
        createdAt: now,
        updatedAt: now
      };
      state.sync_outbox.push(created);
      flushAtomic();
      return created;
    },

    listOutbox({ empresaId, filialId, statuses = null, limit = 100 }) {
      const normalized = normalizeScope({ empresaId, filialId });
      return state.sync_outbox
        .filter((item) => item.empresaId === normalized.empresaId && item.filialId === normalized.filialId)
        .filter((item) => !Array.isArray(statuses) || statuses.length === 0 || statuses.includes(item.status))
        .slice(0, Math.max(1, Math.min(Number(limit) || 100, 500)));
    },

    claimNextOutbox({ empresaId, filialId, now = Date.now() }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const candidate = state.sync_outbox.find(
        (item) => item.empresaId === normalized.empresaId
          && item.filialId === normalized.filialId
          && ['PENDING', 'FAILED'].includes(item.status)
          && item.nextRetryAt <= now
      );
      if (!candidate) {
        return null;
      }
      candidate.status = 'SYNCING';
      candidate.updatedAt = now;
      flushAtomic();
      return { ...candidate };
    },

    markOutboxSynced({ id, empresaId, filialId, httpStatus = 200, message = 'Sincronizado' }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const row = state.sync_outbox.find(
        (item) => item.id === String(id) && item.empresaId === normalized.empresaId && item.filialId === normalized.filialId
      );
      if (!row) {
        return null;
      }
      const now = Date.now();
      row.status = 'SYNCED';
      row.lastError = null;
      row.updatedAt = now;
      state.sync_history.unshift({
        id: state.nextHistoryId++,
        outboxId: row.id,
        empresaId: normalized.empresaId,
        filialId: normalized.filialId,
        operationType: row.operationType,
        idempotencyKey: row.idempotencyKey,
        status: 'SYNCED',
        httpStatus,
        message: String(message || 'Sincronizado'),
        syncedAt: now
      });
      flushAtomic();
      return { ...row };
    },

    markOutboxFailed({ id, empresaId, filialId, status = 'FAILED', error, nextRetryAt = 0, httpStatus = null }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const row = state.sync_outbox.find(
        (item) => item.id === String(id) && item.empresaId === normalized.empresaId && item.filialId === normalized.filialId
      );
      if (!row) {
        return null;
      }
      const now = Date.now();
      row.status = status === 'CONFLICT' ? 'CONFLICT' : 'FAILED';
      row.attempts += 1;
      row.nextRetryAt = Number(nextRetryAt) || 0;
      row.lastError = String(error || 'Falha de sincronizacao');
      row.updatedAt = now;
      state.sync_history.unshift({
        id: state.nextHistoryId++,
        outboxId: row.id,
        empresaId: normalized.empresaId,
        filialId: normalized.filialId,
        operationType: row.operationType,
        idempotencyKey: row.idempotencyKey,
        status: row.status,
        httpStatus,
        message: row.lastError,
        syncedAt: now
      });
      flushAtomic();
      return { ...row };
    },

    listSyncHistory({ empresaId, filialId, limit = 100 }) {
      const normalized = normalizeScope({ empresaId, filialId });
      return state.sync_history
        .filter((item) => item.empresaId === normalized.empresaId && item.filialId === normalized.filialId)
        .slice(0, Math.max(1, Math.min(Number(limit) || 100, 500)));
    },

    pruneSyncedOutbox({ empresaId, filialId, olderThanMs = 7 * 24 * 60 * 60 * 1000 }) {
      const normalized = normalizeScope({ empresaId, filialId });
      const cutoff = Date.now() - Math.max(0, Number(olderThanMs) || 0);
      const before = state.sync_outbox.length;
      state.sync_outbox = state.sync_outbox.filter(
        (item) => !(item.empresaId === normalized.empresaId && item.filialId === normalized.filialId && item.status === 'SYNCED' && item.updatedAt <= cutoff)
      );
      flushAtomic();
      return before - state.sync_outbox.length;
    },

    close() {}
  };
}

function createLocalDb({ dbPath, forceFallback = false } = {}) {
  const targetPath = dbPath || ':memory:';
  if (!forceFallback && sqliteModule?.DatabaseSync) {
    try {
      return createSqliteBackend(targetPath);
    } catch {
      return createJsonWalBackend(targetPath);
    }
  }
  return createJsonWalBackend(targetPath);
}

module.exports = {
  createLocalDb,
  buildScopeKey,
  normalizeScope
};
