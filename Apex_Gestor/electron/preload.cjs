const { contextBridge, ipcRenderer } = require('electron');

const defaultApiUrl = String(
  process.env.APEX_API_BASE_URL
    || process.env.ELECTRON_API_URL
    || process.env.API_BASE_URL
    || 'http://localhost:8080'
).trim().replace(/\/$/, '');

contextBridge.exposeInMainWorld('apexDesktop', {
  platform: process.platform,
  isDesktop: true,
  defaultApiUrl,
  getDeviceInfo: () => ipcRenderer.invoke('desktop:get-info'),
  secureStorage: {
    isAvailable: () => ipcRenderer.invoke('secure-store:is-available'),
    getItem: (key) => ipcRenderer.invoke('secure-store:get', key),
    setItem: (key, value) => ipcRenderer.invoke('secure-store:set', key, value),
    removeItem: (key) => ipcRenderer.invoke('secure-store:remove', key)
  },
  localDb: {
    status: (scope) => ipcRenderer.invoke('local-db:status', scope),
    getDraft: (scope) => ipcRenderer.invoke('local-db:get-draft', scope),
    saveDraft: (payload) => ipcRenderer.invoke('local-db:save-draft', payload),
    deleteDraft: (scope) => ipcRenderer.invoke('local-db:delete-draft', scope),
    upsertCatalog: (payload) => ipcRenderer.invoke('local-db:upsert-catalog', payload),
    listCatalog: (query) => ipcRenderer.invoke('local-db:list-catalog', query),
    findByBarcode: (query) => ipcRenderer.invoke('local-db:find-barcode', query),
    clearCatalog: (scope) => ipcRenderer.invoke('local-db:clear-catalog', scope),
    enqueueOutbox: (payload) => ipcRenderer.invoke('local-db:enqueue-outbox', payload),
    listOutbox: (query) => ipcRenderer.invoke('local-db:list-outbox', query),
    claimOutbox: (query) => ipcRenderer.invoke('local-db:claim-outbox', query),
    markSynced: (payload) => ipcRenderer.invoke('local-db:mark-synced', payload),
    markFailed: (payload) => ipcRenderer.invoke('local-db:mark-failed', payload),
    listHistory: (query) => ipcRenderer.invoke('local-db:list-history', query),
    pruneOutbox: (query) => ipcRenderer.invoke('local-db:prune-outbox', query)
  },
  hardware: {
    probe: (config) => ipcRenderer.invoke('hardware:probe', config),
    printReceipt: (options) => ipcRenderer.invoke('hardware:print-receipt', options),
    openCashDrawer: (options) => ipcRenderer.invoke('hardware:open-drawer', options),
    readScaleWeight: (options) => ipcRenderer.invoke('hardware:read-scale', options),
    parseBarcode: (rawScan, options) => ipcRenderer.invoke('hardware:parse-barcode', rawScan, options)
  },
  updater: {
    getStatus: () => ipcRenderer.invoke('updater:get-status'),
    checkForUpdates: () => ipcRenderer.invoke('updater:check'),
    downloadUpdate: () => ipcRenderer.invoke('updater:download'),
    installUpdate: () => ipcRenderer.invoke('updater:install'),
    getRollbackInfo: () => ipcRenderer.invoke('updater:rollback-info'),
    onEvent: (listener) => {
      if (typeof listener !== 'function') {
        return () => {};
      }
      const wrapped = (_event, payload) => listener(payload);
      ipcRenderer.on('updater:event', wrapped);
      return () => ipcRenderer.removeListener('updater:event', wrapped);
    }
  }
});
