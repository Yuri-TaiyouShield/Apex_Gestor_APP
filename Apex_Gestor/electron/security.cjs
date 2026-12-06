const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const PROD_ORIGIN = 'app://localhost';
const DEFAULT_DEV_ORIGINS = ['http://localhost:4200', 'http://127.0.0.1:4200'];
const SECURE_STORE_KEY_PATTERN = /^apex\.[a-zA-Z0-9._-]{1,64}$/;
const BASE_CSP_DIRECTIVES = [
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
];

function isLoopbackHostname(hostname) {
  const normalized = String(hostname || '').toLowerCase();
  return normalized === 'localhost' || normalized === '127.0.0.1' || normalized === '[::1]';
}

function getCanonicalOrigin(rawUrl) {
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) {
    return null;
  }
  let parsed;
  try {
    parsed = new URL(rawUrl);
  } catch {
    return null;
  }

  if (parsed.protocol === 'app:') {
    if (!parsed.host) {
      return null;
    }
    return `app://${parsed.host.toLowerCase()}`;
  }

  if (parsed.protocol === 'http:' || parsed.protocol === 'https:') {
    return parsed.origin.toLowerCase();
  }

  return null;
}

function isAllowedExternalUrl(rawUrl, options = {}) {
  const { isPackaged = false, allowHttpInProd = false } = options;
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) {
    return false;
  }

  let parsed;
  try {
    parsed = new URL(rawUrl);
  } catch {
    return false;
  }

  if (parsed.protocol === 'https:') {
    return Boolean(parsed.hostname);
  }

  if (parsed.protocol === 'http:') {
    if (!parsed.hostname) {
      return false;
    }
    if (!isPackaged || allowHttpInProd) {
      return true;
    }
    return isLoopbackHostname(parsed.hostname);
  }

  return false;
}

function safeOpenExternal(shell, rawUrl, options = {}) {
  if (!isAllowedExternalUrl(rawUrl, options)) {
    return false;
  }
  const normalizedUrl = new URL(rawUrl).toString();
  void shell.openExternal(normalizedUrl);
  return true;
}

function isAllowedNavigationUrl(rawUrl, options = {}) {
  const { isDev = false, devStartUrl } = options;
  const origin = getCanonicalOrigin(rawUrl);
  if (!origin) {
    return false;
  }

  if (!isDev) {
    return origin === PROD_ORIGIN;
  }

  const allowedOrigins = new Set(DEFAULT_DEV_ORIGINS);
  if (devStartUrl) {
    const startOrigin = getCanonicalOrigin(devStartUrl);
    if (startOrigin) {
      allowedOrigins.add(startOrigin);
    }
  }
  allowedOrigins.add(PROD_ORIGIN);

  return allowedOrigins.has(origin);
}

function isPathInsideRoot(rootDir, targetPath, { allowEqual = false } = {}) {
  const resolvedRoot = path.resolve(rootDir);
  const resolvedTarget = path.resolve(targetPath);
  const rel = path.relative(resolvedRoot, resolvedTarget);
  if (!rel) {
    return allowEqual;
  }
  return !rel.startsWith('..') && !path.isAbsolute(rel);
}

function resolveSafeAssetPath(requestUrl, distRoot, fsImpl = fs) {
  const resolvedRoot = path.resolve(distRoot);
  const fallback = path.join(resolvedRoot, 'index.html');

  let parsed;
  try {
    parsed = new URL(requestUrl);
  } catch {
    return fallback;
  }

  if (getCanonicalOrigin(parsed.toString()) !== PROD_ORIGIN) {
    return fallback;
  }

  let decodedPath;
  try {
    decodedPath = decodeURIComponent(parsed.pathname === '/' ? '/index.html' : parsed.pathname);
  } catch {
    return fallback;
  }

  const relativePath = decodedPath.replace(/^[/\\]+/, '');
  if (!relativePath) {
    return fallback;
  }

  const candidate = path.resolve(resolvedRoot, relativePath);
  if (!isPathInsideRoot(resolvedRoot, candidate)) {
    return fallback;
  }

  try {
    if (fsImpl.existsSync(candidate) && fsImpl.statSync(candidate).isFile()) {
      return candidate;
    }
  } catch {
    return fallback;
  }

  return fallback;
}

function validateIpcSender(event, options = {}) {
  const senderUrl = event?.senderFrame?.url;
  if (typeof senderUrl !== 'string' || !senderUrl) {
    throw new Error('IPC origin rejected: missing senderFrame URL.');
  }

  if (!isAllowedNavigationUrl(senderUrl, options)) {
    throw new Error(`IPC origin rejected: ${senderUrl}`);
  }

  return true;
}

function registerSecureIpcHandle(ipcMain, channel, handler, getOptions) {
  ipcMain.handle(channel, (event, ...args) => {
    const options = typeof getOptions === 'function' ? getOptions() : (getOptions || {});
    validateIpcSender(event, options);
    return handler(event, ...args);
  });
}

function verifyIntegrityManifest(distRoot, options = {}) {
  const { isPackaged = false, force = false, fsImpl = fs } = options;
  if (!isPackaged && !force) {
    return { verified: true, skipped: true, fileCount: 0 };
  }

  const resolvedRoot = path.resolve(distRoot);
  const candidates = ['integrity-manifest.json', 'security-manifest.json'];
  const manifestPath = candidates
    .map((name) => path.join(resolvedRoot, name))
    .find((candidate) => fsImpl.existsSync(candidate));

  if (!manifestPath) {
    throw new Error('Falha de integridade: manifesto de integridade ausente em build empacotado.');
  }

  let manifest;
  try {
    manifest = JSON.parse(fsImpl.readFileSync(manifestPath, 'utf8'));
  } catch {
    throw new Error('Falha de integridade: manifesto de integridade corrompido.');
  }

  const files = manifest && typeof manifest === 'object' ? manifest.files : null;
  if (!files || typeof files !== 'object' || Array.isArray(files) || Object.keys(files).length === 0) {
    throw new Error('Falha de integridade: manifesto de integridade invalido ou vazio.');
  }

  let fileCount = 0;
  for (const [relativePath, expectedHash] of Object.entries(files)) {
    if (typeof expectedHash !== 'string' || !/^[a-f0-9]{64}$/i.test(expectedHash)) {
      throw new Error(`Falha de integridade: hash invalido para ${relativePath}`);
    }
    const cleanRel = String(relativePath).replace(/^[/\\]+/, '');
    const absolutePath = path.resolve(resolvedRoot, cleanRel);
    if (!isPathInsideRoot(resolvedRoot, absolutePath) || !fsImpl.existsSync(absolutePath)) {
      throw new Error(`Falha de integridade: ${relativePath}`);
    }
    const actualHash = crypto.createHash('sha256').update(fsImpl.readFileSync(absolutePath)).digest('hex');
    if (actualHash.toLowerCase() !== expectedHash.toLowerCase()) {
      throw new Error(`Falha de integridade: ${relativePath}`);
    }
    fileCount++;
  }

  return { verified: true, skipped: false, fileCount };
}

function assertSecureStoreKey(key) {
  if (typeof key !== 'string' || !SECURE_STORE_KEY_PATTERN.test(key)) {
    throw new Error('Chave de armazenamento invalida');
  }
}

function encryptSecretValue(value, { safeStorage, isPackaged }) {
  const plaintext = String(value ?? '');
  if (safeStorage?.isEncryptionAvailable?.()) {
    return {
      encrypted: true,
      value: safeStorage.encryptString(plaintext).toString('base64')
    };
  }

  if (isPackaged) {
    throw new Error('SECURE_STORAGE_UNAVAILABLE: Keyring do sistema operacional obrigatorio em producao.');
  }

  return {
    encrypted: false,
    value: Buffer.from(plaintext, 'utf8').toString('base64')
  };
}

function decryptSecretValue(entry, { safeStorage, isPackaged }) {
  if (!entry) {
    return null;
  }

  if (entry.encrypted) {
    if (!safeStorage?.isEncryptionAvailable?.()) {
      throw new Error('SECURE_STORAGE_UNAVAILABLE: Keyring do sistema operacional indisponivel.');
    }
    const bytes = Buffer.from(entry.value, 'base64');
    return safeStorage.decryptString(bytes);
  }

  if (isPackaged) {
    throw new Error('SECURE_STORAGE_INSECURE_ENTRY: Entrada sem criptografia recusada em producao.');
  }

  return Buffer.from(entry.value, 'base64').toString('utf8');
}

function resolveCspApiOrigin(rawApiBaseUrl) {
  if (typeof rawApiBaseUrl !== 'string' || !rawApiBaseUrl.trim()) {
    return null;
  }

  let parsed;
  try {
    parsed = new URL(rawApiBaseUrl.trim());
  } catch {
    return null;
  }

  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    return null;
  }

  if (!parsed.hostname || parsed.username || parsed.password) {
    return null;
  }

  const origin = parsed.origin.toLowerCase();
  if (!/^https?:\/\/[^\s;'"]+$/.test(origin)) {
    return null;
  }

  return origin;
}

function buildElectronCsp(rawApiBaseUrl) {
  const apiOrigin = resolveCspApiOrigin(rawApiBaseUrl);
  return BASE_CSP_DIRECTIVES.map((directive) => {
    if (!apiOrigin) {
      return directive;
    }
    if (directive.startsWith('img-src ') || directive.startsWith('connect-src ')) {
      const parts = directive.split(' ');
      if (!parts.includes(apiOrigin)) {
        parts.push(apiOrigin);
      }
      return parts.join(' ');
    }
    return directive;
  }).join('; ');
}

module.exports = {
  PROD_ORIGIN,
  DEFAULT_DEV_ORIGINS,
  getCanonicalOrigin,
  isAllowedExternalUrl,
  safeOpenExternal,
  isAllowedNavigationUrl,
  isPathInsideRoot,
  resolveSafeAssetPath,
  validateIpcSender,
  registerSecureIpcHandle,
  verifyIntegrityManifest,
  assertSecureStoreKey,
  encryptSecretValue,
  decryptSecretValue,
  resolveCspApiOrigin,
  buildElectronCsp
};
