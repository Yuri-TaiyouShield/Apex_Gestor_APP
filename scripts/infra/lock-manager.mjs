import { randomUUID } from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

function defaultSleep(ms, signal) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new Error('Lock wait aborted'));
      return;
    }
    const timer = setTimeout(() => {
      if (signal) signal.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    const onAbort = () => {
      clearTimeout(timer);
      reject(new Error('Lock wait aborted'));
    };
    if (signal) signal.addEventListener('abort', onAbort, { once: true });
  });
}

export function isProcessAlive(pid, killFn = process.kill.bind(process)) {
  if (!Number.isInteger(pid) || pid <= 0) {
    return false;
  }
  try {
    killFn(pid, 0);
    return true;
  } catch (err) {
    return err?.code === 'EPERM';
  }
}

/**
 * File-based exclusive lock with TOCTOU-free stale reclamation via atomic rename + unique token verification.
 */
export function createLockManager(options = {}) {
  const fsApi = options.fs || fs;
  const lockDir = options.lockDir || path.join(os.tmpdir(), 'apex-gestor-locks');
  const staleAfterMs = options.staleAfterMs ?? 5 * 60 * 1000;
  const sleep = options.sleep || defaultSleep;
  const killFn = options.killFn || process.kill.bind(process);

  function resolveLockPath(name) {
    const safeName = String(name || 'default').replace(/[^A-Za-z0-9_.-]/g, '_');
    return path.join(lockDir, `${safeName}.lock`);
  }

  function tryBreakStaleLock(lockPath) {
    let raw;
    try {
      raw = fsApi.readFileSync(lockPath, 'utf8');
    } catch (err) {
      return { retryNow: err?.code === 'ENOENT', error: null };
    }

    let isStale = false;
    try {
      const parsed = JSON.parse(raw);
      const ageMs = Date.now() - (Date.parse(parsed.createdAt) || 0);
      const alive = isProcessAlive(parsed.pid, killFn);
      isStale = !alive || ageMs > staleAfterMs;
    } catch {
      try {
        const stat = fsApi.statSync(lockPath);
        isStale = (Date.now() - stat.mtimeMs) > staleAfterMs;
      } catch (err) {
        return { retryNow: err?.code === 'ENOENT', error: null };
      }
    }

    if (!isStale) {
      return { retryNow: false, error: null };
    }

    const tombstone = `${lockPath}.stale-${process.pid}-${randomUUID()}`;
    try {
      fsApi.renameSync(lockPath, tombstone);
    } catch (err) {
      if (err?.code === 'ENOENT') {
        return { retryNow: false, error: null };
      }
      if (err?.code === 'EACCES') {
        return { retryNow: false, error: err };
      }
      return { retryNow: false, error: null };
    }

    try {
      fsApi.unlinkSync(tombstone);
    } catch {
      // Stale tombstone cleanup failure is non-fatal once renamed away from lockPath.
    }
    return { retryNow: true, error: null };
  }

  async function acquire(name, acquireOptions = {}) {
    fsApi.mkdirSync(lockDir, { recursive: true });
    const lockPath = resolveLockPath(name);
    const waitTimeoutMs = acquireOptions.waitTimeoutMs ?? 30_000;
    const pollMs = acquireOptions.pollMs ?? 200;
    const deadline = Date.now() + waitTimeoutMs;
    const token = randomUUID();
    const payload = JSON.stringify({
      pid: process.pid,
      token,
      command: acquireOptions.command || 'infra',
      host: os.hostname(),
      createdAt: new Date().toISOString()
    });

    while (true) {
      if (acquireOptions.signal?.aborted) {
        throw new Error('Aquisicao de lock cancelada.');
      }

      try {
        const fd = fsApi.openSync(lockPath, 'wx');
        try {
          fsApi.writeFileSync(fd, payload, 'utf8');
        } catch (writeErr) {
          try { fsApi.unlinkSync(lockPath); } catch {}
          throw writeErr;
        } finally {
          fsApi.closeSync(fd);
        }

        let released = false;
        const release = () => {
          if (released) return;
          released = true;
          try {
            const current = JSON.parse(fsApi.readFileSync(lockPath, 'utf8'));
            if (current.pid === process.pid && current.token === token) {
              fsApi.unlinkSync(lockPath);
            }
          } catch {
            // Lock already removed or unreadable.
          }
        };

        return { lockPath, token, release };
      } catch (err) {
        if (err?.code !== 'EEXIST') {
          throw err;
        }
        const staleCheck = tryBreakStaleLock(lockPath);
        if (staleCheck.error) {
          throw staleCheck.error;
        }
        if (Date.now() >= deadline) {
          const holder = (() => {
            try {
              return fsApi.readFileSync(lockPath, 'utf8').trim();
            } catch {
              return 'desconhecido';
            }
          })();
          const timeoutErr = new Error(`LOCK_CONTENTION: outra inicializacao em andamento (${lockPath}, holder=${holder}).`);
          timeoutErr.code = 'LOCK_CONTENTION';
          throw timeoutErr;
        }
        if (staleCheck.retryNow) {
          continue;
        }
        await sleep(pollMs, acquireOptions.signal);
      }
    }
  }

  async function withLock(name, fn, acquireOptions = {}) {
    const handle = await acquire(name, acquireOptions);
    const onExit = () => handle.release();
    process.once('exit', onExit);
    try {
      return await fn();
    } finally {
      process.removeListener('exit', onExit);
      handle.release();
    }
  }

  return { resolveLockPath, acquire, withLock };
}
