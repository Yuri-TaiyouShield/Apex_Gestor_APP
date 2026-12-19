# Qualidade, Cobertura de Testes e Evidências — Fase 4

- **Branch:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Política:** `Apex_Gestor/src/karma.conf.js` permanece **100% intacto** (sem redução de thresholds `82 / 69 / 78 / 84`); JaCoCo no `Apex-Gestordemo/pom.xml` foi **elevado** de `0.30` para `0.78` LINE / `0.52` BRANCH (`1c9bcf73`).

---

## 1. Matriz de Resultados Verificados (Pós-Correções `#138` e Merge `14796312`)

| Camada / Gate | Comando Executado | Resultado Exato |
|---|---|---|
| **Auditoria de Segredos** | `node scripts/audit-no-secrets.cjs` | **PASS (`exit 0`)** — 0 credenciais/keystores expostos (executado em `14796312`) |
| **Auditoria Spring Data JPA** | `node scripts/audit-spring-data-jpa.cjs` | **PASS (`exit 0`)** — 0 padrões proibidos de query manual (executado em `14796312`) |
| **Testes Infra Node** | `node --test scripts/infra/apex-infra.test.mjs` | **17/17 PASS (`1.51s`, 0 falhas, 0 skips)** (executado em `14796312`) |
| **Electron Security** | `npm --prefix Apex_Gestor run test:electron` | **11/11 PASS (`0.17s`, 0 falhas, 0 skips)** (executado em `14796312`) |
| **Backend Maven + Surefire** | `node scripts/run-maven.cjs -B test` | **BUILD SUCCESS (`03:26 min`)** — **`Tests run: 220, Failures: 0, Errors: 0, Skipped: 0`** (`ed365800` / `#138`) |
| **Backend JaCoCo Coverage** | `node scripts/run-maven.cjs -B clean verify` | **PASS (`863` classes em `1c9bcf73`)** — **LINE `79.80%`** (`29326/36748` >= `78%`), **BRANCH `54.14%`** (`10191/18822` >= `52%`), **INSTRUCTION `79.48%`**, **METHOD `78.04%`** |
| **MySQL `8.4.9` Integração Real** | `MySql84SchemaAndQueryIT` + `MySql84OperationalConcurrencyIT` (`-Pmysql-integration` em schema efêmero) | **BUILD SUCCESS (`01:03 min`)** — **2/2 suites PASS, `5/5` ITs PASS (`0` falhas/skips)**; `V2..V29` Flyway + `ddl-auto=validate` + FK/UNIQUE + `EXPLAIN` real + 4 testes de concorrência/idempotência/rollback InnoDB (`1c9bcf73`) |
| **Frontend ESLint** | `npm --prefix Apex_Gestor run lint -- --quiet` | **PASS (`exit 0`, 0 erros)** (`ed365800` / `#138`) |
| **Frontend Build Produção** | `npm --prefix Apex_Gestor run build:web` | **PASS** — `Initial total: 1.25 MB`, `266.77 kB` transfer, **0 warnings de budget** (`ed365800` / `#138`) |
| **Frontend Karma + Coverage** | `npm --prefix Apex_Gestor run test:coverage` | **EXIT 0 — `425/425 SUCCESS`** (`0` falhas/skips): **Statements `87.03%`** (`10033/11528` vs `82%`), **Branches `73.99%`** (`4875/6588` vs `69%`), **Functions `83.8%`** (`2809/3352` vs `78%`), **Lines `88.3%`** (`9423/10671` vs `84%`) (`ed365800` / `#138`) |
| **Drill Backup/Restore & PITR** | `scripts/verify-backup-restore.{ps1,sh}` (`-UseLocalMySql` / `--local-mysql`) | **PASS ao vivo** em MySQL `8.4.9` (`2` tabelas, `5` linhas, AES-256-GCM + SHA-256 + `.manifest.json` + PITR) (`4bccb2e1`) |
| **Playwright E2E Live** | `playwright test` contra MySQL `8.4.9` + Spring Boot `dev` + `ng serve` + Chrome | **`13/24` PASS** (suíte completa) e **`14/22` PASS** (sem `finance-ux-scroll`), com 3 bugs reais identificados + cascata `net::ERR_ABORTED` (`#136`) |

---

## 2. Evolução de Cobertura Frontend na Onda 3 (`3f6789fd` -> `ed365800`)

| Métrica | Onda 0 (`41395b60`) | Pós-Onda 3 (`3f6789fd`) | Pós-Review (`ed365800`) | Threshold `karma.conf.js` | Delta vs Threshold |
|---|---|---|---|---|---|
| **Specs Executados** | `378` (`EXIT 1`) | `423` (`EXIT 0`) | **`425` (`EXIT 0`)** | 100% PASS | `0` falhas / `0` skips |
| **Statements** | `80.70%` | `86.98%` | **`87.03%`** | `82%` | **`+5.03 pp`** |
| **Branches** | `66.51%` | `73.89%` | **`73.99%`** | `69%` | **`+4.99 pp`** |
| **Functions** | `77.01%` | `83.69%` | **`83.80%`** | `78%` | **`+5.80 pp`** |
| **Lines** | `81.83%` | `88.26%` | **`88.30%`** | `84%` | **`+4.30 pp`** |

Durante a ampliação de specs na Onda 3 (`3f6789fd`), dois defeitos reais de produção foram detectados e corrigidos imediatamente:
1. `unsavedChangesGuard` (`core/guards/unsaved-changes.guard.ts:10-18`) chamava `inject(DialogService)` após `await component.hasUnsavedChanges()`, lançando `NG0203`; corrigido movendo `inject` para antes do `await`.
2. `IndexedDbLocalStoreAdapter.appendHistory` (`core/offline/local-store.service.ts:209,597-599`) enviava `id` reiniciado em `1` após reload para object store `sync_history` com `autoIncrement: true`, gerando `ConstraintError`; corrigido para delegar geração ao IndexedDB.

---

## 3. Detalhamento dos Testes de Concorrência & MySQL `8.4.9` (`1c9bcf73`)

- **`MySql84SchemaAndQueryIT`:** Valida aplicação integral das 28 migrações Flyway (`V2..V29`), colunas `DECIMAL(19,2)` em `forecast_versao`/`_aud`, `refresh_token.version`, índice `idx_consentimento_privacidade_revogacao`, `Hibernate ddl-auto=validate`, integridade FK/UNIQUE (`uk_venda_tenant_idemp`, `uk_pdv_sync_empresa_idem`) e planos `EXPLAIN` com uso de índice real.
- **`MySql84OperationalConcurrencyIT` (`@Tag("mysql-integration")`, 4 testes):**
  1. **Vendas concorrentes com baixa fracionada e ordem invertida:** 8 threads x `(1.2500 + 0.7500)` -> `0` deadlocks, saldo exato `42.0000` (`DECIMAL(15,4)`), `16` movimentações e `8` títulos `conta_receber`.
  2. **Abertura concorrente de `CaixaOperacaoFilial` e `CaixaSessao` no mesmo terminal (`READ_COMMITTED` + lock):** exatamente `1` sucesso, `7` rejeições controladas, `0` deadlocks.
  3. **Replay idempotente concorrente (`8` threads mesma `Idempotency-Key`):** exatamente `1` venda, `1` pagamento, `1` `conta_receber`, `1` movimentação e saldo `23.5000`.
  4. **Rollback InnoDB transacional:** falha no item 2 após baixa do item 1 e falha simulada pós-lançamento financeiro preservam `0` mutações residuais em todas as 6 tabelas.

---

## 4. Detalhamento Playwright E2E Live (`#136`)

- **Suítes verdes ao vivo contra stack completa (14 testes):** `crud-catalog-suppliers-expenses.spec.ts` (1/1), `finance-end-to-end.spec.ts` (2/2), `frontend-ui-a11y.spec.ts` (10/10) e `multifilial-isolation.spec.ts` teste 1 (1/2).
- **Falhas reais exigindo correção pré-piloto:**
  1. `multifilial-isolation.spec.ts` teste 2: `GET /api/produtos` aceitou header forjado `X-Filial-Id: 999999` com status `200` (esperado `400`/`403`/`404`).
  2. `nfe-xml-import.spec.ts`: `POST /api/nfs/xml/pre-analisar` retornou HTTP `400` no fluxo de teste.
  3. `operational-flow.spec.ts`: timeout de `90s` no seletor `getByRole('button', { name: /Cimento HML 50kg/ })` após login e carga `GET /api/produtos` (`200`).
- **Falha de harness / browser no runner local:** `finance-ux-scroll.spec.ts` passa o viewport `Desktop` (8 rotas), mas ao abrir novos `BrowserContext` no mesmo worker Chrome (`Tablet` / `Dark`), requisições `GET /actuator/health` de `ApiReadinessService.waitForApi()` (timeout `3500ms`) recebem `net::ERR_ABORTED` apesar do backend responder `200 UP`, propagando falha de `/login` para testes subsequentes (`pdv-shortcuts-offline` e `returns-and-credit` após timeout de `operational-flow`).
