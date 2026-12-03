import fs from 'node:fs';
import path from 'node:path';
import { createDockerRuntime } from './docker-fsm.mjs';
import { resolveInfraEnvironment } from './env-resolver.mjs';
import { createLogger } from './logger.mjs';
import { isTcpPortOpen, resolveHostPorts } from './port-probe.mjs';
import { runProcess } from './process-runner.mjs';
import { verifySurefireReports } from './surefire-verifier.mjs';

async function detectMaven(repoRoot, runner, signal) {
  if (process.platform === 'win32') {
    const globalMvn = await runner('cmd.exe', ['/d', '/c', 'mvn', '-v'], { cwd: repoRoot, timeoutMs: 10_000, signal })
      .catch((e) => ({ exitCode: 1, stdout: '', stderr: e.message }));
    if (globalMvn.exitCode === 0) return globalMvn;
    const mvnwPath = path.join(repoRoot, 'Apex-Gestordemo', 'mvnw.cmd');
    if (fs.existsSync(mvnwPath)) {
      return runner('cmd.exe', ['/d', '/c', mvnwPath, '-v'], { cwd: path.join(repoRoot, 'Apex-Gestordemo'), timeoutMs: 10_000, signal })
        .catch((e) => ({ exitCode: 1, stdout: '', stderr: e.message }));
    }
    return globalMvn;
  }

  return runner('sh', ['-c', 'command -v mvn >/dev/null && mvn -v || ./Apex-Gestordemo/mvnw -v'], {
    cwd: repoRoot,
    timeoutMs: 10_000,
    signal
  }).catch((e) => ({ exitCode: 1, stdout: '', stderr: e.message }));
}

/**
 * Runs a non-destructive diagnostic across OS, toolchains, Docker runtime, native MySQL84, ports, .env, and reports.
 */
export async function runDoctor(options = {}) {
  const repoRoot = options.repoRoot || process.cwd();
  const logger = options.logger || createLogger();
  const runner = options.runner || runProcess;
  const dockerRuntime = options.dockerRuntime || createDockerRuntime({ logger, runner });

  const envCheck = resolveInfraEnvironment({
    repoRoot,
    env: options.env,
    dbMode: options.dbMode,
    envFile: options.envFile,
    logger
  });

  const [nodeVer, javaVer, mavenVer, dockerEnv, nativeMysqlOpen, portCheck] = await Promise.all([
    Promise.resolve(process.version),
    runner('java', ['-version'], { timeoutMs: 5000, signal: options.signal }).catch((e) => ({ exitCode: 1, stdout: '', stderr: e.message })),
    detectMaven(repoRoot, runner, options.signal),
    dockerRuntime.detectEnvironment({ repoRoot, signal: options.signal }),
    isTcpPortOpen(3306, '127.0.0.1', 800, options.signal),
    resolveHostPorts(envCheck.ports, { allowAutoPort: false, dbMode: envCheck.dbMode })
  ]);

  const surefireDir = path.join(repoRoot, 'Apex-Gestordemo', 'target', 'surefire-reports');
  const failsafeDir = path.join(repoRoot, 'Apex-Gestordemo', 'target', 'failsafe-reports');
  const reportStatus = (fs.existsSync(surefireDir) || fs.existsSync(failsafeDir))
    ? verifySurefireReports([surefireDir, failsafeDir], { failOnSkipped: false })
    : null;

  const statePath = path.join(repoRoot, 'docs', 'infra', 'infrastructure_execution_state.json');
  let executionStateSummary = null;
  if (fs.existsSync(statePath)) {
    try {
      const parsed = JSON.parse(fs.readFileSync(statePath, 'utf8'));
      executionStateSummary = {
        status: parsed.status,
        currentPhase: parsed.currentPhase,
        completedPhases: parsed.completedPhases
      };
    } catch {
      executionStateSummary = { error: 'JSON invalido' };
    }
  }

  const checks = {
    host: {
      platform: process.platform,
      arch: process.arch,
      node: nodeVer,
      javaOk: javaVer.exitCode === 0,
      javaLine: (javaVer.stderr || javaVer.stdout || '').split(/\r?\n/)[0] || null,
      mavenOk: mavenVer.exitCode === 0,
      mavenLine: (mavenVer.stdout || mavenVer.stderr || '').split(/\r?\n/)[0] || null
    },
    docker: {
      cliInstalled: dockerEnv.cliInstalled,
      composeReady: dockerEnv.composeReady,
      daemonHealthy: dockerEnv.daemon.healthy,
      serverVersion: dockerEnv.daemon.serverVersion,
      rootless: dockerEnv.daemon.rootless
    },
    nativeMysql84: {
      host: '127.0.0.1',
      port: 3306,
      acceptingConnections: nativeMysqlOpen
    },
    environment: {
      ok: envCheck.ok,
      targetEnv: envCheck.targetEnv,
      dbMode: envCheck.dbMode,
      envFileFound: Boolean(envCheck.envFilePath),
      errors: envCheck.errors,
      warnings: envCheck.warnings
    },
    ports: {
      ok: portCheck.ok,
      requested: envCheck.ports,
      conflicts: portCheck.conflicts
    },
    testReports: reportStatus
      ? { ok: reportStatus.ok, suiteCount: reportStatus.suiteCount, totals: reportStatus.totals }
      : null,
    executionState: executionStateSummary
  };

  const blockers = [];
  if (!checks.host.javaOk) blockers.push('Java runtime indisponivel.');
  if (!checks.docker.cliInstalled || !checks.docker.composeReady) blockers.push('Docker CLI ou Compose v2+ ausente.');
  if (!checks.environment.ok) blockers.push(...checks.environment.errors);
  if (!checks.ports.ok) blockers.push(...checks.ports.conflicts.map((c) => `Conflito na porta ${c.port} (${c.service})`));

  return {
    ok: blockers.length === 0,
    blockers,
    checks
  };
}
