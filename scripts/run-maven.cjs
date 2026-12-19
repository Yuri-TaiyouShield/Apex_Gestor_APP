const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const repoRoot = path.resolve(__dirname, '..');
const backendDir = path.join(repoRoot, 'Apex-Gestordemo');
const rawArgs = process.argv.slice(2);

const ALLOWED_FIXED_ARGS = new Set([
  '-B',
  '-q',
  '-e',
  '-DskipTests',
  '-DskipITs',
  '-Pmysql-integration',
  'clean',
  'compile',
  'test-compile',
  'test',
  'verify',
  'package',
  'jacoco:report',
  'jacoco:check',
  'dependency:resolve',
  'dependency:go-offline',
  'spring-boot:run'
]);
const ALLOWED_DYNAMIC_RE = /^(?:-Dtest=[A-Za-z0-9_.*,$+#-]+|-Dit\.test=[A-Za-z0-9_.*,$+#-]+|-DfailIfNoTests=(?:true|false)|-Dmaven\.test\.skip=(?:true|false)|-D[A-Za-z0-9_.-]+=[A-Za-z0-9._:+\/@,-]+)$/;
const SAFE_CHAR_TABLE = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_.*,$+#-/:=@';
const SAFE_CHAR_MAP = new Map(Array.from(SAFE_CHAR_TABLE, (ch) => [ch, ch]));

function reconstructCleanArg(value) {
  let clean = '';
  for (let i = 0; i < value.length; i += 1) {
    const ch = SAFE_CHAR_MAP.get(value[i]);
    if (ch === undefined) {
      return null;
    }
    clean += ch;
  }
  return clean;
}

const safeArgs = [];
for (const arg of rawArgs) {
  if (typeof arg !== 'string' || arg.includes('..')) {
    console.error(`[run-maven] Argumento rejeitado: ${String(arg).replace(/[\0\r\n]/g, '')}`);
    process.exit(2);
  }
  if (ALLOWED_FIXED_ARGS.has(arg)) {
    // Use canonical literal from allowlist so tainted argv never flows into spawnSync
    for (const allowed of ALLOWED_FIXED_ARGS) {
      if (allowed === arg) {
        safeArgs.push(allowed);
        break;
      }
    }
    continue;
  }
  if (!ALLOWED_DYNAMIC_RE.test(arg)) {
    console.error(`[run-maven] Argumento rejeitado por nao constar na allowlist: ${arg.replace(/[\0\r\n]/g, '')}`);
    process.exit(2);
  }
  const cleanDynamicArg = reconstructCleanArg(arg);
  if (cleanDynamicArg === null) {
    console.error(`[run-maven] Argumento rejeitado por caractere fora da allowlist: ${arg.replace(/[\0\r\n]/g, '')}`);
    process.exit(2);
  }
  safeArgs.push(cleanDynamicArg);
}

let result;
if (process.platform === 'win32') {
  const winWrapper = path.join(backendDir, 'mvnw.cmd');
  if (!fs.existsSync(winWrapper)) {
    console.error('[run-maven] mvnw.cmd nao encontrado no backend.');
    process.exit(1);
  }
  result = spawnSync('cmd.exe', ['/d', '/c', 'mvnw.cmd', ...safeArgs], {
    cwd: backendDir,
    stdio: 'inherit',
    shell: false
  });
} else {
  const posixWrapper = path.join(backendDir, 'mvnw');
  if (!fs.existsSync(posixWrapper)) {
    console.error('[run-maven] mvnw nao encontrado no backend.');
    process.exit(1);
  }
  result = spawnSync('./mvnw', safeArgs, {
    cwd: backendDir,
    stdio: 'inherit',
    shell: false
  });
}

if (result.error) {
  console.error(`[run-maven] Falha ao executar Maven: ${result.error.message}`);
  process.exit(1);
}

process.exit(result.status ?? 1);
