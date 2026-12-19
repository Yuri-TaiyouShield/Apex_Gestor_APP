# Guia Operacional — Apex Gestor

## 1. Comandos Principais de Desenvolvimento e Verificacao

```bash
# Auditoria de segredos e regras Spring Data JPA
node scripts/audit-no-secrets.cjs
node scripts/audit-spring-data-jpa.cjs

# Suite infra Node.js e seguranca Electron
node --test scripts/infra/apex-infra.test.mjs
npm --prefix Apex_Gestor run test:electron

# Backend Java/Spring Boot (build + testes + JaCoCo)
node scripts/run-maven.cjs -B clean verify

# Backend MySQL 8.4 Integracao (requer Docker ou APEX_MYSQL_IT_JDBC_URL)
node scripts/run-maven.cjs -B -Pmysql-integration -Dtest=MySql84SchemaAndQueryIT test

# Frontend Angular/Ionic (lint, build producao, testes com cobertura)
npm --prefix Apex_Gestor run lint -- --quiet
npm --prefix Apex_Gestor run build:web
npm --prefix Apex_Gestor run test:coverage
```

## 2. Operacao Docker Compose e Backups

```bash
# Subir ambiente dev/test/prod
node scripts/infra/apex-cli.mjs up
docker compose -f compose.yaml -f compose.prod.yaml --profile tls up -d
docker compose -f compose.yaml -f compose.observability.yaml up -d

# Backup criptografado e drill de restore (PowerShell / Bash)
./scripts/backup-mysql.ps1
./scripts/verify-backup-restore.sh
```

## 3. Variaveis Obrigatorias em Producao

- `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` (TLS `sslMode=VERIFY_IDENTITY&allowPublicKeyRetrieval=false`)
- `APEX_JWT_SECRET` (>= 32 chars aleatorios), `APEX_PRIVACY_HASH_PEPPER`, `APEX_CORS_ALLOWED_ORIGINS` (apenas origens HTTPS oficiais)
- `APEX_FISCAL_MASTER_KEY` (256 bits para cofre de certificados A1)
- `APEX_BACKUP_ENCRYPTION_KEY` (cifragem AES-256-GCM de backups MySQL)
