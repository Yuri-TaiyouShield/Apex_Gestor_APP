# Relatório de Prontidão para Merge na `main` — Fase 4

- **Branch de Origem:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Branch de Destino:** `main` (`592baccc`) — **nenhum push ou merge executado**
- **Divergência Atual (`git rev-list --left-right --count main...HEAD`):** **`4` commits em `main` | `82` commits em `HEAD`** (`merge-base = 39ba7094`)
- **Veredito Atual para Merge Imediato na `main`:** **`BLOQUEADO`**

---

## 1. Motivo Objetivo do Bloqueio Imediato (`2` Bloqueios Mecânicos + Pendências E2E)

1. **`MERGE-01` (`CRÍTICO`):** `git merge-tree --write-tree main HEAD` retorna **`EXIT 1`** com **15 conflitos**. Uma PR direta de `feat/modernizacao-integral-apex-gestor` para `main` nasce não-mergeável no GitHub.
2. **`SEC-F4-05` (`CRÍTICO` CI / `ALTO` Segurança):** `npm --prefix Apex_Gestor audit --omit=dev` retorna **`EXIT 1`** com **8 vulnerabilidades (4 high, 4 moderate)** em `@angular/{core,common,compiler,forms,router,animations,platform-browser*} <=19.2.25` (incl. `GHSA-jfgx-762w-99vr` XSRF e `GHSA-58w9-8g37-x9v5` XSS). Os jobs `web-client` (`main.yml:303`) e `supply-chain-security` (Trivy `main.yml:242-254`) quebrarão no CI da `main`.
3. **E2E Live (`#136`):** Execução ao vivo contra MySQL `8.4.9` + Spring Boot + `ng serve` obteve `13/24` (suíte completa) e `14/22` (sem `finance-ux-scroll`), expondo 3 falhas reais (`X-Filial-Id: 999999` retornando `200` em `GET /api/produtos`, `POST /api/nfs/xml/pre-analisar` retornando `400` no spec NF-e, timeout 90s em `operational-flow`) e `net::ERR_ABORTED` em `/actuator/health` após múltiplos contextos no worker Playwright.

---

## 2. Checklist dos 13 Critérios Mínimos de Integração (`#130` Atualizado em `14796312`)

| # | Critério Mínimo | Status | Evidência Atual (`14796312`) |
|---|---|---|---|
| 1 | Bug Hunter `12/12` + `/api/v1` + LGPD + PIX + SYSADMIN | **`PASS`** | `BUG-1..12` resolvidos; `/api/v1/**` blindado; `LgpdRetentionJob` indexado (`LGPD-SCAN`) |
| 2 | Zero segredos e auditoria JPA (`audit-no-secrets`, `audit-spring-data-jpa`) | **`PASS`** | Ambos `EXIT 0` em `14796312` |
| 3 | Fluxo comercial 17 passos (Orçamento -> `PUT` -> `converter-venda` + frete + `/quotes`) | **`PASS`** | `ORC-FRETE` corrigido e testado (`135.00` em `ed365800`) |
| 4 | Impressão unificada Web (`@media print`) + PDF/ESC-POS | **`PASS`** *(ressalva)* | `A4/80mm/58mm` e `GS ( k` prontos *(ressalva `DANFE-QR` PDF com ZXing antes de NFC-e prod)* |
| 5 | PDV offline (clientes/condições) + clamping + fracionados `< 1` | **`PASS`** | `CatalogCacheService` + `local-store` `autoIncrement` fix + `point-of-sale.page.ts` |
| 6 | Frontend Karma/Coverage `> 82/69/78/84` com `karma.conf.js` intacto | **`PASS`** | `425/425 PASS` — `87.03% / 73.99% / 83.8% / 88.3%` (`EXIT 0`) |
| 7 | Backend Maven + JaCoCo `>= 0.78 / 0.52` (`0` skips) | **`PASS`** | `220/220 PASS`; JaCoCo `79.80%` LINE / `54.14%` BRANCH |
| 8 | MySQL `8.4` real (`V2..V29` + concorrência/idempotência/rollback) | **`PASS`** | `5/5` ITs PASS + `MySql84OperationalConcurrencyIT` no CI (`HYG-01`) |
| 9 | Backup/Restore + PITR + Compose TLS/proto + Dockerfile HealthProbe | **`PASS`** | Drill MySQL `8.4.9` PASS; `INF-02-DF` corrigido no `Dockerfile` (`ed365800`) |
| 10 | Playwright E2E live contra stack local | **`PARCIAL / FAIL`** | Executado (`#136`): `13/24` e `14/22`; 3 falhas reais + `ERR_ABORTED` multi-contexto |
| 11 | Dependências runtime sem `HIGH`/`CRITICAL` (`npm audit --omit=dev`) | **`FAIL`** | `SEC-F4-05`: `4 HIGH, 4 MODERATE` em `@angular/* <=19.2.25` (`EXIT 1`) |
| 12 | Merge limpo contra `main` (`0` conflitos) | **`FAIL`** | `MERGE-01`: `15` conflitos no `git merge-tree --write-tree main HEAD` |
| 13 | Pendências operacionais críticas (`ARC-05/06/07/08`) | **`PARCIAL`** | **`ARC-06` e `ARC-05/08` (`cancelarVenda` + troco) resolvidos (`ed365800`)**; restam estorno PIX/Cartão no caixa, `PERDA`/`AVARIA`, transferência destino e devolução/troca parcial |

---

## 3. Análise dos 15 Conflitos `main` vs `HEAD` (`4` vs `82` commits)

Os 4 commits exclusivos em `main` (`592baccc`, `ea0e3aa1`, `df05db6a`, `a78e8f7d`, após `merge-base = 39ba7094`) contêm cherry-picks antigos de hardening/Spring AI BOM e configs de deploy rápido (`docs/DEPLOY_PROFESSORA.md`, `railway.toml`, `render.yaml`, `pages-web-client` em `.github/workflows/main.yml`). Em todos os arquivos de segurança e backend, `HEAD` já possui implementação estritamente superior.

| Arquivo em Conflito | Tipo | Estratégia Recomendada ao Mesclar `main` -> `HEAD` |
|---|---|---|
| `.github/workflows/main.yml` | Content | Manter `HEAD` (incl. `MySql84SchemaAndQueryIT` + `MySql84OperationalConcurrencyIT` + `verify-backup-restore`) e **decidir explicitamente** se mantém o job `pages-web-client` vindo de `main` (`a78e8f7d`). |
| `.gitignore` | Content | Manter `HEAD` (e avaliar inclusão de `.agents/`/`*.log` preservando `.agents/memory/`). |
| `Apex-Gestordemo/Dockerfile` | Content | Manter `HEAD` (`ed365800` com override `JAVA_TOOL_OPTIONS` no `HEALTHCHECK`). |
| `Apex-Gestordemo/pom.xml` | Content | Manter `HEAD` (`1c9bcf73` com JaCoCo `0.78/0.52`, MySQL/Flyway/OpenPDF/Bucket4j atuais). |
| `SecurityConfig.java`, `SecurityConfigTests.java` | Content / Add-Add | Manter `HEAD` (`/api/v1` paridade, CSP, webhook PIX HMAC, cookie CSRF). |
| `ApiExceptionHandler.java`, `RequestTraceFilter.java`, `application.properties` | Add-Add / Content | Manter `HEAD` (RFC 7807 ProblemDetail e trace IDs unificados). |
| `docker-compose.yml` | Modify/Delete | Manter deleção de `HEAD` (substituído por `compose.yaml` + `compose.prod.yaml` + `compose.observability.yaml`). |
| `docs/DEPLOY_PROFESSORA.md`, `railway.toml`, `render.yaml` | Add-Add | Revisar e preservar apenas se deploy acadêmico continuar ativo, **removendo** qualquer instrução insegura como `APEX_SECURITY_REQUIRE_AUTH=false` ou `JPA_DDL_AUTO=update`. |
| `tools/audit/apex-enterprise-audit.ps1`, `check-spring-data-repositories.ps1` | Add-Add | Manter `HEAD` (regras atuais da Fase 3/4). |

---

## 4. Opções para `SEC-F4-05` (`@angular/*`), Riscos Residuais & Plano de Rollback

- **Opções para `SEC-F4-05`:**
  1. *(Recomendada antes da `main`)* **Major upgrade Angular (`19.2.22` -> `20.x` ou `22.x` LTS suportado pelo Ionic 8)** em branch dedicada de atualização de dependências, validando `ng update`, `lint`, `build:web`, `test:coverage` (`>=82/69/78/84`) e `npm audit --omit=dev --audit-level=high` (`EXIT 0`).
  2. *(Se bloqueio de janela impedir major upgrade imediato)* Excluir SSR/hydration não usado e configurar `npm audit` / Trivy exception temporária documentada com prazo de expiração — **apenas com aprovação explícita de engenharia/segurança**, pois os CVEs incluem XSRF/XSS no `@angular/common`/`@angular/compiler`.
- **Riscos Residuais Abertos:** `X-Filial-Id: 999999` em `GET /api/produtos` (`200`), falhas E2E em `nfe-xml-import` / `operational-flow` / `finance-ux-scroll`, `DANFE-QR` no PDF (não ISO 18004), residuais `ARC-05/07`, ausência de `electron-updater` em deps (`FE-11`) e Caffeine single-node em `RateLimitFilter`/`JwtSessionDenylistService`.
- **Plano de Rollback Pós-Merge na `main`:**
  - **Aplicação / Containers:** `git revert -m 1 <merge_commit_sha>` + redeploy imediato da tag de imagem anterior pinada.
  - **Banco de Dados:** A migração `V29` é estritamente aditiva/expansiva (`DECIMAL(15,2) -> DECIMAL(19,2)`, `ADD COLUMN version BIGINT NOT NULL DEFAULT 0`, `CREATE INDEX idx_consentimento_privacidade_revogacao`), retrocompatível com a versão anterior da aplicação sem perda de dados; em caso de corrupção operacional externa, restaurar snapshot pré-deploy + PITR via `scripts/restore-mysql.{sh,ps1} --manifest <arquivo.manifest.json> --stop-datetime <UTC>`.

---

## 5. Template de Pull Request (`feat/modernizacao-integral-apex-gestor` -> `main`)

```markdown
## Resumo
Consolida a Fase 4 de Estabilização, Segurança, Fluxo Comercial 17 Passos, Cobertura QA, Infraestrutura PITR e Correções de Revisão Independente na branch `feat/modernizacao-integral-apex-gestor`.

## Principais Entregas
- Segurança & Bug Hunter (12/12): paridade `/api/v1/**`, lock pessimista em refresh token, logout síncrono revogando `sid`/tokens, webhook PIX HMAC+mTLS allowlist, `SYSADMIN` isolado, `LgpdRetentionJob` indexado.
- Comercial & Impressão: Orçamentos 17 passos (`PUT`, alçada no servidor, conversão idempotente com frete preservado), `/quotes`, cache offline PDV, impressão A4/80mm/58mm `@media print` + OpenPDF + ESC/POS `GS ( k`, `CatalogApiService` `/paginado`, `cancelarVenda` fail-closed com troco líquido.
- QA & Infra: Maven `220/220` PASS, JaCoCo `79.80%/54.14%` (gate `0.78/0.52`), MySQL 8.4 real `5/5` ITs, Karma `425/425` (`87.03/73.99/83.8/88.3`), Electron `11/11`, Infra Node `17/17`, `HealthProbe` heap fix, PITR `--start-position` validado em MySQL 8.4.9.

## Verificação Pré-Merge Obrigatória
- [ ] `git merge main` resolvido (`15` conflitos reconciliados)
- [ ] `npm --prefix Apex_Gestor audit --omit=dev --audit-level=high` = 0 (`SEC-F4-05`)
- [ ] `node scripts/audit-no-secrets.cjs` & `node scripts/audit-spring-data-jpa.cjs` PASS
- [ ] `node scripts/run-maven.cjs -B clean verify` PASS
- [ ] `npm --prefix Apex_Gestor run lint -- --quiet && npm --prefix Apex_Gestor run build:web && npm --prefix Apex_Gestor run test:coverage` PASS
- [ ] Playwright E2E live com `X-Filial-Id`, `nfe-xml-import` e `operational-flow` verdes
```
