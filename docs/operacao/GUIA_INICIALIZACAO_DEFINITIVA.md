# Guia Definitivo de Inicialização e Operação Local — Apex Gestor

**Ambiente:** Windows 11 (PowerShell 5.1 / Node.js ESM / Java 25 / Docker Desktop)  
**Data:** 25 de Novembro de 2026  

---

## 1. Visão Geral da Arquitetura Local

| Componente | Tecnologia | Configuração Local | Porta |
|---|---|---|---|
| **Linguagem / Runtime** | Java OpenJDK (Temurin) | `JAVA_HOME` detectado via `bootstrap-env.ps1` | N/A |
| **Node.js** | Node.js v24 / npm | `NODE_HOME` | N/A |
| **Build Tool Backend** | Maven 3.9 / Maven Wrapper | `MAVEN_HOME` ou `.\mvnw.cmd` | N/A |
| **Banco de Dados** | MySQL Server 8.4 (`MySQL84` ou container `apex-db`) | Schema `apex_db` | `3306` (nativo) / `2705` (container) |
| **Backend API** | Spring Boot 4.0.0 (Java 25) | `Apex-Gestordemo` (Spring Security, JWT, JPA, Flyway `V2..V20`) | `8080` (`18080` em `test`) |
| **Frontend Web** | Angular 19 + Ionic 8 | `Apex_Gestor` (`web-client` padrão; `web-staff` com `--profile full`; `same-origin` `/api/` via Nginx `nginxinc/nginx-unprivileged`) | `4201` (`web-client`), `4200` (`web-staff`) / `14200`, `14201` em `test` |
| **CLI Unificada** | `ApexInfrastructureManager` | `.\apex.ps1` (Windows) / `./apex.sh` (Linux/macOS) + `compose.yaml` | N/A |
| **Mensageria** | Transactional Outbox Pattern | Armazenamento transacional em MySQL (`financial_document_outbox`) | N/A |

---

## 2. Pré-requisitos e Inicialização do Ambiente (Bootstrap)

O script `scripts/bootstrap-env.ps1` é **idempotente** e configura `PATH`, `JAVA_HOME`, `NODE_HOME`, `NPM_CONFIG_PREFIX`, `DOCKER_HOME` e `MAVEN_HOME` no escopo do **Usuário**.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\bootstrap-env.ps1 -CheckOnly -SkipNpmGlobalInstall
```

---

## 3. Banco de Dados MySQL e Rotinas de Backup/Restore

### Migrações Flyway:
O sistema seleciona o diretório de migrações automaticamente em `FlywayRuntimeConfig.java`:
- MySQL: `classpath:db/migration-mysql`
- H2 / Testes: `classpath:db/migration`
- Migrações aplicadas: cadeia versionada incremental (`V2` até `V20`).

### Configurações de Conexão (via `.env` não versionado):
- **Host / Porta nativa:** `127.0.0.1:3306` (`MySQL84`) ou container Docker (`HOST_DB_PORT=2705`)
- **Base de Dados:** `apex_db`
- **Usuário da Aplicação:** `apex_app` (`DB_USERNAME`)
- **Senha e JWT Secret:** definidos exclusivamente em `.env` ou variáveis de processo (nunca versionar segredos reais).

### Rotinas de Backup e Restauração:
- Backup completo (via CLI no Windows ou script direto; gera `.sql` e `.sql.sha256` preservando backups anteriores):
  ```powershell
  .\apex.ps1 db:backup --env dev
  # ou diretamente:
  powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backup-mysql.ps1 -OutputDirectory .\backups
  ```
- Restauração segura em banco isolado/descartável (valida `.sha256`, bloqueia `prod` e realiza streaming binário em PS 5.1):
  ```powershell
  .\apex.ps1 db:restore --env test --file .\backups\arquivo.sql --confirm-db apex_db --allow-data-loss
  # ou diretamente em banco isolado distinto do .env:
  powershell -NoProfile -ExecutionPolicy Bypass -File scripts\restore-mysql.ps1 -SqlFile .\backups\arquivo.sql -DatabaseName apex_restore_homolog -ConfirmDatabase apex_restore_homolog -AllowDataLoss
  ```

---

## 4. Inicialização do Backend (Spring Boot)

O Spring Boot exige que `DB_PASSWORD` e `APEX_JWT_SECRET` estejam presentes no ambiente do processo (fail-closed). Caso utilize `.env` local com `mvnw.cmd`, carregue as variáveis na sessão PowerShell antes de iniciar:

```powershell
Get-Content .\.env | ForEach-Object {
  if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim('"'), "Process")
  }
}
node scripts/run-maven.cjs spring-boot:run
```

### Endpoints de Diagnóstico e Validação:
- Health Check: `GET http://localhost:8080/actuator/health` -> `{"status":"UP"}`
- Segurança: `GET http://localhost:8080/api/produtos` -> `401 Unauthorized` ou `402` sem credenciais
- Login: `POST http://localhost:8080/api/auth/login`

---

## 5. Orquestração Full-Stack e Frontend

Via CLI unificada (`.\apex.ps1` no Windows ou `./apex.sh` em Linux/macOS), o `web-client` é servido em `same-origin` atrás do proxy reverso Nginx (`/api/` -> `backend-api:8080`, evitando CORS em runtime containerizado):

```powershell
.\apex.ps1 doctor --env test --json
.\apex.ps1 up --env test
.\apex.ps1 status --env test
.\apex.ps1 stop --env test
```

Para desenvolvimento frontend isolado com `ng serve`:

```powershell
npm run dev:frontend
```
Ou dentro de `Apex_Gestor`: `npm run start:web` (`http://localhost:4200`). Build web seguro: `npm --prefix Apex_Gestor run build:web:client:secure`.

---

## 6. Execução de Testes Automatizados e Auditorias

```powershell
# Suíte rápida unificada (auditorias + Node infra + lint frontend + Maven fast com 0 skips)
.\apex.ps1 test

# Suíte de integração real MySQL 8.4 (Testcontainers fail-fast, 0 skips)
.\apex.ps1 test:mysql

# Auditorias individuais
node scripts/audit-no-secrets.cjs
node scripts/audit-spring-data-jpa.cjs
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\audit\apex-enterprise-audit.ps1 -SkipBuild -Strict
```

*Baseline homologada (Fases 6–9): perfil `fast` com `35` suítes (`128` no cabeçalho Surefire / `139` casos `<testcase>` com `@Nested`, `0` skips) e `MySqlOperationalFlowTests` com fail-fast obrigatório quando o Docker daemon está indisponível (`-Pmysql-integration`, `0` skips).*
