const fs = require('node:fs');
const path = require('node:path');

const distDir = path.resolve(__dirname, '..', 'dist', 'apex-gestor', 'browser');
const indexPath = path.join(distDir, 'index.html');
if (!fs.existsSync(indexPath)) {
  console.error(`index.html nao encontrado em ${indexPath}`);
  process.exit(1);
}

let html = fs.readFileSync(indexPath, 'utf8');
const tags = [
  '<meta name="apex-api-mode" content="same-origin">',
  '<meta name="robots" content="noindex, nofollow">'
];

for (const tag of tags) {
  const nameMatch = tag.match(/name="([^"]+)"/);
  if (nameMatch && !html.includes(`name="${nameMatch[1]}"`)) {
    html = html.replace('</head>', `  ${tag}\n</head>`);
  }
}

fs.writeFileSync(indexPath, html, 'utf8');

const headersContent = `/*
  X-Robots-Tag: noindex, nofollow
  X-Content-Type-Options: nosniff
  X-Frame-Options: DENY
  Referrer-Policy: no-referrer
  Permissions-Policy: camera=(), microphone=(), geolocation=()

/index.html
  Cache-Control: no-cache, no-store, must-revalidate

/*.js
  Cache-Control: public, max-age=31536000, immutable

/*.css
  Cache-Control: public, max-age=31536000, immutable

/assets/*
  Cache-Control: public, max-age=31536000, immutable
`;

fs.writeFileSync(path.join(distDir, '_headers'), headersContent, 'utf8');
fs.writeFileSync(path.join(distDir, 'robots.txt'), 'User-agent: *\nDisallow: /\n', 'utf8');

console.log('Demo metadata, _headers e robots.txt gerados em dist/apex-gestor/browser');
