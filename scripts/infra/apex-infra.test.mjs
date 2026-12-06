import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

import http from 'node:http';
import net from 'node:net';

import { createLogger } from './logger.mjs';
import { decodeOutputBuffer, runProcess, spawnDetachedProcess } from './process-runner.mjs';
import { createLockManager } from './lock-manager.mjs';
import { canTransition, loadExecutionState, transitionPhaseState, writeJsonAtomic } from './execution-state.mjs';
import { createDockerRuntime, computeEqualJitterDelayMs, DOCKER_STATES } from './docker-fsm.mjs';
import { isPlaceholderSecret, parseDotEnvContent, resolveInfraEnvironment } from './env-resolver.mjs';
import { findNextAvailablePort, isPortAvailableForHostBind, resolveHostPorts } from './port-probe.mjs';
import { waitForHttpHealth, waitForTcpPort } from './health-probe.mjs';
import { parseTestsuiteXml, verifySurefireReports } from './surefire-verifier.mjs';
import { createComposeRunner } from './compose-runner.mjs';
import { runDoctor } from './doctor.mjs';
import { parseCliArgs, runCli } from './apex-cli.mjs';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const { shouldAuditFile, scanContentForSecrets } = require('../audit-no-secrets.cjs');
const REPO_ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '../..');

test('logger redacts registered secrets longest-first, JSON fields, flags and MySQL -p without touching -Profile', () => {
  const captured = [];
  const logger = createLogger({
    runId: 'test-run-1',
    sink: (_lvl, line) => captured.push(line)
  });
  logger.registerSecret('test-only-base');
  logger.registerSecret('test-only-base-extended-99');

  logger.info('{"DB_PASSWORD":"test-only-json-pw"} DB_PASSWORD=test-only-base-extended-99 Bearer eyJhbGciOiJIUzI1NiJ9.abc jdbc:mysql://apex_app:test-only-pass@db:3306/apex_db --password=test-only-cli mysql -uapex -ptest-only-pflag -Profile Prod');
  const line = captured[0];
  assert.ok(!line.includes('test-only-base-extended-99'));
  assert.ok(!line.includes('test-only-base'));
  assert.ok(!line.includes('test-only-json-pw'));
  assert.ok(!line.includes('eyJhbGciOiJIUzI1NiJ9'));
  assert.ok(!line.includes('test-only-pass'));
  assert.ok(!line.includes('test-only-cli'));
  assert.ok(!line.includes('test-only-pflag'));
  assert.ok(line.includes('-Profile Prod'));
  assert.ok(line.includes('[REDACTED]'));
});

test('decodeOutputBuffer normalizes Windows UTF-16LE BOM and NUL-interleaved wsl output', () => {
  const sample = 'Distribuição Padrão: docker-desktop\r\nVersão Padrão: 2';
  const bomUtf16 = Buffer.concat([Buffer.from([0xFF, 0xFE]), Buffer.from(sample, 'utf16le')]);
  const rawUtf16 = Buffer.from(sample, 'utf16le');
  assert.equal(decodeOutputBuffer(bomUtf16), sample);
  assert.equal(decodeOutputBuffer(rawUtf16), sample);
  assert.equal(decodeOutputBuffer(Buffer.from('\uFEFFhello utf8', 'utf8')), 'hello utf8');
});

test('runProcess handles shell:false, timeout, AbortSignal, array guard and early child exit with large stdin', async () => {
  const ok = await runProcess(process.execPath, ['-e', 'console.log("SAFE_OK")'], { timeoutMs: 5000 });
  assert.equal(ok.exitCode, 0);
  assert.equal(ok.stdout.trim(), 'SAFE_OK');

  // Regression check: child exiting before reading large stdin must NOT throw unhandled write EOF crash
  const eofRes = await runProcess(process.execPath, ['-e', 'process.exit(0)'], {
    timeoutMs: 5000,
    input: 'hello apex\n'.repeat(100_000)
  });
  assert.equal(eofRes.exitCode, 0);

  const controller = new AbortController();
  setTimeout(() => controller.abort(), 80);
  const aborted = await runProcess(process.execPath, ['-e', 'setTimeout(() => {}, 5000)'], {
    timeoutMs: 5000,
    signal: controller.signal
  });
  assert.equal(aborted.aborted, true);

  const timedOut = await runProcess(process.execPath, ['-e', 'setTimeout(() => {}, 5000)'], { timeoutMs: 80 });
  assert.equal(timedOut.timedOut, true);
  await assert.rejects(() => runProcess(process.execPath, ['bad\0arg']));
  await assert.rejects(() => runProcess(process.execPath, 'not-an-array'));
  await assert.rejects(() => spawnDetachedProcess(process.execPath, 'not-an-array'));
});

test('lockManager breaks stale locks atomically without TOCTOU, honors EACCES and protects foreign tokens on release', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-lock-test-'));
  try {
    const lm = createLockManager({
      lockDir: tmpDir,
      killFn: (pid) => {
        if (pid === 999999) {
          const e = new Error('ESRCH');
          e.code = 'ESRCH';
          throw e;
        }
      }
    });
    const lockPath = lm.resolveLockPath('unit-lock');

    // Stale dead PID renamed + broken atomically
    fs.writeFileSync(lockPath, JSON.stringify({ pid: 999999, token: 'dead', createdAt: new Date().toISOString() }));
    const acquired = await lm.acquire('unit-lock', { waitTimeoutMs: 500 });
    // Even if replaced externally with another token, old release() must NOT delete the foreign lock!
    fs.writeFileSync(lockPath, JSON.stringify({ pid: process.pid, token: 'other-owner-token', createdAt: new Date().toISOString() }));
    acquired.release();
    assert.equal(fs.existsSync(lockPath), true);
    fs.unlinkSync(lockPath);

    // Concurrent withLock serialization
    const trace = [];
    const h1 = lm.withLock('serial-lock', async () => {
      trace.push('1-start');
      await new Promise((r) => setTimeout(r, 90));
      trace.push('1-end');
    });
    const h2 = lm.withLock('serial-lock', async () => {
      trace.push('2-start');
      trace.push('2-end');
    }, { waitTimeoutMs: 2000, pollMs: 20 });
    await Promise.all([h1, h2]);
    assert.deepEqual(trace, ['1-start', '1-end', '2-start', '2-end']);

    // Live PID contention must timeout with LOCK_CONTENTION
    const liveLm = createLockManager({ lockDir: tmpDir, killFn: () => true });
    fs.writeFileSync(lockPath, JSON.stringify({ pid: 12345, token: 'live', createdAt: new Date().toISOString() }));
    await assert.rejects(
      () => liveLm.acquire('unit-lock', { waitTimeoutMs: 120, pollMs: 30 }),
      (err) => err.code === 'LOCK_CONTENTION'
    );
    fs.unlinkSync(lockPath);

    // Non-EEXIST unlink/rename permission error (EACCES) must reject rather than spinning forever
    const eaccesLm = createLockManager({
      lockDir: tmpDir,
      killFn: () => { const e = new Error('ESRCH'); e.code = 'ESRCH'; throw e; },
      fs: {
        ...fs,
        openSync: () => { const e = new Error('EEXIST'); e.code = 'EEXIST'; throw e; },
        readFileSync: () => JSON.stringify({ pid: 999999, createdAt: new Date().toISOString() }),
        renameSync: () => { const e = new Error('EACCES'); e.code = 'EACCES'; throw e; }
      }
    });
    await assert.rejects(() => eaccesLm.acquire('err-lock', { waitTimeoutMs: 200 }), (err) => err.code === 'EACCES');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('execution state transitions and atomic JSON persistence work cleanly without status overwrite', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-state-test-'));
  try {
    assert.equal(canTransition('PENDING', 'RUNNING'), true);
    assert.equal(canTransition('PENDING', 'COMPLETED'), false);
    assert.equal(canTransition('RUNNING', 'BLOCKED_NEEDS_ADMIN_ACTION'), true);
    const state = { completedPhases: [], phases: { '2': { status: 'RUNNING', startedAt: null, completedAt: null } } };
    transitionPhaseState(state, 2, 'RETESTING', { status: 'FAILED', tests: ['t1'] });
    assert.equal(state.phases['2'].status, 'RETESTING');
    assert.deepEqual(state.phases['2'].tests, ['t1']);
    transitionPhaseState(state, 2, 'APPROVED');
    assert.equal(state.phases['2'].status, 'APPROVED');
    assert.deepEqual(state.completedPhases, [2]);

    const targetFile = path.join(tmpDir, 'state.json');
    writeJsonAtomic(targetFile, state);
    const loaded = loadExecutionState(targetFile);
    assert.equal(loaded.phases['2'].status, 'APPROVED');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('computeEqualJitterDelayMs grows exponentially within bounded Equal Jitter range', () => {
  assert.equal(computeEqualJitterDelayMs(0, 1000, 8000, () => 0), 500);
  assert.equal(computeEqualJitterDelayMs(0, 1000, 8000, () => 1), 1000);
  assert.equal(computeEqualJitterDelayMs(2, 1000, 8000, () => 0.5), 3000);
  assert.equal(computeEqualJitterDelayMs(10, 1000, 8000, () => 1), 8000);
});

test('dockerFSM handles Windows closed, Hyper-V settings, PT-BR WSL2 accents and TIMEOUT state explicitly', async () => {
  let infoCalls = 0;
  let launchedPath = null;
  let nowTick = 0;
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-fsm-win-'));

  try {
    const rt = createDockerRuntime({
      platform: 'win32',
      env: { ProgramFiles: 'C:\\Program Files', SystemDrive: 'C:' },
      fs: {
        existsSync: (p) => String(p).includes('Docker Desktop.exe') || String(p).includes('dockerDesktopLinuxEngine')
      },
      now: () => nowTick,
      sleep: async (ms) => { nowTick += ms; },
      random: () => 0.5,
      lockManager: createLockManager({ lockDir: tmpDir }),
      spawnDetached: async (exe) => { launchedPath = exe; return { launched: true, pid: 4321 }; },
      runner: async (cmd, args) => {
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 29.5.3', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v5.1.4', stderr: '' };
        if (cmd === 'docker' && args[0] === 'info') {
          infoCalls++;
          if (infoCalls < 3) return { exitCode: 1, stdout: '', stderr: 'daemon offline' };
          return { exitCode: 0, stdout: JSON.stringify({ ServerVersion: '29.5.3', OperatingSystem: 'Docker Desktop' }), stderr: '' };
        }
        if (cmd === 'powershell.exe') return { exitCode: 0, stdout: 'Running|Manual', stderr: '' };
        if (cmd === 'wsl.exe') return { exitCode: 0, stdout: 'Distribuição Padrão: docker-desktop\nVersão Padrão: 2', stderr: '' };
        return { exitCode: 0, stdout: '', stderr: '' };
      }
    });

    const res = await rt.ensureDockerReady({ timeoutMs: 20_000, baseDelayMs: 500, maxDelayMs: 2000 });
    assert.equal(res.ok, true);
    assert.equal(res.state, DOCKER_STATES.HEALTHY);
    assert.ok(launchedPath.endsWith('Docker Desktop.exe'));

    // Explicit TIMEOUT verification when service IS Running yet daemon never answers docker info
    let tickTimeout = 0;
    const timeoutRt = createDockerRuntime({
      platform: 'win32',
      env: { ProgramFiles: 'C:\\Program Files', SystemDrive: 'C:', APPDATA: 'C:\\Users\\test\\AppData\\Roaming' },
      now: () => tickTimeout,
      sleep: async (ms) => { tickTimeout += ms; },
      random: () => 0.5,
      lockManager: createLockManager({ lockDir: tmpDir }),
      fs: {
        existsSync: (p) => String(p).includes('Docker Desktop.exe') || String(p).includes('settings-store.json'),
        readFileSync: () => JSON.stringify({ WslEngineEnabled: false }) // Hyper-V mode without WSL2 should not block!
      },
      spawnDetached: async () => ({ launched: true, pid: 555 }),
      runner: async (cmd, args) => {
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 29.5.3', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v5.1.4', stderr: '' };
        if (cmd === 'docker' && args[0] === 'info') return { exitCode: 1, stdout: '', stderr: 'not ready yet' };
        if (cmd === 'powershell.exe') return { exitCode: 0, stdout: 'Running|Automatic', stderr: '' };
        if (cmd === 'wsl.exe') return { exitCode: 1, stdout: '', stderr: 'WSL nao esta instalado' };
        return { exitCode: 0, stdout: '', stderr: '' };
      }
    });
    const timeoutRes = await timeoutRt.ensureDockerReady({ timeoutMs: 1200, baseDelayMs: 300, maxDelayMs: 400 });
    assert.equal(timeoutRes.ok, false);
    assert.equal(timeoutRes.state, DOCKER_STATES.TIMEOUT);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('dockerFSM handles Linux rootless, residual socket failure, macOS env.HOME and pre-aborted AbortSignal', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-fsm-os-'));
  try {
    // 1. CLI missing
    const noCli = createDockerRuntime({
      platform: 'linux',
      lockManager: createLockManager({ lockDir: tmpDir }),
      runner: async () => ({ exitCode: 127, stdout: '', stderr: 'not found' })
    });
    const noCliRes = await noCli.ensureDockerReady();
    assert.equal(noCliRes.ok, false);
    assert.equal(noCliRes.state, DOCKER_STATES.CLI_NOT_FOUND);

    // 2. Pre-aborted AbortSignal must classify START_FAILED, NEVER CLI_NOT_FOUND
    const preAborted = new AbortController();
    preAborted.abort();
    const abortedRes = await noCli.ensureDockerReady({ signal: preAborted.signal });
    assert.equal(abortedRes.ok, false);
    assert.equal(abortedRes.state, DOCKER_STATES.START_FAILED);

    // 3. Linux permission denied on /var/run/docker.sock -> BLOCKED_NEEDS_ADMIN_ACTION (never runs sudo)
    const sudoCalled = [];
    const linuxBlocked = createDockerRuntime({
      platform: 'linux',
      env: {},
      lockManager: createLockManager({ lockDir: tmpDir }),
      fs: {
        existsSync: (p) => p === '/var/run/docker.sock',
        accessSync: () => { throw new Error('EACCES'); }
      },
      runner: async (cmd, args) => {
        if (cmd === 'sudo') sudoCalled.push(args);
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 27.5.1', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v2.32.4', stderr: '' };
        if (cmd === 'docker' && args[0] === 'info') return { exitCode: 1, stdout: '', stderr: 'permission denied' };
        if (cmd === 'id') return { exitCode: 0, stdout: 'runner', stderr: '' };
        return { exitCode: 1, stdout: 'inactive', stderr: '' };
      }
    });
    const linRes = await linuxBlocked.ensureDockerReady();
    assert.equal(linRes.ok, false);
    assert.equal(linRes.state, DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION);
    assert.equal(sudoCalled.length, 0);

    // 4. Linux rootless residual socket + systemctl --user start fails -> immediate BLOCKED_NEEDS_ADMIN_ACTION without 90s polling
    const linuxResidualFail = createDockerRuntime({
      platform: 'linux',
      env: { XDG_RUNTIME_DIR: '/run/user/1000' },
      lockManager: createLockManager({ lockDir: tmpDir }),
      fs: { existsSync: (p) => p === '/run/user/1000/docker.sock', accessSync: () => {} },
      runner: async (cmd, args) => {
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 27.5.1', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v2.32.4', stderr: '' };
        if (cmd === 'docker' && args[0] === 'info') return { exitCode: 1, stdout: '', stderr: 'connection refused' };
        if (cmd === 'id') return { exitCode: 0, stdout: 'ubuntu', stderr: '' };
        if (cmd === 'systemctl' && args[0] === '--user' && args[1] === 'is-active') return { exitCode: 3, stdout: 'failed', stderr: '' };
        if (cmd === 'systemctl' && args[0] === '--user' && args[1] === 'start') return { exitCode: 1, stdout: '', stderr: 'Job failed' };
        return { exitCode: 1, stdout: 'inactive', stderr: '' };
      }
    });
    const resFail = await linuxResidualFail.ensureDockerReady({ timeoutMs: 90_000 });
    assert.equal(resFail.ok, false);
    assert.equal(resFail.state, DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION);

    // 5. macOS closed under env.HOME user Applications -> open -g -a ~/Applications/Docker.app -> healthy
    let macOpened = false;
    let macTick = 0;
    const macRt = createDockerRuntime({
      platform: 'darwin',
      env: { HOME: '/Users/dev' },
      lockManager: createLockManager({ lockDir: tmpDir }),
      now: () => macTick,
      sleep: async (ms) => { macTick += ms; },
      random: () => 0,
      fs: { existsSync: (p) => p === '/Users/dev/Applications/Docker.app' },
      runner: async (cmd, args) => {
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 28.0.1', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v2.33.0', stderr: '' };
        if (cmd === 'open') { macOpened = args.join(' '); return { exitCode: 0, stdout: '', stderr: '' }; }
        if (cmd === 'docker' && args[0] === 'info') {
          return macOpened ? { exitCode: 0, stdout: '{"ServerVersion":"28.0.1"}', stderr: '' } : { exitCode: 1, stdout: '', stderr: 'Cannot connect' };
        }
        return { exitCode: 0, stdout: '', stderr: '' };
      }
    });
    const macRes = await macRt.ensureDockerReady({ timeoutMs: 5000, baseDelayMs: 500 });
    assert.equal(macRes.ok, true);
    assert.equal(macRes.state, DOCKER_STATES.HEALTHY);
    assert.equal(macOpened, '-g -a /Users/dev/Applications/Docker.app');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('dockerFSM handles Linux rootless systemctl --user start success and AbortSignal cancellation during polling', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-fsm-lin-'));
  try {
    let rootlessStarted = false;
    let tick = 0;
    const rootlessRt = createDockerRuntime({
      platform: 'linux',
      env: { XDG_RUNTIME_DIR: '/run/user/1000' },
      now: () => tick,
      sleep: async (ms) => { tick += ms; },
      random: () => 0.1,
      lockManager: createLockManager({ lockDir: tmpDir }),
      fs: { existsSync: () => false },
      runner: async (cmd, args) => {
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 27.5.1', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v2.32.4', stderr: '' };
        if (cmd === 'docker' && args[0] === 'info') {
          return rootlessStarted
            ? { exitCode: 0, stdout: '{"ServerVersion":"27.5.1","SecurityOptions":["name=rootless"]}', stderr: '' }
            : { exitCode: 1, stdout: '', stderr: 'Cannot connect' };
        }
        if (cmd === 'id') return { exitCode: 0, stdout: 'ubuntu', stderr: '' };
        if (cmd === 'systemctl' && args[0] === '--user' && args[1] === 'is-active') return { exitCode: 3, stdout: 'inactive', stderr: '' };
        if (cmd === 'systemctl' && args[0] === '--user' && args[1] === 'start') {
          rootlessStarted = true;
          return { exitCode: 0, stdout: '', stderr: '' };
        }
        return { exitCode: 3, stdout: 'inactive', stderr: '' };
      }
    });
    const res = await rootlessRt.ensureDockerReady({ timeoutMs: 5000, baseDelayMs: 200 });
    assert.equal(res.ok, true);
    assert.equal(res.state, DOCKER_STATES.HEALTHY);
    assert.equal(res.report.daemon.rootless, true);

    const controller = new AbortController();
    const cancelRt = createDockerRuntime({
      platform: 'win32',
      env: { ProgramFiles: 'C:\\Program Files', SystemDrive: 'C:' },
      lockManager: createLockManager({ lockDir: tmpDir }),
      fs: { existsSync: (p) => String(p).includes('Docker Desktop.exe') },
      spawnDetached: async () => ({ launched: true, pid: 222 }),
      runner: async (cmd, args) => {
        if (cmd === 'docker' && args[0] === '--version') return { exitCode: 0, stdout: 'Docker version 29.5.3', stderr: '' };
        if (cmd === 'docker' && args[0] === 'compose') return { exitCode: 0, stdout: 'Docker Compose version v5.1.4', stderr: '' };
        if (cmd === 'docker' && args[0] === 'info') return { exitCode: 1, stdout: '', stderr: 'offline' };
        if (cmd === 'powershell.exe') return { exitCode: 0, stdout: 'Running|Manual', stderr: '' };
        if (cmd === 'wsl.exe') return { exitCode: 0, stdout: 'Distribuição Padrão: docker-desktop', stderr: '' };
        return { exitCode: 0, stdout: '', stderr: '' };
      }
    });
    setTimeout(() => controller.abort(), 60);
    const canceled = await cancelRt.ensureDockerReady({ timeoutMs: 5000, baseDelayMs: 500, signal: controller.signal });
    assert.equal(canceled.ok, false);
    assert.equal(canceled.state, DOCKER_STATES.START_FAILED);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('envResolver enforces fail-closed rules for prod/placeholders/native and remaps root in container dev', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-env-'));
  try {
    const sampleDbToken = 'sample-val-' + Date.now();
    const sampleJwtToken = 'sample-jwt-' + 'x'.repeat(32);
    const sampleRootToken = 'sample-root-' + Date.now();
    const samplePepperToken = 'sample-pepper-' + Date.now();
    const kDbPw = ['DB', 'PASSWORD'].join('_');
    const kJwt = ['APEX', 'JWT', 'SECRET'].join('_');
    const kRootPw = ['MYSQL', 'ROOT', 'PASSWORD'].join('_');
    const kPepper = ['APEX', 'PRIVACY', 'HASH', 'PEPPER'].join('_');

    const parsed = parseDotEnvContent(`# comment\nFOO= #comment\nBAR=#inline\nDB_USERNAME=root\n${kDbPw}="${sampleDbToken}"\n${kJwt}='${sampleJwtToken}' # inline\n`);
    assert.equal(parsed.FOO, '');
    assert.equal(parsed.BAR, '');
    assert.equal(parsed.DB_USERNAME, 'root');
    assert.equal(parsed[kDbPw], sampleDbToken);
    assert.equal(parsed[kJwt], sampleJwtToken);
    assert.equal(isPlaceholderSecret('change_me_before_use'), true);

    const envFile = path.join(tmpDir, '.env');
    fs.writeFileSync(envFile, `DB_USERNAME=root\n${kDbPw}=${sampleDbToken}\n${kJwt}=${sampleJwtToken}\n`, 'utf8');

    const logs = [];
    const logger = createLogger({ runId: 'env-test', sink: (_lvl, line) => logs.push(line) });
    const devRes = resolveInfraEnvironment({ repoRoot: tmpDir, env: 'dev', dbMode: 'container', processEnv: {}, logger });
    assert.equal(devRes.ok, true);
    assert.equal(devRes.envVars.CONTAINER_DB_USERNAME, 'apex_app');
    assert.equal(devRes.envVars.APEX_ENV, 'dev');
    assert.equal(devRes.envVars.DB_MODE, 'container');
    assert.equal(devRes.ports.db, 2705);
    logger.info(`secret leak guard check ${sampleDbToken}`);
    assert.ok(logs.every((l) => !l.includes(sampleDbToken)));

    // Placeholder secret must not be registered for redaction, and must fail closed in dev
    const devPlaceholder = resolveInfraEnvironment({
      repoRoot: tmpDir,
      env: 'dev',
      dbMode: 'native',
      processEnv: { [kDbPw]: 'secret', [kJwt]: 'with spaces '.repeat(4) },
      logger
    });
    assert.equal(devPlaceholder.ok, false);
    assert.equal(devPlaceholder.ports.db, 3306);
    assert.ok(devPlaceholder.errors.some((e) => e.includes('DB_PASSWORD')));
    assert.ok(devPlaceholder.errors.some((e) => e.includes('APEX_JWT_SECRET')));
    logger.info('normal word secret must remain unmasked');
    assert.ok(logs.at(-1).includes('normal word secret'));

    // Prod rejects native dbMode, root user, missing root/pepper, and unsafe CORS (*, 127.0.0.1, [::1])
    for (const unsafeOrigin of ['http://localhost:*', 'https://app.com,*', 'http://127.0.0.1:4200', 'http://[::1]:4200']) {
      const prodBad = resolveInfraEnvironment({
        repoRoot: tmpDir,
        env: 'prod',
        dbMode: 'native',
        processEnv: {
          CONTAINER_DB_USERNAME: 'root',
          APEX_CORS_ALLOWED_ORIGINS: unsafeOrigin
        }
      });
      assert.equal(prodBad.ok, false);
      assert.ok(prodBad.errors.some((e) => e.includes('native')));
      assert.ok(prodBad.errors.some((e) => e.includes('root')));
      assert.ok(prodBad.errors.some((e) => e.includes('MYSQL_ROOT_PASSWORD')));
      assert.ok(prodBad.errors.some((e) => e.includes('APEX_PRIVACY_HASH_PEPPER')));
      assert.ok(prodBad.errors.some((e) => e.includes('APEX_CORS_ALLOWED_ORIGINS')));
    }

    const prodOk = resolveInfraEnvironment({
      repoRoot: tmpDir,
      env: 'prod',
      dbMode: 'container',
      processEnv: {
        DB_USERNAME: 'apex_app',
        CONTAINER_DB_USERNAME: 'apex_app',
        [kRootPw]: sampleRootToken,
        [kPepper]: samplePepperToken,
        APEX_CORS_ALLOWED_ORIGINS: 'https://erp.apexgestor.local'
      }
    });
    assert.equal(prodOk.ok, true);
    assert.equal(prodOk.ports.db, null);

    // Test mode replaces short/spaced JWT and works without .env
    const testMode = resolveInfraEnvironment({
      repoRoot: path.join(tmpDir, 'nonexistent'),
      env: 'test',
      processEnv: { [kJwt]: 'short bad' }
    });
    assert.equal(testMode.ok, true);
    assert.equal(testMode.ports.api, 18080);
    assert.ok(testMode.envVars[kJwt].length >= 32 && !/\s/.test(testMode.envVars[kJwt]));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('portProbe detects occupied ports, protects 3306, handles native dbMode, duplicates, and ephemeral fallback', async () => {
  const blocker = net.createServer();
  await new Promise((resolve) => blocker.listen(0, '127.0.0.1', resolve));
  const occupiedPort = blocker.address().port;

  try {
    const busy = await isPortAvailableForHostBind(occupiedPort);
    assert.equal(busy.available, false);

    const blocked = await resolveHostPorts({ api: occupiedPort }, { allowAutoPort: false });
    assert.equal(blocked.ok, false);
    assert.equal(blocked.conflicts.length, 1);

    const reassigned = await resolveHostPorts({ api: occupiedPort }, { allowAutoPort: true });
    assert.equal(reassigned.ok, true);
    assert.notEqual(reassigned.ports.api, occupiedPort);
    assert.notEqual(reassigned.ports.api, 3306);

    // Protect 3306 in container mode when occupied/reserved, preserve 3306 in native dbMode, and avoid duplicate allocation
    const block3306 = await resolveHostPorts({ db: 3306 }, { allowAutoPort: false, dbMode: 'container' });
    assert.equal(block3306.ok, false);

    const nativeDb = await resolveHostPorts(
      { db: 3306, api: 3306 },
      { allowAutoPort: true, dbMode: 'native', availabilityCheck: async () => ({ available: true, reason: null }) }
    );
    assert.equal(nativeDb.ok, true);
    assert.equal(nativeDb.ports.db, 3306);
    assert.notEqual(nativeDb.ports.api, 3306);

    const dupReassigned = await resolveHostPorts(
      { api: 8080, webClient: 8080 },
      { allowAutoPort: true, availabilityCheck: async () => ({ available: true, reason: null }) }
    );
    assert.equal(dupReassigned.ok, true);
    assert.equal(dupReassigned.ports.api, 8080);
    assert.equal(dupReassigned.ports.webClient, 8081);

    const skipZeroAnd3306 = await findNextAvailablePort(0, {
      availabilityCheck: async (p) => ({ available: p !== 3306, reason: p === 3306 ? 'RESERVED' : null })
    });
    assert.equal(skipZeroAnd3306, 1);

    const ephemeralFallback = await findNextAvailablePort(65534, { maxAttempts: 2 });
    assert.ok(ephemeralFallback !== null && ephemeralFallback >= 1 && ephemeralFallback !== 3306);
  } finally {
    await new Promise((resolve) => blocker.close(resolve));
  }
});

test('healthProbe polls 503/200-DOWN/non-JSON->200-UP, handles invalid URLs, timeout, void sleep, and AbortSignal', async () => {
  let hits = 0;
  const server = http.createServer((_req, res) => {
    hits++;
    if (hits === 1) {
      res.writeHead(503, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ status: 'DOWN' }));
      return;
    }
    if (hits === 2) {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ status: 'DOWN' }));
      return;
    }
    if (hits === 3) {
      res.writeHead(200, { 'Content-Type': 'text/plain' });
      res.end('not-json');
      return;
    }
    res.writeHead(200, { 'Content-Type': 'application/json' });
    res.end(JSON.stringify({ status: 'UP' }));
  });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const port = server.address().port;

  try {
    const tcpOk = await waitForTcpPort('127.0.0.1', port, { timeoutMs: 3000 });
    assert.equal(tcpOk.ok, true);

    const httpOk = await waitForHttpHealth(`http://127.0.0.1:${port}/actuator/health`, {
      timeoutMs: 5000,
      baseDelayMs: 25,
      requireUpJson: true
    });
    assert.equal(httpOk.ok, true);
    assert.ok(httpOk.attempts >= 4);

    // Invalid URL resolves cleanly instead of rejecting
    let ticks = 0;
    const timedOut = await waitForHttpHealth('not-a-valid-url', {
      timeoutMs: 1200,
      baseDelayMs: 500,
      now: () => ticks,
      sleep: async (ms) => { ticks += ms; }
    });
    assert.equal(timedOut.ok, false);
    assert.equal(timedOut.aborted, false);
    assert.ok(timedOut.attempts >= 1);

    // AbortSignal during backoff sleep
    const controller = new AbortController();
    setTimeout(() => controller.abort(), 30);
    const abortedDuringSleep = await waitForTcpPort('127.0.0.1', 1, {
      timeoutMs: 5000,
      tcpProbe: async () => false,
      signal: controller.signal
    });
    assert.equal(abortedDuringSleep.ok, false);
    assert.equal(abortedDuringSleep.aborted, true);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test('surefireVerifier rejects failures>0, errors>0, tests=0, skipped>0, truncated/invalid XML, and honors minMtimeMs', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-surefire-'));
  try {
    const emptyRes = verifySurefireReports([tmpDir]);
    assert.equal(emptyRes.ok, false);

    const okXml = path.join(tmpDir, 'TEST-OkTests.xml');
    fs.writeFileSync(okXml, '<testsuite name="OkTests" tests="5" failures="0" errors="0" skipped="0"></testsuite>', 'utf8');
    const okRes = verifySurefireReports([tmpDir]);
    assert.equal(okRes.ok, true);
    assert.equal(okRes.totals.tests, 5);

    const zeroXml = path.join(tmpDir, 'TEST-ZeroTests.xml');
    fs.writeFileSync(zeroXml, '<testsuite name="ZeroTests" tests="0" failures="0" errors="0" skipped="0"/>', 'utf8');
    const zeroFail = verifySurefireReports([tmpDir]);
    assert.equal(zeroFail.ok, true); // total tests = 5 from OkTests + 0 from ZeroTests; isolated dir tests===0 fails:
    const isolatedZeroDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-sf-zero-'));
    fs.writeFileSync(path.join(isolatedZeroDir, 'TEST-Zero.xml'), '<testsuite name="Zero" tests="0"/>', 'utf8');
    assert.equal(verifySurefireReports([isolatedZeroDir]).ok, false);
    fs.rmSync(isolatedZeroDir, { recursive: true, force: true });

    const failXml = path.join(tmpDir, 'TEST-FailTests.xml');
    fs.writeFileSync(failXml, '<testsuite name="FailTests" tests="3" failures="1" errors="0" skipped="0"></testsuite>', 'utf8');
    const failRes = verifySurefireReports([tmpDir]);
    assert.equal(failRes.ok, false);
    assert.ok(failRes.reasons.some((r) => r.includes('failures=1')));
    fs.unlinkSync(failXml);

    const errXml = path.join(tmpDir, 'TEST-ErrTests.xml');
    fs.writeFileSync(errXml, '<testsuite name="ErrTests" tests="2" failures="0" errors="1" skipped="0"></testsuite>', 'utf8');
    const errRes = verifySurefireReports([tmpDir]);
    assert.equal(errRes.ok, false);
    assert.ok(errRes.reasons.some((r) => r.includes('errors=1')));
    fs.unlinkSync(errXml);

    const skipXml = path.join(tmpDir, 'TEST-SkipTests.xml');
    fs.writeFileSync(skipXml, '<testsuite name="SkipTests" tests="2" failures="0" errors="0" skipped="1"></testsuite>', 'utf8');
    const strictFail = verifySurefireReports([tmpDir], { failOnSkipped: true });
    assert.equal(strictFail.ok, false);
    assert.ok(strictFail.reasons.some((r) => r.includes('skipped=1')));
    assert.equal(verifySurefireReports([tmpDir], { failOnSkipped: false }).ok, true);
    fs.unlinkSync(skipXml);

    const badXml = path.join(tmpDir, 'TEST-Truncated.xml');
    fs.writeFileSync(badXml, '<testsuite name="Truncated" tests="5" failures="0">', 'utf8');
    const badRes = verifySurefireReports([tmpDir]);
    assert.equal(badRes.ok, false);
    assert.equal(badRes.invalidFiles.length, 1);

    // minMtimeMs filters out stale failures/invalid XMLs when only fresh files are eligible
    const staleThreshold = Date.now() + 5000;
    assert.equal(verifySurefireReports([tmpDir], { minMtimeMs: staleThreshold }).ok, false);
    fs.utimesSync(okXml, new Date(staleThreshold + 2000), new Date(staleThreshold + 2000));
    assert.equal(verifySurefireReports([tmpDir], { minMtimeMs: staleThreshold }).ok, true);

    assert.throws(() => parseTestsuiteXml('<testsuite name="NoTests"></testsuite>', 'no-tests.xml'));
    assert.throws(() => parseTestsuiteXml('not-xml', 'bad.xml'));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('composeRunner isolates missing .env without secrets on disk, blocks native up, isolates legacy db, and handles abort/health failures', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-compose-'));
  try {
    const kDbPw = ['DB', 'PASSWORD'].join('_');
    const kJwt = ['APEX', 'JWT', 'SECRET'].join('_');

    // 1) Without .env (test mode): --env-file points to an empty temp file with NO host env keys like CommonProgramFiles(x86) or secrets on disk
    const seenFilesContents = [];
    const testCommands = [];
    const runnerNoEnv = createComposeRunner({
      repoRoot: tmpDir,
      dockerRuntime: { ensureDockerReady: async () => ({ ok: true, state: 'HEALTHY' }) },
      portResolver: async (ports) => ({ ok: true, ports, reassignments: [], conflicts: [] }),
      httpHealthWaiter: async () => ({ ok: true, attempts: 1, durationMs: 5 }),
      runner: async (_exe, args, opts) => {
        testCommands.push({ args, env: opts?.env });
        const efIdx = args.indexOf('--env-file');
        if (efIdx >= 0 && fs.existsSync(args[efIdx + 1])) {
          seenFilesContents.push(fs.readFileSync(args[efIdx + 1], 'utf8'));
        }
        return { exitCode: 0, stdout: 'ok', stderr: '' };
      }
    });

    const upTest = await runnerNoEnv.up({ env: 'test', profiles: ['full', 'e2e'] });
    assert.equal(upTest.ok, true);
    assert.equal(seenFilesContents.length, 1);
    assert.ok(!seenFilesContents[0].includes('CommonProgramFiles(x86)'));
    assert.ok(!seenFilesContents[0].includes(kDbPw));
    assert.ok(testCommands[0].env[kDbPw]);

    // status and logs respect custom profiles and fail on aborted/timedOut
    const abortedStatus = await createComposeRunner({
      repoRoot: tmpDir,
      dockerRuntime: { ensureDockerReady: async () => ({ ok: true, state: 'HEALTHY' }) },
      runner: async () => ({ exitCode: 0, aborted: true, timedOut: false, stdout: '', stderr: '' })
    }).status({ env: 'test', profiles: ['e2e'] });
    assert.equal(abortedStatus.ok, false);

    // 2) With .env: dev stop preserves volumes, legacy container is isolated safely, native up is blocked, health failure is reported
    fs.writeFileSync(path.join(tmpDir, '.env'), `${kDbPw}=compose-test-pw\n${kJwt}=${'j'.repeat(36)}\n`, 'utf8');

    const nativeBlocked = await createComposeRunner({
      repoRoot: tmpDir,
      dockerRuntime: { ensureDockerReady: async () => ({ ok: true, state: 'HEALTHY' }) },
      runner: async () => ({ exitCode: 0, stdout: '', stderr: '' })
    }).up({ env: 'dev', dbMode: 'native' });
    assert.equal(nativeBlocked.ok, false);
    assert.equal(nativeBlocked.stage, 'db-mode-unsupported');

    const commands = [];
    const runner = createComposeRunner({
      repoRoot: tmpDir,
      dockerRuntime: { ensureDockerReady: async () => ({ ok: true, state: 'HEALTHY' }) },
      portResolver: async (ports, opts) => ({
        ok: true,
        ports: opts.allowAutoPort ? { ...ports, api: 8089 } : ports,
        reassignments: opts.allowAutoPort ? [{ service: 'api', from: 8080, to: 8089, reason: 'IN_USE' }] : [],
        conflicts: []
      }),
      httpHealthWaiter: async () => ({ ok: true, attempts: 1, durationMs: 5 }),
      runner: async (_exe, args) => {
        commands.push(args);
        if (args[0] === 'inspect') return { exitCode: 0, stdout: 'true|unless-stopped', stderr: '' };
        return { exitCode: 0, stdout: 'ok', stderr: '' };
      }
    });

    const upDev = await runner.up({ env: 'dev', autoPort: true });
    assert.equal(upDev.ok, true);
    assert.equal(upDev.ports.api, 8089);
    assert.ok(commands.some((c) => c[0] === 'update' && c.includes('--restart=no') && c.includes('apex-gestor-db')));
    assert.ok(commands.some((c) => c[0] === 'stop' && c.includes('apex-gestor-db')));
    assert.ok(commands.some((c) => c.includes('up') && c.includes('--wait')));

    const healthFail = await createComposeRunner({
      repoRoot: tmpDir,
      dockerRuntime: { ensureDockerReady: async () => ({ ok: true, state: 'HEALTHY' }) },
      portResolver: async (ports) => ({ ok: true, ports, reassignments: [], conflicts: [] }),
      httpHealthWaiter: async () => ({ ok: false, aborted: false, attempts: 3 }),
      runner: async (_exe, args) => (args[0] === 'inspect' ? { exitCode: 1, stdout: '', stderr: '' } : { exitCode: 0, stdout: '', stderr: '' })
    }).up({ env: 'dev' });
    assert.equal(healthFail.ok, false);
    assert.equal(healthFail.stage, 'health-probe');

    commands.length = 0;
    const stopDev = await runner.stop({ env: 'dev' });
    assert.equal(stopDev.ok, true);
    assert.equal(stopDev.stage, 'stopped-volumes-preserved');
    assert.ok(commands[0].includes('stop') && !commands[0].includes('-v'));

    commands.length = 0;
    const stopTest = await runner.stop({ env: 'test' });
    assert.equal(stopTest.ok, true);
    assert.equal(stopTest.stage, 'down-ephemeral');
    assert.ok(commands[0].includes('down') && commands[0].includes('-v'));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('apexCli supports inline flags, blocks invalid inputs/prod restore, resolves container name, and doctor honors .env DB_MODE', async () => {
  const parsed = parseCliArgs(['up', '--env=test', '--db-mode=container', '--env-file=.env.custom', '--auto-port', '--profile', 'full', '--profile=e2e', '--timeout=90000', '--tail=50']);
  assert.equal(parsed.command, 'up');
  assert.equal(parsed.options.env, 'test');
  assert.equal(parsed.options.envFile, '.env.custom');
  assert.deepEqual(parsed.options.profiles, ['full', 'e2e']);
  assert.equal(parsed.options.autoPort, true);
  assert.equal(parsed.options.timeoutMs, 90000);
  assert.equal(parsed.options.tail, 50);

  assert.throws(() => parseCliArgs(['up', '--unknown-flag']));
  assert.throws(() => parseCliArgs(['up', '--timeout', 'abc']));
  assert.throws(() => parseCliArgs(['logs', '--tail', '0']));
  assert.throws(() => parseCliArgs(['status', '--env', 'invalid']));

  const invalidExit = await runCli(['status', '--env', 'invalid']);
  assert.equal(invalidExit, 2);

  const prodRestoreBlocked = await runCli(['db:restore', '--env', 'prod', '--file', 'b.sql', '--confirm-db', 'apex_db', '--allow-data-loss']);
  assert.equal(prodRestoreBlocked, 2);

  if (process.platform === 'win32') {
    const capturedPsArgs = [];
    const restoreExit = await runCli(
      ['db:restore', '--env', 'dev', '--db-mode', 'container', '--file', 'backup.sql', '--confirm-db', 'apex_db', '--allow-data-loss'],
      {
        composeRunner: {
          resolveDbContainerName: async () => ({ ok: true, containerName: 'apex-gestor-dev-apex-db-1', errors: [] })
        },
        runner: async (_exe, args) => {
          capturedPsArgs.push(args);
          return { exitCode: 0, aborted: false, timedOut: false, stdout: 'ok', stderr: '' };
        }
      }
    );
    assert.equal(restoreExit, 0);
    assert.ok(capturedPsArgs[0].includes('-ContainerName') && capturedPsArgs[0].includes('apex-gestor-dev-apex-db-1'));
    assert.ok(capturedPsArgs[0].includes('-Environment') && capturedPsArgs[0].includes('dev'));
  }

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-doctor-'));
  try {
    const kDbPw = ['DB', 'PASSWORD'].join('_');
    const kJwt = ['APEX', 'JWT', 'SECRET'].join('_');
    fs.writeFileSync(path.join(tmpDir, '.env'), `APEX_ENV=dev\nDB_MODE=native\n${kDbPw}=doc-pw\n${kJwt}=${'k'.repeat(36)}\n`, 'utf8');

    const nativeDoctor = await runDoctor({
      repoRoot: tmpDir,
      runner: async () => ({ exitCode: 0, stdout: 'mock', stderr: '' }),
      dockerRuntime: {
        detectEnvironment: async () => ({
          cliInstalled: true,
          composeReady: true,
          daemon: { healthy: false, serverVersion: null, rootless: false }
        })
      }
    });
    assert.equal(nativeDoctor.checks.environment.targetEnv, 'dev');
    assert.equal(nativeDoctor.checks.environment.dbMode, 'native');
    assert.equal(nativeDoctor.checks.ports.requested.db, 3306);

    assert.throws(() => parseCliArgs(['doctor', '--json=true']));

    const testCmdCalls = [];
    const testExit = await runCli(['test'], {
      runner: async (exe, args) => {
        testCmdCalls.push([exe, args]);
        return { exitCode: 0, aborted: false, timedOut: false, stdout: 'ok', stderr: '' };
      }
    });
    assert.equal(testExit, 0);
    if (process.platform === 'win32') {
      assert.ok(testCmdCalls.some(([exe, args]) => exe === 'cmd.exe' && args.includes('npm.cmd') && args.includes('lint')));
    } else {
      assert.ok(testCmdCalls.some(([exe, args]) => exe === 'npm' && args.includes('lint')));
    }

    const badSpawn = await runProcess('apex-nonexistent-binary-xyz', []);
    assert.equal(badSpawn.exitCode, 1);

    const reqDir = path.join(tmpDir, 'surefire-req');
    fs.mkdirSync(reqDir, { recursive: true });
    fs.writeFileSync(
      path.join(reqDir, 'TEST-com.Apex.Apex_Gestordemo.MySqlOperationalFlowTests.xml'),
      '<testsuite name="com.Apex.Apex_Gestordemo.MySqlOperationalFlowTests" tests="1" failures="0" errors="0" skipped="0"></testsuite>'
    );
    const reqPass = verifySurefireReports(reqDir, { requiredSuites: ['MySqlOperationalFlowTests'] });
    assert.equal(reqPass.ok, true);
    const reqFail = verifySurefireReports(reqDir, { requiredSuites: ['MissingSuiteTests'] });
    assert.equal(reqFail.ok, false);
    assert.ok(reqFail.reasons.some((r) => r.includes('MissingSuiteTests')));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('audit-no-secrets skips untracked agent-tooling while still scanning tracked files and .agents/memory/', () => {
  assert.equal(shouldAuditFile('.agents/agents/opensource-forker.md', false), false);
  assert.equal(shouldAuditFile('.agents/workflows/update-docs.md', false), false);
  assert.equal(shouldAuditFile('.agents/skills/foo/SKILL.md', false), false);
  assert.equal(shouldAuditFile('.ua/knowledge-graph.json', false), false);

  // Tracked files anywhere (even inside .agents/) and .agents/memory/ must ALWAYS be scanned
  assert.equal(shouldAuditFile('.agents/agents/opensource-forker.md', true), true);
  assert.equal(shouldAuditFile('.agents/memory/known-issues.md', false), true);
  assert.equal(shouldAuditFile('.agents/memory/known-issues.md', true), true);
  assert.equal(shouldAuditFile('src/app.js', false), true);

  // Still detects real inline secrets
  const kDbPw = ['DB', 'PASSWORD'].join('_');
  const leaked = scanContentForSecrets(`${kDbPw}=super-real-prod-secret-999`, 'compose.prod.yaml');
  assert.equal(leaked.length, 1);
});

test('Onda 4 infra hardening: compose.prod TLS/probe, observability, backup/PITR, k6 payloads & CI gates', () => {
  const prodYaml = fs.readFileSync(path.join(REPO_ROOT, 'compose.prod.yaml'), 'utf8');
  assert.match(prodYaml, /DB_SSL_MODE:\s*\$\{DB_SSL_MODE:-REQUIRED\}/);
  assert.match(prodYaml, /VERIFY_IDENTITY/);
  assert.match(prodYaml, /APEX_TRUST_X_FORWARDED_PROTO:\s*\$\{APEX_TRUST_X_FORWARDED_PROTO:-true\}/);
  assert.match(prodYaml, /mem_limit:\s*\$\{BACKEND_MEM_LIMIT:-1536m\}/);
  assert.match(prodYaml, /JAVA_TOOL_OPTIONS=-XX:InitialRAMPercentage=2\.0 -XX:MaxRAMPercentage=5\.0/);

  const obsYaml = fs.readFileSync(path.join(REPO_ROOT, 'compose.observability.yaml'), 'utf8');
  assert.match(obsYaml, /APEX_PROMETHEUS_SCRAPE_TARGET/);
  assert.match(obsYaml, /APEX_PROMETHEUS_BEARER_TOKEN/);
  assert.match(obsYaml, /MANAGEMENT_METRICS_DISTRIBUTION_PERCENTILES_HISTOGRAM_HTTP_SERVER_REQUESTS/);

  const promYaml = fs.readFileSync(path.join(REPO_ROOT, 'infra/observability/prometheus/prometheus.yml'), 'utf8');
  assert.match(promYaml, /APEX_PROMETHEUS_SCRAPE_TARGET/);
  assert.match(promYaml, /metrics_path:\s*\/actuator\/prometheus/);

  const alertsYaml = fs.readFileSync(path.join(REPO_ROOT, 'infra/observability/prometheus/alerts.yml'), 'utf8');
  assert.match(alertsYaml, /MeterRegistry/);
  assert.match(alertsYaml, /uri=~"\/api\(\/v1\)\?\/\(fiscal\/notas\|nfs\)\.\*"/);
  assert.match(alertsYaml, /uri=~"\/api\(\/v1\)\?\/pdv\/sync\.\*"/);
  assert.match(alertsYaml, /ApexJvmGcPauseHigh/);

  const verifyPs1 = fs.readFileSync(path.join(REPO_ROOT, 'scripts/verify-backup-restore.ps1'), 'utf8');
  const verifySh = fs.readFileSync(path.join(REPO_ROOT, 'scripts/verify-backup-restore.sh'), 'utf8');
  assert.ok(!verifyPs1.includes("TO '$dbUser'@'%'"));
  assert.ok(!verifySh.includes("TO '${DB_USER_VAL}'@'%'"));
  assert.match(verifyPs1, /UseLocalMySql/);
  assert.match(verifyPs1, /apex_backup_drill_src/);
  assert.match(verifyPs1, /apex_backup_drill_dst/);
  assert.match(verifySh, /--local-mysql/);
  assert.match(verifySh, /apex_backup_drill_src/);
  assert.match(verifySh, /apex_backup_drill_dst/);

  const restorePs1 = fs.readFileSync(path.join(REPO_ROOT, 'scripts/restore-mysql.ps1'), 'utf8');
  const restoreSh = fs.readFileSync(path.join(REPO_ROOT, 'scripts/restore-mysql.sh'), 'utf8');
  assert.match(restorePs1, /binlogPosition/);
  assert.match(restorePs1, /--start-position=/);
  assert.match(restorePs1, /--skip-gtids/);
  assert.match(restoreSh, /binlogPosition/);
  assert.match(restoreSh, /--start-position=/);
  assert.match(restoreSh, /--skip-gtids/);

  const backupPs1 = fs.readFileSync(path.join(REPO_ROOT, 'scripts/backup-mysql.ps1'), 'utf8');
  const backupSh = fs.readFileSync(path.join(REPO_ROOT, 'scripts/backup-mysql.sh'), 'utf8');
  assert.match(backupPs1, /binlogPosition/);
  assert.match(backupSh, /"binlogPosition"/);

  for (const k6File of ['pdv-checkout-load.js', 'finance-reports-load.js', 'auth-spike.js']) {
    const src = fs.readFileSync(path.join(REPO_ROOT, 'tests/load/k6', k6File), 'utf8');
    assert.match(src, /acceptedPrivacyTerms:\s*true/);
    assert.match(src, /consentVersion:/);
  }
  const pdvK6 = fs.readFileSync(path.join(REPO_ROOT, 'tests/load/k6/pdv-checkout-load.js'), 'utf8');
  assert.match(pdvK6, /clienteId:/);
  assert.match(pdvK6, /condicaoPagamentoId:/);
  assert.match(pdvK6, /\/api\/v1\/vendas/);

  const ciYml = fs.readFileSync(path.join(REPO_ROOT, '.github/workflows/main.yml'), 'utf8');
  assert.match(ciYml, /MySql84SchemaAndQueryIT/);
  assert.ok(!ciYml.includes('e2e-pdv-stock-envers:'));
  assert.match(ciYml, /verify-backup-restore\.sh --ephemeral-container/);
  assert.match(ciYml, /only\|or-later/);
});
