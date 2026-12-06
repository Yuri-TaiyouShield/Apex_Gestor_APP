# Plano de Correções e Fechamento — Fase 4

- **Branch de Execução:** `feat/modernizacao-integral-apex-gestor`
- **Política de Branches:** Nenhuma alteração é enviada para remoto (`push`) nem mesclada em `main` antes da conclusão integral e aprovação final das Ondas 1–5.
- **Legenda Oficial de Status:** `NAO INICIADO` | `EM INVESTIGACAO` | `EM IMPLEMENTACAO` | `EM TESTE` | `APROVADO` | `BLOQUEADO` | `ADIADO PARA FASE FUTURA`

---

## Visão Geral das Ondas

| Onda | Escopo Principal | Status Atual | Condição de Saída |
|---|---|---|---|
| **Onda 0 — Rediagnóstico & Triagem** | Auditoria read-only, triagem 12/12 `.bug-hunter/`, contrato front-back, baseline real | `APROVADO` (Board `#86..#89` + `docs/modernizacao/FASE_4/*`) | 3 documentos de diagnóstico/triagem/plano commitados |
| **Onda 1 — Segurança, Bug Hunter, LGPD & Contrato Fiscal** | `BUG-1..4, 6..10, 12`, `SEC-F4-01..06`, `LGPD-GAP`, `V29`, `ARC-01/FE-02` (`FiscalApiService`), `FE-12` (`registerPlugin`) | `EM IMPLEMENTACAO` (`@f4-onda1-backend-sec` e `@f4-onda1-frontend-sec` despachados em `#91`/`#92`) | Maven 0 falhas/skips, replay MySQL 8.4 `V2..V29`, lint + `build:web <= 1.25 MB`, `test:electron` + specs novas PASS |
| **Onda 2 — Orçamentos, PDV/Caixa/Estoque, Impressão Unificada & Contratos** | Fluxo completo 17 passos (Orçamento -> `PUT` -> `converter-venda` -> `VendaService`), `/quotes` + PDV, `CommercialDocumentPrintService` (`@media print` + OpenPDF + ESC/POS), `ARC-05..11`, `FE-03..09`, `UnidadeMedidaController` | `NAO INICIADO` | Fluxo orçamento->venda->pagamento->impressão funcionando E2E com testes integrados |
| **Onda 3 — QA, Cobertura Frontend (`karma.conf.js`), E2E & k6** | Elevar cobertura `core/offline`, `core/hardware`, `cashier`, `point-of-sale`, `sales-history` acima dos thresholds; atualizar `MySql84SchemaAndQueryIT` (`V2..V29+`); Playwright E2E local + ajustes `k6` | `NAO INICIADO` | `npm --prefix Apex_Gestor run test:coverage` com **`EXIT 0`**, Playwright E2E PASS |
| **Onda 4 — Infraestrutura, Observabilidade, Backup PITR & `main`-Readiness** | `INF-01..06`: `HealthProbe` sem heap 40%, Prometheus porta `8081`/métricas reais, `compose.prod.yaml` TLS/proxy, `verify-backup-restore` + PITR `--start-position` testado em MySQL 8.4.9 local, `.gitignore`/`.agents`, estudo final de hospedagem | `NAO INICIADO` | Drill backup/restore PASS em MySQL 8.4.9, `audit-no-secrets` exit 0 local, `compose config` válido |
| **Onda 5 — Consolidação Final, Auditoria Independente & Preparação `main`** | Reexecução integral de todos os gates, auditoria final read-only, atualização de `docs/modernizacao/`, `.agents/memory/` e dossiê `.docx` | `NAO INICIADO` | Zero achados `CRITICO`/`ALTO` abertos; parecer pronto para decisão de merge em `main` |
| **Onda 6 — Fases Futuras (Fora do Escopo de Go-Live Atual)** | Fase C-iOS, Fase D E-commerce B2C isolado, Fase E PWA / App Links / Universal Links | `ADIADO PARA FASE FUTURA` | Roadmap técnico documentado sem falsas declarações |

---

## Detalhamento por Onda e Ownership Disjunto

### Onda 1 — Segurança Crítica, Bug Hunter, LGPD, `V29` e Contrato Fiscal

- **Executor Backend (`@f4-onda1-backend-sec`) — Status:** `EM IMPLEMENTACAO`
  - **Arquivos exclusivos:** `SecurityConfig.java`, `LicenseEnforcementFilter.java`, `com/apexgestor/security/**`, `Controller/{Auth,Usuario,Perfil,Menu,PrivacyConsent,Notificacao,VendaPagamento,ProdutoVenda}Controller.java`, `Service/{Auth,Authorization,ConsentimentoPrivacidade,DireitosTitular,Usuario}Service.java`, `RefreshTokenRepository.java`, `Model/{RefreshToken,ForecastVersao}.java`, `com/apexgestor/financeiro/forecast/**`, `com/apexgestor/pagamentos/pix/**`, `db/migration*/V29__forecast_versao_precision_and_lgpd_retention.sql`, `src/test/java/com/apexgestor/{security,qa}/**`.
  - **Critérios de aceite:** `BUG-1`, `BUG-2`, `BUG-3`, `BUG-4` (+ gêmeo `ProdutoVendaController`), `BUG-6`, `BUG-7`, `BUG-8` (`V29` `DECIMAL(19,2)`), `SEC-F4-01` (`/api/v1/**` em `SecurityConfig` e filtros + 5 controllers), `SEC-F4-02` (consentimento login atômico + revogação + `@Scheduled` `LgpdRetentionJob`), `SEC-F4-03` (webhook PIX `permitAll` + HMAC estrito/anti-spoofing + tenant check de `vendaId`/`clienteId`), `SEC-F4-04` (`Perfil`/`Menu` somente `ROLE_SYSADMIN`), replay MySQL `8.4.9` `V2..V29` e `mvn test` 100% verdes.
- **Executor Frontend (`@f4-onda1-frontend-sec`) — Status:** `EM IMPLEMENTACAO`
  - **Arquivos exclusivos:** `Apex_Gestor/src/app/core/{auth.service*,auth.interceptor*,session.service*,secure-storage.service*}`, `core/api/fiscal-api.service*`, `core/models/fiscal.models.ts`, `app.routes.ts`, `pages/login.page*`, `electron/{main,security}.cjs`, `scripts/electron-security.test.mjs`, `Apex_Gestor/package*.json` (apenas patch seguro).
  - **Critérios de aceite:** `BUG-2` (envio de logout autenticado antes de limpar sessão), `BUG-9` (preservar `redirect` em `/login`), `BUG-10` (`ROLE_ESTOQUISTA`), `BUG-12` (CSP dinâmica LAN), `SEC-F4-02` (enviar aceite LGPD no payload de login, remover TOTP ilusório), `FE-12` (`registerPlugin('ApexSecureStorage')`), `FE-02/ARC-01` (`FiscalApiService` alinhado 1:1 com `FiscalController`), `SEC-F4-05` (avaliação/patch prod), `lint`, `build:web <= 1.25 MB` e `test:electron` PASS.

### Onda 2 — Fluxo Comercial Completo (Orçamentos -> Venda), Estoque/Caixa, Impressão Unificada e `ARC-05..11`

- **Status:** `NAO INICIADO`
- **Escopo Backend (disjunto da Onda 1):**
  1. **Orçamentos Comerciais reais (`ARC-02` / `FE-05`):** adicionar `PUT /api/v1/comercial/orcamentos/{id}` (editável em `RASCUNHO`/`ENVIADO`), validar tenant de cliente/produtos/preços, derivar alçada de desconto no servidor (`DISCOUNT_APPROVE` para excedente), permitir conversão direta dentro da alçada e implementar `converterParaVenda()` chamando `VendaService.realizarVenda(...)` transacionalmente com idempotência e snapshot congelado (zero baixa de estoque/financeiro ao salvar orçamento).
  2. **Integração Comercial/Pagamentos (`ARC-03` / `ARC-11`):** ligar eventos/serviços de PIX/TEF/Boleto/Crediário/Comissões/Entregas ao ciclo real (`Venda`, `CaixaSessao`, `ContaReceber`, `ContaPagar`, `Estoque`), validar tenant em `EntregaPedidoService` e adicionar filtros de agenda (`prazoInicio`/`prazoFim`).
  3. **Caixa, Estoque, Trocas & UoM (`ARC-05`, `ARC-07`, `ARC-08`, `ARC-09`):** estorno líquido de dinheiro (`valorPago - valorTroco`) e estorno por modalidade no `CaixaService`; adicionar `PERDA`/`AVARIA` e transferência origem->destino; expor `UnidadeMedidaController` (`/api/v1/unidades-medida` e `/api/v1/produtos/{id}/conversoes`); corrigir `devolucaoIntegral` e diferença financeira na troca; remover overloads sem `empresaId`; separar `findLockedBy...` em `ProdutoRepository`; trocar últimos `RuntimeException` por `EntityNotFoundException`.
  4. **PDFs & DANFE (`FE-07`):** corrigir cabeçalho de Filial/Cliente, formatação `pt-BR`, `setHeaderRows(1)`, `setKeepTogether(true)` em `OrcamentoPdfGenerator`/`CarnePdfGenerator`, altura dinâmica + QR Code gráfico + codepage ESC/POS em `DanfeRenderer`.
- **Escopo Frontend (disjunto da Onda 1):**
  1. **Orçamentos & PDV (`FE-01`, `FE-03`, `FE-04`, `FE-05`, `ARC-06`):** `QuotesApiService` + `/quotes` (lista, detalhe, criação/edição, aprovação, conversão em venda, reabertura no PDV), botão "Salvar como Orçamento" no `/pos`, cache offline de clientes/condições/formas em `CatalogCacheService` + fallback "Consumidor Final", correção de clamping em `addToCart` e restauração fracionada, correção `listPage` -> `/paginado` e rota de movimentações em `catalog-api.service.ts`.
  2. **Impressão Unificada (`FE-06`) & Higiene (`FE-08`, `FE-09`):** `CommercialDocumentPrintService` + modal de preview com `@media print` (A4 + 80mm/58mm + ESC/POS + download PDF), remoção da duplicação nos 3 builders + alinhamento de `hardware-bridge.cjs`, `CanDeactivateFn` nos formulários, estado de erro + retry no Caixa/PDV/formulários e resolução do botão morto em `settings.page.ts:45`.

### Onda 3 — QA, Cobertura Frontend (`karma.conf.js`), Playwright E2E & Carga

- **Status:** `NAO INICIADO`
- **Escopo:** Expandir specs unitárias em `core/offline`, `core/hardware`, `cashier.page.spec.ts`, `point-of-sale.page.spec.ts` e `sales-history.page.spec.ts` até que `npm --prefix Apex_Gestor run test:coverage` passe com **`EXIT 0`** acima dos thresholds globais; atualizar `MySql84SchemaAndQueryIT` para checar `V2..V29+`; validar Playwright E2E contra stack local (sem dependência de Docker); corrigir payloads em `tests/load/k6/*.js`.

### Onda 4 — Infraestrutura, Observabilidade, Backup/PITR, `audit-no-secrets` & `main`-Readiness

- **Status:** `NAO INICIADO`
- **Escopo (`INF-01..06`):** Desacoplar `JAVA_TOOL_OPTIONS` do `HealthProbe` (`mem_limit: 1536m`), expor Actuator/Prometheus na porta `8081` (ou auth dedicada) e instrumentar métricas `MeterRegistry` reais; alinhar `DB_SSL_MODE` container vs gerenciado e `APEX_TRUST_X_FORWARDED_PROTO` no profile `tls`; corrigir `GRANT` e `--start-position` em `verify-backup-restore.{ps1,sh}` e `restore-mysql.{ps1,sh}` com drill real validado em MySQL `8.4.9` local; elevar gate JaCoCo em `pom.xml`; resolver falso positivo local de `audit-no-secrets.cjs` em `.agents/`; consolidar comparativo técnico-financeiro de hospedagem para decisão de piloto.

### Onda 5 — Fechamento, Gates Globais & Documentação Final

- **Status:** `NAO INICIADO`
- **Escopo:** Merge ordenado de todas as ondas na branch `feat/modernizacao-integral-apex-gestor`, reexecução completa de todos os gates (Maven, MySQL `8.4.9`, ESLint, `build:web`, Karma `test:coverage` exit 0, `test:electron`, `apex-infra`, Playwright E2E, backup drill, `audit-no-secrets`, `audit-spring-data-jpa`), auditoria independente final e atualização dos relatórios em `docs/modernizacao/` e `F:\Relatórios Apex Gestor\`.

### Onda 6 — Evoluções Futuras Explicitamente Adiadas

- **Status:** `ADIADO PARA FASE FUTURA`
- **Itens:** Implementação nativa **iOS** (`ios/`, `@capacitor/ios`, Keychain Swift, `PrivacyInfo.xcprivacy`), **E-commerce B2C** desacoplado (`Fase D` com auth B2C, frete e gateway público) e **PWA / App Links / Universal Links** (`Fase E`).
