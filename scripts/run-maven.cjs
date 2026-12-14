const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const repoRoot = path.resolve(__dirname, '..');
const backendDir = path.join(repoRoot, 'Apex-Gestordemo');
const rawArgs = process.argv.slice(2);

const SAFE_ARG_RE = /^[A-Za-z0-9._:=+\/@,-]+$/;
const safeArgs = [];
for (const arg of rawArgs) {
  if (typeof arg !== 'string' || !SAFE_ARG_RE.test(arg) || arg.includes('..')) {
    console.error(`[run-maven] Argumento rejeitado por conter caractere nao permitido: ${String(arg).replace(/[\0\r\n]/g, '')}`);
    process.exit(2);
  }
  safeArgs.push(arg);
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
