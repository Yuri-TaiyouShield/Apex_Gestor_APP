# Guia de Banco de Dados Local

O backend Spring Boot usa MySQL em `127.0.0.1:2705` (`HOST_DB_PORT` do container Docker) ou `127.0.0.1:3306` (`MySQL84` nativo) e o schema `apex_db`.

## Subir o MySQL com Docker

Na raiz do projeto (com variaveis definidas em `.env`):

```powershell
docker compose up -d apex-db
docker compose ps
```

O schema atual e aplicado pelo Flyway em `Apex-Gestordemo/src/main/resources/db/migration-mysql`. O dump historico de referencia fica em `docs/database/apex-bd-base.sql`.

Credenciais locais recomendadas (definidas exclusivamente em `.env` nao versionado):

- Host: `127.0.0.1`
- Porta container: `2705` (`HOST_DB_PORT`) ou nativa `3306` (`MySQL84`)
- Banco: `apex_db`
- Usuario aplicacao: `apex_app` (`DB_USERNAME`)
- Senha: `<definir DB_PASSWORD no .env>`

## Rodar o backend

Exporte as variaveis de ambiente na sessao antes de iniciar (o Maven/Spring Boot nao carrega `.env` automaticamente sem injeção no processo):

```powershell
$env:DB_HOST="127.0.0.1"
$env:DB_PORT="2705"
$env:DB_NAME="apex_db"
$env:DB_USERNAME="apex_app"
# Defina tambem $env:DB_PASSWORD e $env:APEX_JWT_SECRET via secret manager ou arquivo .env local
node scripts/run-maven.cjs spring-boot:run
```

## Diagnostico rapido

Se aparecer `Connection refused`, confirme se o container ou o servico nativo esta aceitando conexoes na porta configurada:

```powershell
docker compose ps
Test-NetConnection 127.0.0.1 -Port 2705
```

Se aparecer erro de banco inexistente, confirme que o schema esta como `apex_db`. O dump historico do projeto fica em `docs/database/apex-bd-base.sql` e deve ser usado apenas como referencia ou carga manual controlada.
