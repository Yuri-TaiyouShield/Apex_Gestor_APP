const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const repoRoot = path.resolve(__dirname, '..');
const backendDir = path.join(repoRoot, 'Apex-Gestordemo');
const rawArgs = process.argv.slice(2);

const unsafeArgPattern = /[&|;><^%!\r\n"`\0]/;
for (const arg of rawArgs) {
  if (unsafeArgPattern.test(arg)) {
    console.error(`[run-maven] Argumento rejeitado por conter caractere de controle ou shell: ${arg.replace(/\0/g, '\\0')}`);
    process.exit(2);
  }
}

function resolveWindowsMavenLauncher() {
  const wrapper = path.join(backendDir, 'mvnw.cmd');
  if (fs.existsSync(wrapper)) {
    return wrapper;
  }
  const mavenHome = process.env.MAVEN_HOME || process.env.M2_HOME;
  if (mavenHome) {
    const candidate = path.join(mavenHome, 'bin', 'mvn.cmd');
    if (fs.existsSync(candidate)) {
      return candidate;
    }
  }
  console.error('[run-maven] Nem mvnw.cmd nem MAVEN_HOME/bin/mvn.cmd encontrados.');
  process.exit(1);
}

let executable;
let args;

if (process.platform === 'win32') {
  executable = process.env.ComSpec || 'cmd.exe';
  args = ['/d', '/c', resolveWindowsMavenLauncher(), ...rawArgs];
} else {
  const wrapper = path.join(backendDir, 'mvnw');
  if (!fs.existsSync(wrapper)) {
    console.error('[run-maven] mvnw nao encontrado no backend.');
    process.exit(1);
  }
  executable = wrapper;
  args = rawArgs;
}

const result = spawnSync(executable, args, {
  cwd: backendDir,
  stdio: 'inherit',
  shell: false
});

if (result.error) {
  console.error(`[run-maven] Falha ao executar Maven: ${result.error.message}`);
  process.exit(1);
}

process.exit(result.status ?? 1);
