# Diagnóstico Consolidado — Fase 4 (Onda 0)

- **Repositório / Branch:** `F:\Apex_Gestor_APP` | `feat/modernizacao-integral-apex-gestor`
- **Commit Base Auditado:** `41395b60` (`merge-base main HEAD = 39ba7094`, divergência: `4` commits em `main` ausentes em `HEAD` | `68` commits em `HEAD` ausentes em `main`)
- **Data da Auditoria Read-Only:** 2026-12-06
- **Fontes:** Inspeção direta do código-fonte, reexecução ao vivo das suítes e triagem de `.bug-hunter/` (Board `#86`, `#87`, `#88`, `#89`).

---

## 1. Baseline Real Reexecutada (`41395b60`)

| Verificação | Comando Executado | Resultado Real Observado |
|---|---|---|
| Auditoria JPA | `node scripts/audit-spring-data-jpa.cjs` | **PASS** (`exit 0`) |
| Auditoria Segredos | `node scripts/audit-no-secrets.cjs` | **FAIL local (`exit 1`)** apenas em 2 templates não-rastreados em `.agents/` (`opensource-forker.md`, `update-docs.md`); **0 achados** nos `1.452` arquivos rastreados no Git |
| Infra Node | `node --test scripts/infra/apex-infra.test.mjs` | **15/15 PASS** (`1.63s`) |
| Electron Security | `npm --prefix Apex_Gestor run test:electron` | **10/10 PASS** (`0.18s`) |
| Backend Maven + JaCoCo | `node scripts/run-maven.cjs -B test jacoco:report` | **204/204 PASS** (`0` falhas/erros/skips, `266.31s`); JaCoCo (`840` classes): INSTR `79.07%`, BRANCH `53.97%`, LINE `79.36%`, METHOD `77.56%` |
| Frontend ESLint | `npm --prefix Apex_Gestor run lint -- --quiet` | **PASS** (`0` erros) |
| Frontend Bundle | `npm --prefix Apex_Gestor run build:web` | **PASS** (`Initial total: 1.25 MB` / `264.49 kB` transfer, `0` warnings) |
| Frontend Karma/Coverage | `npm --prefix Apex_Gestor run test:coverage` | **378/378 specs PASS**, porém **`EXIT 1`** por violar os 4 thresholds em `karma.conf.js` (`82/69/78/84`): Statements `80.70%` (`-1.30pp`), Branches `66.51%` (`-2.49pp`), Functions `77.01%` (`-0.99pp`), Lines `81.83%` (`-2.17pp`) |
| Ambiente Local | Serviços & Binários | MySQL `8.4.9` (`MySQL84`) ativo; Java `25.0.4.1`; Maven `3.9.16`; Node/npm ativos; Playwright Chromium `1254` local; Docker Desktop daemon parado; `k6`/`age`/`rclone`/`openssl` não instalados |

### 1.1 Principais Lacunas de Cobertura Frontend (`1.981` branches perdidas em `144` arquivos)

- `core/offline` (5 arquivos): **48.39%** (`240/465` missed — `local-store.service.ts` 40.37%, `sync-outbox.service.ts` 60.37%, `catalog-cache.service.ts` 62.22%)
- `core/hardware` (6 arquivos): **37.13%** (`127/202` missed — `hardware-adapters.ts` 4.54%, `hardware-parsers.ts` 64.28%, `pdv-hardware-panel.component.ts` 0%)
- PDV / Caixa (9 arquivos): **36.09%** (`363/568` missed — `cashier.page.ts` 27.14%, `point-of-sale.page.ts` 38.23%, `cashier-api.service.ts` 22.58%)
- Financeiro (29 arquivos): **73.22%** (`305/1139` missed); outros hotspots: `client-form.page.ts` (`49/163`), `entity-list.page.ts` (`47/97`), `entity-form.page.ts` (`42/93`), `sales-history.page.ts` (`31.03%`).

---

## 2. Recursos Declarados "Prontos" na Fase 3 sem Ligação End-to-End (Gaps de Realidade)

1. **`PAY-01` (PIX, TEF, Boleto/CNAB, Crediário, Comissões, Orçamentos Comerciais, Entregas):** Existe no backend apenas em tabelas/serviços isolados (`com.apexgestor.{pagamentos,comercial}.*`) com **0** chamadas a `VendaService`, `CaixaService`, `EstoqueMovimentacaoService`, `ContaReceberRepository` ou `ContaPagarRepository`. `OrcamentoComercialService.converterParaVenda()` não cria `Venda`; `EntregaIntegracaoHook` tem **0** `@EventListener`; webhook PIX toma 401/402; e o Frontend possui **0** telas/serviços para esses módulos.
2. **`FISC-01` (Emissão NF-e/NFC-e no App):** O motor fiscal Java funciona e tem testes unitários, mas `Apex_Gestor/src/app/core/api/fiscal-api.service.ts` e `fiscal.models.ts` chamam URLs inexistentes (`/api/fiscal/nfce/emitir`, `/api/fiscal/documentos`) e DTOs incompatíveis com `FiscalController`/`FiscalDtos` (404/400 em runtime).
3. **`ARCH-01` (`/api/v1` e Paginação Real):** `SecurityConfig`, `LicenseEnforcementFilter` e `RateLimitFilter` não cobrem `/api/v1/**`; 5 controllers de segurança/consentimento ficaram sem `/api/v1`; e `catalog-api.service.ts` chama `listPage` sem `/paginado` (recebendo lista completa do endpoint legado).
4. **`DB-02` (UoM Fracionado no Lojista):** `UnidadeMedidaConversaoService` e `DECIMAL(15,4)` existem no backend, porém não há controller nem UI para criar/editar `UnidadeMedida` e `ProdutoUnidadeConversao`.
5. **Segurança & LGPD (`SEGURANCA_MULTI_TENANT.md`):** Logout no cliente Angular envia `POST /api/auth/logout` após limpar `accessToken` (`401` silencioso -> sem revogação real); `ADMIN_MASTER` ainda edita `Perfil`/`Menu` globais; consentimento LGPD no login falha com `401` silencioso (`permitAll` removido); `possuiConsentimentoAtivo()` não possui chamadores e não há `@Scheduled` de retenção/expurgo.

### O Que Foi Confirmado Como Sólido em `41395b60`

- Importação manual de NF-e XML (`V22`: `NfeXmlParserService` anti-XXE + `NfeImportacaoService` transacional com De-Para, custo médio ponderado, `ContaPagar` e `sefazVerificada=false`).
- PDV Sync Offline (`com.apexgestor.pdvsync` <-> `sync-outbox.service.ts` via `/api/v1/pdv/sync/batch`, chamando `VendaService` com idempotência).
- Higiene JPA (`0/69` entidades com `@Data`), eliminação de `catch (RuntimeException)` em controllers, decomposição dos 7 God Services financeiros, `FiscalCryptoVaultService` AES-256-GCM, `ProdSecurityConfigValidator`, `electron/security.cjs` (`10/10` testes) e `logback-spring.xml` com mascaramento PII.

---

## 3. Auditoria de Fluxo Varejo (17 Passos), Impressão, Estoque, Caixa e LGPD

- **Fluxo de 17 passos (Orçamentos vs Rascunhos vs Vendas):** Passos 1–4 funcionam online (com bug de clamping em `addToCart` e falha offline por ausência de cache de clientes/condições); passos **5–14** estão ausentes/quebrados (sem botão "Salvar como Orçamento" no `/pos`, sem `/quotes`, sem `PUT /orcamentos/{id}` e `converter-venda` não cria `Venda`); passos 15–17 funcionam com lacunas de impressão/tratamento de erro.
- **Impressão & Documentos:** `0` regras `@media print` e `0` `window.print()` na Web; 3 builders ESC/POS duplicados no frontend + duplicação em `electron/hardware-bridge.cjs` (sem QR `GS ( k` e sem unidade); `OrcamentoPdfGenerator` e `CarnePdfGenerator` sem dados da filial/cliente/desconto/`keepTogether`; `DanfeRenderer` NFC-e com altura fixa `680f`, QR Code em texto puro e formatação com ponto decimal.
- **Caixa & Estoque:** `CaixaService.saldoAtual` corrigido (`BUG-5`), mas `VendaService.cancelarVenda` estorna `valorPago` bruto sem descontar `valorTroco` e nunca abate `totalVendasPix`/`totalVendasCartao` na sessão aberta; `EstoqueMovimentacaoService` não possui `PERDA`/`AVARIA` e `TRANSFERENCIA` só debita a origem sem creditar o destino; `VendaService.registrarDevolucao` ignora devoluções parciais anteriores ao decidir `DEVOLVIDA` e troca não liquida diferença financeira.
- **LGPD:** Mascaramento PII, logs JSON mascarados, exportação JSON e anonimização (`privacy.page.ts`) funcionam; faltam registro efetivo do consentimento no login, revogação de consentimento, job `@Scheduled` de retenção, remoção de 3 tabelas/serviço mortos (`PrivacyService`) e expurgo em `*_aud`/backups.

---

## 4. Diagnóstico Honesto de Maturidade por Plataforma (Somente Diagnóstico)

| Plataforma / Fase | Maturidade | Estado Real | Principais Lacunas |
|---|---|---|---|
| **Fase A — Web / ERP** | **~75% (Beta Avançado)** | Base Angular 19/Ionic 8, `pt-BR`, HttpOnly+CSRF, `GlobalErrorHandler`, 8 telas financeiras, bundle `1.25 MB` | Faltam UIs comerciais/fiscais, impressão Web A4/80mm, `CanDeactivateFn`, cache offline de clientes, cobertura de branches |
| **Fase B — Desktop / Electron** | **~55% (Beta Inicial)** | Shell hardened (`10/10` testes), SQLite WAL local, bridge de hardware | `electron-updater` ausente no pacote, duplicação ESC/POS em `hardware-bridge.cjs`, CSP bloqueia servidor LAN (`BUG-12`), falta teste em hardware físico e Authenticode |
| **Fase C — Mobile / Capacitor** | **Android ~35% (Alfa) / iOS 0%** | Android flavors `staff`/`client`, R8 `minifyEnabled`, `allowBackup=false`, `ApexSecureStoragePlugin` Keystore | Falta `registerPlugin` (Cap 8), build AAB release assinado no CI (hoje publica debug APK), leitor câmera/Bluetooth; **iOS inexistente** (`ios/`, `PrivacyInfo.xcprivacy`, Keychain, regras de exclusão de conta B2C) |
| **Fase D — E-commerce** | **~15% (Protótipo Interno)** | `storefront`/`cart`/`checkout` acoplados ao ERP (`api.clients()`, `usuarioId: 1`) | Exige storefront e auth B2C isolados, catálogo público, frete e gateway antes de tráfego público |
| **Fase E — PWA / Deep Links** | **0%** | Sem `manifest.webmanifest`, sem `ngsw-config.json`, sem `assetlinks.json` / `apple-app-site-association` | Ativar somente após domínio HTTPS final, sem cache de `/api/*` sensível no Service Worker |

---

## 5. Sizing e Comparativo Oficial de Hospedagem (Base para Onda 4)

- **Footprint Real:** API Java 25 (`512–900 MB` RSS estável, picos `1.1–1.3 GB`, 1–2 vCPU); MySQL 8.4 + binlog ROW (`512 MB` dev, `1.5–2 GB` piloto, `4–8 GB` prod); Nginx+Caddy (`~128 MB`); Observability (`~1.3 GB`).
- **Sizing:** **Dev** `2 vCPU / 4 GB` | **Staging** `2 vCPU / 4–8 GB` | **Piloto (1–5 lojas, <=30 users)** `4 vCPU / 8 GB` app + MySQL Gerenciado `2 vCPU / 4 GB` + S3/R2 | **Prod (5–30 lojas)** 2x API (`2–4 vCPU / 4–8 GB`) + MySQL HA (`2–4 vCPU / 8 GB` + PITR) + Redis `1 GB`.

| Provedor | Perfil / Especificação Típica | Custo Aprox. (USD/mês) | Adequação ao Apex Gestor |
|---|---|---|---|
| **Hetzner Cloud** | `CX32` (4 vCPU/8 GB/80 GB) / `CPX31` (4 vCPU/8 GB/160 GB) | `~$7.50` (EU) / `~$18–$20` | Menor custo para Staging/VPS; sem MySQL gerenciado nativo e sem região Brasil |
| **Oracle Cloud (OCI)** | Ampere A1 Flex ARM + MySQL HeatWave (Vinhedo/SP) | `~$0.01/OCPU-hr` (Always Free sujeito a cota) | Bom para PoC/Staging no Brasil; produção requer conta paga |
| **DigitalOcean** | Droplet 4 vCPU/8 GB (`$48`) + Managed MySQL (`$15–$60`) | `~$85–$110` | Melhor simplicidade para Piloto SMB; sem DC no Brasil (~110ms) |
| **AWS (`sa-east-1` SP)** | EC2 `t4g.medium` (`~$24.50`) + RDS `db.t4g.medium` (`~$48–$55` / Multi-AZ ~2x) | `~$120–$260` | Padrão ouro para produção e residência de dados LGPD no Brasil |
| **GCP (`southamerica-east1` SP)** | `e2-medium` (`~$24.50`) + Cloud SQL MySQL (`~$50–$120+`) | `~$100–$240` | Alternativa sólida no Brasil com rede premium |
| **Azure (`brazilsouth` SP)** | VM B2s/B2ms + MySQL Flexible `B2s` (`~$49.64` base) | `~$100–$220` | Recomendado para clientes corporativos com stack Microsoft |

---

## 6. Tabela Priorizada de Achados (Onda 0)

| ID | Problema | Gravidade | Impacto | Evidência | Ação recomendada |
|---|---|---|---|---|---|
| **BUG-2** | Logout race no Angular (`clearStoredSession` antes de `POST /logout`) + backend não revoga tokens do `authenticatedUserId` | `CRITICO` | `100%` dos logouts falham com 401 silencioso; JWT e refresh token de 30d seguem válidos | `auth.service.ts:107-121`; `AuthController.java:100-121` | Enviar logout com `Authorization` + `refreshToken` antes de limpar sessão e revogar tokens do usuário no backend |
| **SEC-F4-01 / ARC-04** | `SecurityConfig`, `RateLimitFilter` e `LicenseEnforcementFilter` ignoram `/api/v1/**`; 5 controllers sem `/api/v1` | `CRITICO` | Bypass de regras RBAC de URL em `/api/v1/**`, bypass de rate-limit e 401/402 em rotas v1 | `SecurityConfig.java:145-222`; `RateLimitFilter.java:163-169`; `LicenseEnforcementFilter.java:45-81` | Cobrir `/api` + `/api/v1` em todas as regras e filtros; dual-mapear os 5 controllers restantes |
| **SEC-F4-02** | Consentimento LGPD no login dispara `POST /api/privacy/consents` sem auth (401 silenciado); TOTP ignorado | `CRITICO` | `0%` dos consentimentos de login gravados; falsa percepção de MFA | `login.page.ts:81-96`; `SecurityConfig.java:155-156` | Gravar consentimento `ACESSO_SISTEMA` dentro de `AuthService.login()`; remover ou implementar TOTP |
| **SEC-F4-03** | Webhook PIX bloqueado por JWT/402, bypass de HMAC via headers `X-SSL-Client-*` sem allowlist e FK sem tenant | `CRITICO` | PSP externo não entrega webhooks; atacante pode forjar webhook com headers spoofing | `PixCobrancaController.java:114-136`; `PixWebhookSignatureVerifier.java:48-59,97-102`; `PixCobrancaService.java:106` | Liberar webhook público autenticado estritamente por HMAC / mTLS allowlistado + proxy confiável; validar tenant de `vendaId`/`clienteId` |
| **ARC-01 / FE-02** | `fiscal-api.service.ts` e `fiscal.models.ts` 100% incompatíveis com `FiscalController`/`FiscalDtos` | `CRITICO` | 404/400 garantido em emissão, listagem e cancelamento fiscal pelo frontend | `fiscal-api.service.ts:71-112`; `FiscalController.java:104-285` | Alinhar URLs e DTOs 1:1 com `FiscalController` e expor DANFE/XML/certificados |
| **ARC-02 / FE-05** | `OrcamentoComercialService.converterParaVenda()` não cria `Venda`, sem `PUT /{id}`, bypass de desconto, zero UI | `CRITICO` | Passos 5–14 do fluxo varejo inoperantes; risco de desconto não autorizado | `OrcamentoComercialService.java:73-156,292-360`; `OrcamentoComercialController.java:50-158` | Implementar `PUT /{id}`, validação de desconto/tenant, conversão real atômica via `VendaService` e UI `/quotes` + PDV |
| **ARC-03 / FE-01** | Submódulos `comercial.*` e `pagamentos.*` isolados em ilha (0 refs ao core) e 0 rotas/telas Angular | `CRITICO` | PIX/TEF/Boleto/Crediário/Comissões/Entregas não refletem no Caixa, Estoque, Contas ou UI | `com/apexgestor/{comercial,pagamentos}/**`; `EntregaIntegracaoHook.java:30`; `app.routes.ts` | Conectar fluxos financeiros/operacionais ao core e entregar UI prioritária (Orçamentos) |
| **FE-03** | PDV Offline trava sem clientes/condições cacheados em `CatalogCacheService` | `CRITICO` | Recarregar `/pos` offline zera `clientId` e bloqueia `F8` pré-venda offline | `point-of-sale.page.ts:374,573-594`; `catalog-cache.service.ts:23-90` | Cachear clientes, condições e formas de pagamento por tenant+filial |
| **INF-01** | `npm run test:coverage` falha thresholds `82/69/78/84` em `karma.conf.js` (`80.70/66.51/77.01/81.83`) | `CRITICO` | Job `web-client` no CI quebra automaticamente na `main` | `.github/workflows/main.yml:338`; `karma.conf.js:35-42` | Expandir testes em `core/offline`, `core/hardware`, `cashier`, `point-of-sale` e `sales-history` até superar thresholds |
| **INF-02** | `HealthProbe` herda `JAVA_TOOL_OPTIONS` (`InitialRAMPercentage=40%`) em `mem_limit: 1024m` | `CRITICO` | Risco de OOM-kill em produção a cada healthcheck (10s) e heapdump de `128m` em `/tmp` | `Apex-Gestordemo/Dockerfile:53-57`; `compose.prod.yaml:78,95,98` | Mover flags para `JAVA_OPTS` no `ENTRYPOINT` ou flags mínimas no probe; elevar `mem_limit` para `1536m` |
| **BUG-1** | `ADMIN_MASTER` pode criar/alterar senha de `GERENTE`/`FINANCEIRO`/`CONTADOR`/`AUDITOR` | `ALTO` | Escalação para `PERSONAL_DATA_VIEW` e `FINANCE_MANAGE` | `AuthorizationService.java:85-106,318-355`; `UsuarioController.java:58-98` | Bloquear criação/troca direta de senha por `ADMIN_MASTER` fora do seu escopo de permissões |
| **BUG-3** | `AuthService.refresh` sem `@Lock(PESSIMISTIC_WRITE)` em `RefreshTokenRepository` | `ALTO` | Condição de corrida TOCTOU gera 2 pares de tokens válidos e burla detecção de reuso | `AuthService.java:130-173`; `RefreshTokenRepository.java:10` | Adicionar `findForUpdateByTokenHash` com `PESSIMISTIC_WRITE` + teste concorrente |
| **BUG-4 (+gêmeo)** | `VendaPagamentoController` e `ProdutoVendaController` sem filtro `vendedorPuro` | `ALTO` | Vendedor A lê pagamentos/parcelas/itens de vendas do Vendedor B na mesma filial | `VendaPagamentoController.java:36-51`; `ProdutoVendaController.java:34-40` | Aplicar filtro `vendedorPuro` em ambos os controllers + testes de isolamento |
| **BUG-12** | CSP estática no Electron bloqueia servidor de loja em LAN (`--api-url=http://<ip>:8080`) | `ALTO` | PDV Desktop inoperante em rede local física HTTP | `electron/main.cjs:66-73,214-226` | Incluir origem validada `configuredApiBaseUrl()` em `connect-src` e `img-src` |
| **SEC-F4-04** | `ADMIN_MASTER` (por tenant) pode mutar `Perfil`/`Menu` globais cross-tenant | `ALTO` | Alteração de permissões/menus de todos os tenants | `PerfilController.java:34-100`; `MenuController.java:30-51` | Restringir mutações globais exclusivamente a `ROLE_SYSADMIN` |
| **SEC-F4-05** | `npm audit --omit=dev` aponta 8 vulns prod (4 high, 4 mod) incl. `@angular/core <=19.2.25` | `ALTO` | CVEs de XSS/sanitization/hydration no Angular | `Apex_Gestor/package-lock.json` | Atualizar patch seguro `19.2.x`/deps compatíveis validando build/testes |
| **ARC-05** | Cancelamento em `VendaService` estorna `valorPago` sem descontar troco e ignora PIX/Cartão no `CaixaSessao` | `ALTO` | Quebra de fechamento de caixa em cancelamentos com troco ou pagamento eletrônico | `VendaService.java:486-500,554-568`; `CaixaService.java:538-587` | Estornar líquido (`valorPago - valorTroco`) e registrar estorno por modalidade |
| **ARC-06** | `catalog-api.service.ts` usa `listPage` no endpoint legado, `/api/estoque/movimentacoes` 405, `/api/b2c/cart/merge` 404 | `ALTO` | Paginação falsa no frontend e 2 endpoints quebrados | `catalog-api.service.ts:17-36`; `sales-api.service.ts:78` | Apontar para `/paginado` e corrigir/remover rotas inexistentes |
| **ARC-07** | Sem `PERDA`/`AVARIA`, `TRANSFERENCIA` sem destino, sem CRUD UoM, bug devolução parcial/troca | `ALTO` | Estoque inconsistente em transferência/devoluções parciais; lojista não cria conversões UoM | `EstoqueMovimentacaoService.java:255-278`; `VendaService.java:673-755` | Completar movimentações, expor `UnidadeMedidaController` e corrigir status/troca |
| **ARC-08** | Overloads sem `empresaId` em `VendaService`/`EstoqueMovimentacaoService` + lock em leitura de `ProdutoRepository` | `ALTO` | Risco de chamada sem tenant e contenção InnoDB em `GET` de produto | `VendaService.java:103-127,583`; `ProdutoRepository.java:16-17` | Remover overloads sem tenant e separar `findLockedBy...` |
| **FE-04** | Clamping quebrado em `addToCart` (`Math.min(qty, Math.max(qty, stock))`) e restauração `Math.max(1, stock)` | `ALTO` | Permite vender acima do estoque na 1ª adição e quebra fracionados `< 1` | `point-of-sale.page.ts:722,1139` | Corrigir clamping e respeitar `qtyStep` |
| **FE-06 / FE-07** | 3 builders ESC/POS duplicados, `0` `@media print`, `hardware-bridge.cjs` sem QR/unidade; PDFs/DANFE sem cabeçalho/pt-BR/QR gráfico | `ALTO` | Impressão Web inoperante no F10 e documentos PDF/térmicos incompletos | `point-of-sale.page.ts:932-965`; `cashier.page.ts:1109-1162`; `DanfeRenderer.java:111-261`; `OrcamentoPdfGenerator.java`; `CarnePdfGenerator.java` | Unificar `CommercialDocumentPrintService` + modal preview `@media print` + corrigir OpenPDF/ESC-POS |
| **FE-12** | `SecureStorageService` usa `Capacitor.Plugins` legado no Capacitor 8 | `ALTO` | Plugin nativo Android pode não resolver corretamente no Capacitor 8 | `secure-storage.service.ts:80-92` | Migrar para `registerPlugin<ApexSecureStoragePlugin>('ApexSecureStorage')` |
| **FE-13** | `checkout.page.ts` lista `api.clients()` e fixa `usuarioId: 1` | `ALTO` | Vazamento potencial se exposto ao público B2C | `checkout.page.ts:33-38,108,127` | Manter isolado até Fase D dedicada (E-commerce B2C) |
| **INF-03** | Prometheus scrape toma 401 + 6 métricas fantasmas em `alerts.yml` + sem `mysqld-exporter` | `ALTO` | Alertas silenciosamente cegos | `SecurityConfig.java:149-151`; `alerts.yml:72-104` | Expor porta de gestão interna `8081` ou auth + instrumentar `MeterRegistry` real |
| **INF-04** | `compose.prod.yaml` aplica `VERIFY_IDENTITY` em cert auto-assinado e `X-Forwarded-Proto=false` com Caddy | `ALTO` | Falha TLS MySQL containerizado e perda de contexto HTTPS atrás do Caddy | `compose.prod.yaml:82-84,109,131` | Separar `REQUIRED` (container) vs `VERIFY_IDENTITY` (CA/gerenciado) e ativar proxy headers no profile `tls` |
| **INF-05** | `verify-backup-restore` falha `GRANT` para `root@localhost`, PITR reaplica binlog sem `--start-position`, fora do CI | `ALTO` | Drill de restore falha em MySQL 8.4 nativo e PITR falha por PK duplicada | `verify-backup-restore.{ps1,sh}`; `restore-mysql.{ps1,sh}` | Corrigir `GRANT` e `--start-position` via `.manifest.json`; incluir drill no CI |
| **BUG-6** | `ForecastConsultaExportService.compararExercicio` recalcula versão `PUBLICADO` com dados vivos | `MEDIO` | Divergência entre comparativo e snapshot imutável | `ForecastConsultaExportService.java:356-384` | Usar `desserializarSnapshot` quando `!filtroAdHoc && PUBLICADO` |
| **BUG-7** | `ForecastLifecycleService.criar` passa `anoReferencia=null`; `validarRegrasInput` ignora `GrupoDreGerencial` | `MEDIO` | Perda de vínculo com orçamento e bloqueio de negativos em linhas 12/14 | `ForecastLifecycleService.java:136-145`; `ForecastSupport.java:467-469` | Passar `body.anoReferencia()` e validar por `GrupoDreGerencial` |
| **BUG-9** | `forceExpiredLogout` sobrescreve `redirect` se `router.url` já for `/login` | `MEDIO` | Loop de retorno ao `/login` após reautenticar | `auth.interceptor.ts:172-180` | Preservar `redirect` existente quando já estiver em `/login` |
| **BUG-10** | `ROLE_ESTOQUISTA` cai em `'cliente'` em `personaFromRoles`, `roleLabel` e `STAFF_DASHBOARD_ROLES` | `MEDIO` | Estoquista perde menus operacionais e rota `/` | `auth.service.ts:129-159`; `session.service.ts:22-45`; `app.routes.ts:18-36` | Mapear `ROLE_ESTOQUISTA` como staff nos 3 pontos |
| **ARC-09** | `PerfilService`/`PrivacyService` lançam `RuntimeException` (500 em vez de 404); 3 endpoints retornam 404 vazio | `MEDIO` | Quebra padronização RFC 7807 | `PerfilService.java:76-77`; `PrivacyService.java:72,82` | Trocar por `EntityNotFoundException` e usar `ApiExceptionHandler` |
| **ARC-10** | 14 classes >800L, ciclo `Service <-> com.apexgestor`, 98 `@Autowired` remanescentes | `MEDIO` | Manutenibilidade reduzida e acoplamento cruzado | `Service/*`, `com/apexgestor/**` | Refatorar alvos da Fase 4 e adicionar guardião ArchUnit |
| **ARC-11** | `EntregaPedidoService` sem validação tenant de `vendaId`/`clienteId`, sem filtro de agenda/romaneio e sem UI | `MEDIO` | Risco de referência inválida e ausência de roteirização | `EntregaPedidoService.java:83-108` | Validar tenant e expor filtros de agenda/rota |
| **FE-08 / FE-09 / FE-10** | Botão morto em `settings.page.ts:45`, 0 `CanDeactivateFn`, 56 `catchError(() => of([]))`, 9 páginas >800L | `MEDIO` | Perda de formulário, falhas mascaradas como lista vazia e alta densidade no PDV/Caixa | `settings.page.ts:45`; `cashier.page.ts:713-719`; `app.routes.ts` | Conectar/ocultar botão, adicionar `CanDeactivateFn` e estado erro+retry |
| **FE-11** | `electron-updater` ausente em `package.json` / stage | `MEDIO` | Auto-update desktop retorna `electron-updater-not-installed` | `electron/updater.cjs:46`; `Apex_Gestor/package.json` | Incluir dependência no pipeline de empacotamento desktop |
| **LGPD-GAP** | `possuiConsentimentoAtivo()` sem chamadores, 0 `@Scheduled` de retenção, sem revogação de consentimento, 3 tabelas legadas mortas | `MEDIO` | Governança LGPD incompleta quanto a retenção automática e revogação | `ConsentimentoPrivacidadeService.java:91`; `PrivacyService.java` | Criar endpoint de revogação + `@Scheduled` `LgpdRetentionJob` configurável |
| **SEC-F4-06** | Body >16KB no login consome `InputStream` em `RateLimitFilter`; Caffeine single-node; `forward-headers-strategy` sem `internal-proxies` | `MEDIO` | Possível falha no body >16KB e limite local por instância | `RateLimitFilter.java:99-107`; `application-prod.properties:24` | Usar wrapper/peek não destrutivo e documentar perfil distribuído |
| **INF-06** | JaCoCo gate 30%, `MySql84SchemaAndQueryIT` só checa `V2..V27`, `main.yml` omite IT/duplica job, `k6` payload desatualizado, `audit-no-secrets` falha em `.agents/` | `MEDIO` | Regressões de cobertura/migração e falha local em `audit-no-secrets` | `pom.xml:247`; `MySql84SchemaAndQueryIT.java:104`; `main.yml`; `tests/load/k6/*.js` | Elevar JaCoCo gate, atualizar IT para `V29+`, corrigir `k6` e `.gitignore`/allowlist |
| **BUG-8** | Colunas totalizadoras de `forecast_versao`/`_aud` em `DECIMAL(15,2)` | `BAIXO` | Overflow HTTP 409 em horizontes de 12–24 meses com valores no teto do DTO | `V19__planejamento_forecast.sql:91-101`; `Model/ForecastVersao.java:126-157` | Migração `V29` (H2+MySQL) alterando para `DECIMAL(19,2)` + `@Column(precision=19)` |
| **PLAT-IOS / ECOM / PWA** | Suporte iOS nativo, E-commerce B2C público isolado e PWA/App Links/Universal Links | `MELHORIA FUTURA` | Escopo de fases futuras D/E e mobile iOS | `Apex_Gestor/` (ausência `ios/`, `manifest.webmanifest`, auth B2C) | Adiar conscientemente para fases dedicadas pós-go-live Web/Desktop |
