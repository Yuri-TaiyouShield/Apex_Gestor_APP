const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');

const forbiddenKeyFilePattern = /(?:^|\/)(?:\.env(?:\.(?!example$).+)?|secrets\.[^/]+|credentials\.[^/]+|application-local-secrets\.properties)$|\.(?:pem|key|p12|pfx|jks|keystore)$/i;
const skipBinaryContentPattern = /(package-lock\.json|\.(?:png|jpg|jpeg|gif|webp|svg|pdf|ico|woff2?|ttf|eot|jar|apk|exe|msi|zip|docx|xlsx))$/i;

const strictConfigPlaceholders = new Set([
  'change_me_before_use',
  'change_me_before_use_unique_pepper',
  'replace-with-at-least-32-random-characters'
]);

const testDocPlaceholders = [
  'apex_test_only',
  'test-only-',
  '-test-secret',
  '-probe-secret',
  'integration-secret',
  'secret-with-32-chars',
  'replace-with-at-least-32-random-characters-for-ci',
  'replace-with-at-least-32-random-characters',
  'change_me_before_use'
];

function unwrapQuotes(raw) {
  const s = raw.trim();
  if ((s.startsWith('"') && s.endsWith('"') && s.length >= 2) ||
      (s.startsWith("'") && s.endsWith("'") && s.length >= 2)) {
    return s.slice(1, -1).trim();
  }
  return s;
}

function isAllowedPlaceholder(value, isDocOrTestOrWorkflow, isAuditSelfTest) {
  if (isAuditSelfTest) {
    return true;
  }
  const normalized = unwrapQuotes(value).toLowerCase();
  if (!normalized || (normalized.startsWith('<') && normalized.endsWith('>'))) {
    return true;
  }
  if (strictConfigPlaceholders.has(normalized)) {
    return true;
  }
  if (isDocOrTestOrWorkflow) {
    return testDocPlaceholders.some((marker) => normalized.includes(marker));
  }
  return false;
}

function extractAssignmentValue(text, startIdx, unclosedQuoteChar = null) {
  let i = startIdx;
  while (i < text.length && (text[i] === ' ' || text[i] === '\t')) {
    i++;
  }
  let inSingle = false;
  let inDouble = false;
  let escapeNext = false;
  let exprBraceDepth = 0;
  let out = '';

  for (; i < text.length; i++) {
    const ch = text[i];
    if (escapeNext) {
      out += ch;
      escapeNext = false;
      continue;
    }
    if (unclosedQuoteChar && ch === unclosedQuoteChar && exprBraceDepth === 0) {
      break;
    }
    if (ch === '\\' && inDouble) {
      out += ch;
      escapeNext = true;
      continue;
    }
    if (ch === "'" && !inDouble && exprBraceDepth === 0) {
      inSingle = !inSingle;
      out += ch;
      continue;
    }
    if (ch === '"' && !inSingle && exprBraceDepth === 0) {
      inDouble = !inDouble;
      out += ch;
      continue;
    }
    if (!inSingle) {
      if (ch === '$' && text[i + 1] === '{') {
        if (text[i + 2] === '{') {
          exprBraceDepth += 2;
          out += '${{';
          i += 2;
          continue;
        }
        exprBraceDepth++;
        out += '${';
        i++;
        continue;
      }
      if (ch === '{' && exprBraceDepth > 0) {
        exprBraceDepth++;
        out += ch;
        continue;
      }
      if (ch === '}' && exprBraceDepth > 0) {
        exprBraceDepth--;
        out += ch;
        continue;
      }
    }
    if (ch === '\r' || ch === '\n') {
      break;
    }
    if (!inSingle && !inDouble && exprBraceDepth === 0) {
      if (ch === ',' || ch === '}') {
        break;
      }
      if (ch === '#' && (out.length === 0 || /\s/.test(out[out.length - 1]))) {
        break;
      }
    }
    out += ch;
  }

  return out.trim();
}

function splitPlaceholderExpression(expr) {
  if (!expr.startsWith('${') || !expr.endsWith('}')) {
    return null;
  }
  const inner = expr.slice(2, -1);
  const match = /^([A-Za-z0-9_.]+)(.*)$/.exec(inner);
  if (!match) {
    return null;
  }
  return { name: match[1], rest: match[2] };
}

function extractSecretLiteral(rawRhs, isDocOrTestOrWorkflow, isAuditSelfTest, normalizedPath) {
  const trimmed = rawRhs.trim();
  if (!trimmed) {
    return null;
  }
  if (normalizedPath.endsWith('.java') && /"\s*\+\s*[A-Z0-9_]+\s*\+\s*"/.test(trimmed)) {
    return null;
  }

  let quoteTrimmed = rawRhs.trim();
  if (normalizedPath.endsWith('.java') && !quoteTrimmed.startsWith('"') && quoteTrimmed.endsWith('"')) {
    quoteTrimmed = quoteTrimmed.slice(0, -1).trim();
  }
  const unquoted = unwrapQuotes(quoteTrimmed);
  if (!unquoted) {
    return null;
  }

  const parsedExpr = splitPlaceholderExpression(unquoted);
  if (parsedExpr) {
    const rest = parsedExpr.rest;
    if (!rest || rest.startsWith(':?')) {
      return null;
    }
    if (rest.startsWith(':-')) {
      return extractSecretLiteral(rest.slice(2), isDocOrTestOrWorkflow, isAuditSelfTest, normalizedPath);
    }
    if (rest.startsWith(':')) {
      return extractSecretLiteral(rest.slice(1), isDocOrTestOrWorkflow, isAuditSelfTest, normalizedPath);
    }
    return null;
  }

  if (/^\$\{\{[^}]+\}\}$/.test(unquoted)) {
    return null;
  }

  if (/^\$[A-Za-z_][A-Za-z0-9_]*$/.test(unquoted)) {
    return null;
  }

  if (!isAllowedPlaceholder(unquoted, isDocOrTestOrWorkflow, isAuditSelfTest)) {
    return unquoted;
  }
  return null;
}

const assignmentKeyRegex = /(?:^|[ \t,{;])['"]?(?:DB_PASSWORD|MYSQL_ROOT_PASSWORD|MYSQL_PASSWORD|APEX_JWT_SECRET|JWT_SECRET|PRIVACY_HASH_PEPPER|API_SECRET|PRIVATE_KEY_PASSWORD|apex\.jwt\.secret|apex\.privacy\.hash-pepper|spring\.datasource\.password|spring\.rabbitmq\.password)['"]?[ \t]*[:=]/gim;

const rawPatternDetectors = [
  { label: 'private key block', regex: /-----BEGIN (?:[A-Z0-9 ]*PRIVATE|PGP PRIVATE) KEY(?: BLOCK)?-----/ },
  { label: 'GitHub token', regex: /\b(?:gh[pousr]_[A-Za-z0-9_]{36,}|github_pat_[A-Za-z0-9_]{22,})\b/ },
  { label: 'AWS access key', regex: /\b(?:AKIA|ASIA)[0-9A-Z]{16}\b/ },
  { label: 'Slack token', regex: /\bxox[baprs]-[A-Za-z0-9-]{20,}\b/ },
  { label: 'Google API key', regex: /\bAIza[0-9A-Za-z\-_]{35}\b/ },
  { label: 'OpenAI/Bearer secret key', regex: /\bsk-[A-Za-z0-9_-]{24,}\b/ }
];

const connectionStringRegex = /(?:jdbc:)?(?:mysql|postgres(?:ql)?|amqp|mongodb(?:\+srv)?|redis):\/\/[^:\s/]+:([^\s@/]{4,})@[^/\s]+/gi;

function scanContentForSecrets(content, filePath) {
  const normalizedPath = filePath.replace(/\\/g, '/');
  const fileFindings = [];
  if (forbiddenKeyFilePattern.test(normalizedPath)) {
    fileFindings.push(`${filePath}: sensitive env/keystore/private-key file should not be tracked or unignored in git`);
    return fileFindings;
  }

  const isAuditSelfTest = normalizedPath === 'scripts/audit-no-secrets.cjs';
  const isDocOrTestOrWorkflow = /^(?:docs\/|\.agents\/|\.github\/workflows\/|Apex-Gestordemo\/src\/test\/|Apex_Gestor\/e2e\/|scripts\/infra\/.*\.test\.mjs$)/.test(normalizedPath);

  assignmentKeyRegex.lastIndex = 0;
  let m;
  while ((m = assignmentKeyRegex.exec(content)) !== null) {
    if (content[m.index] === '{' && m.index > 0 && content[m.index - 1] === '$') {
      const afterBrace = content.slice(m.index + 1, assignmentKeyRegex.lastIndex);
      if (/^[A-Z0-9_]+[ \t]*[:=]/.test(afterBrace)) {
        continue;
      }
    }
    const keyLead = m[0].trimStart();
    const unclosedQuoteChar =
      (keyLead.startsWith('"') && !/['"][ \t]*[:=]$/.test(m[0])) ? '"' :
      (keyLead.startsWith("'") && !/['"][ \t]*[:=]$/.test(m[0])) ? "'" : null;
    const rhs = extractAssignmentValue(content, assignmentKeyRegex.lastIndex, unclosedQuoteChar);
    const leaked = extractSecretLiteral(rhs, isDocOrTestOrWorkflow, isAuditSelfTest, normalizedPath);
    if (leaked !== null) {
      if (normalizedPath.startsWith('docs/auditoria-software/') && /^apex_dev_2026$/i.test(leaked)) {
        continue;
      }
      if (normalizedPath.startsWith('Apex-Gestordemo/src/test/') && /^apex_dev_2026$/i.test(leaked)) {
        continue;
      }
      fileFindings.push(`${filePath}: hardcoded secret or property assignment`);
      break;
    }
  }

  connectionStringRegex.lastIndex = 0;
  while ((m = connectionStringRegex.exec(content)) !== null) {
    const leaked = extractSecretLiteral(m[1], isDocOrTestOrWorkflow, isAuditSelfTest, normalizedPath);
    if (leaked !== null) {
      fileFindings.push(`${filePath}: connection string with inline password`);
      break;
    }
  }

  if (!isAuditSelfTest) {
    for (const detector of rawPatternDetectors) {
      if (detector.regex.test(content)) {
        fileFindings.push(`${filePath}: ${detector.label}`);
      }
    }
  }

  return fileFindings;
}

const untrackedAgentToolingPattern = /^(?:\.agents\/(?:agents|workflows|skills|plugins|rules|scripts)\/|\.ua\/)/;

function shouldAuditFile(normalizedPath, isTracked) {
  if (isTracked) {
    return true;
  }
  return !untrackedAgentToolingPattern.test(normalizedPath);
}

function runCli() {
  const trackedFiles = execFileSync(
    'git',
    ['-c', 'core.quotePath=false', 'ls-files', '--cached', '-z'],
    { encoding: 'utf8' }
  )
    .split('\0')
    .filter(Boolean);

  const untrackedFiles = execFileSync(
    'git',
    ['-c', 'core.quotePath=false', 'ls-files', '--others', '--exclude-standard', '-z'],
    { encoding: 'utf8' }
  )
    .split('\0')
    .filter(Boolean);

  const trackedSet = new Set(trackedFiles.map((f) => f.replace(/\\/g, '/')));
  const filesToAudit = [];
  const seen = new Set();

  for (const file of [...trackedFiles, ...untrackedFiles]) {
    const normalizedPath = file.replace(/\\/g, '/');
    if (seen.has(normalizedPath)) {
      continue;
    }
    seen.add(normalizedPath);
    const isTracked = trackedSet.has(normalizedPath);
    if (!shouldAuditFile(normalizedPath, isTracked)) {
      continue;
    }
    filesToAudit.push(file);
  }

  const findings = [];

  for (const file of filesToAudit) {
    const normalizedPath = file.replace(/\\/g, '/');
    if (forbiddenKeyFilePattern.test(normalizedPath)) {
      findings.push(`${file}: sensitive env/keystore/private-key file should not be tracked or unignored in git`);
      continue;
    }
    if (skipBinaryContentPattern.test(normalizedPath)) {
      continue;
    }
    if (!fs.existsSync(file) || !fs.statSync(file).isFile()) {
      continue;
    }
    if (fs.statSync(file).size > 2 * 1024 * 1024) {
      continue;
    }

    const content = fs.readFileSync(file, 'utf8');
    findings.push(...scanContentForSecrets(content, file));
  }

  if (findings.length > 0) {
    console.error('Potential committed/unignored secret found:');
    for (const finding of findings) {
      console.error(`- ${finding}`);
    }
    process.exit(1);
  }

  console.log('Secret audit passed: no exposed credentials, keystores, or high-confidence secrets found.');
}

if (require.main === module) {
  runCli();
}

module.exports = { scanContentForSecrets, extractAssignmentValue, extractSecretLiteral, shouldAuditFile };
