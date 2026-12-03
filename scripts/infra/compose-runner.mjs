import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createDockerRuntime } from './docker-fsm.mjs';
import { resolveInfraEnvironment } from './env-resolver.mjs';
import { waitForHttpHealth } from './health-probe.mjs';
import { createLogger } from './logger.mjs';
import { resolveHostPorts } from './port-probe.mjs';
import { runProcess } from './process-runner.mjs';

/**
 * Creates an empty temporary .env file when no repo .env exists so Docker Compose
 * never leaks host env vars like CommonProgramFiles(x86) to disk nor reads an unintended cwd .env.
 */
function createEmptyIsolationEnvFile() {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'apex-compose-empty-'));
  const filePath = path.join(tmpDir, '.env');
  fs.writeFileSync(filePath, '# ephemeral empty env-file (vars supplied strictly in memory)\n', { encoding: 'utf8', mode: 0o600 });
  return { tmpDir, filePath };
}

function buildPortOverrides(targetEnv, ports) {
  if (!ports) return {};
  if (targetEnv === 'test') {
    return {
      TEST_DB_PORT: String(ports.db ?? 2715),
      TEST_API_PORT: String(ports.api ?? 18080),
      TEST_WEB_PORT: String(ports.webClient ?? 14200),
      TEST_WEB_STAFF_PORT: String(ports.webStaff ?? 14201)
    };
  }
  if (targetEnv === 'prod') {
    return {
      HOST_WEB_CLIENT_PORT: String(ports.webClient ?? 8081),
      HOST_WEB_STAFF_PORT: String(ports.webStaff ?? 8082)
    };
  }
  return {
    HOST_DB_PORT: String(ports.db ?? 2705),
    HOST_API_PORT: String(ports.api ?? 8080),
    HOST_WEB_CLIENT_PORT: String(ports.webClient ?? 4201),
    HOST_WEB_STAFF_PORT: String(ports.webStaff ?? 4200)
  };
}

function buildComposeBaseArgs(resolved, envFileOverride, profiles = []) {
  const args = ['compose'];
  const effectiveEnvFile = envFileOverride || resolved.envFilePath;
  if (effectiveEnvFile) {
    args.push('--env-file', effectiveEnvFile);
  }
  args.push('-p', resolved.projectName);
  for (const f of resolved.composeFiles) {
    args.push('-f', f);
  }
  for (const prof of profiles) {
    if (prof) args.push('--profile', prof);
  }
  return args;
}

async function stopLegacyDbIfBlocking(runner, logger) {
  const inspect = await runner('docker', ['inspect', '-f', '{{.State.Running}}|{{.HostConfig.RestartPolicy.Name}}', 'apex-gestor-db'], { timeoutMs: 10_000 });
  if (inspect.exitCode !== 0) {
    return false;
  }
  const [running] = inspect.stdout.trim().split('|');
  if (running === 'true') {
    logger.warn('Container legado apex-gestor-db ativo na porta 2705; desabilitando auto-restart e parando preservando seu volume.', {
      phase: 'compose',
      operation: 'legacy-isolation'
    });
    await runner('docker', ['update', '--restart=no', 'apex-gestor-db'], { timeoutMs: 10_000 });
    await runner('docker', ['stop', 'apex-gestor-db'], { timeoutMs: 25_000 });
    return true;
  }
  return false;
}

/**
 * Orchestrates Compose stack lifecycle safely across dev, test, and prod without deleting persistent volumes.
 */
export function createComposeRunner(deps = {}) {
  const repoRoot = deps.repoRoot || process.cwd();
  const logger = deps.logger || createLogger();
  const runner = deps.runner || runProcess;
  const dockerRuntime = deps.dockerRuntime || createDockerRuntime({ logger, runner });
  const envResolver = deps.envResolver || resolveInfraEnvironment;
  const portResolver = deps.portResolver || resolveHostPorts;
  const httpHealthWaiter = deps.httpHealthWaiter || waitForHttpHealth;

  async function ensureValidEnvAndDocker(options = {}, { requireDocker = true, startDocker = true } = {}) {
    const resolved = envResolver({
      repoRoot,
      env: options.env,
      dbMode: options.dbMode,
      envFile: options.envFile,
      logger
    });

    if (!resolved.ok) {
      return { ok: false, stage: 'env-validation', resolved, docker: null, errors: resolved.errors };
    }

    for (const w of resolved.warnings) {
      logger.warn(w, { phase: 'env', operation: 'resolve' });
    }

    if (!requireDocker) {
      return { ok: true, stage: 'ready', resolved, docker: null, errors: [] };
    }

    const dockerRes = await dockerRuntime.ensureDockerReady({
      allowStart: startDocker && !options.noDockerStart,
      timeoutMs: options.timeoutMs ?? 120_000,
      signal: options.signal,
      repoRoot
    });

    if (!dockerRes.ok) {
      return {
        ok: false,
        stage: 'docker-ready',
        resolved,
        docker: dockerRes,
        errors: [dockerRes.reason || `Docker indisponivel (${dockerRes.state})`, ...(dockerRes.remediation || [])]
      };
    }

    return { ok: true, stage: 'ready', resolved, docker: dockerRes, errors: [] };
  }

  async function up(options = {}) {
    const prep = await ensureValidEnvAndDocker(options, { requireDocker: true, startDocker: true });
    if (!prep.ok) {
      return prep;
    }
    const { resolved } = prep;

    if (resolved.dbMode === 'native') {
      return {
        ok: false,
        stage: 'db-mode-unsupported',
        resolved,
        errors: [
          'compose up com --db-mode native nao e suportado para evitar colisao com MySQL84 na porta 3306 (compose.yaml depende do servico containerizado apex-db).',
          'Para usar MySQL84 nativo na 3306, execute o backend na JVM local (`npm run dev:backend`) ou use `--db-mode container` (padrao do Compose).'
        ]
      };
    }

    const profiles = Array.isArray(options.profiles) && options.profiles.length > 0
      ? options.profiles
      : ['full'];

    if (resolved.targetEnv === 'dev') {
      await stopLegacyDbIfBlocking(runner, logger);
    }

    const requestedPorts = { ...resolved.ports };
    if (!profiles.includes('full') && !profiles.includes('e2e')) {
      requestedPorts.webStaff = null;
    }

    const portRes = await portResolver(requestedPorts, {
      allowAutoPort: Boolean(options.autoPort),
      dbMode: resolved.dbMode
    });
    if (!portRes.ok) {
      return {
        ok: false,
        stage: 'port-probe',
        resolved,
        ports: portRes,
        errors: portRes.conflicts.map((c) => `Porta ${c.port} (${c.service}) ocupada [${c.reason}]. ${c.remediation}`)
      };
    }

    for (const r of portRes.reassignments) {
      logger.warn(`Porta ${r.from} ocupada para '${r.service}'; realocada automaticamente para ${r.to}.`, {
        phase: 'compose',
        operation: 'auto-port',
        service: r.service
      });
    }

    const portEnv = buildPortOverrides(resolved.targetEnv, portRes.ports);
    const childEnv = { ...resolved.envVars, ...portEnv };
    const tempEnv = resolved.envFilePath ? null : createEmptyIsolationEnvFile();

    try {
      const composeArgs = buildComposeBaseArgs(resolved, tempEnv?.filePath, profiles);
      const upArgs = [...composeArgs, 'up', '-d'];
      if (!options.skipBuild) {
        upArgs.push('--build');
      }
      upArgs.push('--wait', '--wait-timeout', String(Math.ceil((options.timeoutMs ?? 180_000) / 1000)));

      const res = await runner('docker', upArgs, {
        cwd: repoRoot,
        env: childEnv,
        timeoutMs: (options.timeoutMs ?? 240_000) + 30_000,
        signal: options.signal
      });

      if (res.exitCode !== 0 || res.aborted || res.timedOut) {
        return {
          ok: false,
          stage: 'compose-up',
          resolved,
          ports: portRes.ports,
          exitCode: res.exitCode,
          errors: [logger.maskText(res.stderr || res.stdout || 'Falha ao subir stack Compose.')]
        };
      }

      const probeTargets = [];
      if (portRes.ports.api) {
        probeTargets.push({ name: 'backend-api', url: `http://127.0.0.1:${portRes.ports.api}/actuator/health`, requireUpJson: true });
      }
      if (portRes.ports.webClient) {
        probeTargets.push({ name: 'web-client', url: `http://127.0.0.1:${portRes.ports.webClient}/healthz`, requireUpJson: false });
      }
      if (portRes.ports.webStaff && (profiles.includes('full') || profiles.includes('e2e'))) {
        probeTargets.push({ name: 'web-staff', url: `http://127.0.0.1:${portRes.ports.webStaff}/healthz`, requireUpJson: false });
      }

      for (const target of probeTargets) {
        const probe = await httpHealthWaiter(target.url, {
          timeoutMs: 45_000,
          requireUpJson: target.requireUpJson,
          signal: options.signal
        });
        if (!probe.ok) {
          return {
            ok: false,
            stage: 'health-probe',
            resolved,
            ports: portRes.ports,
            errors: [`Endpoint ${target.name} (${target.url}) nao respondeu saudavel dentro do tempo limite.`]
          };
        }
      }

      return {
        ok: true,
        stage: 'healthy',
        resolved,
        ports: portRes.ports,
        profiles
      };
    } finally {
      if (tempEnv) {
        fs.rmSync(tempEnv.tmpDir, { recursive: true, force: true });
      }
    }
  }

  async function stop(options = {}) {
    const prep = await ensureValidEnvAndDocker(options, { requireDocker: true, startDocker: false });
    if (!prep.ok && prep.stage === 'env-validation') {
      return prep;
    }
    if (!prep.ok && prep.docker && !prep.docker.ok) {
      return { ok: true, stage: 'already-stopped', resolved: prep.resolved, note: 'Docker daemon offline; nenhum container em execucao.' };
    }

    const { resolved } = prep;
    const profiles = Array.isArray(options.profiles) && options.profiles.length > 0
      ? options.profiles
      : ['full', 'messaging', ...(resolved.targetEnv === 'test' ? ['e2e'] : [])];

    const tempEnv = resolved.envFilePath ? null : createEmptyIsolationEnvFile();
    try {
      const baseArgs = buildComposeBaseArgs(resolved, tempEnv?.filePath, profiles);
      // Persistent volumes in dev/prod MUST NEVER be deleted automatically; only ephemeral test stacks use down -v.
      const stopArgs = resolved.targetEnv === 'test'
        ? [...baseArgs, 'down', '-v', '--remove-orphans']
        : [...baseArgs, 'stop'];

      const res = await runner('docker', stopArgs, {
        cwd: repoRoot,
        env: resolved.envVars,
        timeoutMs: options.timeoutMs ?? 60_000,
        signal: options.signal
      });
      const ok = res.exitCode === 0 && !res.aborted && !res.timedOut;
      return {
        ok,
        stage: resolved.targetEnv === 'test' ? 'down-ephemeral' : 'stopped-volumes-preserved',
        resolved,
        exitCode: res.exitCode,
        stdout: logger.maskText(res.stdout),
        errors: ok ? [] : [logger.maskText(res.stderr || 'Falha ao parar stack Compose.')]
      };
    } finally {
      if (tempEnv) {
        fs.rmSync(tempEnv.tmpDir, { recursive: true, force: true });
      }
    }
  }

  async function status(options = {}) {
    const prep = await ensureValidEnvAndDocker(options, { requireDocker: true, startDocker: false });
    if (!prep.ok) {
      return prep;
    }
    const { resolved } = prep;
    const profiles = Array.isArray(options.profiles) && options.profiles.length > 0
      ? options.profiles
      : ['full', 'messaging', ...(resolved.targetEnv === 'test' ? ['e2e'] : [])];

    const tempEnv = resolved.envFilePath ? null : createEmptyIsolationEnvFile();
    try {
      const baseArgs = buildComposeBaseArgs(resolved, tempEnv?.filePath, profiles);
      const res = await runner('docker', [...baseArgs, 'ps', '-a'], {
        cwd: repoRoot,
        env: resolved.envVars,
        timeoutMs: 15_000,
        signal: options.signal
      });
      const ok = res.exitCode === 0 && !res.aborted && !res.timedOut;
      return {
        ok,
        resolved,
        stdout: logger.maskText(res.stdout),
        errors: ok ? [] : [logger.maskText(res.stderr || 'Falha ao consultar status Compose.')]
      };
    } finally {
      if (tempEnv) {
        fs.rmSync(tempEnv.tmpDir, { recursive: true, force: true });
      }
    }
  }

  async function logs(options = {}) {
    const prep = await ensureValidEnvAndDocker(options, { requireDocker: true, startDocker: false });
    if (!prep.ok) {
      return prep;
    }
    const { resolved } = prep;
    const profiles = Array.isArray(options.profiles) && options.profiles.length > 0
      ? options.profiles
      : ['full', 'messaging', ...(resolved.targetEnv === 'test' ? ['e2e'] : [])];
    const tail = Number.isInteger(options.tail) && options.tail > 0 ? String(options.tail) : '100';
    const tempEnv = resolved.envFilePath ? null : createEmptyIsolationEnvFile();
    try {
      const baseArgs = buildComposeBaseArgs(resolved, tempEnv?.filePath, profiles);
      const logArgs = [...baseArgs, 'logs', '--no-color', '--tail', tail];
      if (options.service) {
        logArgs.push(options.service);
      }
      const res = await runner('docker', logArgs, {
        cwd: repoRoot,
        env: resolved.envVars,
        timeoutMs: 20_000,
        signal: options.signal
      });
      const ok = res.exitCode === 0 && !res.aborted && !res.timedOut;
      return {
        ok,
        resolved,
        stdout: logger.maskText(res.stdout),
        errors: ok ? [] : [logger.maskText(res.stderr || 'Falha ao ler logs Compose.')]
      };
    } finally {
      if (tempEnv) {
        fs.rmSync(tempEnv.tmpDir, { recursive: true, force: true });
      }
    }
  }

  async function resolveDbContainerName(options = {}) {
    const resolved = envResolver({
      repoRoot,
      env: options.env,
      dbMode: options.dbMode,
      envFile: options.envFile,
      logger
    });
    if (!resolved.ok) {
      return { ok: false, containerName: null, resolved, errors: resolved.errors };
    }
    const tempEnv = resolved.envFilePath ? null : createEmptyIsolationEnvFile();
    try {
      const baseArgs = buildComposeBaseArgs(resolved, tempEnv?.filePath, []);
      const psId = await runner('docker', [...baseArgs, 'ps', '-q', 'apex-db'], {
        cwd: repoRoot,
        env: resolved.envVars,
        timeoutMs: 10_000,
        signal: options.signal
      });
      const id = psId.exitCode === 0 ? psId.stdout.trim().split(/\r?\n/)[0] : '';
      if (!id) {
        return {
          ok: false,
          containerName: null,
          resolved,
          errors: [`Container apex-db do projeto '${resolved.projectName}' nao esta em execucao. Inicie com 'apex up --env ${resolved.targetEnv}'.`]
        };
      }
      const insp = await runner('docker', ['inspect', '-f', '{{.Name}}', id], { timeoutMs: 10_000, signal: options.signal });
      const name = insp.exitCode === 0 ? insp.stdout.trim().replace(/^\//, '') : id;
      return { ok: true, containerName: name, resolved, errors: [] };
    } finally {
      if (tempEnv) {
        fs.rmSync(tempEnv.tmpDir, { recursive: true, force: true });
      }
    }
  }

  return { up, stop, status, logs, resolveDbContainerName };
}
