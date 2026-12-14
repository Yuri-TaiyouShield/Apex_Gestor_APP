# Consolidação do CodeQL (Opção A — GitHub Default Setup)

- **Commit:** `f1ea0c4e` (`ci(security): consolidate CodeQL configuration to GitHub Default Setup`)
- **Arquivo ajustado:** `.github/workflows/security-sast.yml`

## 1. Problema Identificado

Na 1ª execução da Draft PR #34, o workflow personalizado `security-sast.yml` falhou nos jobs `CodeQL SAST (javascript-typescript)` e `CodeQL SAST (java-kotlin)` com:

> `Code Scanning could not process the submitted SARIF file: CodeQL analyses from advanced configurations cannot be processed when the default setup is enabled`

Simultaneamente, o **GitHub CodeQL Default Setup** (run `49150657356`) executou e aprovou **3/3** análises nativas (`Analyze (javascript-typescript)`, `Analyze (java-kotlin)` e `Analyze (actions)`).

## 2. Decisão Arquitetural Aplicada (Opção A)

- **Preservado integralmente** o GitHub CodeQL Default Setup no repositório (gerenciado nativamente pelo GitHub, sem risco de drift de versões de `codeql-action`).
- **Removido exclusivamente** o job duplicado `codeql` (e suas etapas de upload SARIF) de `.github/workflows/security-sast.yml`.
- **Preservado integralmente** o job `iac-and-secrets-audit` (`IaC Misconfiguration & Secret Audit`) com:
  - `permissions: {}` no topo e `contents: read` no job;
  - `actions/checkout` com `persist-credentials: false` e SHA-pinning;
  - `node scripts/audit-no-secrets.cjs`;
  - `trivy config` (`--severity HIGH,CRITICAL --exit-code 1`) sobre Dockerfiles, Compose e workflows.
- **Auditoria nos demais workflows:** confirmadas `0` ocorrências remanescentes de `codeql-action` em `.github/workflows/*.yml` e `YAML_VALID=5` (`main.yml`, `backend-ci.yml`, `security-sast.yml`, `deploy-release.yml`, `dependabot.yml`).
