const fs = require('node:fs');
const path = require('node:path');

function validateFeedUrl(rawUrl) {
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) {
    return null;
  }
  try {
    const parsed = new URL(rawUrl.trim());
    if (parsed.protocol !== 'https:' || !parsed.hostname) {
      return null;
    }
    return parsed.toString().replace(/\/$/, '');
  } catch {
    return null;
  }
}

function verifyUpdateIntegrity(info) {
  if (!info || typeof info !== 'object') {
    return { valid: false, reason: 'Metadata de atualizacao ausente.' };
  }
  const files = Array.isArray(info.files) ? info.files : [];
  if (files.length === 0) {
    return { valid: false, reason: 'Nenhum artefato com checksum informado no manifesto de atualizacao.' };
  }
  const missingSha512 = files.some((file) => typeof file?.sha512 !== 'string' || file.sha512.trim().length < 32);
  if (missingSha512) {
    return { valid: false, reason: 'Checksum SHA-512 ausente para um ou mais artefatos da atualizacao.' };
  }
  return { valid: true, sha512List: files.map((file) => file.sha512) };
}

function createUpdaterManager({ app, getMainWindow, env = process.env, loader } = {}) {
  const isPackaged = Boolean(app?.isPackaged);
  const currentVersion = typeof app?.getVersion === 'function' ? app.getVersion() : '0.0.0';
  const rawFeedUrl = env.APEX_UPDATE_FEED_URL || env.ELECTRON_UPDATE_URL || '';
  const feedUrl = validateFeedUrl(rawFeedUrl);
  const statePath = typeof app?.getPath === 'function'
    ? path.join(app.getPath('userData'), 'updater-state.json')
    : null;

  let updaterPackage = null;
  if (isPackaged && feedUrl) {
    try {
      updaterPackage = typeof loader === 'function' ? loader() : require('electron-updater');
    } catch {
      updaterPackage = null;
    }
  }

  const autoUpdater = updaterPackage?.autoUpdater ?? null;
  const enabled = Boolean(isPackaged && feedUrl && autoUpdater);

  let status = {
    enabled,
    reason: !isPackaged
      ? 'disabled-in-dev'
      : !feedUrl
        ? 'missing-or-insecure-feed-url'
        : !autoUpdater
          ? 'electron-updater-not-installed'
          : 'ready',
    state: enabled ? 'idle' : 'disabled',
    currentVersion,
    availableVersion: null,
    downloadedVersion: null,
    previousVersion: readPreviousVersion(statePath, currentVersion),
    progressPercent: 0,
    feedUrl: feedUrl || null,
    lastError: null
  };

  function emit(eventName, extra = {}) {
    status = { ...status, ...extra };
    const win = typeof getMainWindow === 'function' ? getMainWindow() : null;
    if (win && !win.isDestroyed() && win.webContents && !win.webContents.isDestroyed()) {
      win.webContents.send('updater:event', { event: eventName, status });
    }
  }

  if (enabled && autoUpdater) {
    autoUpdater.autoDownload = false;
    autoUpdater.autoInstallOnAppQuit = true;
    autoUpdater.setFeedURL({ provider: 'generic', url: feedUrl });

    autoUpdater.on('checking-for-update', () => {
      emit('checking', { state: 'checking', lastError: null });
    });

    autoUpdater.on('update-available', (info) => {
      const integrity = verifyUpdateIntegrity(info);
      if (!integrity.valid) {
        emit('error', { state: 'error', lastError: integrity.reason });
        return;
      }
      emit('available', {
        state: 'available',
        availableVersion: info.version || null,
        lastError: null
      });
    });

    autoUpdater.on('update-not-available', () => {
      emit('not-available', { state: 'up-to-date', lastError: null });
    });

    autoUpdater.on('download-progress', (progress) => {
      emit('progress', {
        state: 'downloading',
        progressPercent: Number(progress?.percent || 0)
      });
    });

    autoUpdater.on('update-downloaded', (info) => {
      const integrity = verifyUpdateIntegrity(info);
      if (!integrity.valid) {
        emit('error', { state: 'error', lastError: integrity.reason });
        return;
      }
      persistPreviousVersion(statePath, currentVersion, info.version || null);
      emit('downloaded', {
        state: 'downloaded',
        downloadedVersion: info.version || status.availableVersion,
        progressPercent: 100,
        lastError: null
      });
    });

    autoUpdater.on('error', (error) => {
      emit('error', { state: 'error', lastError: error?.message || 'Erro ao verificar atualizacao.' });
    });
  }

  return {
    getStatus() {
      return { ...status };
    },

    async checkForUpdates() {
      if (!enabled) {
        return { ...status, checked: false };
      }
      await autoUpdater.checkForUpdates();
      return { ...status, checked: true };
    },

    async downloadUpdate() {
      if (!enabled) {
        return { ...status, downloading: false };
      }
      await autoUpdater.downloadUpdate();
      return { ...status, downloading: true };
    },

    installUpdate() {
      if (!enabled || status.state !== 'downloaded') {
        return { ok: false, reason: status.reason || 'update-not-downloaded' };
      }
      autoUpdater.quitAndInstall(false, true);
      return { ok: true };
    },

    getRollbackInfo() {
      return {
        currentVersion,
        previousVersion: status.previousVersion,
        canRollbackManual: Boolean(status.previousVersion && status.previousVersion !== currentVersion),
        feedUrl: status.feedUrl
      };
    }
  };
}

function readPreviousVersion(statePath, currentVersion) {
  if (!statePath || !fs.existsSync(statePath)) {
    return null;
  }
  try {
    const parsed = JSON.parse(fs.readFileSync(statePath, 'utf8'));
    if (parsed.lastInstalledVersion && parsed.lastInstalledVersion === currentVersion) {
      return parsed.previousVersion || null;
    }
    return parsed.previousVersion || null;
  } catch {
    return null;
  }
}

function persistPreviousVersion(statePath, previousVersion, targetVersion) {
  if (!statePath) {
    return;
  }
  try {
    fs.mkdirSync(path.dirname(statePath), { recursive: true });
    fs.writeFileSync(
      statePath,
      JSON.stringify({ previousVersion, lastInstalledVersion: targetVersion, recordedAt: Date.now() }, null, 2),
      { encoding: 'utf8', mode: 0o600 }
    );
  } catch {
    // Non-fatal metadata write failure.
  }
}

module.exports = {
  validateFeedUrl,
  verifyUpdateIntegrity,
  createUpdaterManager
};
