# Backup, Criptografia, PITR e Restore Operacional

Este runbook cobre o ciclo completo de backup e recuperação do MySQL 8.4 do Apex Gestor em Windows (`.ps1`) e Linux/macOS (`.sh`), com compressão Gzip, criptografia autenticada **AES-256-GCM**, integridade **SHA-256**, sincronização off-site S3/R2, alertas por webhook e **Point-in-Time Recovery (PITR)** via binary logs.

## Objetivos de Continuidade (SLOs)

- **RPO alvo:** `<= 5 minutos` em produção com envio contínuo de binary logs (`infra/mysql/my-pitr.cnf`: `log-bin=mysql-bin`, `binlog_format=ROW`, `gtid_mode=ON`, `binlog_expire_logs_seconds=604800`) e backups full diários automatizados.
- **RTO alvo:** `<= 30 minutos` para provisionar base limpa, restaurar o snapshot `.sql.gz.enc`, aplicar replay PITR (`mysqlbinlog`) e validar migrations/integridade antes de retomar tráfego.
- **Retenção segura:** backups anteriores **nunca são apagados automaticamente** (`-PruneExpired -RetentionDays <N>` / `--prune-expired --retention-days <N>` é opt-in explícito).
- **Criptografia e cópia off-site:** defina `APEX_BACKUP_ENCRYPTION_KEY` (mínimo 16 caracteres via Secret Manager) para gerar `.sql.gz.enc` (`APEXGCM1` AES-256-GCM) e `APEX_BACKUP_S3_URI` (com `APEX_BACKUP_S3_ENDPOINT` opcional para Cloudflare R2/MinIO) para cópia geográfica imediata.
- **Alerta de falha:** defina `APEX_BACKUP_WEBHOOK_URL` para notificação automática caso o job de backup falhe.

## Execução do Backup

Os scripts auto-detectam containers Compose v2 (`apex-gestor-prod-apex-db-1`, `apex-gestor-banco-de-dados`, `apex-gestor-dev-apex-db-1`, `apex-gestor-db`) ou operam em modo `native` com `--single-transaction --routines --triggers --events --source-data=2 --flush-logs`.

### Windows (PowerShell)

```powershell
# Via CLI unificada (resolve container Compose v2 dinamicamente)
.\apex.ps1 db:backup --env dev

# Execucao direta com criptografia AES-256-GCM, Gzip, manifesto e retencao de 14 dias
$env:APEX_BACKUP_ENCRYPTION_KEY = "<chave-forte-do-secret-manager>"
& .\scripts\backup-mysql.ps1 -OutputDirectory "D:\Backups\apex" -PruneExpired -RetentionDays 14
```

### Linux / macOS (Bash)

```bash
export APEX_BACKUP_ENCRYPTION_KEY="<chave-forte-do-secret-manager>"
./scripts/backup-mysql.sh --output-dir /var/backups/apex --prune-expired --retention-days 14
```

Artefatos gerados:
1. `apex-<db>-<timestamp>.sql.gz` (ou `.sql.gz.enc` quando `APEX_BACKUP_ENCRYPTION_KEY` estiver definida)
2. `<arquivo>.sha256` (checksum obrigatório verificado antes de qualquer restore)
3. `<arquivo>.manifest.json` (metadados, `binlogFile` e `binlogPos` para PITR)

## Restore Controlado e PITR (`mysqlbinlog`)

1. Selecionar o backup íntegro e confirmar a presença dos sidecars `.sha256` e `.manifest.json`.
2. **Proteção anti-produção:** os scripts `restore-mysql.{ps1,sh}` e a CLI `apex` bloqueiam execução automática se `SPRING_PROFILES_ACTIVE`, `APEX_ENV`, `APP_ENV` ou `-Environment`/`--env` indicar `prod`/`production`. Restaure primeiro em base isolada/homologação.
3. Executar o restore (verifica SHA-256 -> descriptografa AES-256-GCM -> descompacta Gzip -> valida cabeçalho SQL -> aplica em streaming):

```powershell
# Windows: restore completo em schema isolado
& .\scripts\restore-mysql.ps1 `
  -SqlFile "D:\Backups\apex\apex-apex_db-20261203-020000.sql.gz.enc" `
  -DatabaseName "apex_restore_homolog" `
  -ConfirmDatabase "apex_restore_homolog" `
  -AllowDataLoss
```

```bash
# Linux/macOS: restore + PITR ate instante exato via mysqlbinlog
./scripts/restore-mysql.sh \
  --file /var/backups/apex/apex-apex_db-20261203-020000.sql.gz.enc \
  --database apex_restore_homolog \
  --confirm-db apex_restore_homolog \
  --allow-data-loss \
  --stop-datetime "2026-12-03 14:25:00" \
  --binlog-dir /var/backups/apex/binlogs
```

4. Se aplicar PITR manualmente após o snapshot base, utilize a coordenada `binlogFile`/`binlogPos` registrada no `.manifest.json`:

```bash
mysqlbinlog \
  --start-position=<binlogPos> \
  --stop-datetime="2026-12-03 14:25:00" \
  --database=apex_db \
  /var/lib/mysql/mysql-bin.000012 | mysql -h 127.0.0.1 -u apex_app -p apex_restore_homolog
```

## Drill Automatizado End-to-End (Backup -> Checksum -> Decrypt -> Restore -> Verificação)

Execute periodicamente (mensalmente ou em CI) os scripts de verificação end-to-end para comprovar o RTO `<= 30 min`:

```powershell
# Windows (contra stack dev/test em execucao)
.\scripts\verify-backup-restore.ps1
```

```bash
# Linux/macOS (inclui modo isolado com container MySQL 8.4 efemero)
./scripts/verify-backup-restore.sh --ephemeral-container
```

## Checklist Pós-Restore (antes de liberar tráfego)

1. Confirmar `SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;` sem entradas com `success = 0`.
2. Executar testes de validação:
   ```powershell
   node scripts/run-maven.cjs -Dtest=FlywayRuntimeTests test
   ```
3. Executar smoke tests de login, consulta tenant-scoped, venda/PDV, estoque e outbox.
4. Registrar horário de início/fim, arquivo utilizado, hash SHA-256, timestamp PITR aplicado e responsável pela aprovação.
