const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const DEFAULT_ROOT = path.resolve(__dirname, '..', 'dist', 'apex-gestor', 'browser');
const IGNORED_MANIFEST_NAMES = new Set(['integrity-manifest.json', 'security-manifest.json']);

function generateIntegrityManifest(root = DEFAULT_ROOT, manifestFileName = 'integrity-manifest.json') {
  const resolvedRoot = path.resolve(root);
  if (!fs.existsSync(resolvedRoot)) {
    throw new Error(`Build directory not found: ${resolvedRoot}`);
  }

  const files = {};
  function walk(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const absolute = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        walk(absolute);
        continue;
      }
      if (IGNORED_MANIFEST_NAMES.has(entry.name)) {
        continue;
      }
      const relative = path.relative(resolvedRoot, absolute).replace(/\\/g, '/');
      files[relative] = crypto.createHash('sha256').update(fs.readFileSync(absolute)).digest('hex');
    }
  }

  walk(resolvedRoot);

  const manifestPath = path.join(resolvedRoot, manifestFileName);
  const payload = {
    algorithm: 'sha256',
    generatedAt: new Date().toISOString(),
    files
  };
  fs.writeFileSync(manifestPath, JSON.stringify(payload, null, 2));
  return { manifestPath, fileCount: Object.keys(files).length };
}

if (require.main === module) {
  const { fileCount } = generateIntegrityManifest();
  console.log(`Integrity manifest generated with ${fileCount} files.`);
}

module.exports = { generateIntegrityManifest };
