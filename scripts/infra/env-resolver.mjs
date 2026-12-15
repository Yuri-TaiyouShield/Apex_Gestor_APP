import { randomBytes } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

export const ALLOWED_ENVIRONMENTS = new Set(['dev', 'test', 'prod']);
export const ALLOWED_DB_MODES = new Set(['container', 'native']);

const PLACEHOLDER_VALUES = new Set([
  'change_me_before_use',
  'change_me_before_use_unique_pepper',
  'replace-with-at-least-32-random-characters',
  'replace-with-random-privacy-pepper-before-prod',
  'apex_test_only',
  'changeme',
  'secret'
]);

function buildEphemeralTestDefaults() {
  const token = () => randomBytes(24).toString('hex');
  const defaults = {
    DB_NAME: 'apex_db',
    CONTAINER_DB_USERNAME: 'apex_app',
    TEST_DB_PORT: '2715',
    TEST_API_PORT: '18080',
    TEST_WEB_PORT: '14200',
    TEST_WEB_STAFF_PORT: '14201'
  };
  for (const secretKey of ['DB_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'APEX_JWT_SECRET']) {
    defaults[secretKey] = token();
  }
  return defaults;
}

/**
 * Parses a .env file into a plain object without mutating process.env or logging values.
 */
export function parseDotEnvContent(content) {
  const result = {};
  if (typeof content !== 'string' || !content) {
    return result;
  }
  const lines = content.split(/\r?\n/);
  for (const rawLine of lines) {
    const trimmed = rawLine.trim();
    if (!trimmed || trimmed.startsWith('#')) {
      continue;
    }
    const clean = trimmed.startsWith('export ') ? trimmed.slice(7).trim() : trimmed;
    const eqIdx = clean.indexOf('=');
    if (eqIdx <= 0) {
      continue;
    }
    const key = clean.slice(0, eqIdx).trim();
    let val = clean.slice(eqIdx + 1).trimStart();
    if (val.startsWith('#')) {
      val = '';
    } else {
      const quote = (val.startsWith('"') || val.startsWith("'")) ? val[0] : null;
      if (quote) {
        const endQuoteIdx = val.indexOf(quote, 1);
        val = endQuoteIdx > 0 ? val.slice(1, endQuoteIdx) : val.slice(1);
      } else {
        const commentIdx = val.search(/\s+#/);
        if (commentIdx >= 0) {
          val = val.slice(0, commentIdx);
        }
        val = val.trim();
      }
    }
    result[key] = val;
  }
  return result;
}

export function isPlaceholderSecret(value) {
  if (typeof value !== 'string') {
    return true;
  }
  const trimmed = value.trim();
  if (!trimmed) {
    return true;
  }
  const lower = trimmed.toLowerCase();
  return PLACEHOLDER_VALUES.has(lower) || lower.startsWith('change_me') || lower.startsWith('replace-with');
}

function parsePort(raw, fallback) {
  const n = Number(raw);
  if (Number.isInteger(n) && n >= 1 && n <= 65535) {
    return n;
  }
  return fallback;
}

/**
 * Resolves runtime environment, database mode, Compose files, port targets, and fail-closed security gates.
 */
export function resolveInfraEnvironment(options = {}) {
  const repoRoot = options.repoRoot || process.cwd();
  const fsApi = options.fsApi || fs;
  const processEnv = options.processEnv || process.env;
  const logger = options.logger;

  const envFilePath = options.envFile
    ? path.resolve(repoRoot, options.envFile)
    : path.join(repoRoot, '.env');
  const envFileExists = fsApi.existsSync(envFilePath);
  const fileEnv = envFileExists ? parseDotEnvContent(fsApi.readFileSync(envFilePath, 'utf8')) : {};

  // Precedence: explicit CLI overrides > processEnv > .env file
  const merged = {
    ...fileEnv,
    ...Object.fromEntries(Object.entries(processEnv).filter(([, v]) => v !== undefined)),
    ...(options.overrides || {})
  };

  const targetEnv = String(options.env || merged.APEX_ENV || 'dev').trim().toLowerCase();
  if (!ALLOWED_ENVIRONMENTS.has(targetEnv)) {
    throw new Error(`Ambiente invalido '${targetEnv}'. Valores suportados: dev, test, prod.`);
  }

  const dbMode = String(options.dbMode || merged.DB_MODE || 'container').trim().toLowerCase();
  if (!ALLOWED_DB_MODES.has(dbMode)) {
    throw new Error(`Modo de banco invalido '${dbMode}'. Valores suportados: container, native.`);
  }

  const effectiveEnv = {
    ...merged,
    APEX_ENV: targetEnv,
    DB_MODE: dbMode
  };
  if (targetEnv === 'test') {
    const testDefaults = buildEphemeralTestDefaults();
    for (const [k, v] of Object.entries(testDefaults)) {
      const current = effectiveEnv[k];
      const invalidJwtInTest = k === 'APEX_JWT_SECRET' && (typeof current !== 'string' || current.trim().length < 32 || /\s/.test(current));
      if (!current || isPlaceholderSecret(current) || invalidJwtInTest) {
        effectiveEnv[k] = v;
      }
    }
  }

  // Register only real sensitive values (never placeholders) for automatic masking.
  if (logger?.registerSecret) {
    for (const key of ['DB_PASSWORD', 'MYSQL_ROOT_PASSWORD', 'APEX_JWT_SECRET', 'APEX_PRIVACY_HASH_PEPPER', 'RABBITMQ_PASS']) {
      if (effectiveEnv[key] && !isPlaceholderSecret(effectiveEnv[key])) {
        logger.registerSecret(effectiveEnv[key]);
      }
    }
  }

  const errors = [];
  const warnings = [];

  if (targetEnv === 'prod' && dbMode !== 'container') {
    errors.push('Modo de banco native nao e suportado em producao; compose.prod.yaml exige dbMode=container.');
  }

  const rawDbUser = String(effectiveEnv.DB_USERNAME || '').trim();
  const rawContainerUser = String(effectiveEnv.CONTAINER_DB_USERNAME || '').trim();

  if (targetEnv === 'prod' && (rawDbUser === 'root' || rawContainerUser === 'root')) {
    errors.push('Usuario root (DB_USERNAME ou CONTAINER_DB_USERNAME) e estritamente proibido em producao.');
  } else if (dbMode === 'container' && ((rawDbUser === 'root' && !rawContainerUser) || rawContainerUser === 'root')) {
    effectiveEnv.CONTAINER_DB_USERNAME = 'apex_app';
    warnings.push('Usuario root detectado para ambiente containerizado; utilizando usuario nao-root apex_app.');
  }

  if (targetEnv !== 'test') {
    if (!envFileExists && (!effectiveEnv.DB_PASSWORD || !effectiveEnv.APEX_JWT_SECRET)) {
      errors.push(`Arquivo ${envFilePath} ausente e variaveis obrigatorias (DB_PASSWORD, APEX_JWT_SECRET) nao definidas.`);
    }
    if (isPlaceholderSecret(effectiveEnv.DB_PASSWORD)) {
      errors.push('DB_PASSWORD ausente ou usando placeholder generico de .env.example.');
    }
    const jwtRaw = String(effectiveEnv.APEX_JWT_SECRET || '');
    if (isPlaceholderSecret(jwtRaw) || jwtRaw.trim().length < 32 || /\s/.test(jwtRaw.trim())) {
      errors.push('APEX_JWT_SECRET ausente, placeholder, menor que 32 caracteres ou contendo espacos.');
    }
  }

  if (targetEnv === 'prod') {
    if (isPlaceholderSecret(effectiveEnv.MYSQL_ROOT_PASSWORD)) {
      errors.push('MYSQL_ROOT_PASSWORD obrigatorio e nao-generico em producao.');
    }
    if (isPlaceholderSecret(effectiveEnv.APEX_PRIVACY_HASH_PEPPER)) {
      errors.push('APEX_PRIVACY_HASH_PEPPER obrigatorio e nao-generico em producao.');
    }
    const corsRaw = String(effectiveEnv.APEX_CORS_ALLOWED_ORIGINS || '').trim();
    if (!corsRaw) {
      errors.push('APEX_CORS_ALLOWED_ORIGINS obrigatorio explicitamente em producao.');
    } else if (corsRaw.includes('*') || /http:\/\/(localhost|127\.0\.0\.1|\[::1\])/i.test(corsRaw)) {
      errors.push('APEX_CORS_ALLOWED_ORIGINS em producao nao pode conter wildcard (*) nem HTTP loopback.');
    }
  }

  const composeFiles = [path.join(repoRoot, 'compose.yaml')];
  if (targetEnv === 'dev') composeFiles.push(path.join(repoRoot, 'compose.dev.yaml'));
  if (targetEnv === 'test') composeFiles.push(path.join(repoRoot, 'compose.test.yaml'));
  if (targetEnv === 'prod') composeFiles.push(path.join(repoRoot, 'compose.prod.yaml'));

  const ports = targetEnv === 'test'
    ? {
        db: parsePort(effectiveEnv.TEST_DB_PORT, 2715),
        api: parsePort(effectiveEnv.TEST_API_PORT, 18080),
        webClient: parsePort(effectiveEnv.TEST_WEB_PORT, 14200),
        webStaff: parsePort(effectiveEnv.TEST_WEB_STAFF_PORT, 14201)
      }
    : targetEnv === 'prod'
      ? {
          db: null,
          api: null,
          webClient: parsePort(effectiveEnv.HOST_WEB_CLIENT_PORT, 8081),
          webStaff: parsePort(effectiveEnv.HOST_WEB_STAFF_PORT, 8082)
        }
      : {
          db: dbMode === 'native' ? parsePort(effectiveEnv.DB_PORT, 3306) : parsePort(effectiveEnv.HOST_DB_PORT, 2705),
          api: parsePort(effectiveEnv.HOST_API_PORT, 8080),
          webClient: parsePort(effectiveEnv.HOST_WEB_CLIENT_PORT, 4201),
          webStaff: parsePort(effectiveEnv.HOST_WEB_STAFF_PORT, 4200)
        };

  return {
    ok: errors.length === 0,
    targetEnv,
    dbMode,
    envFilePath: envFileExists ? envFilePath : null,
    composeFiles,
    projectName: `apex-gestor-${targetEnv}`,
    ports,
    envVars: effectiveEnv,
    errors,
    warnings
  };
}
