# Arquitetura e Operacao — ApexInfrastructureManager

**Projeto:** Apex Gestor ERP  
**Repositório:** `F:\Apex_Gestor_APP`  
**Entrada Unificada:** `.\apex.ps1` (Windows PowerShell 5.1+) | `./apex.sh` (Linux / WSL2 / macOS POSIX)

---

## 1. Visão Geral dos Módulos (`scripts/infra/`)

| Módulo | Responsabilidade |
|---|---|
| `logger.mjs` | Redação longest-first de segredos em logs JSON/texto, mascaramento de flags `-p` e campos sensíveis. |
| `process-runner.mjs` | Execução `shell: false` (Windows `.cmd` via `cmd.exe /d /c`), suporte a `AbortSignal`, timeout (`130`/`124`) e normalização UTF-16LE BOM. |
| `lock-manager.mjs` | Lock atômico via `renameSync` + token UUID sem corrida TOCTOU, detecção de lock stale e preservação de sinais. |
| `execution-state.mjs` | Persistência atômica de estado e diagnósticos em `docs/infra/infrastructure_execution_state.json`. |
| `docker-fsm.mjs` | Máquina de estados multiplataforma para inicialização do Docker sem UAC/sudo (Windows Desktop user-space, Linux rootless/socket, macOS `/Applications/Docker.app`) com Equal Jitter backoff. |
| `env-resolver.mjs` | Validação fail-closed de `.env` e ambiente (`dev`, `test`, `prod`), bloqueio de `dbMode=native` e `root` em `prod`, defaults efêmeros exclusivos de `test`. |
| `port-probe.mjs` | Sondagem TCP real de portas, proteção obrigatória de `MySQL84` (`127.0.0.1:3306`), detecção de duplicidades e realocação automática segura (com fallback efêmero WinNAT). |
| `health-probe.mjs` | Polling HTTP com `AbortSignal` para `/actuator/health` e `/healthz` sem falso positivo em 503/non-JSON. |
| `surefire-verifier.mjs` | Leitura estrita de `TEST-*.xml` exigindo XML completo, `tests >= 1`, `failures=0`, `errors=0`, `skipped=0`, `minMtimeMs` e `requiredSuites`. |
| `compose-runner.mjs` | Orquestração de `compose.yaml` + `compose.{dev,test,prod}.yaml` com isolamento de `.env` em memória (sem segredos em disco) e proteção de volumes persistentes. |
| `doctor.mjs` | Diagnóstico não-destrutivo completo de toolchain, Docker, `MySQL84`, portas, `.env` e relatórios Surefire. |
| `apex-cli.mjs` | Parser de flags inline (`up`, `start`, `stop`, `down`, `status`, `logs`, `doctor`, `test`, `test:mysql`, `db:backup`, `db:restore`, `help`). |

---

## 2. Topologia Docker Compose & Perfis Maven

- **Base (`compose.yaml`):** `apex-db` (`mysql:8.4.0`), `backend-api` (non-root `10001:10001`, `HealthProbe.class` Java puro), `web-client` (`nginxinc/nginx-unprivileged`, `101:101`, `same-origin` atrás do proxy), `web-staff` e `rabbitmq` opcional (`--profile messaging`).
- **Overlays:** `compose.dev.yaml` (desenvolvimento com volume persistente), `compose.test.yaml` (`tmpfs`, portas `2715`/`18080`/`14200`/`14201`, `--profile e2e` com `playwright-e2e`), `compose.prod.yaml` (`read_only: true`, `cap_drop: ALL`, rede `apex_internal`, fail-closed).
- **Perfis Maven (`Apex-Gestordemo/pom.xml`):**
  - `fast` (padrão): exclui `mysql-integration` e `mysql-schema-probe` (executa em ~30s com H2 + MockMvc).
  - `mysql-integration`: executa `MySqlOperationalFlowTests` contra container real `mysql:8.4.0` (Testcontainers) com guarda fail-fast se Docker estiver indisponível (`Skipped: 0`).

---

## 3. Comandos Operacionais Principais

```powershell
# Diagnóstico não-destrutivo
.\apex.ps1 doctor --env test --json

# Suíte rápida (auditorias + Node infra + frontend lint + Maven fast)
.\apex.ps1 test

# Suíte de integração MySQL 8.4 real (Testcontainers, 0 skips)
.\apex.ps1 test:mysql

# Subir/parar ambiente de teste ou dev
.\apex.ps1 up --env test
.\apex.ps1 status --env test
.\apex.ps1 stop --env test

# Backup e Restore controlado (Windows; bloqueado em prod; Linux/macOS retorna exit 2)
.\apex.ps1 db:backup --env dev
.\apex.ps1 db:restore --env test --file .\backups\arquivo.sql --confirm-db apex_db --allow-data-loss
```

---

## 4. Matriz de Aceitação (20 Cenários)

| # | Cenário | Resultado | Evidência / Escopo |
|---|---|---|---|
| 1 | `doctor` sem destruir estado | **PASS** | `.\apex.ps1 doctor --env test --json` (Windows 11 + WSL2 Ubuntu) |
| 2 | Preservação do `MySQL84` nativo (`127.0.0.1:3306`) | **PASS** | Porta 3306 protegida em `port-probe.mjs` e `MySQL84` `Running` contínuo |
| 3 | Preservação de volumes Docker persistentes | **PASS** | Nenhum `prune`/`down -v` em volumes persistentes |
| 4 | Auto-start Docker Desktop em Windows sem UAC | **PASS** | `docker-fsm.mjs`: `DAEMON_PROBE -> STARTING -> HEALTHY` (`com.docker.service` mantido `Stopped/Manual`) |
| 5 | Detecção de Docker ausente / bloqueado sem loop | **PASS** | `apex-infra.test.mjs` (`CLI_NOT_FOUND`, `BLOCKED_NEEDS_ADMIN_ACTION`, `TIMEOUT`) |
| 6 | Cancelamento via `AbortSignal` em voo | **PASS** | `apex-infra.test.mjs` (`START_FAILED` em `68ms`, `healthProbe` abortado) |
| 7 | Lock atômico contra execução concorrente | **PASS** | `apex-infra.test.mjs` (sem TOCTOU, token UUID) |
| 8 | Bloqueio fail-closed em `prod` (`dbMode=native`, `root`, placeholders) | **PASS** | `env-resolver.mjs` + `compose.prod.yaml` (`--env-file NUL` falha) |
| 9 | Realocação automática de porta ocupada + fallback WinNAT | **PASS** | `port-probe.mjs` + `apex-infra.test.mjs` |
| 10 | Stack Compose `test` + Nginx `same-origin` + `14/14` Playwright E2E | **PASS** | Execução ao vivo na Fase 3 (script temporário `test_fase3_compose_live.mjs` removido após homologação) + `compose.test.yaml` |
| 11 | Hardening `prod` (`read_only`, `cap_drop: ALL`, `apex_internal`, `/actuator/` 404) | **PASS** | Validado em container na Fase 3 (`code-reviewer` Round 2) |
| 12 | Suíte rápida `.\apex.ps1 test` com `0` skips | **PASS** | `35` suítes `fast` (`128` no atributo `tests` / `139` casos `<testcase>` com `@Nested`, `0` skips) + `15/15` Node + lint + auditorias (`doctor` soma `37` suítes / `130` no cabeçalho incluindo relatórios MySQL) |
| 13 | Suíte `.\apex.ps1 test:mysql` em MySQL 8.4 real (`0` skips) | **PASS** | `MySqlOperationalFlowTests`: Flyway `V2..V20`, SoD, Orçamento, Forecast, Envers (`1/1 PASS`) |
| 14 | Correção real de bug MySQL 8.4 (`QueryInfo` `exigir_aprovador_distinto`) | **PASS** | Migration `V20__fix_politica_sod_column_name.sql` idempotente + `ApiExceptionHandler` mascarado |
| 15 | Fail-fast Testcontainers sem `@Testcontainers(disabledWithoutDocker=true)` | **PASS** | Removido `disabledWithoutDocker` e `@EnabledIf`; `surefire-verifier.mjs` exige `0` skips e `requiredSuites` |
| 16 | Backup/Restore MySQL 8.4 com `.sha256` e UTF-8/emoji | **PASS** | Execução ao vivo na Fase 8 (script temporário `test_fase8_resilience.ps1` em `scratch/`) + validação do schema ERP completo (`97` tabelas) |
| 17 | Rejeição de `.sha256` adulterado e trava `db:restore --env prod` | **PASS** | `exit 2` em `prod` e exceção explícita em checksum divergente |
| 18 | Injeção de falha `apex-db` stop -> `503 DOWN` -> start -> `200 UP` | **PASS** | Validado ao vivo em `-p apex_fase8_fault` |
| 19 | CI/CD GitHub Actions endurecido (`main.yml`, `backend-ci.yml`, `dependabot.yml`) | **PASS** | `permissions: {}`, `persist-credentials: false`, SHA-pinning, Trivy digest, SBOM CycloneDX, `YAML_PARSE_OK` |
| 20 | Multiplataforma: Windows 11 + Linux (WSL2/Containers) + macOS (POSIX) | **PASS (Win/Containers) / PARCIAL (macOS)** | Windows 11 validado ao vivo; WSL2 Ubuntu validado (`bash -n`, `yaml.safe_load`, fail-fast `./apex.sh` sem Node Linux) + containers Linux locais (`Playwright`/`Nginx`/`MySQL`); workflows `ubuntu-latest` definidos e aguardando execução remota no GitHub; macOS validado via `apex.sh` POSIX e mocks unitários em `apex-infra.test.mjs` (pendente de hardware Apple físico) |
