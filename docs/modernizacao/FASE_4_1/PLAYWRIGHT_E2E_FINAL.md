# Relatório Final Playwright E2E (Live) — Fase 4.1 (`Apex_Gestor`)

- **Branch:** `integration/reconcile-main-fase-4-1`
- **Commit das Correções:** `8c8be610` (`fix(e2e): estabiliza api readiness e alinha specs playwright para 100% pass`)
- **Placar Final (Suíte Completa sem Filtros/Skips):** **24/24 PASS (`0 failed`, `0 skipped`)** em `1.6m`
- **Stack Live Validado:** MySQL `8.4.9` (Win64, banco temporário isolado `apex_e2e_f41_tmp` removido ao final) + Spring Boot (`SPRING_PROFILES_ACTIVE=dev`, `APEX_SEED_HOMOLOGACAO=true`, porta `8080`) + Angular CLI `ng serve` (`127.0.0.1:4200`)

---

## 1. Causas-Raiz Diagnosticadas e Correções Aplicadas

### 1.1 Estabilidade de Readiness, CORS e Preflights (`src/app/core/`)
1. **`Apex_Gestor/src/app/core/api-readiness.service.ts`:**
   - Substituído `switchMap` por `exhaustMap` no polling `timer(0, 1500)`, eliminando o cancelamento (`net::ERR_ABORTED`) de probes `/actuator/health` em andamento quando uma resposta demora > 1500 ms.
   - Adicionado cache TTL de readiness (`20_000 ms`, escopado por `healthUrl`) e compartilhamento single-flight (`shareReplay({ bufferSize: 1, refCount: true })`) para evitar rajadas redundantes de health-checks em carregamentos paralelos (`forkJoin`).
   - Timeout padrão elevado de `3500 ms` para `8000 ms`.
   - Cobertura unitária ampliada em `Apex_Gestor/src/app/core/api-readiness.service.spec.ts` (4 novos cenários cobrindo `exhaustMap`, timeout em `8000 ms`, cache TTL e single-flight).
2. **`Apex_Gestor/src/app/core/auth.interceptor.ts` e `Apex_Gestor/src/app/core/trace.interceptor.ts`:**
   - Probes `/actuator/health` passaram a ser ignorados por ambos os interceptors (sem `withCredentials`, `Authorization`, `X-Client-Platform`, `X-License-*` ou `X-Trace-Id`), convertendo o health-check em *simple request* CORS sem preflight `OPTIONS`.
   - Unit tests adicionados em `auth.interceptor.spec.ts` e `trace.interceptor.spec.ts`.
3. **`Apex_Gestor/src/app/core/api-config.service.ts`:**
   - Alinhado `defaultBaseUrl()` para espelhar o host loopback da página (`http://${host}:8080` para `localhost` e `127.0.0.1`), evitando tráfego cross-origin artificial entre `127.0.0.1:4200` e `localhost:8080`.

### 1.2 Alinhamento dos Specs E2E aos Contratos Reais (`Apex_Gestor/e2e/`)
1. **`Apex_Gestor/e2e/nfe-xml-import.spec.ts`:**
   - Rotas interceptadas corrigidas para os endpoints reais do `FiscalApiService`: `**/api/nfs/xml/pre-analisar` e `**/api/nfs/xml/efetivar` (incluindo campos completos do DTO `NfeXmlPreview`).
2. **`Apex_Gestor/e2e/operational-flow.spec.ts`:**
   - Atualizados seletores de navegação Ionic (`role="link"` para `ion-item[routerLink]` e `ion-button[routerLink]`) e do PDV/Caixa atual (`.product-row`, `.cart-item-card`, `.qty-input`, `.summary-total`, `Enviar para o Caixa`, `.pending-row`, `.payment-line-card`, `ion-alert`, `.split-summary`).
   - Fluxo hierárquico real preservado sem mocks: `v5_gerente` garante operação da filial e sessão do operador `v5_caixa` abertas antes de `v5_caixa` receber o split payment (Dinheiro + PIX) e gerar os 2 lançamentos em Contas a Receber.
3. **`Apex_Gestor/e2e/multifilial-isolation.spec.ts`:**
   - Teste de isolamento passa a validar explicitamente os dois controles reais de segurança: (a) envio de `X-Filial-Id: 999999` em `GET /api/produtos` é ignorado pelo backend (que extrai `filialId` exclusivamente da claim assinada do JWT), sem vazar dados da filial `999999`, e (b) `POST /api/auth/trocar-filial` com `{ filialId: 999999 }` retorna `403` ou `404`.
4. **`Apex_Gestor/e2e/pdv-shortcuts-offline.spec.ts`:**
   - Removido o bloco condicional silencioso `if (await firstProductCard.isVisible())` e atualizados todos os seletores e asserções obrigatórias para `.product-row ion-button`, `.cart-item-card` e `'Limpar rascunho (Alt+⌫)'`.
5. **`Apex_Gestor/e2e/returns-and-credit.spec.ts`:**
   - Corrigida rota de listagem (`**/api/vendas/historico*`), rota de devolução para plural (`**/api/vendas/701/devolucoes`) e campos reais do DTO `VendaItem` (`precoUnitario`, `precoTotal`), validando o feedback final de devolução parcial registrada.

---

## 2. Resultado por Spec — Execução Live Completa (`npx playwright test`)

| # | Spec | Cenários | Status | Duração Observada |
|---|---|---|---|---|
| 1 | `e2e/crud-catalog-suppliers-expenses.spec.ts` | 1 | **PASS** | `5.0s` |
| 2 | `e2e/finance-end-to-end.spec.ts` | 2 | **PASS** | `4.2s`, `940ms` |
| 3 | `e2e/finance-ux-scroll.spec.ts` | 2 (Light & Dark x 8 rotas x 3 viewports) | **PASS** | `21.7s`, `21.6s` |
| 4 | `e2e/frontend-ui-a11y.spec.ts` | 10 (CSP, 6 viewports, tokens CSS, teclado, login) | **PASS** | `528ms` – `905ms` cada |
| 5 | `e2e/multifilial-isolation.spec.ts` | 2 | **PASS** | `2.0s`, `1.2s` |
| 6 | `e2e/nfe-xml-import.spec.ts` | 1 | **PASS** | `2.4s` |
| 7 | `e2e/operational-flow.spec.ts` | 4 (PDV→Caixa→Estoque→Histórico→RBAC→LGPD, inatividade, sidebar, clientes) | **PASS** | `10.9s`, `3.1s`, `3.0s`, `3.1s` |
| 8 | `e2e/pdv-shortcuts-offline.spec.ts` | 1 | **PASS** | `2.6s` |
| 9 | `e2e/returns-and-credit.spec.ts` | 1 | **PASS** | `2.4s` |
| **Total** | **9 arquivos `.spec.ts`** | **24 testes** | **24/24 PASS (0 fail, 0 skip)** | **`1.6m`** |

---

## 3. Gates de Qualidade Frontend Associados (Pós-Correções)

| Gate | Comando | Resultado | Evidência |
|---|---|---|---|
| **ESLint** | `npm --prefix Apex_Gestor run lint -- --quiet` | **EXIT 0** | 0 erros/warnings |
| **Build Web Produção** | `npm --prefix Apex_Gestor run build:web` | **EXIT 0** | `Initial total: 1.25 MB` (`268.24 kB` transfer), 0 budget warnings |
| **Unit Tests + Cobertura** | `npm --prefix Apex_Gestor run test:coverage` | **EXIT 0** | **`431/431 SUCCESS`** · Stmts `87.11%` / Branch `74.12%` / Func `84.08%` / Lines `88.33%` (thresholds `82/69/78/84`) |
| **Limpeza Pós-E2E** | `DROP DATABASE IF EXISTS apex_e2e_f41_tmp` + check portas `8080`/`4200` | **OK** | Banco temporário removido; zero processos escutando em `8080`/`4200` |
