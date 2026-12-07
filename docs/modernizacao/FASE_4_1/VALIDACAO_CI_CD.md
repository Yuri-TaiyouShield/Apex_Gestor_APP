# Validação e Auditoria de CI/CD — Fase 4.1 (`02cf88a8`)

- **Escopo Auditado:** `.github/workflows/{main,backend-ci,deploy-release,security-sast}.yml` + `Apex_Gestor/Dockerfile` + `Apex-Gestordemo/Dockerfile`
- **Commits de Correção Aplicados:** `6689d3fa` (`sonarcloud` `if:`, `backend-ci` `requiredSuites`, `test:electron`), `8100de9b` (`Apex_Gestor/Dockerfile`), `e27a9ae2` (remoção de `--legacy-peer-deps` em `main.yml`)

---

## 1. Inventário e Compatibilidade dos 4 Workflows

| Workflow | Trigger Principal | Stack / Versões Configuradas | Ajustes Aplicados na Fase 4.1 | Status |
|---|---|---|---|---|
| **`.github/workflows/main.yml`** | `push` (`main`, `v*`), `pull_request` (`main`), `workflow_dispatch` | `NODE_VERSION: '22'`, `JAVA_VERSION: '25'`, `ANDROID_JAVA_VERSION: '21'`, Trivy `0.61.1`, SonarScan `v8.5.1` | 1. Corrigido `sonarcloud.if` (L353) de `secrets.SONAR_TOKEN != ''` para `vars.SONAR_ENABLED == 'true'`.<br>2. Adicionado `npm run test:electron` em `desktop-windows` (L550) antes de `build:electron:secure`.<br>3. Removido `--legacy-peer-deps` em todos os 5 passos `npm ci` (`205, 300, 408, 548, 638`). | **VALIDO (`YAML_VALID`)** |
| **`.github/workflows/backend-ci.yml`** | `pull_request`, `push` (`main`, `codex/**`) | Node `22`, Temurin Java `25`, Maven `run-maven.cjs`, MySQL 8.4 | Sincronizado `requiredSuites` (L121) para `['MySqlOperationalFlowTests', 'MySql84SchemaAndQueryIT', 'MySql84OperationalConcurrencyIT']`. | **VALIDO (`YAML_VALID`)** |
| **`.github/workflows/security-sast.yml`** | `push`/`PR` `main`, `cron` semanal, `workflow_dispatch` | CodeQL `v4.39.5` (`java-kotlin` Java 25, `javascript-typescript`), Trivy `0.61.1` config scan, `audit-no-secrets.cjs` | Nenhuma alteração necessária; já isento de `secrets` em `if:` e com `permissions` restritas. | **VALIDO (`YAML_VALID`)** |
| **`.github/workflows/deploy-release.yml`** | Tags `v*`, `workflow_dispatch` (`staging`/`production`) | GHCR, Buildx `v4.4.1`, Trivy `0.61.1` (`HIGH,CRITICAL --ignore-unfixed`), `STAGING_DEPLOY_ENABLED` | Nenhuma alteração necessária; usa `vars.STAGING_DEPLOY_ENABLED == 'true'` e varre imagens antes do push. | **VALIDO (`YAML_VALID`)** |

---

## 2. Verificação de Compatibilidade Técnica para PR na `main`

1. **Angular `21.2.27` + CLI/Build `21.2.32` + Node `22`:**
   - `NODE_VERSION: '22'` no `ubuntu-latest` (`actions/setup-node@v6.4.0`) atende `^20.19.0 || ^22.12.0 || >=24.0.0`.
   - `Apex_Gestor/Dockerfile:2` atualizado para `node:22-bookworm-slim@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb` e `npm ci` estrito sem `--legacy-peer-deps`.
   - `npm --prefix Apex_Gestor audit --omit=dev --audit-level=high` em `main.yml:303` e Trivy SBOM/Image em `main.yml:251-266` desbloqueados (`0` CVEs em produção).
2. **Backend Java `25` + Flyway `V30` + ZXing `3.5.3`:**
   - `com.google.zxing:core:3.5.3` e `com.google.zxing:javase:3.5.3` possuem licença **`Apache-2.0`**, aprovada no gate de licenças de `main.yml:208-229` (bloqueia apenas `AGPL|GPL-*|SSPL|BUSL` sem `classpath-exception`).
   - `MySql84SchemaAndQueryIT`, `FlywayRuntimeTests` e `MySqlSchemaValidationProbeTests` atualizados para `V2..V30` (`29` scripts).
3. **Android SDK `36` & Electron:**
   - `mobile-android` (`main.yml:589-732`) instala `platforms;android-36` e `build-tools;36.0.0`, compatíveis com `ANDROID_JAVA_VERSION: '21'`, `compileSdk 36`, `targetSdk 36` e Capacitor `8.6.3`.
   - `desktop-windows` passa a bloquear build se `npm run test:electron` (`11/11`) falhar.
4. **Higiene de Permissões & Execução Local:**
   - Todos os 4 workflows mantêm `permissions: {}` na raiz, `persist-credentials: false`, actions pinadas por SHA e `FORCE_JAVASCRIPT_ACTIONS_TO_NODE24: 'true'`.
   - Busca por `if:.*secrets\.` e `legacy-peer-deps` em `.github/workflows/*.yml`: **`0` ocorrências**.

---

## 3. Riscos Residuais e Atenções para a Primeira Execução de PR na `main`

1. **Docker Daemon em Runners Self-Hosted / Estação Local:** Os jobs `mysql-integration`, `supply-chain-security` (Trivy), `orchestration` (`compose.test.yaml`) e `iac-and-secrets-audit` dependem do daemon Docker ativo (funcionam nativamente em `ubuntu-latest` no GitHub Actions; na estação Windows local exigem iniciar Docker Desktop).
2. **Ativação Opcional do SonarCloud (`main.yml:353`):** Como o gate foi alterado para `if: ${{ vars.SONAR_ENABLED == 'true' }}`, o job `sonarcloud` ficará em `skipped` até que o mantenedor configure a Repository Variable `SONAR_ENABLED=true` e o secret `SONAR_TOKEN` no GitHub.
3. **Secrets para Artefatos Assinados (`deploy-release.yml` / `main.yml`):** Sem `WIN_CSC_LINK` e `ANDROID_KEYSTORE_*`, o CI produz artefatos marcados explicitamente `[NON-PRODUCTION CI VERIFICATION ONLY]`; distribuição final em produção requer configuração desses segredos no repositório.
4. **Pendência Externa no Workspace Local:** As alterações não commitadas de logística (`V31`/`V32`) existentes fora desta branch no diretório `F:\Apex_Gestor_APP` devem ser segregadas antes de qualquer push/PR deste branch de integração para evitar mistura de escopo.
