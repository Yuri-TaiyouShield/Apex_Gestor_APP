# Triagem Completa Bug Hunter — Fase 4 (Baseline `41395b60` -> Pós-Onda 1/Review)

Fontes auditadas integralmente: `.bug-hunter/findings.json`, `.bug-hunter/report.md`, `.bug-hunter/referee.json` e `.bug-hunter/verification-report.json`, revalidadas na Onda 0 (`41395b60`, Board `#88`), corrigidas na Onda 1 (`713b035f` / `5171aa0c`) e conferidas pelo revisor independente na Onda 6 (`#130`).

## 1. Resumo Executivo

- **Total de itens do Bug Hunter:** `12` (`BUG-1` a `BUG-12`).
- **Estado na Onda 0 (`41395b60`):** `2` resolvidos/não-bug (`BUG-5`, `BUG-11`), `10` ainda abertos, parciais ou agravados (`BUG-1..4`, `BUG-6..10`, `BUG-12`).
- **Estado Pós-Onda 1 e Revisão Independente (`#130`, atual `14796312`):** **`12/12` RESOLVIDOS E VERIFICADOS NO CÓDIGO** com testes automatizados de regressão em backend, frontend e Electron.

---

## 2. Matriz de Triagem e Resolução (`BUG-1` a `BUG-12`)

| ID | Origem `.bug-hunter/` | Estado em `41395b60` | Estado Atual (`14796312`) | Evidência de Correção e Regressão |
|---|---|---|---|---|
| **BUG-1** | `MANUAL_REVIEW` (68) | Aberto (`ALTO`) | **RESOLVIDO** | `AuthorizationService.isRoleOutsideAdminMasterScope` + `UsuarioController`/`UsuarioService` bloqueiam `ADMIN_MASTER` de criar/alterar/desativar/redefinir senha de contas com permissões fora do seu escopo (`GERENTE`, `FINANCEIRO`, `CONTADOR`, `AUDITOR`, `PERSONAL_DATA_VIEW`, `FINANCE_MANAGE`), salvo `ROLE_SYSADMIN`/`ROLE_DONO`/`ROLE_DONO_GERENTE`. |
| **BUG-2** | `REAL_BUG` (97, CWE-613) | Agravado (`CRÍTICO`) | **RESOLVIDO** | Frontend (`auth.service.ts:107-128`): captura `accessToken` e `refreshToken` antes de limpar sessão, dispara `POST /api/auth/logout` autenticado e executa `clearStoredSession()` somente em `finalize()`. Backend (`AuthController.logout` / `AuthService.logout`): revoga `sid` em `JwtSessionDenylistService`, limpa cookie (`path=/api`) e revoga tokens ativos do `authenticatedUserId` mesmo sem body/cookie. |
| **BUG-3** | `REAL_BUG` (93, CWE-362) | Aberto (`ALTO`) | **RESOLVIDO** | `RefreshTokenRepository.findForUpdateByTokenHash` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) + `@Version` em `Model/RefreshToken` (coluna `version` em `V29`); testado com concorrência (`ExecutorService` + `CountDownLatch`) em `Onda1Fase4SecurityRegressionTests`. |
| **BUG-4 (+gêmeo)** | `REAL_BUG` (95, CWE-639) | Aberto + gêmeo (`ALTO`) | **RESOLVIDO** | `VendaPagamentoController` e gêmeo `ProdutoVendaController` aplicam `isVendedorPuro` / `requireOwnerIfSeller` impedindo leitura horizontal entre vendedores da mesma filial. |
| **BUG-5** | `REAL_BUG` (95) | Resolvido (`RESOLVIDO`) | **MANTIDO RESOLVIDO** | `CaixaService.java:804-810`: `saldoAtual` soma apenas `saldoInicial + totalVendasDinheiro + totalSuprimentos - totalSangrias - totalEstornos`. *(Obs.: estorno de cancelamento com troco corrigido em `ed365800` / `ARC-05`.)* |
| **BUG-6** | `REAL_BUG` (92) | Aberto (`MÉDIO`) | **RESOLVIDO** | `ForecastConsultaExportService.compararExercicio:380-385` desserializa `snapshotJson` quando `!filtroAdHoc && StatusVersaoForecast.PUBLICADO`, garantindo imutabilidade; coberto por `ForecastFase4BugsRegressionTests`. |
| **BUG-7** | `REAL_BUG` (93) | Aberto (`MÉDIO`) | **RESOLVIDO** | `ForecastLifecycleService.criar:144` repassa `body.anoReferencia()` e `ForecastSupport.validarRegrasInput:467-468` valida negativos por `GrupoDreGerencial` (`DESPESA_FINANCEIRA`, `OUTRAS_DESPESAS`). |
| **BUG-8** | `REAL_BUG` (90) | Aberto (`BAIXO`) | **RESOLVIDO** | Migração `V29` (H2 + MySQL) e `Model/ForecastVersao` ampliam os 10 totalizadores em `forecast_versao` e `forecast_versao_aud` para `DECIMAL(19,2)`, validadas em `MySql84SchemaAndQueryIT`. |
| **BUG-9** | `REAL_BUG` (95) | Parcial (`MÉDIO`) | **RESOLVIDO** | `auth.interceptor.ts:181-198`: `resolveExpiredRedirect` preserva o parâmetro `redirect` existente quando `router.url` já está em `/login`, sem criar loop. |
| **BUG-10** | `REAL_BUG` (97) | Aberto (`MÉDIO`) | **RESOLVIDO** | `ROLE_ESTOQUISTA` incluída em `personaFromRoles` (`auth.service.ts:156`), `roleLabel` (`session.service.ts:42`) e `STAFF_DASHBOARD_ROLES` (`app.routes.ts:35`). |
| **BUG-11** | `NOT_A_BUG` (15) | Falso positivo + blindado | **MANTIDO RESOLVIDO** | `electron/security.cjs` valida esquemas e origens permitidas em `shell.openExternal` (`scripts/electron-security.test.mjs`, `11/11` PASS). |
| **BUG-12** | `REAL_BUG` (96) | Aberto (`ALTO`) | **RESOLVIDO** | `electron/security.cjs` + `electron/main.cjs`: `resolveCspApiOrigin` e `buildElectronCsp` injetam origem `--api-url` (`http:`/`https:` LAN validada) em `connect-src` e `img-src`, validado em `electron-security.test.mjs`. |
