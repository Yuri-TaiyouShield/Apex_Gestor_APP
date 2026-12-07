# Diagnóstico Consolidado — Fase 4 (Onda 0 -> Pós-Correções)

- **Repositório / Branch:** `F:\Apex_Gestor_APP` | `feat/modernizacao-integral-apex-gestor`
- **Commit Base da Onda 0:** `41395b60` (`merge-base main HEAD = 39ba7094`)
- **Estado Integrado Pós-Ondas 1–4 & Review Fixes:** `14796312` (`4` commits exclusivos em `main` | `82` commits exclusivos em `HEAD`)
- **Data da Consolidação Final:** 2026-12-06
- **Fontes:** Inspeção direta do código-fonte, reexecução das suítes, triagem de `.bug-hunter/` e relatórios oficiais das Ondas 0–6 (`#86..#89`, `#95`, `#99`, `#102`, `#115`, `#118`, `#123`, `#127`, `#130`, `#136`, `#138`).

---

## 1. Evolução da Baseline: Onda 0 (`41395b60`) vs. Estado Atual (`14796312`)

| Verificação | Baseline Onda 0 (`41395b60`) | Estado Atual (`14796312`) |
|---|---|---|
| Auditoria JPA (`audit-spring-data-jpa.cjs`) | **PASS** (`exit 0`) | **PASS** (`exit 0`) |
| Auditoria Segredos (`audit-no-secrets.cjs`) | **FAIL local** em 2 templates `.agents/` não-rastreados (`0` nos rastreados) | **PASS** (`exit 0`, tooling `.agents/{agents,workflows,...}` excluído preservando rastreados + `.agents/memory/`) |
| Infra Node (`scripts/infra/apex-infra.test.mjs`) | **15/15 PASS** (`1.63s`) | **17/17 PASS** (`1.51s`) |
| Electron Security (`npm --prefix Apex_Gestor run test:electron`) | **10/10 PASS** (`0.18s`) | **11/11 PASS** (`0.17s`, incl. CSP LAN) |
| Backend Maven (`node scripts/run-maven.cjs -B test`) | **204/204 PASS** (`266.31s`) | **220/220 PASS** (`03:26 min`, 0 falhas/erros/skips) |
| JaCoCo Gate & Cobertura (`pom.xml`) | Gate `0.30` LINE \| Real `79.36%` LINE / `53.97%` BRANCH (`840` classes) | Gate elevado para **`0.78` LINE / `0.52` BRANCH** \| Real **`79.80%` LINE / `54.14%` BRANCH** (`863` classes em `1c9bcf73`) |
| MySQL `8.4.9` Real (`-Pmysql-integration`) | `MySql84SchemaAndQueryIT` (`V2..V28`) | **5/5 PASS** (`MySql84SchemaAndQueryIT` `V2..V29` + `MySql84OperationalConcurrencyIT` concorrência/idempotência/rollback) |
| Frontend ESLint (`lint -- --quiet`) | **PASS** (`0` erros) | **PASS** (`0` erros) |
| Frontend Bundle (`build:web`) | `1.25 MB` / `264.49 kB` transfer (`0` warnings) | `1.25 MB` / `266.77 kB` transfer (`0` budget warnings) |
| Frontend Karma/Coverage (`karma.conf.js` `82/69/78/84`) | **378/378 PASS, `EXIT 1`** (`80.70 / 66.51 / 77.01 / 81.83`) | **425/425 PASS, `EXIT 0`** (`87.03% / 73.99% / 83.8% / 88.3%`, `karma.conf.js` intacto) |
| Backup/Restore & PITR MySQL `8.4.9` | Falhava `GRANT` e `--start-position` | **PASS ao vivo** (`PS1 -UseLocalMySql` e `SH --local-mysql`: AES-256-GCM + SHA-256 + PITR manifest) |
| Playwright E2E Live (`Apex_Gestor/e2e/`) | Não executado na Onda 0 | Executado ao vivo contra MySQL `8.4.9` + Spring Boot `dev` + `ng serve`: `13/24` (suíte completa) e `14/22` (sem `finance-ux-scroll`), expondo 3 bugs reais + cascata `ERR_ABORTED` em `/actuator/health` |
| Dependências Prod (`npm audit --omit=dev`) | `8` vulns (`4 high, 4 mod`) em `@angular/* <=19.2.25` | **Aberto (`SEC-F4-05`)**: exige major upgrade Angular (`20.x`/`22.3.2`) |
| Merge Limpo vs `main` (`git merge-tree main HEAD`) | `4` em `main` vs `68` em `HEAD` | **15 conflitos (`MERGE-01`)** (`4` em `main` vs `82` em `HEAD`) |

---

## 2. Diagnóstico das Lacunas Originais da Onda 0 e Resolução na Fase 4

1. **Segurança & Bug Hunter (`713b035f`, `5171aa0c`, `ed365800`):** Todos os `12/12` itens do `.bug-hunter/` foram revalidados e resolvidos no código (`BUG-1..12`), com exceção apenas de `SEC-F4-05` (`@angular/*` major upgrade). Paridade `/api` + `/api/v1` restaurada em `SecurityConfig`, `RateLimitFilter`, `LicenseEnforcementFilter` e nos 5 controllers faltantes; webhook PIX protegido por HMAC constante + mTLS allowlistado; consentimento LGPD no login gravado atomicamente + `LgpdRetentionJob` otimizado via índice `idx_consentimento_privacidade_revogacao` (`LGPD-SCAN`).
2. **Fluxo Comercial 17 Passos & Impressão (`25614ed2`, `f6f0eabe`, `ed365800`):** `OrcamentoComercialService` passou a oferecer `PUT /{id}`, alçada de desconto calculada no servidor, conversão real idempotente via `VendaService.realizarVenda` preservando `valorFrete` (`ORC-FRETE`), tela `/quotes`, botão **Salvar como Orçamento** no PDV, cache offline de clientes/condições/formas (`FE-03`), clamping de estoque/fracionados `< 1` (`FE-04`), impressão unificada Web `@media print` + OpenPDF + ESC/POS (`FE-06`/`FE-07`), `CatalogApiService` `/paginado` (`ARC-06`) e guarda fail-closed + troco líquido em `VendaService.cancelarVenda` (`ARC-05/08`).
3. **Infraestrutura, SRE & Container (`4bccb2e1`, `ed365800`):** `HealthProbe` isolado com heap reduzido tanto no `compose.prod.yaml` quanto no `Apex-Gestordemo/Dockerfile` (`INF-02-DF`), `DB_SSL_MODE=REQUIRED` default em container, `APEX_TRUST_X_FORWARDED_PROTO=true` no profile `tls`, `ApexBusinessMetrics` reais no `MeterRegistry`, `MySql84OperationalConcurrencyIT` incluído no CI (`HYG-01`) e scripts de PITR validados ao vivo.

---

## 3. Maturidade Atual por Plataforma e Pendências Residuais

| Plataforma / Frente | Maturidade Atual | Principais Evidências e Restrições Remanescentes |
|---|---|---|
| **Fase A — Web / ERP** | **~88% (Beta Pré-Piloto)** | `425/425` specs (`87%+`), `0` budget warnings, Orçamentos 17 passos + Impressão A4/80mm/58mm + PDV offline prontos. **Pendências antes de `main`/piloto:** `MERGE-01` (15 conflitos), `SEC-F4-05` (`@angular/*`), validação de `X-Filial-Id` no backend (`multifilial-isolation` teste 2 retornou `200`), ajuste NF-e XML E2E (`POST /api/nfs/xml/pre-analisar` 400) e seletor/fluxo `operational-flow`, além dos itens residuais de `ARC-05/07` (estorno PIX/Cartão no caixa, `PERDA`/`AVARIA`, transferência destino e devolução parcial/troca) e `DANFE-QR` ISO 18004 (ZXing) no PDF antes de NFC-e produção. |
| **Fase B — Desktop / Electron** | **~65% (Beta Avançado)** | Shell hardened (`11/11` `test:electron`), CSP dinâmica LAN (`BUG-12`), SQLite WAL, `hardware-bridge.cjs` com QR `GS ( k` + unidade. Restam instalação/stage de `electron-updater` (`FE-11`), certificado Authenticode/notarization e homologação em impressora/balança/TEF físicos. |
| **Fase C — Mobile / Capacitor** | **Android ~40% (Alfa) / iOS 0%** | `registerPlugin('ApexSecureStorage')` corrigido para Capacitor 8 (`FE-12`), Keystore/ProGuard/`targetSdk 36` ativos; ainda exige build AAB release assinado no CI e hardware Bluetooth/câmera. **iOS inexistente** (adiado). |
| **Fase D — E-commerce B2C** | **~15% (Protótipo Interno)** | Mantido isolado do tráfego público até criação de storefront e autenticação B2C dedicadas (`FE-13`). |
| **Fase E — PWA / Deep Links** | **0%** | Adiado para pós-go-live Web/Desktop com domínio HTTPS final. |
