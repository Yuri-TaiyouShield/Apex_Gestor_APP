import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createComposeRunner } from './compose-runner.mjs';
import { createDockerRuntime } from './docker-fsm.mjs';
import { runDoctor } from './doctor.mjs';
import { ALLOWED_DB_MODES, ALLOWED_ENVIRONMENTS, resolveInfraEnvironment } from './env-resolver.mjs';
import { createLogger } from './logger.mjs';
import { runProcess } from './process-runner.mjs';
import { verifySurefireReports } from './surefire-verifier.mjs';

const THIS_DIR = path.dirname(fileURLToPath(import.meta.url));
const DEFAULT_REPO_ROOT = path.resolve(THIS_DIR, '..', '..');

const HELP_TEXT = `ApexInfrastructureManager CLI

Uso:
  apex <comando> [opcoes]

Comandos:
  start | up        Inicializa Docker (se necessario), valida ambiente/portas e sobe Compose
  stop  | down      Para a stack preservando volumes persistentes (em test limpa containers tmpfs)
  status            Exibe status dos containers do ambiente selecionado
  logs              Exibe logs recentes (--service <nome> --tail <n>)
  doctor            Executa diagnostico nao-destrutivo completo de toolchain, Docker, MySQL84, .env e portas
  test              Executa auditorias estaticas, testes infra Node, frontend lint e Maven rapido
  test:mysql        Garante Docker ativo, executa integracao MySQL 8.4 Testcontainers e valida Surefire (0 skips)
  db:backup         Executa backup seguro (PowerShell no Windows / mysqldump em container)
  db:restore        Executa restore seguro com validacao SHA-256 e travas anti-producao

Opcoes:
  --env <dev|test|prod>        Ambiente alvo (padrao: dev ou APEX_ENV do .env)
  --db-mode <container|native> Modo de banco (padrao: container ou DB_MODE do .env)
  --env-file <caminho>         Arquivo .env alternativo
  --profile <nome>             Profile Compose adicional (pode repetir; padrao em up: full)
  --auto-port                  Realoca portas ocupadas automaticamente (nunca altera 3306)
  --timeout <ms>               Timeout global de operacao em ms (inteiro > 0)
  --no-docker-start            Nao tenta iniciar Docker automaticamente
  --service <nome>             Filtra servico em logs
  --tail <n>                   Linhas em logs (padrao: 100, inteiro > 0)
  --verbose                    Habilita logs de debug
  --json                       Saida estruturada em JSON
  -h, --help                   Exibe esta ajuda
`;

const BOOLEAN_FLAGS = new Set([
  '--auto-port',
  '--no-docker-start',
  '--verbose',
  '--json',
  '--skip-build',
  '--allow-data-loss',
  '--help'
]);

function expandInlineFlags(rawArgs) {
  const expanded = [];
  for (const token of rawArgs) {
    if (token.startsWith('--') && token.includes('=')) {
      const idx = token.indexOf('=');
      const flag = token.slice(0, idx);
      if (BOOLEAN_FLAGS.has(flag)) {
        throw new Error(`Flag booleana ${flag} nao aceita valor inline ('${token}').`);
      }
      expanded.push(flag, token.slice(idx + 1));
    } else {
      expanded.push(token);
    }
  }
  return expanded;
}

function requirePositiveInt(flag, raw) {
  if (!/^\d+$/.test(String(raw))) {
    throw new Error(`Valor invalido para ${flag}: '${raw}'. Informe um inteiro positivo.`);
  }
  const n = Number(raw);
  if (!Number.isSafeInteger(n) || n <= 0) {
    throw new Error(`Valor invalido para ${flag}: '${raw}'. Informe um inteiro maior que zero.`);
  }
  return n;
}

export function parseCliArgs(argv) {
  const args = expandInlineFlags(Array.isArray(argv) ? argv : []);
  const positionals = [];
  const profiles = [];
  const options = {
    env: undefined,
    dbMode: undefined,
    envFile: undefined,
    profiles,
    autoPort: false,
    timeoutMs: undefined,
    noDockerStart: false,
    service: undefined,
    tail: 100,
    verbose: false,
    json: false,
    skipBuild: false,
    help: false,
    backupFile: undefined,
    confirmDatabase: undefined,
    allowDataLoss: false
  };

  for (let i = 0; i < args.length; i++) {
    const token = args[i];
    if (token === '-h' || token === '--help') {
      options.help = true;
    } else if (token === '--auto-port') {
      options.autoPort = true;
    } else if (token === '--no-docker-start') {
      options.noDockerStart = true;
    } else if (token === '--verbose') {
      options.verbose = true;
    } else if (token === '--json') {
      options.json = true;
    } else if (token === '--skip-build') {
      options.skipBuild = true;
    } else if (token === '--allow-data-loss') {
      options.allowDataLoss = true;
    } else if (token === '--env' && i + 1 < args.length) {
      const val = String(args[++i]).trim().toLowerCase();
      if (!ALLOWED_ENVIRONMENTS.has(val)) {
        throw new Error(`Ambiente invalido '${val}'. Valores suportados: dev, test, prod.`);
      }
      options.env = val;
    } else if (token === '--db-mode' && i + 1 < args.length) {
      const val = String(args[++i]).trim().toLowerCase();
      if (!ALLOWED_DB_MODES.has(val)) {
        throw new Error(`Modo de banco invalido '${val}'. Valores suportados: container, native.`);
      }
      options.dbMode = val;
    } else if (token === '--env-file' && i + 1 < args.length) {
      options.envFile = args[++i];
    } else if (token === '--profile' && i + 1 < args.length) {
      profiles.push(args[++i]);
    } else if (token === '--timeout' && i + 1 < args.length) {
      options.timeoutMs = requirePositiveInt('--timeout', args[++i]);
    } else if (token === '--service' && i + 1 < args.length) {
      options.service = args[++i];
    } else if (token === '--tail' && i + 1 < args.length) {
      options.tail = requirePositiveInt('--tail', args[++i]);
    } else if (token === '--file' && i + 1 < args.length) {
      options.backupFile = args[++i];
    } else if (token === '--confirm-db' && i + 1 < args.length) {
      options.confirmDatabase = args[++i];
    } else if (!token.startsWith('-')) {
      positionals.push(token);
    } else {
      throw new Error(`Flag desconhecida ou valor ausente: ${token}`);
    }
  }

  return { command: positionals[0] || 'help', options };
}

export async function runCli(argv, deps = {}) {
  const repoRoot = deps.repoRoot || DEFAULT_REPO_ROOT;
  let parsed;
  try {
    parsed = parseCliArgs(argv);
  } catch (err) {
    process.stderr.write(`${err.message}\n`);
    return 2;
  }

  const { command, options } = parsed;
  if (options.help || command === 'help') {
    process.stdout.write(HELP_TEXT);
    return 0;
  }

  const logger = deps.logger || createLogger({ verbose: options.verbose, json: options.json });
  const runner = deps.runner || runProcess;
  const controller = new AbortController();
  const onSig = () => controller.abort();
  process.on('SIGINT', onSig);
  process.on('SIGTERM', onSig);

  const runOpts = { ...options, signal: controller.signal };
  const compose = deps.composeRunner || createComposeRunner({ repoRoot, logger, runner });

  try {
    if (command === 'start' || command === 'up') {
      const res = await compose.up(runOpts);
      if (options.json) process.stdout.write(JSON.stringify(res, null, 2) + '\n');
      else if (res.ok) process.stdout.write(`Stack '${res.resolved.projectName}' pronta: ${JSON.stringify(res.ports)}\n`);
      else process.stderr.write(`Falha (${res.stage}): ${(res.errors || []).join(' | ')}\n`);
      return res.ok ? 0 : 1;
    }

    if (command === 'stop' || command === 'down') {
      const res = await compose.stop(runOpts);
      if (options.json) process.stdout.write(JSON.stringify(res, null, 2) + '\n');
      else if (res.ok) process.stdout.write(`Stack interrompida (${res.stage}).\n`);
      else process.stderr.write(`Falha ao parar stack: ${(res.errors || []).join(' | ')}\n`);
      return res.ok ? 0 : 1;
    }

    if (command === 'status') {
      const res = await compose.status(runOpts);
      if (options.json) process.stdout.write(JSON.stringify(res, null, 2) + '\n');
      else if (res.ok) process.stdout.write(res.stdout + '\n');
      else process.stderr.write(`Falha status: ${(res.errors || []).join(' | ')}\n`);
      return res.ok ? 0 : 1;
    }

    if (command === 'logs') {
      const res = await compose.logs(runOpts);
      if (options.json) process.stdout.write(JSON.stringify(res, null, 2) + '\n');
      else if (res.ok) process.stdout.write(res.stdout + '\n');
      else process.stderr.write(`Falha logs: ${(res.errors || []).join(' | ')}\n`);
      return res.ok ? 0 : 1;
    }

    if (command === 'doctor') {
      const res = await (deps.doctorFn || runDoctor)({ ...runOpts, repoRoot, logger, runner });
      if (options.json) {
        process.stdout.write(JSON.stringify(res, null, 2) + '\n');
      } else {
        const c = res.checks;
        process.stdout.write([
          `=== ApexInfrastructureManager Doctor ===`,
          `Host: ${c.host.platform}/${c.host.arch} | Node ${c.host.node} | Java: ${c.host.javaOk ? c.host.javaLine : 'AUSENTE'}`,
          `Docker: CLI=${c.docker.cliInstalled} ComposeV2=${c.docker.composeReady} Daemon=${c.docker.daemonHealthy ? c.docker.serverVersion : 'OFFLINE'}`,
          `MySQL84 Nativo (127.0.0.1:3306): ${c.nativeMysql84.acceptingConnections ? 'ATIVO' : 'INATIVO'}`,
          `Ambiente (${c.environment.targetEnv}/${c.environment.dbMode}): ${c.environment.ok ? 'OK' : 'BLOQUEADO -> ' + c.environment.errors.join('; ')}`,
          `Portas: ${c.ports.ok ? JSON.stringify(c.ports.requested) : 'CONFLITO -> ' + c.ports.conflicts.map((x) => `${x.service}:${x.port}`).join(', ')}`,
          `Resultado Geral: ${res.ok ? 'APROVADO' : 'PENDENCIAS -> ' + res.blockers.join(' | ')}`
        ].join('\n') + '\n');
      }
      return res.ok ? 0 : 1;
    }

    if (command === 'test') {
      const lintStep = process.platform === 'win32'
        ? ['cmd.exe', ['/d', '/c', 'npm.cmd', '--prefix', 'Apex_Gestor', 'run', 'lint']]
        : ['npm', ['--prefix', 'Apex_Gestor', 'run', 'lint']];
      const steps = [
        ['node', ['scripts/audit-no-secrets.cjs']],
        ['node', ['scripts/audit-spring-data-jpa.cjs']],
        ['node', ['--test', 'scripts/infra/apex-infra.test.mjs']],
        lintStep,
        ['node', ['scripts/run-maven.cjs', 'test']]
      ];
      for (const [exe, cmdArgs] of steps) {
        const stepRes = await runner(exe, cmdArgs, { cwd: repoRoot, timeoutMs: options.timeoutMs ?? 300_000, signal: controller.signal });
        if (stepRes.exitCode !== 0 || stepRes.aborted || stepRes.timedOut) {
          process.stderr.write(`Falha em '${exe} ${cmdArgs.join(' ')}':\n${logger.maskText(stepRes.stderr || stepRes.stdout)}\n`);
          return stepRes.aborted ? 130 : 1;
        }
      }
      process.stdout.write('Suite rapida (auditorias + infra Node + frontend lint + Maven) executada com sucesso.\n');
      return 0;
    }

    if (command === 'test:mysql') {
      const dockerRt = deps.dockerRuntime || createDockerRuntime({ logger, runner });
      const ready = await dockerRt.ensureDockerReady({
        allowStart: !options.noDockerStart,
        timeoutMs: options.timeoutMs ?? 120_000,
        signal: controller.signal,
        repoRoot
      });
      if (!ready.ok) {
        process.stderr.write(`Docker indisponivel para test:mysql: ${ready.reason}\n`);
        return 1;
      }

      const startedAtMs = Date.now();
      const mvnRes = await runner('node', ['scripts/run-maven.cjs', '-Pmysql-integration', '-Dtest=MySqlOperationalFlowTests', 'test'], {
        cwd: repoRoot,
        timeoutMs: options.timeoutMs ?? 360_000,
        signal: controller.signal
      });
      if (mvnRes.exitCode !== 0 || mvnRes.aborted || mvnRes.timedOut) {
        process.stderr.write(`Maven MySQL integration falhou:\n${logger.maskText(mvnRes.stderr || mvnRes.stdout)}\n`);
        return mvnRes.aborted ? 130 : 1;
      }

      const verification = verifySurefireReports(
        [
          path.join(repoRoot, 'Apex-Gestordemo', 'target', 'surefire-reports'),
          path.join(repoRoot, 'Apex-Gestordemo', 'target', 'failsafe-reports')
        ],
        { failOnSkipped: true, minMtimeMs: startedAtMs - 1000 }
      );
      if (!verification.ok) {
        process.stderr.write(`Falha na verificacao Surefire/Failsafe (zero skips obrigatorio): ${verification.reasons.join(' | ')}\n`);
        return 1;
      }
      process.stdout.write(`MySQL 8.4 integration PASS: ${verification.totals.tests} testes, 0 falhas, 0 ignorados.\n`);
      return 0;
    }

    if (command === 'db:backup' || command === 'db:restore') {
      const resolvedEnv = resolveInfraEnvironment({
        repoRoot,
        env: options.env,
        dbMode: options.dbMode,
        envFile: options.envFile,
        logger
      });
      if (command === 'db:restore' && (options.env === 'prod' || resolvedEnv.targetEnv === 'prod')) {
        process.stderr.write('BLOQUEADO: db:restore e estritamente proibido no ambiente prod.\n');
        return 2;
      }
      if (process.platform !== 'win32') {
        process.stderr.write(`Comando '${command}' delega aos scripts PowerShell no Windows; em Linux/macOS utilize mysqldump/mysql diretamente no container apex-db.\n`);
        return 2;
      }
      const scriptName = command === 'db:backup' ? 'backup-mysql.ps1' : 'restore-mysql.ps1';
      const psArgs = ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', path.join(repoRoot, 'scripts', scriptName)];
      psArgs.push('-Mode', resolvedEnv.dbMode);
      if (options.envFile) {
        psArgs.push('-EnvFile', options.envFile);
      }

      if (resolvedEnv.dbMode === 'container') {
        const containerLookup = await compose.resolveDbContainerName(runOpts);
        if (!containerLookup.ok) {
          process.stderr.write(`${(containerLookup.errors || []).join(' | ')}\n`);
          return 1;
        }
        psArgs.push('-ContainerName', containerLookup.containerName);
      }

      if (command === 'db:restore') {
        if (!options.backupFile || !options.confirmDatabase) {
          process.stderr.write('db:restore exige --file <caminho.sql> --confirm-db <nome_banco> [--allow-data-loss].\n');
          return 2;
        }
        psArgs.push('-Environment', resolvedEnv.targetEnv);
        psArgs.push('-BackupFile', options.backupFile, '-ConfirmDatabase', options.confirmDatabase);
        if (options.allowDataLoss) psArgs.push('-AllowDataLoss');
      }
      const psRes = await runner('powershell.exe', psArgs, { cwd: repoRoot, timeoutMs: options.timeoutMs ?? 120_000, signal: controller.signal });
      process.stdout.write(logger.maskText(psRes.stdout));
      if (psRes.stderr) process.stderr.write(logger.maskText(psRes.stderr));
      if (psRes.aborted) return 130;
      if (psRes.timedOut) return 124;
      return psRes.exitCode;
    }

    process.stderr.write(`Comando desconhecido: '${command}'. Use --help para ver os comandos disponiveis.\n`);
    return 2;
  } catch (err) {
    process.stderr.write(`Erro na CLI: ${logger.maskText(err?.message || String(err))}\n`);
    return 1;
  } finally {
    process.off('SIGINT', onSig);
    process.off('SIGTERM', onSig);
  }
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  runCli(process.argv.slice(2))
    .then((code) => {
      process.exitCode = code;
    })
    .catch((err) => {
      process.stderr.write(`Erro fatal na CLI: ${err?.message || String(err)}\n`);
      process.exitCode = 1;
    });
}
