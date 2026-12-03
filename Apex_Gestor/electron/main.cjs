const { app, BrowserWindow, dialog, ipcMain, net, protocol, safeStorage, session, shell } = require('electron');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

const { createLocalDb } = require('./local-db.cjs');
const hardwareBridge = require('./hardware-bridge.cjs');
const { createUpdaterManager } = require('./updater.cjs');
const {
  assertSecureStoreKey,
  decryptSecretValue,
  encryptSecretValue,
  isAllowedNavigationUrl,
  registerSecureIpcHandle,
  resolveSafeAssetPath,
  safeOpenExternal,
  verifyIntegrityManifest
} = require('./security.cjs');

const isDev = !app.isPackaged;
let mainWindow = null;
let localDb = null;
let updaterManager = null;

function loadLocalEnv() {
  const candidates = [
    path.join(process.cwd(), '.env.local'),
    path.join(app.getAppPath(), '.env.local')
  ];

  for (const envPath of candidates) {
    if (!fs.existsSync(envPath)) {
      continue;
    }
    const lines = fs.readFileSync(envPath, 'utf8').split(/\r?\n/);
    for (const line of lines) {
      const trimmed = line.trim();
      if (!trimmed || trimmed.startsWith('#') || !trimmed.includes('=')) {
        continue;
      }
      const [key, ...valueParts] = trimmed.split('=');
      if (!process.env[key]) {
        process.env[key] = valueParts.join('=').replace(/^['"]|['"]$/g, '');
      }
    }
  }
}

function readArgValue(name) {
  const direct = process.argv.find((value) => value.startsWith(`${name}=`));
  if (direct) {
    return direct.slice(name.length + 1);
  }
  const index = process.argv.indexOf(name);
  if (index >= 0 && process.argv[index + 1]) {
    return process.argv[index + 1];
  }
  return undefined;
}

function normalizeBaseUrl(value) {
  return String(value || 'http://localhost:8080').trim().replace(/\/$/, '');
}

function configuredApiBaseUrl() {
  return normalizeBaseUrl(
    readArgValue('--api-url')
      || process.env.APEX_API_BASE_URL
      || process.env.ELECTRON_API_URL
      || process.env.API_BASE_URL
  );
}

loadLocalEnv();
process.env.APEX_API_BASE_URL = configuredApiBaseUrl();

protocol.registerSchemesAsPrivileged([
  {
    scheme: 'app',
    privileges: {
      standard: true,
      secure: true,
      supportFetchAPI: true
    }
  }
]);

function distRoot() {
  return path.join(app.getAppPath(), 'dist', 'apex-gestor', 'browser');
}

function getIpcSecurityOptions() {
  return {
    isDev,
    devStartUrl: process.env.ELECTRON_START_URL
  };
}

function secureStorePath() {
  return path.join(app.getPath('userData'), 'secure-store.json');
}

function readSecureStore() {
  const file = secureStorePath();
  if (!fs.existsSync(file)) {
    return {};
  }
  try {
    return JSON.parse(fs.readFileSync(file, 'utf8'));
  } catch {
    return {};
  }
}

function writeSecureStore(store) {
  fs.mkdirSync(path.dirname(secureStorePath()), { recursive: true });
  fs.writeFileSync(secureStorePath(), JSON.stringify(store, null, 2), { encoding: 'utf8', mode: 0o600 });
}

function desktopDeviceInfo() {
  const source = [
    app.getPath('userData'),
    process.platform,
    process.arch,
    process.env.COMPUTERNAME || process.env.HOSTNAME || ''
  ].join('|');

  return {
    platform: process.platform,
    isDesktop: true,
    defaultApiUrl: configuredApiBaseUrl(),
    deviceFingerprint: crypto.createHash('sha256').update(source).digest('hex'),
    deviceLabel: `Apex Desktop ${process.platform} ${process.arch}`
  };
}

function getDb() {
  if (!localDb) {
    localDb = createLocalDb({
      dbPath: path.join(app.getPath('userData'), 'apex-local.sqlite')
    });
  }
  return localDb;
}

function configureIpcHandlers() {
  const handle = (channel, handler) =>
    registerSecureIpcHandle(ipcMain, channel, handler, getIpcSecurityOptions);

  handle('desktop:get-info', () => desktopDeviceInfo());

  handle('secure-store:is-available', () => ({
    available: Boolean(safeStorage.isEncryptionAvailable()),
    isPackaged: app.isPackaged
  }));

  handle('secure-store:get', (_event, key) => {
    assertSecureStoreKey(key);
    return decryptSecretValue(readSecureStore()[key], {
      safeStorage,
      isPackaged: app.isPackaged
    });
  });

  handle('secure-store:set', (_event, key, value) => {
    assertSecureStoreKey(key);
    const store = readSecureStore();
    store[key] = encryptSecretValue(value, {
      safeStorage,
      isPackaged: app.isPackaged
    });
    writeSecureStore(store);
    return true;
  });

  handle('secure-store:remove', (_event, key) => {
    assertSecureStoreKey(key);
    const store = readSecureStore();
    delete store[key];
    writeSecureStore(store);
    return true;
  });

  handle('local-db:status', (_event, scope) => getDb().getStatus(scope));
  handle('local-db:get-draft', (_event, scope) => getDb().getDraft(scope));
  handle('local-db:save-draft', (_event, payload) => getDb().saveDraft(payload));
  handle('local-db:delete-draft', (_event, scope) => getDb().deleteDraft(scope));
  handle('local-db:upsert-catalog', (_event, payload) => getDb().upsertCatalogItems(payload));
  handle('local-db:list-catalog', (_event, query) => getDb().listCatalogItems(query));
  handle('local-db:find-barcode', (_event, query) => getDb().findCatalogByBarcode(query));
  handle('local-db:clear-catalog', (_event, scope) => getDb().clearCatalog(scope));
  handle('local-db:enqueue-outbox', (_event, payload) => getDb().enqueueOutbox(payload));
  handle('local-db:list-outbox', (_event, query) => getDb().listOutbox(query));
  handle('local-db:claim-outbox', (_event, query) => getDb().claimNextOutbox(query));
  handle('local-db:mark-synced', (_event, payload) => getDb().markOutboxSynced(payload));
  handle('local-db:mark-failed', (_event, payload) => getDb().markOutboxFailed(payload));
  handle('local-db:list-history', (_event, query) => getDb().listSyncHistory(query));
  handle('local-db:prune-outbox', (_event, query) => getDb().pruneSyncedOutbox(query));

  handle('hardware:probe', (_event, config) => hardwareBridge.probeHardware(config));
  handle('hardware:print-receipt', (_event, options) => hardwareBridge.printReceipt(options));
  handle('hardware:open-drawer', (_event, options) => hardwareBridge.openCashDrawer(options));
  handle('hardware:read-scale', (_event, options) => hardwareBridge.readScaleWeight(options));
  handle('hardware:parse-barcode', (_event, rawScan, options) => hardwareBridge.parseBarcodePayload(rawScan, options));

  handle('updater:get-status', () => updaterManager.getStatus());
  handle('updater:check', () => updaterManager.checkForUpdates());
  handle('updater:download', () => updaterManager.downloadUpdate());
  handle('updater:install', () => updaterManager.installUpdate());
  handle('updater:rollback-info', () => updaterManager.getRollbackInfo());
}

function configureSecurityHeaders() {
  const csp = [
    "default-src 'self' app:",
    "script-src 'self' app:",
    "style-src 'self' 'unsafe-inline' app:",
    "img-src 'self' data: blob: app:",
    "font-src 'self' data: app:",
    "connect-src 'self' app: http://localhost:* http://127.0.0.1:* ws://localhost:* ws://127.0.0.1:* https:",
    "object-src 'none'",
    "frame-ancestors 'none'",
    "base-uri 'self'",
    "form-action 'self'"
  ].join('; ');

  session.defaultSession.webRequest.onHeadersReceived((details, callback) => {
    const cleanedHeaders = Object.fromEntries(
      Object.entries(details.responseHeaders || {}).filter(
        ([header]) => ![
          'content-security-policy',
          'x-content-type-options',
          'x-frame-options',
          'referrer-policy'
        ].includes(header.toLowerCase())
      )
    );
    callback({
      responseHeaders: {
        ...cleanedHeaders,
        'Content-Security-Policy': [csp],
        'X-Content-Type-Options': ['nosniff'],
        'X-Frame-Options': ['DENY'],
        'Referrer-Policy': ['no-referrer']
      }
    });
  });

  session.defaultSession.setPermissionRequestHandler((_webContents, _permission, callback) => {
    callback(false);
  });
}

async function createWindow() {
  const iconCandidates = [
    path.join(app.getAppPath(), 'public', 'apex-logo-512.png'),
    path.join(distRoot(), 'apex-logo-512.png'),
    path.join(distRoot(), 'favicon.ico')
  ];
  const windowIcon = iconCandidates.find((candidate) => fs.existsSync(candidate));

  const win = new BrowserWindow({
    width: 1360,
    height: 860,
    minWidth: 1040,
    minHeight: 680,
    backgroundColor: '#0b1020',
    title: 'Apex Gestor',
    ...(windowIcon ? { icon: windowIcon } : {}),
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      webSecurity: true,
      allowRunningInsecureContent: false
    }
  });

  mainWindow = win;
  win.on('closed', () => {
    if (mainWindow === win) {
      mainWindow = null;
    }
  });

  win.webContents.setWindowOpenHandler(({ url }) => {
    safeOpenExternal(shell, url, { isPackaged: app.isPackaged });
    return { action: 'deny' };
  });

  win.webContents.on('will-navigate', (event, url) => {
    const allowed = isAllowedNavigationUrl(url, getIpcSecurityOptions());
    if (!allowed) {
      event.preventDefault();
      safeOpenExternal(shell, url, { isPackaged: app.isPackaged });
    }
  });

  if (isDev) {
    await win.loadURL(process.env.ELECTRON_START_URL || 'http://localhost:4200');
    win.webContents.openDevTools({ mode: 'detach' });
  } else {
    await win.loadURL('app://localhost/index.html');
  }
}

app.whenReady().then(async () => {
  try {
    verifyIntegrityManifest(distRoot(), { isPackaged: app.isPackaged });
  } catch (error) {
    console.error('Falha critica na verificacao de integridade:', error);
    if (app.isPackaged) {
      dialog.showErrorBox(
        'Apex Gestor - Erro de Integridade',
        error?.message || 'O pacote da aplicacao falhou na verificacao de integridade.'
      );
      app.exit(1);
      return;
    }
    throw error;
  }

  updaterManager = createUpdaterManager({
    app,
    getMainWindow: () => mainWindow
  });

  configureIpcHandlers();
  configureSecurityHeaders();

  if (!isDev) {
    protocol.handle('app', (request) =>
      net.fetch(pathToFileURL(resolveSafeAssetPath(request.url, distRoot())).toString())
    );
  }

  await createWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      void createWindow();
    }
  });
});

app.on('will-quit', () => {
  if (localDb) {
    localDb.close();
    localDb = null;
  }
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
