# Backup e restore operacional

Este procedimento usa `mysqldump`/`mysql` (modo `native` ou `container` via `docker exec`) e exige que o operador defina as variáveis `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` e `DB_PASSWORD` no ambiente do processo ou via `.env`. Nenhuma credencial deve ser gravada no repositório ou passada na linha de comando.

## Objetivos

- RPO alvo: 24 horas, com execução diária e verificação de sucesso.
- RTO alvo: 4 horas para restaurar o último backup íntegro e validar as migrations.
- Segurança de retenção: backups anteriores **nunca são apagados automaticamente** (`-PruneExpired -RetentionDays <N>` é opt-in explícito).
- Armazenamento: copiar o arquivo `.sql` e o sidecar `.sql.sha256` para uma conta/volume separado, com criptografia em repouso e acesso restrito ao operador de produção. O diretório local de trabalho não é a única cópia.

## Execução

No Windows, utilizando a CLI unificada (`.\apex.ps1`) ou o script PowerShell diretamente contra o MySQL nativo ou container Compose v2 (`apex-gestor-dev-apex-db-1`, `apex-gestor-test-apex-db-1`):

O job deve injetar `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME` e `DB_PASSWORD` como variáveis de processo a partir do secret manager. Não use senha literal em script, arquivo `.env` versionado, pipeline ou linha de comando.

```powershell
# Via CLI unificada no Windows (resolve container Compose v2 dinamicamente)
.\apex.ps1 db:backup --env dev

# Ou chamada direta ao script PowerShell (com diretorio customizado)
& .\scripts\backup-mysql.ps1 -Mode container -ContainerName apex-gestor-dev-apex-db-1 -OutputDirectory "D:\Backups\apex"
```

> **Linux / macOS:** os subcomandos `db:backup` e `db:restore` de `./apex.sh` são exclusivos para Windows (retornam exit `2` em outros sistemas). Em Linux/macOS, execute `mysqldump` e `mysql` diretamente via `docker exec` no container `apex-db` da stack.

O job gera o dump com streaming binário, valida o cabeçalho SQL e cria o arquivo obrigatório `<backup>.sql.sha256`.

## Restore controlado

1. Selecionar um backup íntegro e confirmar a presença do sidecar `.sql.sha256` (checksum, data e tamanho).
2. Restaurar em uma base isolada e descartável com a mesma versão compatível do MySQL (o script e a CLI bloqueiam automaticamente qualquer execução com `SPRING_PROFILES_ACTIVE`, `APEX_ENV`, `APP_ENV`, `-Environment` ou `--env` definido como `prod`).
3. Executar o restore com confirmação explícita de perda de dados e do nome exato do banco alvo (informando `-DatabaseName` quando o alvo diferir de `DB_NAME` no `.env`):

```powershell
# Via CLI unificada no Windows (alvo conforme .env / --env)
.\apex.ps1 db:restore --env test --file .\backups\apex-apex_db-20260917-020000.sql --confirm-db apex_db --allow-data-loss

# Ou chamada direta para banco isolado de homologacao
& .\scripts\restore-mysql.ps1 -SqlFile "D:\Backups\apex\apex-apex_db-20260917-020000.sql" -DatabaseName "apex_restore_homolog" -ConfirmDatabase "apex_restore_homolog" -AllowDataLoss
```

4. O script valida obrigatoriamente o SHA-256 antes de abrir conexão, rejeita checksum ausente/divergente ou cabeçalho inválido e injeta o SQL em streaming binário puro (PowerShell 5.1+).
5. Validar migrations, constraints e contagens mínimas antes de qualquer tráfego:

```powershell
node scripts/run-maven.cjs -Dtest=FlywayRuntimeTests test
```

6. Executar smoke tests de login, consulta tenant-scoped, criação de venda, leitura de estoque e outbox, além de conferir `SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;` no banco restaurado. Confirmar que o banco não expõe dados de outro tenant.
7. Registrar horário de início/fim, backup usado, checksum, versão da aplicação, resultado da validação e decisão de retorno ao tráfego.

## Proteções

- A CLI e o script de restore bloqueiam execução automática em produção (`prod`/`production`).
- O restore exige `-AllowDataLoss` (`--allow-data-loss`), sidecar `.sha256` íntegro e confirmação explícita do banco alvo (`-ConfirmDatabase` / `--confirm-db` ou digitação interativa).
- O backup não deve ser enviado para issue, log, artefato público ou diretório versionado.
- A restauração de produção deve ocorrer primeiro em ambiente isolado; a troca de tráfego exige aprovação operacional e plano de rollback.
- Criptografia, cópia geograficamente separada e monitoramento dependem do provedor de infraestrutura e precisam ser confirmados no runbook do ambiente.
