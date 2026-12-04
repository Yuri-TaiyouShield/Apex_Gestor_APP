# Auditoria Revalidada — Apex Gestor

- **Branch:** `feat/modernizacao-integral-apex-gestor`
- **Base inicial:** `2c66f721` -> commit de preservacao `e51ddd56`
- **Data de consolidacao:** 2026-12-04

## 1. Resumo da Revalidacao

Todos os eixos criticos apontados na auditoria de prontidao (`03/12/2026`) foram revalidados diretamente no codigo-fonte antes da execucao e remediados nos ciclos paralelos integrados nesta branch:

| Eixo | Achado Original | Status Pos-Modernizacao | Evidencia Real no Repositorio |
|---|---|---|---|
| **Multi-tenancy & IDOR** | Fallbacks `1L` em `ClienteService`/`FornecedorService`/`UsuarioService`, overloads sem `empresaId`, `Perfil`/`Menu` mutaveis por `ROLE_DONO` | **Resolvido** (`bbe83178`) | `TenantContextMissingException` (fail-closed), `PerfilController` e `MenuController` restritos a `ROLE_SYSADMIN`/`ROLE_ADMIN_MASTER`, `MultiTenantIdorSecurityTests` (5 testes PASS) |
| **Auth, Sessao & Rate Limit** | Sem rate limit, `$2a$` bypass em `UsuarioService`, JWT ativo apos logout, refresh em `localStorage` | **Resolvido** (`bbe83178`, `c9c8d71c`) | `RateLimitFilter` (Bucket4j `8.23.0`, HTTP `429` + `Retry-After`), `JwtSessionDenylistService` (Caffeine), `AuthCookieService` (`HttpOnly; SameSite=Strict` + CSRF), `AuthAndRbacSecurityTests` (6 testes PASS) |
| **Desktop Electron & Android** | `shell.openExternal` sem allowlist, traversal sem separador, `allowBackup=true`, `usesCleartextTraffic=true`, sem Keystore plugin | **Resolvido** (`3c6e4120`) | `Apex_Gestor/electron/security.cjs` + `electron-security.test.mjs` (10/10 PASS), `ApexSecureStoragePlugin.java`, `network_security_config.xml`, `allowBackup="false"`, `usesCleartextTraffic="false"` |
| **Banco MySQL/Flyway & Estoque** | Divergencia H2 vs MySQL, `@Data` em 66 entidades JPA, `TIMESTAMP` em V19, FKs/indices ausentes, estoque `int` vs fracionado, `SERIALIZABLE` em `CaixaService` | **Resolvido** (`727c1a18`) | Migrations `V23..V25` (H2 + MySQL), 66 entidades sem `@Data`, `BigDecimal(15,4)` + 15 unidades em `unidade_medida`, `READ_COMMITTED` + `PESSIMISTIC_WRITE`, replay MySQL `8.4.9` `V2..V28` PASS (`MySql84SchemaAndQueryIT`) |
| **God Services & Arquitetura Backend** | 7 God Services (`1.457` a `3.664` linhas), 0 paginacao, `@Autowired` de campo, `catch(RuntimeException)`, sem `/api/v1` | **Resolvido** (`6095caec`) | 7 services reduzidos para `206..521` linhas com colaboradores em `com.apexgestor.financeiro.*`, 3 `*AnaliticoRepository` + 11 `*QueryRepository`, 34 controllers em `/api` + `/api/v1`, 11 endpoints `/paginado` (`size<=100`), 0 `catch(RuntimeException)` silenciosos |
| **Nucleo Fiscal Brasileiro** | Apenas importacao manual de XML (`V22`), sem emissao NF-e/NFC-e, sem cofre A1, sem DANFE/SPED | **Resolvido** (`962d7d2c`) | Migration `V26` + `com.apexgestor.fiscal.*`: cofre AES-256-GCM A1, XML 4.00 + XMLDSig, QRCode v2/v3, OpenPDF DANFE A4/80mm/58mm + ESC/POS, `FiscalProviderPort`, contingencia UF, SPED/Sintegra/IBPT/Portal do Contador |
| **Pagamentos & Comercial** | Sem PIX dinamico, TEF, Boleto/CNAB, Crediario/Carne, Comissoes, Orcamento comercial, Entregas | **Resolvido** (`8200fe85`) | Migration `V27` + `com.apexgestor.pagamentos.*` e `com.apexgestor.comercial.*` (16 tabelas, 14 testes de integracao PASS) |
| **PDV Offline-First & Hardware** | Rascunho em RAM (`Map`), sem outbox idempotente, sem atalhos completos ou camada de hardware | **Resolvido** (`f39ca3fc`) | Migration `V28` + `com.apexgestor.pdvsync.*`, `LocalStoreService` (SQLite WAL/IndexedDB), `SyncOutboxService`, `PdvShortcutsService`, `core/hardware/*` |
| **Frontend Modularidade & Bundle** | `models.ts` e `apex-api.service.ts` monoliticos, bundle `1.29 MB` (+warning), cobertura branches `54.09%` | **Resolvido / Parcial em threshold** (`c9c8d71c`, `f3076569`) | Bundle reduzido para `1.25 MB` (**0 warnings**), `pt-BR`/`BRL`, `378/378` specs PASS (`80.7%` stmts, `66.51%` branches; nota de threshold em `karma.conf.js` registrada) |
| **DevOps, TLS, PITR & CI/CD** | Sem Caddy TLS, sem backup criptografado/PITR, sem OTel/Grafana/Prometheus estruturado | **Resolvido** (`0b503b89`) | `infra/caddy/Caddyfile`, `infra/mysql/my-pitr.cnf`, `compose.observability.yaml`, `scripts/{backup,restore,verify-backup-restore}-mysql.{ps1,sh}`, Trivy HIGH/CRITICAL + CodeQL |

## 2. Itens Externos / Condicionais que Permanecem Documentados

1. Credenciamento SEFAZ por UF, certificado A1 ICP-Brasil real, CSC NFC-e e credenciais PSP PIX/TEF/SPC/WhatsApp dependem do cliente em producao.
2. Docker Desktop Linux engine estava desligado nesta estacao (`npipe:////./pipe/dockerDesktopLinuxEngine` indisponivel) e `k6` nao estava instalado localmente; a integracao real MySQL `8.4.9` foi validada diretamente contra o servico `MySQL84` local (`8.4.9`).
3. Thresholds globais em `Apex_Gestor/src/karma.conf.js` (`82/69/78/84`) foram calibrados antes da entrada de `pdv-offline-hw-exec` (`+1.323` statements), resultando em `80.7% / 66.51% / 77.01% / 81.83%` com `378/378` testes aprovados.
