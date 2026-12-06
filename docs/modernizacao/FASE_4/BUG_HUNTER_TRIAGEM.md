# Triagem Completa Bug Hunter — Fase 4 (Baseline `41395b60`)

Fontes auditadas integralmente: `.bug-hunter/findings.json`, `.bug-hunter/report.md`, `.bug-hunter/referee.json` e `.bug-hunter/verification-report.json`, revalidadas diretamente no código-fonte da branch `feat/modernizacao-integral-apex-gestor` (`41395b60`, Board `#88`).

## 1. Resumo Executivo da Revalidação

- **Total de itens históricos do Bug Hunter:** `12` (`BUG-1` a `BUG-12`).
- **Resolvidos antes/na Fase 3:** `2` (`BUG-5` corrigido em `CaixaService`; `BUG-11` mantido como falso positivo e agora blindado em `electron/security.cjs`).
- **Ainda existentes / Parciais / Agravados em `41395b60`:** `10` (`BUG-1`, `BUG-2` agravado, `BUG-3`, `BUG-4` + gêmeo em `ProdutoVendaController`, `BUG-6`, `BUG-7`, `BUG-8`, `BUG-9` parcial, `BUG-10`, `BUG-12`).

---

## 2. Triagem Detalhada dos 12 Itens

### `BUG-1` — Escalação de Privilégios por `ADMIN_MASTER` sobre Perfis Financeiros/PII
- **Origem `.bug-hunter/`:** `MANUAL_REVIEW` (confiança 68)
- **Status em `41395b60`:** **Ainda existe** (gravidade real: **ALTO**)
- **Evidência:** `AuthorizationService.java:85-106,318-355`; `UsuarioController.java:58-98`
- **Causa raiz:** `AuthorizationService` remove `PERSONAL_DATA_VIEW` e `FINANCE_MANAGE` de `ROLE_ADMIN_MASTER`, mas `validatePerfilAssignment` e `validateProtectedTargetUser` bloqueiam apenas `SYSADMIN`, `DONO` e `ADMIN_MASTER`, permitindo criar/redefinir senha de `GERENTE`, `FINANCEIRO`, `CONTADOR` e `AUDITOR`.
- **Impacto & Reprodução:** `ADMIN_MASTER` executa `POST /api/usuarios` ou `PUT /api/usuarios/{idGerente}` com senha controlada e faz login como `GERENTE` para acessar PII sem máscara e aprovações financeiras.
- **Plano de correção & Teste:** Bloquear criação/troca direta de senha por `ADMIN_MASTER` para contas com permissões fora do seu escopo (`PERSONAL_DATA_VIEW`, `FINANCE_MANAGE`, `FINANCE_COMPLIANCE_SIGN`), reservando a `ROLE_SYSADMIN`/`ROLE_DONO`. Regressão em `MultiTenantIdorSecurityTests` / `AuthAndRbacSecurityTests`.

### `BUG-2` — Logout Não Revoga Sessão Ativa e Tokens de Refresh
- **Origem `.bug-hunter/`:** `REAL_BUG` (`High`, confiança 97, `CWE-613`)
- **Status em `41395b60`:** **Agravado (regressão na Fase 3)** (gravidade real: **CRÍTICO**)
- **Evidência:** `Apex_Gestor/src/app/core/auth.service.ts:107-121,161-173`; `Controller/AuthController.java:100-121`; `Service/AuthService.java:225-239`
- **Causa raiz:** `auth.service.ts` dispara `secureStorage.getItem().then(POST /logout)` assincronamente, mas executa `clearStoredSession()` antes na linha 119, zerando `accessToken()`; o `POST /api/auth/logout` sai sem `Authorization: Bearer`, falha com `401` (engolido) e nunca revoga `sid`, `refreshToken` ou cookie. Além disso, `AuthController.logout` não revoga os tokens do `authenticatedUserId` quando body e cookie estão ausentes.
- **Impacto & Reprodução:** Efetuar logout no app e reutilizar o JWT antigo ou o `refreshToken` em `/api/auth/refresh`: ambos continuam válidos até expirar.
- **Plano de correção & Teste:** No frontend, capturar `accessToken` e `refreshToken` antes de limpar a sessão, enviar `POST /api/auth/logout` com `Bearer` + `{ reason, refreshToken }` + `withCredentials: true`, e limpar estado local em `finalize()`. No backend, revogar sempre o `sid` na `JwtSessionDenylistService`, limpar o cookie e revogar tokens ativos do `authenticatedUserId` se `refreshToken` não vier no payload/cookie. Provar com specs em `auth.service.spec.ts` e `AuthAndRbacSecurityTests`.

### `BUG-3` — Condição de Corrida (TOCTOU) na Rotação de `RefreshToken`
- **Origem `.bug-hunter/`:** `REAL_BUG` (`High`, confiança 93, `CWE-362`)
- **Status em `41395b60`:** **Ainda existe (100%)** (gravidade real: **ALTO**)
- **Evidência:** `Service/AuthService.java:130-173`; `Repository/RefreshTokenRepository.java:10`; `Model/RefreshToken.java`
- **Causa raiz:** `findByTokenHash` lê sem `@Lock(LockModeType.PESSIMISTIC_WRITE)` e `RefreshToken` não possui `@Version`.
- **Impacto & Reprodução:** Duas chamadas concorrentes a `POST /api/auth/refresh` com o mesmo token leem `revokedAt == null` simultaneamente, emitem 2 pares válidos e burlam `revokeActiveTokens()`.
- **Plano de correção & Teste:** Criar `findForUpdateByTokenHash` com `@Lock(LockModeType.PESSIMISTIC_WRITE)` em `RefreshTokenRepository` e usar em `AuthService.refresh(...)`. Testar com `ExecutorService` + `CountDownLatch` (apenas 1 sucesso, concorrente recebe `401` e revoga família).

### `BUG-4` — Vazamento Horizontal de Vendedor em Pagamentos e Itens de Venda (com Gêmeo)
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Medium`, confiança 95, `CWE-639`)
- **Status em `41395b60`:** **Ainda existe + caso gêmeo identificado** (gravidade real: **ALTO**)
- **Evidência:** `Controller/VendaPagamentoController.java:36-51` **+ gêmeo:** `Controller/ProdutoVendaController.java:34-40`
- **Causa raiz:** Ambos exigem apenas `ApexPermission.SALE_HISTORY_VIEW` (concedida a `ROLE_VENDEDOR`) sem aplicar o filtro de titularidade `vendedorPuro` existente em `VendaController`.
- **Impacto & Reprodução:** Vendedor A autenticado consulta `/api/pagamentosvenda` ou `/api/produtosvenda` de vendas do Vendedor B na mesma filial.
- **Plano de correção & Teste:** Aplicar o filtro `vendedorPuro` em ambos os controllers e validar com testes de isolamento horizontal entre Vendedor A e Vendedor B.

### `BUG-5` — Inclusão de Pagamentos Não-Dinheiro no Saldo Físico do Caixa
- **Origem `.bug-hunter/`:** `REAL_BUG` (`High`, confiança 95)
- **Status em `41395b60`:** **Resolvido anteriormente** (gravidade: **RESOLVIDO**)
- **Evidência:** `Service/CaixaService.java:804-810` (`saldoAtual` soma apenas `saldoInicial + totalVendasDinheiro + totalSuprimentos - totalSangrias - totalEstornos`).
- **Ação:** Manter teste de regressão com vendas mistas (Dinheiro + PIX + Cartão) e corrigir o achado relacionado `ARC-05` (troco/estorno eletrônico em cancelamento).

### `BUG-6` — `ForecastConsultaExportService.compararExercicio` Viola Imutabilidade de Versão `PUBLICADO`
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Medium`, confiança 92)
- **Status em `41395b60`:** **Ainda existe (100%)** (gravidade real: **MÉDIO**)
- **Evidência:** `com/apexgestor/financeiro/forecast/ForecastConsultaExportService.java:356-384` (vs `detalhar` nas linhas `203-207`)
- **Causa raiz:** `compararExercicio` recalcula com dados vivos e `LocalDate.now()` mesmo quando `!filtroAdHoc && versao.getStatus() == StatusVersaoForecast.PUBLICADO`.
- **Plano de correção & Teste:** Desserializar `snapshotJson` quando `!filtroAdHoc && PUBLICADO` e `snapshotJson` preenchido; adicionar teste de imutabilidade após movimentação financeira posterior à publicação.

### `BUG-7` — `ForecastLifecycleService.criar` Omite `anoReferencia` e `validarRegrasInput` Bloqueia Negativos
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Medium`, confiança 93)
- **Status em `41395b60`:** **Ainda existe (100%)** (gravidade real: **MÉDIO**)
- **Evidência:** `com/apexgestor/financeiro/forecast/ForecastLifecycleService.java:136-145,164`; `ForecastSupport.java:467-469`
- **Causa raiz:** `criar()` passa `anoReferencia = null` deixando `orcamentoReferenciaId`/`orcamentoVersaoRefId` nulos; `validarRegrasInput` checa apenas `numeroLinhaDre == 12 || 14` ignorando `GrupoDreGerencial` (`DESPESA_FINANCEIRA`, `OUTRAS_DESPESAS`) quando informada apenas a conta analítica.
- **Plano de correção & Teste:** Passar `body.anoReferencia()` em `criar()` e verificar `GrupoDreGerencial` em `validarRegrasInput`; cobrir ambos os cenários com testes.

### `BUG-8` — Overflow `DECIMAL(15,2)` nos Totalizadores de `forecast_versao`
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Low`, confiança 90)
- **Status em `41395b60`:** **Ainda existe (100%)** (gravidade real: **BAIXO**)
- **Evidência:** `Model/ForecastVersao.java:126-157`; `V19__planejamento_forecast.sql:91-101` (`V23` alterou apenas tipo de data)
- **Causa raiz:** Totalizadores plurianuais (12–24 meses) mantidos com a mesma precisão (`DECIMAL(15,2)`) do teto unitário mensal.
- **Plano de correção & Teste:** Criar migração `V29` (H2 + MySQL) ampliando as 10 colunas totalizadoras em `forecast_versao` e `forecast_versao_aud` para `DECIMAL(19,2)` e atualizar `@Column(precision = 19, scale = 2)` em `ForecastVersao.java`, com teste de persistência acima de `10^13`.

### `BUG-9` — Sobrescrita de `redirect` em `/login` após Expiração de Sessão
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Medium`, confiança 95)
- **Status em `41395b60`:** **Parcialmente resolvido** (gravidade real: **MÉDIO**)
- **Evidência:** `Apex_Gestor/src/app/core/auth.interceptor.ts:12,17-56,172-180`
- **Causa raiz:** Refresh single-flight e `REFRESH_SKIP_PATHS` foram adicionados, porém `forceExpiredLogout` (L175) ainda grava `redirect: router.url` mesmo quando `router.url` já inicia por `/login`.
- **Plano de correção & Teste:** Preservar o `redirect` original quando `router.url.startsWith('/login')` e adicionar spec de regressão em `auth.interceptor.spec.ts`.

### `BUG-10` — Omissão de `ROLE_ESTOQUISTA` no Frontend (Persona, Rótulo e Rotas Staff)
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Medium`, confiança 97)
- **Status em `41395b60`:** **Ainda existe (100%)** (gravidade real: **MÉDIO**)
- **Evidência:** `auth.service.ts:129-159`; `session.service.ts:22-45`; `app.routes.ts:18-36`
- **Causa raiz:** `ROLE_ESTOQUISTA` cai no fallback `'cliente'` em `personaFromRoles`, não tem rótulo em `roleLabel` e falta em `STAFF_DASHBOARD_ROLES`.
- **Impacto & Reprodução:** Login com `ROLE_ESTOQUISTA` oculta menus operacionais de estoque e bloqueia acesso à rota raiz `/`.
- **Plano de correção & Teste:** Incluir `ROLE_ESTOQUISTA` nos 3 pontos e validar com testes unitários em `auth.service.spec.ts`, `session.service.spec.ts` e `app.routes.spec.ts`.

### `BUG-11` — `shell.openExternal` sem Validação de Esquema no Electron
- **Origem `.bug-hunter/`:** `NOT_A_BUG` (`Low`, confiança 15)
- **Status em `41395b60`:** **Falso positivo mantido + Hardening preventivo implementado** (gravidade: **RESOLVIDO**)
- **Evidência:** `Apex_Gestor/electron/main.cjs:288-299`; `electron/security.cjs:39-76`; `scripts/electron-security.test.mjs` (`10/10` PASS).

### `BUG-12` — CSP Estática do Electron Bloqueia Servidor de Loja em Rede Local (LAN)
- **Origem `.bug-hunter/`:** `REAL_BUG` (`Medium`, confiança 96)
- **Status em `41395b60`:** **Ainda existe (100%)** (gravidade real: **ALTO**)
- **Evidência:** `Apex_Gestor/electron/main.cjs:66-73,214-226`
- **Causa raiz:** Diretiva `connect-src` na linha 221 é fixa para `localhost`/`127.0.0.1`/`https:`, bloqueando `--api-url=http://<ip-lan>:8080` ou `APEX_API_BASE_URL` HTTP em loja física.
- **Plano de correção & Teste:** Extrair `new URL(configuredApiBaseUrl()).origin` (validado `http:`/`https:`) dinamicamente para `connect-src` e `img-src` em `electron/security.cjs` / `main.cjs` e adicionar caso de regressão em `electron-security.test.mjs`.
