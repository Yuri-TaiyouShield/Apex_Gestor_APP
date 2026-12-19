# Operacao em Producao, SRE, Observabilidade e Backup PITR

## 1. Topologia, TLS e Protecao de Borda

- **Caddy TLS (`infra/caddy/Caddyfile` + `compose.prod.yaml --profile tls`):** imagem pinada por digest, HTTPS/ACME automatico, redirect HTTP->HTTPS 301, HSTS (`max-age=31536000; includeSubDomains; preload`), bloqueio de `/actuator/*` (403) liberando apenas `/actuator/health*`.
- **Nginx (`Apex_Gestor/nginx.conf.template`):** `limit_req_zone` (`30r/m` em `/api/auth/`, `120r/s` em `/api/`, retorno `429`), `client_max_body_size 15m`, `/actuator/` restrito a probes de saude.
- **JVM (`Apex-Gestordemo/Dockerfile` + `compose.prod.yaml`):** `JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=40.0 -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp/heapdump.hprof"` alinhado a `mem_limit: 1024m`.

## 2. Observabilidade & Telemetria

- **Logs Estruturados (`logback-spring.xml`):** formato legivel em `!prod` e JSON (`LogstashEncoder`) em `prod` com MDC (`traceId`, `spanId`, `empresaId`, `filialId`, `userId`) e mascaramento de Bearer, JWT, senhas, CPF e CNPJ.
- **Actuator + Prometheus + Grafana + OTel (`compose.observability.yaml`):** `HealthController` legado removido; probes nativas `/actuator/health/{liveness,readiness}` ativas; `/actuator/{info,metrics/**,prometheus}` protegidos para `SYSADMIN`/`ADMIN_MASTER`; alertas Prometheus cobrindo indisponibilidade, 5xx > 2%, latencia p95 > 1s, HikariCP, heap JVM, deadlocks, fila PDV offline e falhas fiscais.

## 3. Backup Criptografado, PITR e CI/CD

- **MySQL PITR (`infra/mysql/my-pitr.cnf`):** `log-bin=mysql-bin`, `binlog_format=ROW`, `binlog_expire_logs_seconds=604800`, `gtid_mode=ON`, `enforce_gtid_consistency=ON`.
- **Scripts (`scripts/backup-mysql.{ps1,sh}`, `restore-mysql.{ps1,sh}`, `verify-backup-restore.{ps1,sh}`):** dump consistente (`--single-transaction --routines --triggers --events --source-data=2 --flush-logs`), compressao gzip + cifragem **AES-256-GCM** (`APEX_BACKUP_ENCRYPTION_KEY`, formato `APEXGCM1`), `.sha256` + `.manifest.json` com coordenadas de binlog, hook S3/R2 (`APEX_BACKUP_S3_URI`) e replay `mysqlbinlog`. Meta documentada: **RPO <= 5 min**, **RTO <= 30 min**.
- **CI/CD (`.github/workflows/`):** `main.yml`, `backend-ci.yml`, `security-sast.yml` (CodeQL Java+TS, Trivy FS/SBOM/Image `HIGH,CRITICAL --exit-code 1`) e `deploy-release.yml`.
