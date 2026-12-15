import fs from 'node:fs';
import path from 'node:path';

/**
 * Parses a single Surefire/Failsafe TEST-*.xml testsuite, validating structural integrity and required attributes.
 */
export function parseTestsuiteXml(xmlContent, fileName = 'unknown.xml') {
  if (typeof xmlContent !== 'string' || !xmlContent.includes('<testsuite')) {
    throw new Error(`Relatorio XML invalido ou corrompido: ${fileName}`);
  }
  const tagMatch = xmlContent.match(/<testsuite\b([^>]*?)(\/?)>/i);
  if (!tagMatch) {
    throw new Error(`Cabecalho <testsuite> ausente em ${fileName}`);
  }
  const selfClosing = tagMatch[2] === '/';
  if (!selfClosing && !/<\/testsuite\s*>/i.test(xmlContent)) {
    throw new Error(`Relatorio XML truncado (sem </testsuite>): ${fileName}`);
  }
  const attrs = tagMatch[1];
  const readRequiredNum = (name) => {
    const m = attrs.match(new RegExp(`\\b${name}\\s*=\\s*["'](\\d+)["']`, 'i'));
    if (!m) {
      throw new Error(`Atributo obrigatorio '${name}' ausente ou nao numerico em ${fileName}`);
    }
    return Number(m[1]);
  };
  const readOptionalNum = (name) => {
    const m = attrs.match(new RegExp(`\\b${name}\\s*=\\s*["'](\\d+)["']`, 'i'));
    return m ? Number(m[1]) : 0;
  };
  const nameMatch = attrs.match(/\bname\s*=\s*["']([^"']+)["']/i);
  return {
    file: fileName,
    name: nameMatch ? nameMatch[1] : fileName,
    tests: readRequiredNum('tests'),
    failures: readOptionalNum('failures'),
    errors: readOptionalNum('errors'),
    skipped: readOptionalNum('skipped')
  };
}

/**
 * Verifies Maven Surefire/Failsafe XML reports strictly, failing when tests===0 or skipped>0 (strict mode).
 */
export function verifySurefireReports(reportDirs, options = {}) {
  const dirs = Array.isArray(reportDirs) ? reportDirs : [reportDirs];
  const fsApi = options.fsApi || fs;
  const failOnSkipped = options.failOnSkipped !== false;
  const minTests = options.minTests ?? 1;
  const minMtimeMs = options.minMtimeMs ?? null;
  const requiredSuites = Array.isArray(options.requiredSuites)
    ? options.requiredSuites.filter((s) => typeof s === 'string' && s.trim().length > 0)
    : [];

  const suites = [];
  const invalidFiles = [];

  for (const dir of dirs) {
    if (!dir || !fsApi.existsSync(dir)) {
      continue;
    }
    const entries = fsApi.readdirSync(dir)
      .filter((name) => /^TEST-.*\.xml$/i.test(name))
      .sort();

    for (const name of entries) {
      const fullPath = path.join(dir, name);
      try {
        if (minMtimeMs !== null && typeof fsApi.statSync === 'function') {
          const stat = fsApi.statSync(fullPath);
          if (stat.mtimeMs < minMtimeMs) {
            continue;
          }
        }
        const xml = fsApi.readFileSync(fullPath, 'utf8');
        suites.push(parseTestsuiteXml(xml, name));
      } catch (err) {
        invalidFiles.push({ file: fullPath, error: err.message });
      }
    }
  }

  const totals = suites.reduce(
    (acc, s) => ({
      tests: acc.tests + s.tests,
      failures: acc.failures + s.failures,
      errors: acc.errors + s.errors,
      skipped: acc.skipped + s.skipped
    }),
    { tests: 0, failures: 0, errors: 0, skipped: 0 }
  );

  const reasons = [];
  if (invalidFiles.length > 0) {
    reasons.push(`Relatorios XML invalidos: ${invalidFiles.map((f) => f.file).join(', ')}`);
  }
  if (suites.length === 0 || totals.tests < minTests) {
    reasons.push(`Nenhum teste executado nos relatorios (tests=${totals.tests}, esperado >= ${minTests}).`);
  }
  if (totals.failures > 0) {
    reasons.push(`Falhas detectadas: failures=${totals.failures}.`);
  }
  if (totals.errors > 0) {
    reasons.push(`Erros detectados: errors=${totals.errors}.`);
  }
  if (failOnSkipped && totals.skipped > 0) {
    const skippedSuites = suites.filter((s) => s.skipped > 0).map((s) => `${s.name}(${s.skipped})`);
    reasons.push(`Testes ignorados (skipped=${totals.skipped}) proibidos neste gate: ${skippedSuites.join(', ')}`);
  }
  for (const required of requiredSuites) {
    const matched = suites.find(
      (s) => s.name === required || s.name.endsWith(`.${required}`)
    );
    if (!matched || matched.tests < 1) {
      reasons.push(`Suite obrigatoria ausente ou sem testes executados: ${required}`);
    }
  }

  return {
    ok: reasons.length === 0,
    suiteCount: suites.length,
    totals,
    suites,
    invalidFiles,
    reasons
  };
}
