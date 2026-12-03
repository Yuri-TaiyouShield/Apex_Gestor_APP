import { spawn } from 'node:child_process';

/**
 * Decodes stdout/stderr buffers cleanly, normalizing Windows UTF-16LE (BOM or NUL-interleaved ASCII) to UTF-8 strings.
 */
export function decodeOutputBuffer(buf) {
  if (!buf || buf.length === 0) {
    return '';
  }
  const buffer = Buffer.isBuffer(buf) ? buf : Buffer.from(buf);

  if (buffer.length >= 2 && buffer[0] === 0xFF && buffer[1] === 0xFE) {
    return buffer.subarray(2).toString('utf16le').replace(/\0/g, '');
  }

  if (buffer.length >= 4 && buffer.length % 2 === 0) {
    let oddNulls = 0;
    const sampleLimit = Math.min(buffer.length, 64);
    for (let i = 1; i < sampleLimit; i += 2) {
      if (buffer[i] === 0) {
        oddNulls++;
      }
    }
    if (oddNulls >= Math.floor(sampleLimit / 4)) {
      return buffer.toString('utf16le').replace(/^\uFEFF/, '').replace(/\0/g, '');
    }
  }

  return buffer.toString('utf8').replace(/^\uFEFF/, '');
}

function assertSafeArgs(executable, args) {
  if (typeof executable !== 'string' || !executable.trim() || executable.includes('\0')) {
    throw new Error('Executavel invalido para subprocesso.');
  }
  if (!Array.isArray(args)) {
    throw new Error('Argumentos de subprocesso devem formar um array.');
  }
  for (const arg of args) {
    if (typeof arg !== 'string' || arg.includes('\0')) {
      throw new Error('Argumento de subprocesso contem byte nulo ou tipo invalido.');
    }
  }
}

/**
 * Terminates a process and escalates with SIGKILL / taskkill /T /F when needed.
 */
export function terminateProcessTree(pid, platform = process.platform) {
  if (!pid || pid <= 0) {
    return null;
  }
  try {
    if (platform === 'win32') {
      const killer = spawn('taskkill.exe', ['/PID', String(pid), '/T', '/F'], {
        shell: false,
        windowsHide: true,
        stdio: 'ignore'
      });
      killer.on('error', () => {});
      killer.unref();
      return null;
    }
    process.kill(pid, 'SIGTERM');
    const killTimer = setTimeout(() => {
      try {
        process.kill(pid, 'SIGKILL');
      } catch {
        // Process already terminated.
      }
    }, 1500);
    killTimer.unref();
    return killTimer;
  } catch {
    return null;
  }
}

/**
 * Executes a subprocess strictly with shell: false, timeouts, AbortSignal support, and UTF-16LE/WSL normalization.
 */
export function runProcess(executable, args = [], options = {}) {
  const timeoutMs = options.timeoutMs ?? 30_000;
  const startedAt = Date.now();
  const env = {
    ...process.env,
    WSL_UTF8: '1',
    ...(options.env || {})
  };

  return new Promise((resolve, reject) => {
    try {
      assertSafeArgs(executable, args);
    } catch (err) {
      reject(err);
      return;
    }

    let stdoutChunks = [];
    let stderrChunks = [];
    let settled = false;
    let timedOut = false;
    let aborted = false;
    let timer = null;
    let killEscalationTimer = null;

    if (options.signal?.aborted) {
      resolve({
        exitCode: 130,
        stdout: '',
        stderr: 'Operacao cancelada antes da execucao.',
        timedOut: false,
        aborted: true,
        durationMs: 0,
        errorCode: 'ABORTED'
      });
      return;
    }

    let child;
    try {
      child = spawn(executable, args, {
        cwd: options.cwd || process.cwd(),
        env,
        shell: false,
        windowsHide: true,
        stdio: ['pipe', 'pipe', 'pipe']
      });
    } catch (err) {
      resolve({
        exitCode: 1,
        stdout: '',
        stderr: err.message,
        timedOut: false,
        aborted: false,
        durationMs: Date.now() - startedAt,
        errorCode: err.code || 'SPAWN_ERROR'
      });
      return;
    }

    const onAbort = () => {
      aborted = true;
      killEscalationTimer = terminateProcessTree(child.pid, options.platform || process.platform);
    };

    const cleanup = () => {
      if (timer) clearTimeout(timer);
      if (killEscalationTimer) clearTimeout(killEscalationTimer);
      if (options.signal) options.signal.removeEventListener('abort', onAbort);
    };

    const finish = (code, err = null) => {
      if (settled) return;
      settled = true;
      cleanup();
      const resolvedCode = code !== null && code !== undefined
        ? code
        : (aborted ? 130 : (timedOut ? 124 : (err ? 1 : 0)));
      resolve({
        exitCode: resolvedCode,
        stdout: decodeOutputBuffer(Buffer.concat(stdoutChunks)),
        stderr: err
          ? `${decodeOutputBuffer(Buffer.concat(stderrChunks))}${stderrChunks.length ? '\n' : ''}${err.message}`
          : decodeOutputBuffer(Buffer.concat(stderrChunks)),
        timedOut,
        aborted,
        durationMs: Date.now() - startedAt,
        errorCode: err?.code || (aborted ? 'ABORTED' : timedOut ? 'TIMEOUT' : null)
      });
    };

    if (options.signal) {
      options.signal.addEventListener('abort', onAbort, { once: true });
    }

    if (timeoutMs > 0) {
      timer = setTimeout(() => {
        timedOut = true;
        killEscalationTimer = terminateProcessTree(child.pid, options.platform || process.platform);
      }, timeoutMs);
    }

    child.stdout.on('data', (chunk) => stdoutChunks.push(chunk));
    child.stderr.on('data', (chunk) => stderrChunks.push(chunk));
    child.stdin.on('error', () => {});

    try {
      if (options.input !== undefined && options.input !== null) {
        child.stdin.write(options.input);
      }
      child.stdin.end();
    } catch {
      // Child already closed stdin pipe.
    }

    child.on('error', (err) => finish(1, err));
    child.on('close', (code) => finish(code));
  });
}

/**
 * Launches a user-space background GUI or daemon launcher without shell interpolation or elevation.
 */
export function spawnDetachedProcess(executable, args = [], options = {}) {
  return new Promise((resolve, reject) => {
    try {
      assertSafeArgs(executable, args);
    } catch (err) {
      reject(err);
      return;
    }

    try {
      const child = spawn(executable, args, {
        cwd: options.cwd || process.cwd(),
        env: { ...process.env, WSL_UTF8: '1', ...(options.env || {}) },
        shell: false,
        detached: true,
        windowsHide: true,
        stdio: 'ignore'
      });
      let settled = false;
      child.once('error', (err) => {
        if (settled) return;
        settled = true;
        resolve({ launched: false, pid: null, error: err.message, errorCode: err.code || 'SPAWN_ERROR' });
      });
      child.once('spawn', () => {
        if (settled) return;
        settled = true;
        child.unref();
        resolve({ launched: true, pid: child.pid || null, error: null, errorCode: null });
      });
    } catch (err) {
      resolve({ launched: false, pid: null, error: err.message, errorCode: err.code || 'SPAWN_ERROR' });
    }
  });
}
