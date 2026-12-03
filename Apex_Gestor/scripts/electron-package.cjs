const { spawnSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { generateIntegrityManifest } = require('./security-manifest.cjs');

const projectRoot = path.resolve(__dirname, '..');
const stageRoot = path.join(projectRoot, '.electron-package');
const appRoot = path.join(stageRoot, 'app');
const distSource = path.join(projectRoot, 'dist', 'apex-gestor', 'browser');
const electronSource = path.join(projectRoot, 'electron');
const builderCli = path.join(projectRoot, 'node_modules', 'electron-builder', 'cli.js');
const releaseDir = path.join(projectRoot, 'release');
const rootPackageJson = JSON.parse(fs.readFileSync(path.join(projectRoot, 'package.json'), 'utf8'));

function assertInsideProject(target) {
  const relative = path.relative(projectRoot, target);
  if (relative.startsWith('..') || path.isAbsolute(relative)) {
    throw new Error(`Unsafe path outside project: ${target}`);
  }
}

function copyDirectory(source, destination) {
  if (!fs.existsSync(source)) {
    throw new Error(`Missing required path: ${source}`);
  }
  fs.mkdirSync(path.dirname(destination), { recursive: true });
  fs.cpSync(source, destination, { recursive: true });
}

function resolveWindowsSigningConfig(env = process.env) {
  const cscLink = String(env.WIN_CSC_LINK || env.CSC_LINK || '').trim();
  if (!cscLink) {
    return {
      enabled: false,
      config: {
        signAndEditExecutable: false
      }
    };
  }

  return {
    enabled: true,
    config: {
      signAndEditExecutable: true,
      signingHashAlgorithms: ['sha256'],
      rfc3161TimeStampServer: env.WIN_TIMESTAMP_SERVER || 'http://timestamp.digicert.com',
      ...(env.WIN_PUBLISHER_NAME ? { publisherName: env.WIN_PUBLISHER_NAME } : {})
    }
  };
}

function buildStagePackageConfig(env = process.env) {
  const winSigning = resolveWindowsSigningConfig(env);
  if (!winSigning.enabled) {
    console.warn(
      '[electron-package] AVISO: WIN_CSC_LINK/CSC_LINK nao configurado. O instalador Windows sera gerado SEM assinatura Authenticode (apenas para validacao nao-produtiva).'
    );
  } else {
    console.log('[electron-package] Assinatura Authenticode habilitada via certificado configurado em ambiente.');
  }

  const updateFeedUrl = String(env.APEX_UPDATE_FEED_URL || env.ELECTRON_UPDATE_URL || '').trim();

  return {
    name: 'apex-gestor-desktop',
    version: rootPackageJson.version,
    private: true,
    author: rootPackageJson.author || 'Apex Gestor',
    description: rootPackageJson.description || 'Apex Gestor desktop shell.',
    main: 'electron/main.cjs',
    dependencies: {},
    build: {
      appId: 'br.com.apexgestor.desktop',
      productName: 'Apex Gestor',
      directories: {
        output: releaseDir
      },
      asar: true,
      compression: 'maximum',
      npmRebuild: true,
      nodeGypRebuild: false,
      buildDependenciesFromSource: false,
      beforeBuild: 'build/before-build.cjs',
      files: [
        'dist/apex-gestor/browser/**/*',
        'electron/**/*',
        'package.json'
      ],
      ...(updateFeedUrl
        ? {
            publish: [
              {
                provider: 'generic',
                url: updateFeedUrl
              }
            ]
          }
        : {}),
      win: {
        target: 'nsis',
        icon: 'dist/apex-gestor/browser/favicon.ico',
        ...winSigning.config
      },
      mac: {
        target: 'dmg',
        icon: 'dist/apex-gestor/browser/apex-logo-512.png'
      },
      linux: {
        target: 'AppImage',
        icon: 'dist/apex-gestor/browser/apex-logo-512.png'
      }
    }
  };
}

function main() {
  assertInsideProject(stageRoot);
  fs.rmSync(stageRoot, { recursive: true, force: true });
  fs.mkdirSync(appRoot, { recursive: true });

  const hasManifest =
    fs.existsSync(path.join(distSource, 'integrity-manifest.json'))
    || fs.existsSync(path.join(distSource, 'security-manifest.json'));
  if (!hasManifest) {
    const { fileCount } = generateIntegrityManifest(distSource);
    console.log(`[electron-package] Manifesto SHA-256 gerado automaticamente (${fileCount} arquivos).`);
  }

  copyDirectory(distSource, path.join(appRoot, 'dist', 'apex-gestor', 'browser'));
  copyDirectory(electronSource, path.join(appRoot, 'electron'));

  const packageJson = buildStagePackageConfig(process.env);
  fs.writeFileSync(path.join(appRoot, 'package.json'), JSON.stringify(packageJson, null, 2));
  fs.mkdirSync(path.join(appRoot, 'build'), { recursive: true });
  fs.writeFileSync(
    path.join(appRoot, 'build', 'before-build.cjs'),
    'module.exports = async function beforeBuild() { return false; };\n'
  );

  const result = spawnSync(process.execPath, [builderCli, ...process.argv.slice(2)], {
    cwd: appRoot,
    stdio: 'inherit',
    env: {
      ...process.env,
      ELECTRON_BUILDER_CACHE: process.env.ELECTRON_BUILDER_CACHE || path.join(projectRoot, 'node_modules', '.cache', 'electron-builder')
    }
  });

  process.exit(result.status ?? 1);
}

if (require.main === module) {
  main();
}

module.exports = {
  resolveWindowsSigningConfig,
  buildStagePackageConfig
};
