import http from 'node:http';
import https from 'node:https';
import { computeEqualJitterDelayMs } from './docker-fsm.mjs';
import { isTcpPortOpen } from './port-probe.mjs';

function sleepWithSignal(ms, signal) {
  return new Promise((resolve) => {
    if (signal?.aborted) {
      resolve(false);
      return;
    }
    const timer = setTimeout(() => {
      if (signal) signal.removeEventListener('abort', onAbort);
      resolve(true);
    }, ms);
    const onAbort = () => {
      clearTimeout(timer);
      resolve(false);
    };
    if (signal) {
      signal.addEventListener('abort', onAbort, { once: true });
    }
  });
}

/**
 * Performs a single HTTP(S) GET probe without throwing on invalid URLs, stream errors, or non-2xx responses.
 */
export function httpGetProbe(url, options = {}) {
  const timeoutMs = options.timeoutMs ?? 3000;
  const signal = options.signal;

  if (signal?.aborted) {
    return Promise.resolve({ ok: false, statusCode: null, body: '', error: 'Operacao cancelada.' });
  }

  let parsedUrl;
  try {
    parsedUrl = new URL(url);
  } catch (err) {
    return Promise.resolve({ ok: false, statusCode: null, body: '', error: err.message });
  }

  const client = parsedUrl.protocol === 'https:' ? https : http;

  return new Promise((resolve) => {
    let settled = false;
    let req = null;

    const onAbort = () => {
      if (req) req.destroy(new Error('Operacao cancelada.'));
      finish({ ok: false, statusCode: null, body: '', error: 'Operacao cancelada.' });
    };

    const finish = (result) => {
      if (settled) return;
      settled = true;
      if (signal) signal.removeEventListener('abort', onAbort);
      resolve(result);
    };

    if (signal) {
      signal.addEventListener('abort', onAbort, { once: true });
    }

    try {
      req = client.get(parsedUrl, { timeout: timeoutMs }, (res) => {
        let body = '';
        res.on('data', (chunk) => {
          if (body.length < 16384) {
            body += chunk.toString('utf8');
          }
        });
        res.on('error', (err) => {
          finish({ ok: false, statusCode: res.statusCode ?? null, body, error: err.message });
        });
        res.on('end', () => {
          finish({
            ok: res.statusCode >= 200 && res.statusCode < 300,
            statusCode: res.statusCode,
            body,
            error: null
          });
        });
      });

      req.on('error', (err) => {
        finish({ ok: false, statusCode: null, body: '', error: err.message });
      });

      req.on('timeout', () => {
        req.destroy();
        finish({ ok: false, statusCode: null, body: '', error: `Timeout (${timeoutMs}ms)` });
      });
    } catch (err) {
      finish({ ok: false, statusCode: null, body: '', error: err.message });
    }
  });
}

/**
 * Waits until an HTTP endpoint returns HTTP 200 (and optional JSON status === 'UP') using Equal Jitter backoff.
 */
export async function waitForHttpHealth(url, options = {}) {
  const timeoutMs = options.timeoutMs ?? 60_000;
  const maxDelayMs = options.maxDelayMs ?? 3000;
  const baseDelayMs = options.baseDelayMs ?? 400;
  const requireUpJson = Boolean(options.requireUpJson);
  const httpFn = options.httpGet || httpGetProbe;
  const sleepFn = options.sleep || sleepWithSignal;
  const nowFn = options.now || Date.now;
  const signal = options.signal;

  const startedAt = nowFn();
  let attempt = 0;
  let lastResult = null;

  while (nowFn() - startedAt < timeoutMs) {
    if (signal?.aborted) {
      return { ok: false, aborted: true, attempts: attempt, durationMs: nowFn() - startedAt, lastResult };
    }
    attempt++;
    const res = await httpFn(url, { timeoutMs: Math.min(3000, timeoutMs), signal });
    lastResult = res;

    if (signal?.aborted) {
      return { ok: false, aborted: true, attempts: attempt, durationMs: nowFn() - startedAt, lastResult };
    }

    if (res.ok && res.statusCode === 200) {
      if (!requireUpJson) {
        return { ok: true, aborted: false, attempts: attempt, durationMs: nowFn() - startedAt, lastResult: res };
      }
      try {
        const parsed = JSON.parse(res.body);
        if (String(parsed?.status || '').toUpperCase() === 'UP') {
          return { ok: true, aborted: false, attempts: attempt, durationMs: nowFn() - startedAt, lastResult: res };
        }
      } catch {
        // Non-JSON or incomplete payload; keep polling until timeout.
      }
    }

    const remaining = timeoutMs - (nowFn() - startedAt);
    if (remaining <= 0) {
      break;
    }
    const delay = Math.min(remaining, computeEqualJitterDelayMs(attempt - 1, baseDelayMs, maxDelayMs));
    const slept = await sleepFn(delay, signal);
    if (slept === false || signal?.aborted) {
      return { ok: false, aborted: true, attempts: attempt, durationMs: nowFn() - startedAt, lastResult };
    }
  }

  return { ok: false, aborted: Boolean(signal?.aborted), attempts: attempt, durationMs: nowFn() - startedAt, lastResult };
}

/**
 * Waits until a TCP port accepts connections using Equal Jitter backoff.
 */
export async function waitForTcpPort(host, port, options = {}) {
  const timeoutMs = options.timeoutMs ?? 45_000;
  const tcpFn = options.tcpProbe || isTcpPortOpen;
  const sleepFn = options.sleep || sleepWithSignal;
  const nowFn = options.now || Date.now;
  const signal = options.signal;

  const startedAt = nowFn();
  let attempt = 0;

  while (nowFn() - startedAt < timeoutMs) {
    if (signal?.aborted) {
      return { ok: false, aborted: true, attempts: attempt, durationMs: nowFn() - startedAt };
    }
    attempt++;
    const open = await tcpFn(port, host, 1000, signal);
    if (signal?.aborted) {
      return { ok: false, aborted: true, attempts: attempt, durationMs: nowFn() - startedAt };
    }
    if (open) {
      return { ok: true, aborted: false, attempts: attempt, durationMs: nowFn() - startedAt };
    }
    const remaining = timeoutMs - (nowFn() - startedAt);
    if (remaining <= 0) {
      break;
    }
    const delay = Math.min(remaining, computeEqualJitterDelayMs(attempt - 1, 400, 2500));
    const slept = await sleepFn(delay, signal);
    if (slept === false || signal?.aborted) {
      return { ok: false, aborted: true, attempts: attempt, durationMs: nowFn() - startedAt };
    }
  }

  return { ok: false, aborted: Boolean(signal?.aborted), attempts: attempt, durationMs: nowFn() - startedAt };
}
