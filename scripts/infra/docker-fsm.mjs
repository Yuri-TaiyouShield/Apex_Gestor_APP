import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createLockManager } from './lock-manager.mjs';
import { createLogger } from './logger.mjs';
import { runProcess, spawnDetachedProcess } from './process-runner.mjs';

export const DOCKER_STATES = {
  CLI_DETECTION: 'CLI_DETECTION',
  DAEMON_PROBE: 'DAEMON_PROBE',
  STARTING: 'STARTING',
  WAITING_FOR_READY: 'WAITING_FOR_READY',
  HEALTHY: 'HEALTHY',
  CLI_NOT_FOUND: 'CLI_NOT_FOUND',
  DAEMON_UNAVAILABLE: 'DAEMON_UNAVAILABLE',
  START_FAILED: 'START_FAILED',
  TIMEOUT: 'TIMEOUT',
  BLOCKED_NEEDS_ADMIN_ACTION: 'BLOCKED_NEEDS_ADMIN_ACTION'
};

export function computeEqualJitterDelayMs(attempt, baseDelayMs = 1500, maxDelayMs = 8000, randomFn = Math.random) {
  const cap = Math.min(maxDelayMs, baseDelayMs * (2 ** Math.max(0, attempt)));
  const half = cap / 2;
  return Math.round(half + randomFn() * half);
}

function defaultSleep(ms, signal) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new Error('Operacao cancelada'));
      return;
    }
    const timer = setTimeout(() => {
      if (signal) signal.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    const onAbort = () => {
      clearTimeout(timer);
      reject(new Error('Operacao cancelada'));
    };
    if (signal) signal.addEventListener('abort', onAbort, { once: true });
  });
}

function parseDockerMajorMinor(text) {
  const m = /(\d+)\.(\d+)\.(\d+)/.exec(String(text || ''));
  if (!m) return null;
  return { raw: `${m[1]}.${m[2]}.${m[3]}`, major: Number(m[1]), minor: Number(m[2]), patch: Number(m[3]) };
}

function stripDiacritics(str) {
  return String(str || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
}

function getDiskSummary(paths, fsApi) {
  const out = [];
  for (const target of paths) {
    try {
      if (typeof fsApi.statfsSync !== 'function' || !fsApi.existsSync(target)) {
        continue;
      }
      const stat = fsApi.statfsSync(target);
      const totalBytes = Number(stat.blocks) * Number(stat.bsize);
      const freeBytes = Number(stat.bavail) * Number(stat.bsize);
      out.push({
        path: target,
        freeGB: Number((freeBytes / (1024 ** 3)).toFixed(2)),
        totalGB: Number((totalBytes / (1024 ** 3)).toFixed(2))
      });
    } catch {
      // Ignore unreachable mount/drive probe.
    }
  }
  return out;
}

/**
 * Creates a testable, cross-platform Docker runtime detector and startup state machine.
 */
export function createDockerRuntime(deps = {}) {
  const platform = deps.platform || process.platform;
  const arch = deps.arch || process.arch;
  const env = deps.env || process.env;
  const fsApi = deps.fs || fs;
  const runner = deps.runner || runProcess;
  const spawnDetached = deps.spawnDetached || spawnDetachedProcess;
  const sleep = deps.sleep || defaultSleep;
  const nowFn = deps.now || Date.now;
  const randomFn = deps.random || Math.random;
  const logger = deps.logger || createLogger();
  const lockManager = deps.lockManager || createLockManager();

  async function probeDaemon(signal) {
    const infoRes = await runner('docker', ['info', '--format', '{{json .}}'], {
      timeoutMs: 8000,
      signal,
      platform
    });
    if (infoRes.aborted) {
      return {
        healthy: false,
        aborted: true,
        serverVersion: null,
        operatingSystem: null,
        rootless: false,
        error: 'Operacao cancelada durante verificacao do daemon Docker.'
      };
    }
    if (infoRes.exitCode !== 0) {
      return {
        healthy: false,
        aborted: false,
        serverVersion: null,
        operatingSystem: null,
        rootless: false,
        error: logger.maskText(infoRes.stderr || infoRes.stdout || `exit ${infoRes.exitCode}`)
      };
    }
    try {
      const parsed = JSON.parse(infoRes.stdout.trim());
      const secOpts = Array.isArray(parsed.SecurityOptions) ? parsed.SecurityOptions : [];
      return {
        healthy: true,
        aborted: false,
        serverVersion: parsed.ServerVersion || null,
        operatingSystem: parsed.OperatingSystem || null,
        rootless: secOpts.some((s) => String(s).toLowerCase().includes('rootless')),
        error: null
      };
    } catch {
      return {
        healthy: true,
        aborted: false,
        serverVersion: null,
        operatingSystem: null,
        rootless: false,
        error: null
      };
    }
  }

  function resolveSafeEnvChildPath(baseDir, pathImpl, ...segments) {
    if (typeof baseDir !== 'string' || !baseDir.trim() || baseDir.includes('\0')) {
      return null;
    }
    const base = pathImpl.resolve(baseDir.trim());
    const target = pathImpl.resolve(base, ...segments);
    const prefix = base.endsWith(pathImpl.sep) ? base : `${base}${pathImpl.sep}`;
    if (!target.startsWith(prefix)) {
      return null;
    }
    return target;
  }

  function readDesktopWslPreference() {
    if (!env.APPDATA || typeof fsApi.readFileSync !== 'function') {
      return null;
    }
    const settingsPath = resolveSafeEnvChildPath(env.APPDATA, path.win32, 'Docker', 'settings-store.json');
    if (!settingsPath) {
      return null;
    }
    try {
      if (!fsApi.existsSync(settingsPath)) return null;
      const parsed = JSON.parse(fsApi.readFileSync(settingsPath, 'utf8'));
      return typeof parsed.UseWindowsContainers === 'boolean' || typeof parsed.WslEngineEnabled === 'boolean'
        ? parsed
        : null;
    } catch {
      return null;
    }
  }

  async function detectWindowsDetails(signal) {
    const programFiles = env.ProgramFiles || 'C:\\Program Files';
    const desktopExe = resolveSafeEnvChildPath(programFiles, path.win32, 'Docker', 'Docker', 'Docker Desktop.exe');
    const desktopExists = Boolean(desktopExe && fsApi.existsSync(desktopExe));
    const pipes = {
      linuxEngine: fsApi.existsSync('\\\\.\\pipe\\dockerDesktopLinuxEngine'),
      dockerEngine: fsApi.existsSync('\\\\.\\pipe\\docker_engine')
    };

    const serviceRes = await runner(
      'powershell.exe',
      [
        '-NoProfile',
        '-NonInteractive',
        '-Command',
        "$s = Get-Service -Name 'com.docker.service' -ErrorAction SilentlyContinue; if ($null -eq $s) { Write-Output 'MISSING' } else { Write-Output ($s.Status.ToString() + '|' + $s.StartType.ToString()) }"
      ],
      { timeoutMs: 8000, signal, platform }
    );
    let service = { exists: false, status: 'MISSING', startType: 'UNKNOWN' };
    if (!serviceRes.aborted && serviceRes.exitCode === 0) {
      const raw = serviceRes.stdout.trim();
      if (raw && raw !== 'MISSING') {
        const [status, startType] = raw.split('|');
        service = { exists: true, status: status || 'UNKNOWN', startType: startType || 'UNKNOWN' };
      }
    }

    const wslStatus = await runner('wsl.exe', ['--status'], { timeoutMs: 8000, signal, platform });
    const wslList = await runner('wsl.exe', ['-l', '-v'], { timeoutMs: 8000, signal, platform });
    const wslOutputNormalized = stripDiacritics(`${wslStatus.stdout}\n${wslStatus.stderr}`);
    const wslMissingMsg = /not installed|nao esta instalado|nao e reconhecido|0x8|0x800/i.test(wslOutputNormalized);
    const wslHealthy = !wslStatus.aborted && wslStatus.exitCode === 0 && !wslMissingMsg;
    const settings = readDesktopWslPreference();
    const wslBackendEnabled = settings?.UseWindowsContainers === true
      ? false
      : (settings && typeof settings.WslEngineEnabled === 'boolean' ? settings.WslEngineEnabled : true);

    return {
      aborted: Boolean(serviceRes.aborted || wslStatus.aborted || wslList.aborted),
      dockerDesktopExe: desktopExists ? desktopExe : null,
      pipes,
      service,
      wslBackendEnabled,
      wsl2: {
        available: wslHealthy,
        statusExit: wslStatus.exitCode,
        statusOutput: wslStatus.stdout.trim(),
        distrosOutput: wslList.stdout.trim()
      }
    };
  }

  async function detectLinuxDetails(signal) {
    const standardSocket = '/var/run/docker.sock';
    const xdgDir = env.XDG_RUNTIME_DIR || '';
    const rootlessSocket = xdgDir ? resolveSafeEnvChildPath(xdgDir, path.posix, 'docker.sock') : null;

    const testSocketAccess = (sock) => {
      if (!sock || sock.includes('..') || sock.includes('\0') || !fsApi.existsSync(sock)) {
        return { exists: false, readableWritable: false };
      }
      try {
        fsApi.accessSync(sock, (fsApi.constants?.R_OK ?? 4) | (fsApi.constants?.W_OK ?? 2));
        return { exists: true, readableWritable: true };
      } catch {
        return { exists: true, readableWritable: false };
      }
    };

    const standardSock = testSocketAccess(standardSocket);
    const rootlessSock = testSocketAccess(rootlessSocket);

    const groupsRes = await runner('id', ['-nG'], { timeoutMs: 5000, signal, platform });
    const groups = groupsRes.exitCode === 0 ? groupsRes.stdout.trim().split(/\s+/).filter(Boolean) : [];
    const userSystemd = await runner('systemctl', ['--user', 'is-active', 'docker.service'], { timeoutMs: 5000, signal, platform });
    const systemSystemd = await runner('systemctl', ['is-active', 'docker.service'], { timeoutMs: 5000, signal, platform });

    return {
      aborted: Boolean(groupsRes.aborted || userSystemd.aborted || systemSystemd.aborted),
      sockets: {
        standard: { path: standardSocket, ...standardSock },
        rootless: { path: rootlessSocket, ...rootlessSock }
      },
      inDockerGroup: groups.includes('docker'),
      groups,
      systemd: {
        userActive: userSystemd.exitCode === 0 && userSystemd.stdout.trim() === 'active',
        userStatus: (userSystemd.stdout || userSystemd.stderr).trim().toLowerCase(),
        systemActive: systemSystemd.exitCode === 0 && systemSystemd.stdout.trim() === 'active',
        systemStatus: (systemSystemd.stdout || systemSystemd.stderr).trim().toLowerCase()
      }
    };
  }

  async function detectMacOsDetails() {
    const homeDir = env.HOME || os.homedir();
    const systemApp = '/Applications/Docker.app';
    const userApp = resolveSafeEnvChildPath(homeDir, path.posix, 'Applications', 'Docker.app');
    const appPath = fsApi.existsSync(systemApp) ? systemApp : (userApp && fsApi.existsSync(userApp) ? userApp : null);
    const defaultSock = '/var/run/docker.sock';
    const desktopSock = resolveSafeEnvChildPath(homeDir, path.posix, '.docker', 'run', 'docker.sock');

    return {
      aborted: false,
      dockerAppPath: appPath,
      sockets: {
        standard: fsApi.existsSync(defaultSock),
        userDesktop: Boolean(desktopSock && fsApi.existsSync(desktopSock))
      }
    };
  }

  async function detectEnvironment(options = {}) {
    const signal = options.signal;
    const cliRes = await runner('docker', ['--version'], { timeoutMs: 5000, signal, platform });
    const cliInstalled = !cliRes.aborted && cliRes.exitCode === 0;
    const cliVersion = cliInstalled ? parseDockerMajorMinor(cliRes.stdout) : null;

    const composeRes = cliInstalled && !signal?.aborted
      ? await runner('docker', ['compose', 'version'], { timeoutMs: 5000, signal, platform })
      : { exitCode: 1, aborted: Boolean(signal?.aborted), stdout: '', stderr: '' };
    const composeVersion = !composeRes.aborted && composeRes.exitCode === 0 ? parseDockerMajorMinor(composeRes.stdout) : null;
    const composeReady = Boolean(composeVersion && composeVersion.major >= 2);

    const daemon = cliInstalled && !signal?.aborted
      ? await probeDaemon(signal)
      : {
          healthy: false,
          aborted: Boolean(signal?.aborted),
          serverVersion: null,
          operatingSystem: null,
          rootless: false,
          error: signal?.aborted ? 'Operacao cancelada.' : 'Docker CLI ausente'
        };

    let platformDetails = {};
    if (!signal?.aborted && !cliRes.aborted && !composeRes.aborted && !daemon.aborted) {
      if (platform === 'win32') {
        platformDetails = await detectWindowsDetails(signal);
      } else if (platform === 'linux') {
        platformDetails = await detectLinuxDetails(signal);
      } else if (platform === 'darwin') {
        platformDetails = await detectMacOsDetails();
      }
    }

    const diskPaths = platform === 'win32'
      ? [env.SystemDrive ? `${env.SystemDrive}\\` : 'C:\\', options.repoRoot || process.cwd()]
      : ['/', options.repoRoot || process.cwd()];

    const aborted = Boolean(
      signal?.aborted || cliRes.aborted || composeRes.aborted || daemon.aborted || platformDetails.aborted
    );

    return {
      platform,
      arch,
      aborted,
      cliInstalled,
      cliVersion,
      composeInstalled: !composeRes.aborted && composeRes.exitCode === 0,
      composeReady,
      composeVersion,
      daemon,
      platformDetails,
      disks: getDiskSummary([...new Set(diskPaths)], fsApi)
    };
  }

  function buildBlockedResult(state, reason, remediation, report, startedAt, previousState = DOCKER_STATES.DAEMON_PROBE) {
    const durationMs = nowFn() - startedAt;
    logger.transition('runtime', 'docker-fsm', previousState, state, {
      service: 'docker-daemon',
      result: 'FAILED',
      durationMs,
      message: reason
    });
    return {
      ok: false,
      state,
      reason,
      remediation,
      report,
      durationMs
    };
  }

  async function attemptStartAndPoll(initialReport, options = {}) {
    const signal = options.signal;
    const timeoutMs = options.timeoutMs ?? (env.CI ? 180_000 : 90_000);
    const baseDelayMs = options.baseDelayMs ?? 1500;
    const maxDelayMs = options.maxDelayMs ?? 8000;
    const startedAt = options.startedAt ?? nowFn();

    if (signal?.aborted) {
      return buildBlockedResult(
        DOCKER_STATES.START_FAILED,
        'Inicializacao Docker cancelada por sinal.',
        [],
        initialReport,
        startedAt,
        DOCKER_STATES.DAEMON_PROBE
      );
    }

    if (platform === 'win32') {
      const win = initialReport.platformDetails;
      if (win.service?.exists && win.service.startType === 'Disabled') {
        return buildBlockedResult(
          DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION,
          "Servico 'com.docker.service' esta com StartType=Disabled.",
          ['Em PowerShell administrativo: Set-Service com.docker.service -StartupType Manual; Start-Service com.docker.service'],
          initialReport,
          startedAt
        );
      }
      if (win.wslBackendEnabled && !win.wsl2?.available && !win.pipes?.dockerEngine) {
        return buildBlockedResult(
          DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION,
          'Subsistema WSL2 ausente ou inoperante para o Docker Desktop Linux Engine.',
          [
            'Execute em PowerShell administrativo: wsl --install (ou wsl --update) e reinicie o Windows se solicitado.',
            'Consulte: https://docs.docker.com/desktop/setup/install/windows-install/'
          ],
          initialReport,
          startedAt
        );
      }
      if (!win.dockerDesktopExe) {
        return buildBlockedResult(
          DOCKER_STATES.DAEMON_UNAVAILABLE,
          'Docker Desktop.exe nao foi localizado no host Windows.',
          ['Instale o Docker Desktop oficial: https://docs.docker.com/desktop/setup/install/windows-install/'],
          initialReport,
          startedAt
        );
      }

      logger.transition('runtime', 'docker-start', DOCKER_STATES.DAEMON_PROBE, DOCKER_STATES.STARTING, {
        service: 'docker-desktop',
        message: 'Iniciando Docker Desktop em contexto de usuario (sem UAC).'
      });

      const launchRes = await spawnDetached(win.dockerDesktopExe, [], { cwd: path.win32.dirname(win.dockerDesktopExe) });
      if (!launchRes.launched) {
        return buildBlockedResult(
          DOCKER_STATES.START_FAILED,
          `Falha ao abrir Docker Desktop em user-space: ${launchRes.error}`,
          ['Inicie o aplicativo Docker Desktop manualmente pelo Menu Iniciar ou verifique permissoes de execucao.'],
          initialReport,
          startedAt,
          DOCKER_STATES.STARTING
        );
      }
    } else if (platform === 'linux') {
      const lin = initialReport.platformDetails;
      if (lin.sockets?.standard?.exists && !lin.sockets.standard.readableWritable && !lin.sockets?.rootless?.exists) {
        return buildBlockedResult(
          DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION,
          'Socket /var/run/docker.sock existe, mas o usuario atual nao possui permissao de leitura/escrita.',
          [
            'Solicite ao administrador incluir o usuario no grupo docker ou configure Docker Rootless.',
            'Comando administrativo sugerido: sudo usermod -aG docker "$USER" && newgrp docker'
          ],
          initialReport,
          startedAt
        );
      }

      const rootlessUnitState = lin.systemd?.userStatus || '';
      const canAttemptRootlessStart = ['inactive', 'failed', 'activating', 'deactivating'].includes(rootlessUnitState);
      if (canAttemptRootlessStart) {
        logger.transition('runtime', 'docker-start', DOCKER_STATES.DAEMON_PROBE, DOCKER_STATES.STARTING, {
          service: 'docker-rootless',
          message: 'Tentando iniciar Docker user-service via systemctl --user.'
        });
        const rootlessStart = await runner('systemctl', ['--user', 'start', 'docker.service'], { timeoutMs: 15_000, signal, platform });
        if (rootlessStart.aborted) {
          return buildBlockedResult(
            DOCKER_STATES.START_FAILED,
            'Inicio do Docker rootless cancelado por sinal.',
            [],
            initialReport,
            startedAt,
            DOCKER_STATES.STARTING
          );
        }
        if (rootlessStart.exitCode !== 0) {
          return buildBlockedResult(
            DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION,
            `Falha ao iniciar Docker rootless em user-space (exit ${rootlessStart.exitCode}).`,
            ['Verifique systemctl --user status docker.service ou execute com privilegio administrativo: sudo systemctl start docker'],
            initialReport,
            startedAt,
            DOCKER_STATES.STARTING
          );
        }
      } else {
        return buildBlockedResult(
          DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION,
          'Docker daemon Linux inativo; inicio do servico de sistema exige privilegio administrativo.',
          ['Execute: sudo systemctl start docker (ou habilite docker rootless em user-space).'],
          initialReport,
          startedAt
        );
      }
    } else if (platform === 'darwin') {
      const mac = initialReport.platformDetails;
      if (!mac.dockerAppPath) {
        return buildBlockedResult(
          DOCKER_STATES.DAEMON_UNAVAILABLE,
          'Docker.app nao foi encontrado em /Applications nem ~/Applications.',
          ['Instale Docker Desktop para macOS: https://docs.docker.com/desktop/setup/install/mac-install/'],
          initialReport,
          startedAt
        );
      }
      logger.transition('runtime', 'docker-start', DOCKER_STATES.DAEMON_PROBE, DOCKER_STATES.STARTING, {
        service: 'docker-desktop-mac',
        message: 'Iniciando /Applications/Docker.app via open -g -a Docker.'
      });
      const openRes = await runner('open', ['-g', '-a', mac.dockerAppPath], { timeoutMs: 10_000, signal, platform });
      if (openRes.aborted) {
        return buildBlockedResult(
          DOCKER_STATES.START_FAILED,
          'Inicio do Docker.app cancelado por sinal.',
          [],
          initialReport,
          startedAt,
          DOCKER_STATES.STARTING
        );
      }
      if (openRes.exitCode !== 0) {
        return buildBlockedResult(
          DOCKER_STATES.START_FAILED,
          `Falha ao abrir Docker.app: ${openRes.stderr || openRes.stdout}`,
          ['Abra o Docker Desktop manualmente em Applications e repita o comando.'],
          initialReport,
          startedAt,
          DOCKER_STATES.STARTING
        );
      }
    } else {
      return buildBlockedResult(
        DOCKER_STATES.DAEMON_UNAVAILABLE,
        `Plataforma nao suportada para inicializacao automatica: ${platform}`,
        ['Inicie o daemon Docker manualmente antes de prosseguir.'],
        initialReport,
        startedAt
      );
    }

    const pollStartedAt = nowFn();
    logger.transition('runtime', 'docker-wait', DOCKER_STATES.STARTING, DOCKER_STATES.WAITING_FOR_READY, {
      service: 'docker-daemon',
      message: `Aguardando docker info responder (timeout=${timeoutMs}ms).`
    });

    const deadline = pollStartedAt + timeoutMs;
    let attempt = 0;

    while (nowFn() < deadline) {
      if (signal?.aborted) {
        return buildBlockedResult(
          DOCKER_STATES.START_FAILED,
          'Inicializacao Docker cancelada por sinal.',
          [],
          initialReport,
          startedAt,
          DOCKER_STATES.WAITING_FOR_READY
        );
      }

      const delayMs = computeEqualJitterDelayMs(attempt, baseDelayMs, maxDelayMs, randomFn);
      attempt++;
      const remaining = deadline - nowFn();
      if (remaining <= 0) break;
      try {
        await sleep(Math.min(delayMs, remaining), signal);
      } catch {
        return buildBlockedResult(
          DOCKER_STATES.START_FAILED,
          'Espera pela inicializacao do Docker foi cancelada.',
          [],
          initialReport,
          startedAt,
          DOCKER_STATES.WAITING_FOR_READY
        );
      }

      const daemon = await probeDaemon(signal);
      if (daemon.aborted) {
        return buildBlockedResult(
          DOCKER_STATES.START_FAILED,
          'Probe do daemon cancelado por sinal.',
          [],
          initialReport,
          startedAt,
          DOCKER_STATES.WAITING_FOR_READY
        );
      }
      if (daemon.healthy) {
        const refreshed = await detectEnvironment(options);
        logger.transition('runtime', 'docker-ready', DOCKER_STATES.WAITING_FOR_READY, DOCKER_STATES.HEALTHY, {
          service: 'docker-daemon',
          durationMs: nowFn() - startedAt,
          message: `Docker Engine ativo (v${daemon.serverVersion || 'desconhecida'}).`
        });
        return {
          ok: true,
          state: DOCKER_STATES.HEALTHY,
          reason: null,
          remediation: [],
          report: refreshed,
          durationMs: nowFn() - startedAt
        };
      }
    }

    if (signal?.aborted) {
      return buildBlockedResult(
        DOCKER_STATES.START_FAILED,
        'Inicializacao Docker cancelada por sinal.',
        [],
        initialReport,
        startedAt,
        DOCKER_STATES.WAITING_FOR_READY
      );
    }

    const finalReport = await detectEnvironment({ ...options, signal: undefined });
    if (finalReport.daemon?.healthy) {
      logger.transition('runtime', 'docker-ready', DOCKER_STATES.WAITING_FOR_READY, DOCKER_STATES.HEALTHY, {
        service: 'docker-daemon',
        durationMs: nowFn() - startedAt,
        message: `Docker Engine ativo (v${finalReport.daemon.serverVersion || 'desconhecida'}).`
      });
      return {
        ok: true,
        state: DOCKER_STATES.HEALTHY,
        reason: null,
        remediation: [],
        report: finalReport,
        durationMs: nowFn() - startedAt
      };
    }

    if (platform === 'win32' && finalReport.platformDetails?.service?.exists && finalReport.platformDetails.service.status !== 'Running') {
      return buildBlockedResult(
        DOCKER_STATES.BLOCKED_NEEDS_ADMIN_ACTION,
        `Docker Desktop foi acionado em user-space, mas 'com.docker.service' permanece '${finalReport.platformDetails.service.status}' (${finalReport.platformDetails.service.startType}).`,
        [
          'Abra PowerShell como Administrador e execute: Start-Service com.docker.service',
          'Opcionalmente, defina Startup automatico do Docker Desktop ou clique no icone Docker Desktop na bandeja.'
        ],
        finalReport,
        startedAt,
        DOCKER_STATES.WAITING_FOR_READY
      );
    }

    return buildBlockedResult(
      DOCKER_STATES.TIMEOUT,
      `Daemon Docker nao respondeu dentro do limite de ${Math.round(timeoutMs / 1000)}s.`,
      ['Verifique o aplicativo Docker Desktop / logs do daemon e execute: apex doctor.'],
      finalReport,
      startedAt,
      DOCKER_STATES.WAITING_FOR_READY
    );
  }

  /**
   * Executes full Docker detection FSM and optional safe daemon startup.
   */
  async function ensureDockerReady(options = {}) {
    const startedAt = nowFn();
    const allowStart = options.allowStart ?? true;
    const signal = options.signal;

    if (signal?.aborted) {
      return buildBlockedResult(
        DOCKER_STATES.START_FAILED,
        'Inicializacao Docker cancelada antes da deteccao.',
        [],
        null,
        startedAt,
        DOCKER_STATES.CLI_DETECTION
      );
    }

    logger.transition('runtime', 'docker-fsm', null, DOCKER_STATES.CLI_DETECTION, {
      service: 'docker-cli',
      message: 'Detectando Docker CLI e Compose v2.'
    });

    const initialReport = await detectEnvironment(options);
    if (initialReport.aborted || signal?.aborted) {
      return buildBlockedResult(
        DOCKER_STATES.START_FAILED,
        'Deteccao do ambiente Docker cancelada por sinal.',
        [],
        initialReport,
        startedAt,
        DOCKER_STATES.CLI_DETECTION
      );
    }

    if (!initialReport.cliInstalled) {
      return buildBlockedResult(
        DOCKER_STATES.CLI_NOT_FOUND,
        'Docker CLI nao encontrado no PATH do sistema.',
        [
          'Instale Docker Desktop (Windows/macOS) ou Docker Engine + compose plugin (Linux):',
          'https://docs.docker.com/get-started/get-docker/'
        ],
        initialReport,
        startedAt,
        DOCKER_STATES.CLI_DETECTION
      );
    }
    if (!initialReport.composeReady) {
      return buildBlockedResult(
        DOCKER_STATES.CLI_NOT_FOUND,
        'Docker Compose v2 plugin nao detectado (`docker compose version`).',
        ['Atualize o Docker Desktop / pacote `docker-compose-plugin` para v2+.'],
        initialReport,
        startedAt,
        DOCKER_STATES.CLI_DETECTION
      );
    }

    logger.transition('runtime', 'docker-fsm', DOCKER_STATES.CLI_DETECTION, DOCKER_STATES.DAEMON_PROBE, {
      service: 'docker-daemon',
      message: 'Verificando disponibilidade real do daemon via docker info.'
    });

    if (initialReport.daemon.healthy) {
      logger.transition('runtime', 'docker-fsm', DOCKER_STATES.DAEMON_PROBE, DOCKER_STATES.HEALTHY, {
        service: 'docker-daemon',
        durationMs: nowFn() - startedAt,
        message: 'Docker daemon ja esta ativo e saudavel.'
      });
      return {
        ok: true,
        state: DOCKER_STATES.HEALTHY,
        reason: null,
        remediation: [],
        report: initialReport,
        durationMs: nowFn() - startedAt
      };
    }

    if (!allowStart) {
      return buildBlockedResult(
        DOCKER_STATES.DAEMON_UNAVAILABLE,
        'Daemon Docker offline e inicializacao automatica desabilitada para esta chamada.',
        ['Inicie o daemon ou remova --no-docker-start para autorizar a inicializacao em user-space.'],
        initialReport,
        startedAt,
        DOCKER_STATES.DAEMON_PROBE
      );
    }

    return lockManager.withLock(
      'apex-docker-start',
      async () => {
        const recheck = await detectEnvironment(options);
        if (recheck.aborted || signal?.aborted) {
          return buildBlockedResult(
            DOCKER_STATES.START_FAILED,
            'Operacao cancelada durante espera de lock.',
            [],
            recheck,
            startedAt,
            DOCKER_STATES.DAEMON_PROBE
          );
        }
        if (recheck.daemon.healthy) {
          logger.transition('runtime', 'docker-fsm', DOCKER_STATES.DAEMON_PROBE, DOCKER_STATES.HEALTHY, {
            service: 'docker-daemon',
            durationMs: nowFn() - startedAt,
            message: 'Docker daemon inicializado por processo concorrente coordenado.'
          });
          return {
            ok: true,
            state: DOCKER_STATES.HEALTHY,
            reason: null,
            remediation: [],
            report: recheck,
            durationMs: nowFn() - startedAt
          };
        }
        return attemptStartAndPoll(recheck, { ...options, startedAt });
      },
      { command: 'docker-start', waitTimeoutMs: options.lockTimeoutMs ?? 30_000, signal }
    );
  }

  return { detectEnvironment, ensureDockerReady, probeDaemon };
}
