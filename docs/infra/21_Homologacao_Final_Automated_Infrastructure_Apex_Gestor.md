# Homologação Final — ApexInfrastructureManager (Fases 1 a 9)

**Projeto:** Apex Gestor ERP (`F:\Apex_Gestor_APP`)  
**Branch:** `feat/fullstack-cadastros-clientes-sidebar-crud-unificado`  
**Status Global:** `COMPLETED` — **Fases 1 a 9 `APPROVED` por revisão independente (`code-reviewer`)**  
**Data:** 25 de Novembro de 2026

---

## 1. Sumário Executivo

O **ApexInfrastructureManager** foi implementado, testado, auditado e homologado integralmente nas **Fases 1 a 9**, unificando o ciclo de inicialização, orquestração Docker, validação de ambiente, integração MySQL 8.4 real via Testcontainers, segurança CI/CD, backup/restore com SHA-256 e documentação operacional do **Apex Gestor ERP**.

Todas as execuções preservaram integralmente o `MySQL84` nativo (`127.0.0.1:3306`, `Running`), os volumes persistentes existentes e o trabalho pré-existente do Sublote 5.2 (`ForecastPlanejamento*`, `V19__planejamento_forecast.sql`, `finance-forecast.page*`, `.agents/`, `.ua/`, `docs/governance/`).

---

## 2. Resultado Consolidado por Fase

| Fase | Escopo | Parecer Independente (`code-reviewer`) |
|---|---|---|
| **1 — Saneamento Base** | Scripts `backup-mysql.ps1`, `restore-mysql.ps1`, `run-maven.cjs`, `audit-no-secrets.cjs`, `bootstrap-env.ps1`, `.env.example`, remoção de legado | `APPROVED` (Rodada 3 — `5a7469bc`) |
| **2 — Docker Runtime & Multiplataforma** | `logger.mjs`, `process-runner.mjs`, `lock-manager.mjs`, `execution-state.mjs`, `docker-fsm.mjs` (auto-start sem UAC, Equal Jitter, AbortSignal) | `APPROVED` (Rodada 2 — `707556bc`) |
| **3 — Compose, Dockerfiles & Nginx** | `compose.yaml` + `compose.{dev,test,prod}.yaml`, containers non-root + `HealthProbe` Java puro, Nginx `same-origin`, `14/14` Playwright E2E, fix `CaixaService` `READ ONLY` | `APPROVED` (Rodada 2 — `eb1ea65a`) |
| **4 — Core do Infrastructure Manager** | `env-resolver.mjs`, `port-probe.mjs` (proteção `3306` + WinNAT), `health-probe.mjs`, `surefire-verifier.mjs` | `APPROVED` (Rodada 2 — `f825fc83`) |
| **5 — CLI & Wrappers** | `compose-runner.mjs`, `doctor.mjs`, `apex-cli.mjs`, `apex.ps1` (PS 5.1+), `apex.sh` (POSIX LF), `infra:*` em `package.json` | `APPROVED` (Rodada 3 — `e7fcd45d`) |
| **6 — Testcontainers & MySQL 8.4** | Perfis `fast` / `mysql-integration`, remoção de skips, fix real `QueryInfo` (`V20__fix_politica_sod_column_name.sql`), `ApiExceptionHandler` mascarado + `ApiExceptionHandlerTests` | `APPROVED` (Rodada 2 — `16f6a646`) |
| **7 — CI/CD & Supply Chain** | `main.yml` e `backend-ci.yml` (`permissions: {}`, `persist-credentials: false`, SHA-pinning, sem `pwsh` no Linux, sem `|| true`), CycloneDX SBOM + Trivy digest, `dependabot.yml`, `requiredSuites` | `APPROVED` (Rodada 2 — `a42b7dd1`) |
| **8 — Segurança, Resiliência & Backup** | Injeção de falha `apex-db` (`200 UP -> 503 DOWN -> 200 UP`), trava `prod`, backup/restore MySQL 8.4 (UTF-8/emoji + schema ERP `97` tabelas), rejeição de `.sha256` adulterado | `APPROVED` (Rodada 1 — `462f7263`) |
| **9 — Documentação & Homologação Final** | `ARQUITETURA_INFRAESTRUTURA_APEX.md`, `backup-restore.md`, `GUIA_INICIALIZACAO_DEFINITIVA.md`, `RUNBOOK_ORQUESTRACAO_APEX.md`, Matriz de 20 Cenários, relatório `.docx` | `APPROVED` (Rodada 2 — `fc2cac45`) |

---

## 3. Descobertas Reais e Correções Estruturais

1. **Bug real de MySQL 8.4 (`Error 1792 / SQLState 25006`) em `GET /api/caixa/atual` (Fase 3):** `CaixaService.statusAtual` (`@Transactional(readOnly = true)`) invocava query com `@Lock(PESSIMISTIC_WRITE)` (`FOR UPDATE`). Corrigido com método de leitura sem lock em `CaixaSessaoRepository` + `CaixaServiceReadOnlyRegressionTests`.
2. **Bug real de `mysql-connector-j:9.5.0` (`QueryInfo.getQueryReturnType()`) em `POST /api/financeiro/orcamentos` (Fase 6):** o parser do driver classificava o sufixo `into` da coluna `exigir_aprovador_distinto` como `SELECT ... INTO` (`DOES_NOT_PRODUCE_RESULT_SET`). Corrigido com migration idempotente `V20__fix_politica_sod_column_name.sql` (`exigir_aprovador_diferente`) preservando intactos os campos Java e contratos JSON/API.
3. **Hardening de Logs em `ApiExceptionHandler` (Fase 6):** `handleDataAccess` passou a emitir log estruturado `data_access_error` com mascaramento via `DataProtectionService`, ocultação de credenciais JDBC e sanitização de `\r\n`, além de guarda `request == null` em `createProblem` e suíte `ApiExceptionHandlerTests`.

---

## 4. Evidências da Regressão Final

- `.\apex.ps1 doctor --env test --json` -> `exit 0` (`ok: true`, `blockers: []`, `nativeMysql84.acceptingConnections: true`).
- `.\apex.ps1 test` -> `exit 0` (`audit-no-secrets.cjs`, `audit-spring-data-jpa.cjs`, `15/15` `apex-infra.test.mjs`, `npm run lint`, Maven `fast`: `35` suítes / `128` no atributo `tests` / `139` `<testcase>` com `@Nested`, `0` falhas, `0` skips).
- `.\apex.ps1 test:mysql` -> `exit 0` (`MySQL 8.4 integration PASS: 1 testes, 0 falhas, 0 ignorados`, Flyway `V2..V20` = `19` migrations, escrita SoD/Orçamento/Forecast/Envers).
- `node scripts/run-maven.cjs -Dtest=FlywayRuntimeTests test` -> `exit 0` (`1/1 PASS`, `0` skips).
- `powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\audit\apex-enterprise-audit.ps1 -SkipBuild -Strict` -> `exit 0`.
- `wsl -d Ubuntu`: `bash -n apex.sh` (`0`), `sh -n apex.sh` (`0`), `yaml.safe_load` nos 7 `.yml`/`.yaml` (`YAML_PARSE_OK`), guarda fail-fast `./apex.sh` sem Node Linux (`exit 1`).
- **Classificação Multiplataforma (Cenário 20):** Windows 11 validado ao vivo; WSL2 Ubuntu e containers Linux locais validados ao vivo (workflows `ubuntu-latest` definidos no GitHub Actions aguardando execução remota); macOS validado via lógica POSIX de `apex.sh` e testes unitários em `apex-infra.test.mjs` (**parcial**, pendente de hardware Apple físico).
