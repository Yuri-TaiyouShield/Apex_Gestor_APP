import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createRequire } from 'node:module';
import test from 'node:test';

const require = createRequire(import.meta.url);

const security = require('../electron/security.cjs');
const { createLocalDb } = require('../electron/local-db.cjs');
const hardware = require('../electron/hardware-bridge.cjs');
const updater = require('../electron/updater.cjs');
const { generateIntegrityManifest } = require('./security-manifest.cjs');
const { resolveWindowsSigningConfig } = require('./electron-package.cjs');

test('URL scheme allowlist blocks dangerous schemes and enforces prod HTTPS preference', () => {
  const dangerous = [
    'file:///C:/Windows/System32/cmd.exe',
    'ms-msdt:/id PCWDiagnostic /skip force',
    'smb://attacker.local/share/payload.exe',
    'javascript:alert(1)',
    'data:text/html,<script>alert(1)</script>',
    'vbscript:msgbox(1)',
    'ftp://files.example.com/app.exe',
    'app://localhost/index.html',
    ''
  ];

  for (const url of dangerous) {
    assert.equal(security.isAllowedExternalUrl(url, { isPackaged: false }), false, `Should block ${url}`);
    assert.equal(security.isAllowedExternalUrl(url, { isPackaged: true }), false, `Should block in prod ${url}`);
  }

  assert.equal(security.isAllowedExternalUrl('https://apexgestor.com.br/ajuda', { isPackaged: true }), true);
  assert.equal(security.isAllowedExternalUrl('http://example.com', { isPackaged: false }), true);
  assert.equal(security.isAllowedExternalUrl('http://example.com', { isPackaged: true }), false);
  assert.equal(security.isAllowedExternalUrl('http://127.0.0.1:8080/health', { isPackaged: true }), true);
});

test('Navigation URL validation checks exact origin rather than prefix', () => {
  assert.equal(security.isAllowedNavigationUrl('app://localhost/index.html', { isDev: false }), true);
  assert.equal(security.isAllowedNavigationUrl('app://localhost/pdv?tab=1', { isDev: false }), true);
  assert.equal(security.isAllowedNavigationUrl('app://localhost.evil.com/index.html', { isDev: false }), false);
  assert.equal(security.isAllowedNavigationUrl('app://localhost:9000/index.html', { isDev: false }), false);
  assert.equal(security.isAllowedNavigationUrl('http://localhost:4200/pdv', { isDev: false }), false);
  assert.equal(security.isAllowedNavigationUrl('http://localhost:4200/pdv', { isDev: true }), true);
  assert.equal(security.isAllowedNavigationUrl('http://localhost:4200.evil.com/pdv', { isDev: true }), false);
});

test('Path traversal guard blocks sibling directories and parent escapes', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-sec-path-'));
  const distRoot = path.join(tmpRoot, 'dist');
  const evilRoot = path.join(tmpRoot, 'dist-evil');
  fs.mkdirSync(distRoot, { recursive: true });
  fs.mkdirSync(evilRoot, { recursive: true });
  fs.writeFileSync(path.join(distRoot, 'index.html'), '<html>ok</html>');
  fs.mkdirSync(path.join(distRoot, 'assets'), { recursive: true });
  fs.writeFileSync(path.join(distRoot, 'assets', 'app.js'), 'console.log(1);');
  fs.writeFileSync(path.join(evilRoot, 'secret.js'), 'console.log("evil");');

  try {
    assert.equal(security.isPathInsideRoot(distRoot, path.join(evilRoot, 'secret.js')), false);
    assert.equal(security.isPathInsideRoot(distRoot, path.join(distRoot, '..', 'dist-evil', 'secret.js')), false);
    assert.equal(security.isPathInsideRoot(distRoot, path.join(distRoot, 'assets', 'app.js')), true);

    const safeIndex = path.join(distRoot, 'index.html');
    assert.equal(
      security.resolveSafeAssetPath('app://localhost/%2e%2e/dist-evil/secret.js', distRoot),
      safeIndex
    );
    assert.equal(
      security.resolveSafeAssetPath('app://localhost/../dist-evil/secret.js', distRoot),
      safeIndex
    );
    assert.equal(
      security.resolveSafeAssetPath('app://localhost/assets/app.js', distRoot),
      path.join(distRoot, 'assets', 'app.js')
    );
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('Integrity verification fails closed when manifest is missing, corrupt, or tampered', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-sec-manifest-'));
  fs.writeFileSync(path.join(tmpRoot, 'index.html'), '<html>v1</html>');
  fs.writeFileSync(path.join(tmpRoot, 'main.js'), 'window.x=1;');

  try {
    assert.throws(
      () => security.verifyIntegrityManifest(tmpRoot, { isPackaged: true }),
      /ausente/i
    );

    fs.writeFileSync(path.join(tmpRoot, 'integrity-manifest.json'), '{not-valid-json');
    assert.throws(
      () => security.verifyIntegrityManifest(tmpRoot, { isPackaged: true }),
      /corrompido/i
    );

    const { fileCount } = generateIntegrityManifest(tmpRoot);
    assert.equal(fileCount, 2);
    const verified = security.verifyIntegrityManifest(tmpRoot, { isPackaged: true });
    assert.equal(verified.verified, true);
    assert.equal(verified.fileCount, 2);

    fs.writeFileSync(path.join(tmpRoot, 'main.js'), 'window.x=2;');
    assert.throws(
      () => security.verifyIntegrityManifest(tmpRoot, { isPackaged: true }),
      /main\.js/
    );
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('safeStorage refuses plaintext fallback in packaged production builds', () => {
  const unavailableSafeStorage = {
    isEncryptionAvailable: () => false
  };

  assert.throws(
    () => security.encryptSecretValue('jwt-token', { safeStorage: unavailableSafeStorage, isPackaged: true }),
    /SECURE_STORAGE_UNAVAILABLE/
  );
  assert.throws(
    () => security.decryptSecretValue({ encrypted: false, value: Buffer.from('x').toString('base64') }, { safeStorage: unavailableSafeStorage, isPackaged: true }),
    /SECURE_STORAGE_INSECURE_ENTRY/
  );

  const devEntry = security.encryptSecretValue('dev-token', { safeStorage: unavailableSafeStorage, isPackaged: false });
  assert.equal(devEntry.encrypted, false);
  assert.equal(
    security.decryptSecretValue(devEntry, { safeStorage: unavailableSafeStorage, isPackaged: false }),
    'dev-token'
  );

  const mockSafeStorage = {
    isEncryptionAvailable: () => true,
    encryptString: (s) => Buffer.from(`enc:${s}`, 'utf8'),
    decryptString: (b) => b.toString('utf8').replace(/^enc:/, '')
  };
  const prodEntry = security.encryptSecretValue('prod-secret', { safeStorage: mockSafeStorage, isPackaged: true });
  assert.equal(prodEntry.encrypted, true);
  assert.equal(
    security.decryptSecretValue(prodEntry, { safeStorage: mockSafeStorage, isPackaged: true }),
    'prod-secret'
  );
});

test('IPC origin validation blocks foreign or missing senderFrame origins', async () => {
  const handlers = new Map();
  const mockIpcMain = {
    handle: (channel, fn) => handlers.set(channel, fn)
  };

  security.registerSecureIpcHandle(
    mockIpcMain,
    'secure-store:get',
    (_event, key) => `ok:${key}`,
    () => ({ isDev: false })
  );

  const fn = handlers.get('secure-store:get');
  assert.equal(fn({ senderFrame: { url: 'app://localhost/index.html' } }, 'apex.refreshToken'), 'ok:apex.refreshToken');

  assert.throws(() => fn({ senderFrame: null }, 'apex.refreshToken'), /IPC origin rejected/);
  assert.throws(() => fn({ senderFrame: { url: 'https://evil.com/steal.html' } }, 'apex.refreshToken'), /IPC origin rejected/);
  assert.throws(() => fn({ senderFrame: { url: 'file:///C:/temp/exploit.html' } }, 'apex.refreshToken'), /IPC origin rejected/);
  assert.throws(() => fn({ senderFrame: { url: 'app://localhost.evil.com/index.html' } }, 'apex.refreshToken'), /IPC origin rejected/);
});

test('local-db.cjs persists drafts, catalog, outbox, and history isolated by empresaId + filialId', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-localdb-'));
  const dbPath = path.join(tmpDir, 'apex-test.sqlite');

  for (const forceFallback of [false, true]) {
    const db = createLocalDb({
      dbPath: forceFallback ? `${dbPath}.fallback` : dbPath,
      forceFallback
    });

    try {
      db.saveDraft({
        empresaId: 1,
        filialId: 2,
        userLogin: 'caixa1',
        draft: { items: [{ produtoId: 10, quantidade: 2 }], total: 35.5 }
      });
      db.saveDraft({
        empresaId: 1,
        filialId: 3,
        userLogin: 'caixa1',
        draft: { items: [{ produtoId: 99, quantidade: 1 }], total: 10 }
      });

      const draftF2 = db.getDraft({ empresaId: 1, filialId: 2, userLogin: 'caixa1' });
      const draftF3 = db.getDraft({ empresaId: 1, filialId: 3, userLogin: 'caixa1' });
      assert.equal(draftF2.draft.total, 35.5);
      assert.equal(draftF3.draft.total, 10);

      const upserted = db.upsertCatalogItems({
        empresaId: 1,
        filialId: 2,
        entityType: 'product',
        items: [
          { id: 101, nome: 'Cafe Torrado 500g', codigoBarras: '7891000100103', preco: 18.9 },
          { id: 102, nome: 'Acucar Cristal 1kg', codigoBarras: '7891000200209', preco: 5.5 }
        ]
      });
      assert.equal(upserted, 2);

      assert.equal(db.findCatalogByBarcode({ empresaId: 1, filialId: 2, barcode: '7891000100103' }).id, 101);
      assert.equal(db.findCatalogByBarcode({ empresaId: 1, filialId: 3, barcode: '7891000100103' }), null);
      assert.equal(db.listCatalogItems({ empresaId: 1, filialId: 2, search: 'cafe' }).length, 1);

      const first = db.enqueueOutbox({
        empresaId: 1,
        filialId: 2,
        operationType: 'PDV_SALE',
        idempotencyKey: 'idem-001',
        endpoint: '/api/pdv/vendas',
        method: 'POST',
        payload: { total: 35.5 }
      });
      const dup = db.enqueueOutbox({
        empresaId: 1,
        filialId: 2,
        operationType: 'PDV_SALE',
        idempotencyKey: 'idem-001',
        endpoint: '/api/pdv/vendas',
        method: 'POST',
        payload: { total: 35.5 }
      });
      assert.equal(dup.id, first.id);

      const claimed = db.claimNextOutbox({ empresaId: 1, filialId: 2 });
      assert.equal(claimed.status, 'SYNCING');
      assert.equal(db.claimNextOutbox({ empresaId: 1, filialId: 3 }), null);

      const failed = db.markOutboxFailed({
        id: claimed.id,
        empresaId: 1,
        filialId: 2,
        error: 'Timeout API',
        nextRetryAt: 0,
        httpStatus: 504
      });
      assert.equal(failed.status, 'FAILED');
      assert.equal(failed.attempts, 1);

      const reclaimed = db.claimNextOutbox({ empresaId: 1, filialId: 2 });
      assert.equal(reclaimed.id, claimed.id);

      const synced = db.markOutboxSynced({
        id: reclaimed.id,
        empresaId: 1,
        filialId: 2,
        httpStatus: 201,
        message: 'Venda registrada'
      });
      assert.equal(synced.status, 'SYNCED');
      assert.equal(db.listSyncHistory({ empresaId: 1, filialId: 2 }).length, 2);
      assert.equal(db.getStatus({ empresaId: 1, filialId: 2 }).counts.pendingOutbox, 0);
    } finally {
      db.close();
    }
  }

  fs.rmSync(tmpDir, { recursive: true, force: true });
});

test('hardware-bridge.cjs generates ESC/POS buffers, drawer kick, and parses scale/barcode frames', async () => {
  const kick = hardware.buildCashDrawerKickBuffer();
  assert.equal(kick.toString('hex'), '1b700019fa');

  const receipt = hardware.buildEscPosReceiptBuffer({
    header: {
      companyName: 'Apex Mercado Ltda',
      cnpj: '12.345.678/0001-99',
      title: 'CUPOM NAO FISCAL',
      documentNumber: 'V-0001',
      sellerName: 'Ana'
    },
    clientName: 'Cliente Teste',
    items: [{ name: 'Pao Frances', quantity: 0.5, unit: 'KG', unitPrice: 14.0, total: 7.0 }],
    total: 7.0,
    payments: [{ method: 'PIX', amount: 7.0 }],
    qrCodeData: 'https://apexgestor.local/cupom/1',
    openDrawer: true
  });
  assert.equal(receipt.buffer[0], 0x1b);
  assert.equal(receipt.buffer[1], 0x40);
  assert.ok(receipt.buffer.includes(Buffer.from([0x1d, 0x28, 0x6b])));
  assert.ok(receipt.buffer.includes(Buffer.from([0x1d, 0x56, 0x42, 0x00])));
  assert.ok(receipt.buffer.includes(kick));
  assert.match(receipt.previewText, /Apex Mercado Ltda/);
  assert.match(receipt.previewText, /0,500 KG/);
  assert.match(receipt.previewText, /\[QR: https:\/\/apexgestor\.local\/cupom\/1\]/);

  const toledo = hardware.parseScaleFrame('\x0201250\r', 'toledo');
  assert.equal(toledo.ok, true);
  assert.equal(toledo.weightKg, 1.25);
  assert.equal(toledo.weightGrams, 1250);

  const filizola = hardware.parseScaleFrame('\x02P002.450\x03', 'filizola');
  assert.equal(filizola.ok, true);
  assert.equal(filizola.weightKg, 2.45);

  const urano = hardware.parseScaleFrame('\x02*003,750\x03', 'urano');
  assert.equal(urano.ok, true);
  assert.equal(urano.weightKg, 3.75);

  const unstable = hardware.parseScaleFrame('\x02IIIII\r');
  assert.equal(unstable.ok, false);
  assert.equal(unstable.error, 'UNSTABLE_OR_OVERLOAD');

  const scaleBarcode = hardware.parseBarcodePayload('2012300012506', { scaleCodeLength: 4, scaleMode: 'weight' });
  assert.equal(scaleBarcode.ok, true);
  assert.equal(scaleBarcode.isScaleLabel, true);
  assert.equal(scaleBarcode.productCode, '0123');
  assert.equal(scaleBarcode.weightKg, 1.25);

  const scaleBarcode6 = hardware.parseBarcodePayload('2000123012505', { scaleCodeLength: 6, scaleMode: 'weight' });
  assert.equal(scaleBarcode6.ok, true);
  assert.equal(scaleBarcode6.productCode, '000123');
  assert.equal(scaleBarcode6.weightKg, 1.25);

  const simPrint = await hardware.printReceipt({ transport: 'simulation', receipt: { rawText: 'Teste PDV', total: 10 } });
  assert.equal(simPrint.ok, true);
  assert.equal(simPrint.mode, 'simulation');

  const simScale = await hardware.readScaleWeight({ transport: 'simulation', simulatedWeightKg: 2.345 });
  assert.equal(simScale.ok, true);
  assert.equal(simScale.weightKg, 2.345);
});

test('updater.cjs disables cleanly in dev and verifies HTTPS feed & SHA-512 integrity', () => {
  const devUpdater = updater.createUpdaterManager({ app: { isPackaged: false, getVersion: () => '3.1.0' }, env: {} });
  assert.equal(devUpdater.getStatus().enabled, false);
  assert.equal(devUpdater.getStatus().reason, 'disabled-in-dev');

  assert.equal(updater.validateFeedUrl('http://updates.apex.com.br'), null);
  assert.equal(updater.validateFeedUrl('https://updates.apex.com.br/desktop/'), 'https://updates.apex.com.br/desktop');

  assert.equal(updater.verifyUpdateIntegrity({ files: [] }).valid, false);
  assert.equal(updater.verifyUpdateIntegrity({ files: [{ sha512: 'short' }] }).valid, false);
  assert.equal(
    updater.verifyUpdateIntegrity({ files: [{ sha512: 'a'.repeat(88) }] }).valid,
    true
  );
});

test('electron-package.cjs gates Windows Authenticode signing strictly by env certificate', () => {
  const unsigned = resolveWindowsSigningConfig({});
  assert.equal(unsigned.enabled, false);
  assert.equal(unsigned.config.signAndEditExecutable, false);

  const signed = resolveWindowsSigningConfig({ WIN_CSC_LINK: 'C:\\certs\\apex.pfx' });
  assert.equal(signed.enabled, true);
  assert.equal(signed.config.signAndEditExecutable, true);
  assert.deepEqual(signed.config.signingHashAlgorithms, ['sha256']);
});

test('buildElectronCsp allows validated LAN HTTP/HTTPS --api-url origins in connect-src and img-src without weakening CSP', () => {
  const lanCsp = security.buildElectronCsp('http://192.168.1.50:8080/api/v1');
  assert.match(lanCsp, /connect-src [^;]*http:\/\/192\.168\.1\.50:8080/);
  assert.match(lanCsp, /img-src [^;]*http:\/\/192\.168\.1\.50:8080/);
  assert.match(lanCsp, /default-src 'self' app:/);
  assert.match(lanCsp, /script-src 'self' app:/);
  assert.match(lanCsp, /object-src 'none'/);
  assert.match(lanCsp, /frame-ancestors 'none'/);

  const httpsCsp = security.buildElectronCsp('https://loja.apexgestor.com.br:8443/');
  assert.match(httpsCsp, /connect-src [^;]*https:\/\/loja\.apexgestor\.com\.br:8443/);
  assert.match(httpsCsp, /img-src [^;]*https:\/\/loja\.apexgestor\.com\.br:8443/);

  const baselineCsp = security.buildElectronCsp(null);
  for (const dangerous of [
    'javascript:alert(1)',
    'file:///C:/Windows/System32',
    'ftp://192.168.1.50:21',
    'http://user:pass@192.168.1.50:8080',
    "http://192.168.1.50:8080; script-src 'unsafe-eval'",
    'not-a-valid-url',
    ''
  ]) {
    assert.equal(security.resolveCspApiOrigin(dangerous), null, `Should reject ${dangerous}`);
    assert.equal(security.buildElectronCsp(dangerous), baselineCsp);
  }
});
