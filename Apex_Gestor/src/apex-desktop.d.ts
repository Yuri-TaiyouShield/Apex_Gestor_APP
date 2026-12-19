export {};

export interface ApexDesktopScope {
  empresaId: number;
  filialId: number;
  userLogin?: string;
}

export interface ApexDesktopDraftRecord<T = Record<string, unknown>> {
  scopeKey: string;
  updatedAt: number;
  draft: T;
}

export interface ApexDesktopOutboxItem<T = Record<string, unknown>> {
  id: string;
  empresaId: number;
  filialId: number;
  operationType: string;
  idempotencyKey: string;
  endpoint: string;
  method: string;
  payload: T;
  status: 'PENDING' | 'SYNCING' | 'SYNCED' | 'CONFLICT' | 'FAILED';
  attempts: number;
  nextRetryAt: number;
  lastError: string | null;
  createdAt: number;
  updatedAt: number;
}

export interface ApexDesktopSyncHistoryItem {
  id: number;
  outboxId: string;
  empresaId: number;
  filialId: number;
  operationType: string;
  idempotencyKey: string;
  status: string;
  httpStatus: number | null;
  message: string | null;
  syncedAt: number;
}

export interface ApexHardwarePrintOptions {
  transport?: 'simulation' | 'tcp' | 'serial';
  host?: string;
  port?: number;
  devicePath?: string;
  timeoutMs?: number;
  receipt?: Record<string, unknown>;
}

export interface ApexHardwareScaleResult {
  mode: 'simulation' | 'tcp';
  ok: boolean;
  protocol: string;
  weightKg: number;
  weightGrams: number;
  stable: boolean;
  unit: 'kg';
  raw: string;
  error?: string;
  timestamp: number;
}

export interface ApexHardwareBarcodeResult {
  ok: boolean;
  format?: 'EAN13_SCALE' | 'EAN13' | 'EAN8' | 'CODE128';
  validCheckDigit?: boolean;
  isScaleLabel?: boolean;
  productCode?: string;
  weightKg?: number | null;
  totalPrice?: number | null;
  raw: string;
  error?: string;
}

export interface ApexUpdaterStatus {
  enabled: boolean;
  reason: string;
  state: 'disabled' | 'idle' | 'checking' | 'available' | 'up-to-date' | 'downloading' | 'downloaded' | 'error';
  currentVersion: string;
  availableVersion: string | null;
  downloadedVersion: string | null;
  previousVersion: string | null;
  progressPercent: number;
  feedUrl: string | null;
  lastError: string | null;
}

declare global {
  interface Window {
    apexDesktop?: {
      defaultApiUrl?: string;
      isDesktop?: boolean;
      platform?: string;
      getDeviceInfo?: () => Promise<{
        defaultApiUrl: string;
        deviceFingerprint: string;
        deviceLabel: string;
        isDesktop: boolean;
        platform: string;
      }>;
      secureStorage?: {
        isAvailable?: () => Promise<{ available: boolean; isPackaged: boolean }>;
        getItem: (key: string) => Promise<string | null>;
        setItem: (key: string, value: string) => Promise<boolean>;
        removeItem: (key: string) => Promise<boolean>;
      };
      localDb?: {
        status: (scope?: Partial<ApexDesktopScope>) => Promise<{
          engine: 'sqlite' | 'json-wal';
          dbPath: string;
          schemaVersion: number;
          counts: { drafts: number; catalogItems: number; pendingOutbox: number; history: number };
        }>;
        getDraft: <T = Record<string, unknown>>(scope: ApexDesktopScope) => Promise<ApexDesktopDraftRecord<T> | null>;
        saveDraft: <T = Record<string, unknown>>(payload: ApexDesktopScope & { draft: T }) => Promise<ApexDesktopDraftRecord<T>>;
        deleteDraft: (scope: ApexDesktopScope) => Promise<boolean>;
        upsertCatalog: (payload: { empresaId: number; filialId: number; entityType?: string; items: Record<string, unknown>[] }) => Promise<number>;
        listCatalog: <T = Record<string, unknown>>(query: { empresaId: number; filialId: number; entityType?: string; search?: string; limit?: number; offset?: number }) => Promise<T[]>;
        findByBarcode: <T = Record<string, unknown>>(query: { empresaId: number; filialId: number; entityType?: string; barcode: string }) => Promise<T | null>;
        clearCatalog: (scope: { empresaId: number; filialId: number; entityType?: string }) => Promise<number>;
        enqueueOutbox: <T = Record<string, unknown>>(payload: {
          id?: string;
          empresaId: number;
          filialId: number;
          operationType: string;
          idempotencyKey?: string;
          endpoint: string;
          method?: string;
          payload: T;
        }) => Promise<ApexDesktopOutboxItem<T>>;
        listOutbox: <T = Record<string, unknown>>(query: { empresaId: number; filialId: number; statuses?: string[]; limit?: number }) => Promise<ApexDesktopOutboxItem<T>[]>;
        claimOutbox: <T = Record<string, unknown>>(query: { empresaId: number; filialId: number; now?: number }) => Promise<ApexDesktopOutboxItem<T> | null>;
        markSynced: (payload: { id: string; empresaId: number; filialId: number; httpStatus?: number; message?: string }) => Promise<ApexDesktopOutboxItem | null>;
        markFailed: (payload: { id: string; empresaId: number; filialId: number; status?: 'FAILED' | 'CONFLICT'; error: string; nextRetryAt?: number; httpStatus?: number | null }) => Promise<ApexDesktopOutboxItem | null>;
        listHistory: (query: { empresaId: number; filialId: number; limit?: number }) => Promise<ApexDesktopSyncHistoryItem[]>;
        pruneOutbox: (query: { empresaId: number; filialId: number; olderThanMs?: number }) => Promise<number>;
      };
      hardware?: {
        probe: (config?: { printerHost?: string; printerPort?: number; scaleHost?: string; scalePort?: number }) => Promise<{
          checkedAt: number;
          checks: Record<string, { status: string; reachable: boolean; detail: string }>;
        }>;
        printReceipt: (options?: ApexHardwarePrintOptions) => Promise<{
          ok: boolean;
          mode: 'simulation' | 'tcp' | 'serial';
          bytesWritten: number;
          previewText: string;
          rawBase64: string;
          timestamp: number;
        }>;
        openCashDrawer: (options?: Omit<ApexHardwarePrintOptions, 'receipt'> & { pin?: number }) => Promise<{
          ok: boolean;
          mode: 'simulation' | 'tcp' | 'serial';
          commandHex: string;
          timestamp: number;
        }>;
        readScaleWeight: (options?: {
          transport?: 'simulation' | 'tcp';
          host?: string;
          port?: number;
          protocol?: 'auto' | 'toledo' | 'filizola' | 'urano';
          simulatedWeightKg?: number;
          simulatedRawFrame?: string;
          timeoutMs?: number;
        }) => Promise<ApexHardwareScaleResult>;
        parseBarcode: (rawScan: string, options?: { scaleCodeLength?: number; scaleMode?: 'weight' | 'price' }) => Promise<ApexHardwareBarcodeResult>;
      };
      updater?: {
        getStatus: () => Promise<ApexUpdaterStatus>;
        checkForUpdates: () => Promise<ApexUpdaterStatus & { checked: boolean }>;
        downloadUpdate: () => Promise<ApexUpdaterStatus & { downloading: boolean }>;
        installUpdate: () => Promise<{ ok: boolean; reason?: string }>;
        getRollbackInfo: () => Promise<{
          currentVersion: string;
          previousVersion: string | null;
          canRollbackManual: boolean;
          feedUrl: string | null;
        }>;
        onEvent: (listener: (payload: { event: string; status: ApexUpdaterStatus }) => void) => () => void;
      };
    };
  }
}
