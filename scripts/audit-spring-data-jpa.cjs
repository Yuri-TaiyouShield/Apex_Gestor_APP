const fs = require('node:fs');
const path = require('node:path');

const repoRoot = path.resolve(__dirname, '..');
const javaRoot = path.join(repoRoot, 'Apex-Gestordemo', 'src', 'main', 'java');

const strictlyForbiddenPatterns = [
  { label: 'nativeQuery', regex: /nativeQuery\s*=/ },
  { label: 'EntityManager', regex: /\bEntityManager\b/ },
  { label: 'createQuery', regex: /\bcreate(Query|NativeQuery)\s*\(/ },
  { label: 'JdbcTemplate', regex: /\bJdbcTemplate\b/ },
  { label: '@Modifying', regex: /@Modifying\b/ }
];

const ALLOWLIST_FILE_REGEX = /(AnaliticoRepository|QueryRepository)\.java$/;
const ALLOWED_RETURN_PROJECTION_REGEX = /(?:DTO|Dto|Projection|Projecao|Resumo)\b/;

function listJavaFiles(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      return listJavaFiles(fullPath);
    }
    return entry.isFile() && entry.name.endsWith('.java') ? [fullPath] : [];
  });
}

function findMatchingParenEnd(source, openParenIdx) {
  let depth = 0;
  let inString = false;
  let inTextBlock = false;
  for (let i = openParenIdx; i < source.length; i++) {
    const ch = source[i];
    if (inTextBlock) {
      if (source.startsWith('"""', i)) {
        inTextBlock = false;
        i += 2;
      }
      continue;
    }
    if (inString) {
      if (ch === '\\') {
        i++;
        continue;
      }
      if (ch === '"') {
        inString = false;
      }
      continue;
    }
    if (source.startsWith('"""', i)) {
      inTextBlock = true;
      i += 2;
      continue;
    }
    if (ch === '"') {
      inString = true;
      continue;
    }
    if (ch === '(') {
      depth++;
    } else if (ch === ')') {
      depth--;
      if (depth === 0) {
        return i;
      }
    }
  }
  return -1;
}

function extractStringLiterals(annotationBody) {
  const literals = [];
  let i = 0;
  while (i < annotationBody.length) {
    if (annotationBody.startsWith('"""', i)) {
      const end = annotationBody.indexOf('"""', i + 3);
      if (end === -1) break;
      literals.push(annotationBody.slice(i + 3, end));
      i = end + 3;
      continue;
    }
    if (annotationBody[i] === '"') {
      let j = i + 1;
      let buf = '';
      while (j < annotationBody.length) {
        if (annotationBody[j] === '\\' && j + 1 < annotationBody.length) {
          buf += annotationBody[j + 1];
          j += 2;
          continue;
        }
        if (annotationBody[j] === '"') {
          break;
        }
        buf += annotationBody[j];
        j++;
      }
      literals.push(buf);
      i = j + 1;
      continue;
    }
    i++;
  }
  return literals;
}

function stripQuotedContent(annotationBody) {
  return annotationBody
    .replace(/"""[\s\S]*?"""/g, '""')
    .replace(/"(?:\\.|[^"\\])*"/g, '""');
}

function lineNumberAt(source, index) {
  return source.slice(0, index).split(/\r?\n/).length;
}

const findings = [];

for (const file of listJavaFiles(javaRoot)) {
  const source = fs.readFileSync(file, 'utf8');
  const relFile = path.relative(repoRoot, file);
  const lines = source.split(/\r?\n/);

  lines.forEach((line, index) => {
    for (const pattern of strictlyForbiddenPatterns) {
      if (pattern.regex.test(line)) {
        findings.push({
          file: relFile,
          line: index + 1,
          pattern: pattern.label,
          text: line.trim()
        });
      }
    }
  });

  const queryRegex = /@Query\s*\(/g;
  let match;
  while ((match = queryRegex.exec(source)) !== null) {
    const startLine = lineNumberAt(source, match.index);
    const openParenIdx = match.index + match[0].length - 1;
    const closeParenIdx = findMatchingParenEnd(source, openParenIdx);
    const baseName = path.basename(file);

    if (!ALLOWLIST_FILE_REGEX.test(baseName)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query',
        text: '@Query is only permitted in *AnaliticoRepository.java or *QueryRepository.java'
      });
      continue;
    }

    if (closeParenIdx === -1) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query',
        text: 'Malformed @Query annotation (unmatched parenthesis)'
      });
      continue;
    }

    const annotationBody = source.slice(openParenIdx + 1, closeParenIdx);
    const unquoted = stripQuotedContent(annotationBody);

    if (/\bnativeQuery\s*=/.test(unquoted)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query-native',
        text: 'nativeQuery is strictly forbidden even in analytical repositories'
      });
      continue;
    }

    if (/\+/.test(unquoted)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query-concat',
        text: 'String concatenation (+) inside @Query is forbidden; use text blocks or static strings'
      });
      continue;
    }

    const literals = extractStringLiterals(annotationBody);
    const jpql = literals.join(' ').trim();
    if (!/^SELECT\b/i.test(jpql)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query-select',
        text: 'Analytical @Query must be a read-only JPQL query starting with SELECT'
      });
      continue;
    }

    if (/\b(INSERT|UPDATE|DELETE|MERGE|DROP|ALTER|TRUNCATE)\b/i.test(jpql) || /;/.test(jpql)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query-dml',
        text: 'Analytical @Query must not contain DML/DDL keywords or semicolons'
      });
      continue;
    }

    if (!/:empresaId\b/.test(jpql)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query-tenant',
        text: 'Analytical @Query must bind :empresaId tenant predicate'
      });
      continue;
    }

    const afterAnnotation = source.slice(closeParenIdx + 1, closeParenIdx + 500);
    const signatureMatch = afterAnnotation.match(/(?:@[A-Za-z0-9_]+(?:\([^)]*\))?\s*)*([\s\S]*?)\(/);
    const returnAndName = signatureMatch ? signatureMatch[1].replace(/\s+/g, ' ').trim() : '';
    const tokens = returnAndName.split(' ');
    const returnType = tokens.slice(0, -1).join(' ');
    if (!ALLOWED_RETURN_PROJECTION_REGEX.test(returnType)) {
      findings.push({
        file: relFile,
        line: startLine,
        pattern: '@Query-projection',
        text: `Analytical @Query must return DTO/interface projection, found: "${returnType || '<unknown>'}"`
      });
    }
  }
}

if (findings.length > 0) {
  console.error('Spring Data JPA audit failed. Prefer derived repository methods before manual queries.');
  for (const finding of findings) {
    console.error(`${finding.file}:${finding.line} [${finding.pattern}] ${finding.text}`);
  }
  process.exit(1);
}

console.log('Spring Data JPA audit passed: no disallowed manual query patterns found.');
