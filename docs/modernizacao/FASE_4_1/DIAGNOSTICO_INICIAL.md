# Diagnóstico Inicial e Plano de Execução — Fase 4.1

- **Branch de Integração:** `integration/reconcile-main-fase-4-1`
- **Commit Base:** `1a87f91b` (`1a87f91be930f8be90150d428376ff49a5c296c0`, cópia íntegra de `feat/modernizacao-integral-apex-gestor`)
- **Backup Imutável:** `backup/modernizacao-fase4-pre-reconcile` (`1a87f91b`)
- **Branches Protegidas (Intocadas):** `main` local (`a78e8f7d`), `origin/main` (`00036415`), `feat/modernizacao-integral-apex-gestor` (`1a87f91b`)
- **Fontes Auditadas:** Evidências diretas em `1a87f91b` + relatórios `#146`, `#147`, `#148` e `#136`/`#138`.

---

## 1. Baseline Revalidado em `1a87f91b`

### 1.1 Topologia Git e Ancestralidade
- `origin/main` (`00036415`) vs. `HEAD` (`1a87f91b`): **`0 | 79`** — `origin/main` já é ancestral direto de `HEAD` (`0` conflitos contra o remoto).
- `main` local (`a78e8f7d`) vs. `origin/main` (`00036415`): **`ahead 4, behind 4`** (`merge-base = 39ba7094`). Os `4` commits locais exclusivos em `main` (`592baccc`, `ea0e3aa1`, `df05db6a`, `a78e8f7d`) são rascunhos antigos de hardening e deploy público que geram **15 conflitos** em `git merge-tree --write-tree main HEAD`.
- `origin/feat/modernizacao-integral-apex-gestor`: inexistente no remoto (branch local).

### 1.2 Checks Revalidados em `1a87f91b` (`#146`)
- `node scripts/audit-no-secrets.cjs`: **PASS** (`exit 0`).
- `node scripts/audit-spring-data-jpa.cjs`: **PASS** (`exit 0`).
- `node --test scripts/infra/apex-infra.test.mjs`: **17/17 PASS** (`0` falhas, `0` skips, `1531ms`).
- `npm --prefix Apex_Gestor run test:electron`: **11/11 PASS** (`0` falhas, `0` skips, `153ms`).
- Baseline consolidado herdado da Fase 4 (`14796312`/`#138`): Maven `220/220` PASS, JaCoCo `79.80%` LINE / `54.14%` BRANCH (gate `0.78/0.52`), MySQL `8.4.9` `5/5` ITs PASS, Karma `425/425` `EXIT 0` (`87.03/73.99/83.80/88.30` vs `82/69/78/84`), ESLint `0` erros, `build:web` `1.25 MB` (`266.77 kB` transfer, `0` warnings).

### 1.3 Inventário de Vulnerabilidades (`#148`)
- **Produção (`npm --prefix Apex_Gestor audit --omit=dev`):** **`EXIT 1`** com **8 pacotes diretos vulneráveis (`4` HIGH, `4` MODERATE)**, **100% em `@angular/*@19.2.22`** (LTS do Angular 19 encerrado em mai/2026; `19.2.25` segue afetado por 10/12 GHSAs):
  - `@angular/common` (`HIGH`): `GHSA-48r7-hpm6-gfxm`, `GHSA-39pv-4j6c-2g6v`, `GHSA-p3vc-36g9-x9gr`, `GHSA-q6f4-qqrg-jv6x`, `GHSA-jhpw-976m-542j`, `GHSA-p297-fm68-3q8c`, `GHSA-jfgx-762w-99vr` (XSRF).
  - `@angular/compiler` (`HIGH`): `GHSA-jj27-h5hq-8x99` (i18n XSS), `GHSA-58w9-8g37-x9v5` (2-way binding XSS), `GHSA-hh8m-fm6v-7cvg` (host binding XSS).
  - `@angular/core` (`HIGH`): `GHSA-rgjc-h3x7-9mwg` (hydration DOM clobbering), `GHSA-jj27-h5hq-8x99`, `GHSA-hh8m-fm6v-7cvg`.
  - `@angular/router` (`HIGH`): `GHSA-ff3f-86qr-9cv3`, `GHSA-62vg-58rm-qff7`.
  - `@angular/forms`, `@angular/platform-browser`, `@angular/animations` (`0` usos em `src/`), `@angular/platform-browser-dynamic` (`0` usos em `src/`): `MODERATE` (transitivas).
- **Dev-only (resumo):** 92 pacotes (`8` critical, `40` high, `40` moderate, `4` low) ligados sobretudo a CLI/build-angular (`vite <=6.4.3`, `webpack-dev-middleware`), `@capacitor/android` e `electron-builder`.
- **Alvo LTS recomendado (`#148`):** **Angular `21.2.27` + CLI/Build `21.2.32` + TypeScript `~5.9.3` + `angular-eslint ^21.4.0` + `@ionic/angular 8.8.21` + `@ionic/angular-toolkit ^13.0.0` + `@capacitor/* 8.6.3`** -> **0 CVEs de produção** (bulk API), LTS ativo até ~mai/2027, compatível com Node `22`/`24.16.0` e Karma `^6.3` sem migração para TS 6.0 / Ionic 9 / Capacitor 9.

### 1.4 Diagnóstico Playwright E2E (`#136` + `#148`), k6, Docker, `DANFE-QR` e `ARC-07`
- **Playwright E2E (`#136`):** `13/24` (completo) e `14/22` (sem `finance-ux-scroll`), com **6 causas-raiz exatas** diagnosticadas em `#148`:
  1. `ApiReadinessService.waitForApi(3500)` usa `timer(0, 1500).pipe(switchMap(...))` sem cache de readiness, abortando (`net::ERR_ABORTED`) qualquer `/actuator/health > 1500ms`; combinado com `ApiConfigService.defaultBaseUrl()` retornando `http://localhost:8080` para página em `127.0.0.1:4200` e `authInterceptor` anexando `withCredentials` + headers customizados em `/actuator/health` (preflight `OPTIONS`).
  2. `nfe-xml-import.spec.ts` mocka URLs antigas (`/api/notas-entrada/pre-analisar-xml-texto` e `/efetivar-xml`) em vez de `/api/nfs/xml/pre-analisar` e `/api/nfs/xml/efetivar` (`400`).
  3. `operational-flow.spec.ts` usa seletores obsoletos do PDV/Caixa antigo (timeout 90s em `Cimento HML 50kg`).
  4. `multifilial-isolation.spec.ts` teste 2 envia `X-Filial-Id: 999999` para `GET /api/produtos` esperando `403/400`, mas o backend extrai `filialId` exclusivamente da claim assinada do JWT (troca real via `POST /api/auth/trocar-filial`).
  5. `pdv-shortcuts-offline.spec.ts` esconde seletores mortos atrás de `if (await firstProductCard.isVisible())` + `API_UNAVAILABLE` no login.
  6. `returns-and-credit.spec.ts` mocka `/api/vendas/701/devolucao` (singular) e campos `valorUnitario`/`subtotal` em vez de `/api/vendas/701/devolucoes` e `precoUnitario`/`precoTotal` + `API_UNAVAILABLE` no login.
- **Docker & k6 (`#146`):** `Docker Desktop.exe` presente (`CLI 29.9.3`, contexto `desktop-linux`), daemon atualmente parado; `k6` ausente no sistema, executável via extração portátil user-space Windows x64 sem elevação administrativa.
- **`DANFE-QR` (`#147`):** `DanfeRenderer.desenharMatrizQrVisual` (L446-509) desenha grid sintético SHA-256 não escaneável; exige `com.google.zxing:core` + `javase` `3.5.4` (Apache-2.0) com round-trip `MultiFormatReader`.
- **`ARC-07` (`#147`):** `TipoMovimentacaoEstoque` e `EstoqueMovimentacaoService` não cobrem `PERDA`, `AVARIA`, `TRANSFERENCIA_ENTRADA` (crédito atômico no destino com lock ordenado por `idProduto`) nem `ESTORNO_MOVIMENTACAO`; próximo slot Flyway é `V30`.

---

## 2. Matriz de Bloqueios e Soluções — Fase 4.1

| ID | Problema | Estado Atual | Gravidade | Solucao | Teste Exigido |
|---|---|---|---|---|---|
| **F41-GIT-01** | Divergência `main` local (`a78e8f7d`) vs `HEAD` (`1a87f91b`) com 15 conflitos (`origin/main` já é ancestral `0/79`) | `BLOQUEADO` (`integration/reconcile-main-fase-4-1` criada) | `CRITICO` | `git merge --no-commit --no-ff main` em `integration/reconcile-main-fase-4-1` com resolução semântica dos 15 arquivos (mantendo hardening de `HEAD` e removendo `docker-compose.yml` obsoleto) | `git diff --check`, 0 marcadores de conflito, `audit-no-secrets`, `audit-spring-data-jpa`, `apex-infra.test.mjs`, `mvn test-compile`, `npm run lint` |
| **F41-SEC-01 (`SEC-F4-05`)** | 8 pacotes `@angular/*@19.2.22` com 4 HIGH + 4 MODERATE (`npm audit --omit=dev` = `EXIT 1`) | `ABERTO` | `CRITICO` | Upgrade em branch dedicada para Angular `21.2.27` LTS + CLI/Build `21.2.32` + TS `~5.9.3` + `angular-eslint ^21.4.0` + Ionic `8.8.21` + `@angular/animations`/`platform-browser-dynamic` removidos + `@if` em `storefront.page.ts` | `npm audit --omit=dev --audit-level=high` (`EXIT 0`), `lint`, `build:web <= 1.25 MB`, `test:coverage` (`425+` PASS acima `82/69/78/84`), `test:electron` |
| **F41-E2E-01..06** | Playwright E2E com `13/24` (`14/22`) por `API_UNAVAILABLE` (`switchMap` + CORS loopback), mocks/seletores defasados (`nfe-xml`, `operational`, `pdv`, `returns`) e contrato `X-Filial-Id` | `ABERTO` | `ALTO` | Corrigir `ApiReadinessService` (`exhaustMap` + TTL + `8000ms`), isentar `/actuator/health` de headers/credenciais extras, alinhar host loopback e atualizar os 5 specs E2E aos contratos reais | Execução LIVE integral de `Apex_Gestor/e2e/` (`24/24` PASS, `0` falhas, `0` skips) contra Spring Boot + MySQL `8.4.9` isolado |
| **F41-K6-01** | `k6` não instalado e suíte `tests/load/k6/*.js` ainda não executada ao vivo | `ABERTO` | `MEDIO` | Extrair portátil user-space `k6` Windows x64 (sem admin), revisar payloads/env e executar carga real contra Spring Boot + MySQL `8.4.9` local | Execução `k6` PASS respeitando thresholds de latência p95 e taxa de erro em auth, PDV e financeiro |
| **F41-FISC-01 (`DANFE-QR`)** | `DanfeRenderer` PDF gera QR sintético SHA-256 não escaneável | `ABERTO` | `ALTO` | Integrar ZXing `3.5.4` (`core` + `javase`, Apache-2.0) com quiet zone 4, ECC `M`, layout 80mm/58mm e atualização de altura térmica | `DanfeQrCodeRoundTripTests` extraindo imagem do PDF (80mm e 58mm, v2.00 e v3.00) e decodificando URL exata via `MultiFormatReader` |
| **F41-EST-01 (`ARC-07`)** | Falta `PERDA`, `AVARIA`, crédito atômico destino em `TRANSFERENCIA` e estorno de movimentação + migração `V30` | `ABERTO` | `ALTO` | Flyway `V30` (H2 + MySQL parity), novos tipos em `TipoMovimentacaoEstoque`, lock ordenado por `idProduto` (sem AB-BA deadlock), custo médio destino, validação de filial/tenant e `POST .../estornar` | `EstoquePerdaAvariaTransferenciaTests` (perda, avaria, transferência 2 pernas, concorrência `A<->B` sem deadlocks, estorno limpo) + `MySql84SchemaAndQueryIT` (`V2..V30`) |
| **F41-CI-01** | Alinhamento final de `.github/workflows/*.yml`, `supply-chain-security` (Trivy), gates locais completos e preparação de PR controlada | `PENDENTE` | `ALTO` | Validar workflows para Node `22`/Angular `21`/Java `25`/V30/k6/Docker (se daemon disponível), consolidar documentação e abrir checklist final de PR | Reexecução integral `clean verify`, `MySql84*IT`, `test:coverage`, `test:electron`, `apex-infra`, Playwright E2E, `k6` e auditorias `EXIT 0` |

---

## 3. Plano de Execução em Ondas e Critérios de Sucesso

| Onda | Escopo Principal | Critério de Saída |
|---|---|---|
| **Onda 0 & 1 (Atual)** | Backup ref `backup/modernizacao-fase4-pre-reconcile`, branch `integration/reconcile-main-fase-4-1`, `DIAGNOSTICO_INICIAL.md`, merge semântico dos 15 conflitos de `main` e `RECONCILIACAO_GIT.md` | Working tree limpo, `0` marcadores de conflito, 5 checks verdes, `main` e `feat/modernizacao-integral-apex-gestor` intactas |
| **Onda 2** | Upgrade Angular `19.2.22` -> `21.2.27` LTS (`SEC-F4-05`), correção `ApiReadinessService` / `ApiConfigService` / interceptors e atualização dos specs Playwright | `npm audit --omit=dev --audit-level=high` = `0`, `build:web <= 1.25 MB`, `test:coverage` >= `82/69/78/84`, Playwright `24/24` PASS |
| **Onda 3** | Execução real `k6` user-space e validação de containers/compose (conforme disponibilidade daemon Docker) | Carga `k6` verde dentro dos thresholds em ambiente MySQL `8.4.9` real |
| **Onda 4** | Implementação `DANFE-QR` (ZXing `3.5.4` + round-trip) e `ARC-07` (`V30` H2/MySQL + `PERDA`/`AVARIA`/`TRANSFERENCIA`/`ESTORNO` + testes concorrentes) | `mvn clean verify` PASS (`>= 78%` LINE / `>= 52%` BRANCH), `MySql84*IT` `V2..V30` PASS |
| **Onda 5 & 6** | Integração final das ondas, revisão independente, atualização `docs/modernizacao/FASE_4_1/` + `.agents/memory/` + `.docx` e prontidão para PR controlada na `main` | `0` conflitos vs `main`, `0` CVEs high/crit em prod, `100%` suítes PASS sem skips |
