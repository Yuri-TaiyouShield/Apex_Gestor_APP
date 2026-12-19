import { randomUUID } from 'node:crypto';

const GENERIC_PLACEHOLDERS = new Set([
  'change_me_before_use',
  'change_me_before_use_unique_pepper',
  'replace-with-at-least-32-random-characters',
  'apex_test_only'
]);

/**
 * Structured logger with automatic secret masking and run correlation IDs.
 */
export function createLogger(options = {}) {
  const runId = options.runId || randomUUID();
  const verbose = Boolean(options.verbose);
  const sink = options.sink || ((level, formatted) => {
    if (level === 'error' || level === 'warn') {
      process.stderr.write(formatted + '\n');
    } else {
      process.stdout.write(formatted + '\n');
    }
  });
  const registeredSecrets = new Set();

  function registerSecret(value) {
    if (typeof value !== 'string') {
      return;
    }
    const trimmed = value.trim();
    if (trimmed.length < 4 || GENERIC_PLACEHOLDERS.has(trimmed.toLowerCase())) {
      return;
    }
    registeredSecrets.add(trimmed);
  }

  function maskText(input) {
    if (input === null || input === undefined) {
      return '';
    }
    let text = String(input);

    const sortedSecrets = [...registeredSecrets].sort((a, b) => b.length - a.length);
    for (const secret of sortedSecrets) {
      if (secret && text.includes(secret)) {
        text = text.split(secret).join('[REDACTED]');
      }
    }

    text = text
      .replace(/(["']?(?:MYSQL_PWD|MYSQL_PASSWORD|MYSQL_ROOT_PASSWORD|DB_PASSWORD|APEX_JWT_SECRET|JWT_SECRET|PRIVACY_HASH_PEPPER|PASSWORD)["']?\s*[:=]\s*)(?:"[^"]*"|'[^']*'|[^\s,;]+)/gi, '$1[REDACTED]')
      .replace(/(--password(?:=|\s+))(?:"[^"]*"|'[^']*'|\S+)/gi, '$1[REDACTED]')
      .replace(/((?:mysql|mysqldump|mysqladmin)(?:\.exe)?[^\r\n]*?\s-p)(?:"[^"]*"|'[^']*'|\S+)/gi, '$1[REDACTED]')
      .replace(/(Bearer\s+)[A-Za-z0-9._~+/-]+=*/gi, '$1[REDACTED]')
      .replace(/((?:jdbc:)?(?:mysql|postgres(?:ql)?|amqp|mongodb(?:\+srv)?|redis):\/\/[^:\s/]+:)([^@\s/]+)(@)/gi, '$1[REDACTED]$3');

    return text;
  }

  function emit(level, message, event = {}) {
    if (level === 'debug' && !verbose) {
      return;
    }
    const record = {
      timestamp: new Date().toISOString(),
      runId,
      level: level.toUpperCase(),
      phase: event.phase || null,
      operation: event.operation || null,
      service: event.service || null,
      previousState: event.previousState || null,
      currentState: event.currentState || null,
      result: event.result || null,
      durationMs: event.durationMs ?? null,
      exitCode: event.exitCode ?? null,
      message: maskText(message)
    };

    if (options.json) {
      sink(level, JSON.stringify(record));
      return;
    }

    const scopeParts = [record.phase, record.operation, record.service].filter(Boolean);
    const prefix = scopeParts.length > 0 ? `[${scopeParts.join(':')}]` : `[${record.level}]`;
    const stateSuffix = record.previousState || record.currentState
      ? ` (${record.previousState || '?'} -> ${record.currentState || '?'})`
      : '';
    const extraParts = [];
    if (record.result) extraParts.push(`result=${record.result}`);
    if (record.durationMs !== null) extraParts.push(`duration=${record.durationMs}ms`);
    if (record.exitCode !== null) extraParts.push(`exit=${record.exitCode}`);
    const suffix = extraParts.length > 0 ? ` [${extraParts.join(' ')}]` : '';
    sink(level, `${record.timestamp} ${prefix} ${record.message}${stateSuffix}${suffix}`);
  }

  return {
    runId,
    registerSecret,
    maskText,
    info: (msg, ev) => emit('info', msg, ev),
    warn: (msg, ev) => emit('warn', msg, ev),
    error: (msg, ev) => emit('error', msg, ev),
    debug: (msg, ev) => emit('debug', msg, ev),
    transition: (phase, operation, previousState, currentState, detail = {}) =>
      emit(detail.result === 'FAILED' ? 'warn' : 'info', detail.message || 'Estado atualizado', {
        phase,
        operation,
        service: detail.service,
        previousState,
        currentState,
        result: detail.result || 'OK',
        durationMs: detail.durationMs ?? null,
        exitCode: detail.exitCode ?? null
      })
  };
}
