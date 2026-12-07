# Relatório de Migração Angular 21.2.27 LTS — Fase 4.1 (`Apex_Gestor`)

- **Branch Experimental:** `upgrade/angular-secure-major` (ramificada de `a1679a60`)
- **Commit de Código:** `8100de9b` (`chore(frontend): migrar angular para 21.2.27 lts e eliminar cves de producao`)
- **Alvo:** Angular `21.2.27` + CLI/Build `21.2.32` + TypeScript `~5.9.3` + `angular-eslint ^21.4.0` + `@ionic/angular 8.8.21` + `@ionic/angular-toolkit ^13.0.0` + `@capacitor/* 8.6.3` + `ionicons 8.1.1`

---

## 1. Passo a Passo Executado

1. **Baseline e Branch Isolada:** Criada a branch `upgrade/angular-secure-major` a partir de `a1679a60` e registrado o inventário pré-migração de CVEs (`8` em prod, `101` no audit completo).
2. **Atualização de Dependências e Remoção de Pacotes Não Utilizados (`Apex_Gestor/package.json`):**
   - Atualizados `@angular/{common,compiler,core,forms,platform-browser,router,compiler-cli}` para `21.2.27`.
   - Atualizados `@angular/cli` para `21.2.32`, `typescript` para `~5.9.3`, `angular-eslint` para `^21.4.0`, `@ionic/angular` para `8.8.21`, `@ionic/angular-toolkit` para `^13.0.0`, `@capacitor/{core,cli,android}` para `8.6.3` e `ionicons` para `8.1.1` (eliminando cópia aninhada duplicada).
   - Substituído `@angular-devkit/build-angular@19.2.26` por `@angular/build@21.2.32`.
   - Removidos `@angular/animations` e `@angular/platform-browser-dynamic` (`0` referências em `src/`).
   - Regenerado `Apex_Gestor/package-lock.json` e validado `npm --prefix Apex_Gestor ci` sem `--legacy-peer-deps`.
3. **Migração de Builders e Karma (`angular.json`, `src/karma.conf.js`):**
   - Atualizados os targets `build`, `serve`, `extract-i18n` e `test` em `Apex_Gestor/angular.json` para `@angular/build:{application,dev-server,extract-i18n,karma}`.
   - Removidas as referências de `@angular-devkit/build-angular` em `Apex_Gestor/src/karma.conf.js`, preservando integralmente os thresholds de cobertura (`82/69/78/84`) e o budget inicial de `1.25 MB`.
4. **Limpeza de Template e Preservação de Change Detection:**
   - Migrado o único `*ngIf` remanescente em `Apex_Gestor/src/app/pages/storefront.page.ts:54` para `@if (product.quantidadeEstoque > 0)` (e removido o import não utilizado `CommonModule`).
   - Mantido `provideZoneChangeDetection({ eventCoalescing: true, runCoalescing: true })` em `Apex_Gestor/src/app/app.config.ts:28` para compatibilidade determinística com Ionic 8 e os 425 specs Karma/Jasmine.
5. **Ajustes Estruturais Descobertos na Validação (Testes + Bundle Budget):**
   - **Race condition assíncrona no PDV (2 specs falhando em `point-of-sale.page.spec.ts` + erro `NG0205` no teardown):**
     - `PdvDraftStateService` (`src/app/core/pdv-draft-state.service.ts`) passou a limpar o listener `apex-auth-cleared` via `DestroyRef` e a checar `destroyed` antes de acessar `Injector` em callbacks assíncronos de `op()`/`k()`, eliminando `NG0205: Injector has already been destroyed`.
     - `PointOfSalePage` (`src/app/pages/point-of-sale.page.ts`) passou a preservar `clientId` e `cart` (e abortar pós-destroy) quando `hydrateCurrentScope()` conclui após `loadCatalogs()`.
   - **Budget inicial (`1.28 MB` -> `1.25 MB`, `0` warnings sem elevar o limite):**
     - `AppComponent` (`app.component.ts` / `app.component.html` / `app.component.spec.ts`) passou a usar `ApiTransportService` (já presente no bundle inicial) no lugar de `ApexApiService`, lazy-load de `LicenseService` (somente quando autenticado) e `PdvDraftStateService` (somente em `onBranchSelected`), e `@defer (...; prefetch on idle)` em `<app-workspace-tab-bar>`, `<app-dialog-host>` e `<app-toast-host>`.
     - Extraídas as políticas puras de papéis em `src/app/pages/tier-b-role-policies.ts` (reexportadas pelos `*.constants.ts` para preservar contratos existentes) e parametrizadas as rotas repetitivas em `src/app/app.routes.ts` via `crudRoutes`, `tierBRoutes` e `financeRoute` mantendo ordem e metadados idênticos.
6. **Hardening do `Apex_Gestor/Dockerfile`:**
   - Digest de `node:22-bookworm-slim` atualizado para `@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb`.
   - Removida a flag `--legacy-peer-deps` do `npm ci`.

---

## 2. Breaking Changes e Comportamento Observado

- `@angular/animations` foi descontinuado no Angular 20.2+; sua remoção não exigiu nenhuma mudança de código porque o projeto já não possuía referências.
- Angular 21 usa modo zoneless por padrão apenas para novos projetos; com `provideZoneChangeDetection({ eventCoalescing: true, runCoalescing: true })` explícito, Ionic 8 e `zone.js 0.15.1` operam sem regressão.
- `@angular/build:karma` executa specs via esbuild com ordem de resolução assíncrona ligeiramente distinta do pipeline webpack anterior, o que expôs a corrida real entre `hydrateCurrentScope()` (dynamic import) e `loadCatalogs()` no `PointOfSalePage` — agora corrigida na origem.

---

## 3. Evidências Finais de Verificação (Pós-Última Edição)

| Gate | Comando | Resultado | Métricas / Detalhes |
|---|---|---|---|
| **Audit Prod** | `npm --prefix Apex_Gestor audit --omit=dev --audit-level=high` | **EXIT 0** | `0` total (`0` critical, `0` high, `0` moderate, `0` low) |
| **Audit Completo** | `npm --prefix Apex_Gestor audit` | `39` dev-only | `1` critical (`tar`), `12` high, `26` moderate, `0` low (vs. `101` antes) |
| **ESLint** | `npm --prefix Apex_Gestor run lint -- --quiet` | **EXIT 0** | `0` erros |
| **Build Web** | `npm --prefix Apex_Gestor run build:web` | **EXIT 0** | `Initial total: 1.25 MB` (`267.86 kB` transfer), **`0` budget warnings** |
| **Testes + Cobertura** | `npm --prefix Apex_Gestor run test:coverage` | **EXIT 0** | **`425/425 SUCCESS`**; Stmts `87.11%`, Branch `74.06%`, Func `84.05%`, Lines `88.33%` (min `82/69/78/84`) |
| **Electron Security** | `npm --prefix Apex_Gestor run test:electron` | **EXIT 0** | **`11/11 PASS`** (`176.81 ms`) |
| **Secret Audit** | `node scripts/audit-no-secrets.cjs` | **EXIT 0** | Sem segredos/credenciais expostos |
| **Clean Install** | `npm --prefix Apex_Gestor ci` | **EXIT 0** | `added 1086 packages` sem `--legacy-peer-deps` |
| **Capacitor / Android** | `npx --prefix Apex_Gestor cap --version` / `cap ls` | **EXIT 0** | CLI `8.6.3`, `capacitor.config.ts` & `android/variables.gradle` (`compileSdk 36`/`minSdk 24`) íntegros, `git status` limpo |

---

## 4. Observações para CI e Procedimento de Rollback

- **CI (`.github/workflows/main.yml`):**
  - Confirmar que a runner usa Node `>=22.12` (o baseline de CI `NODE_VERSION: 22` em `ubuntu-latest` e o digest `node:22-bookworm-slim@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb` atendem ao requisito `^20.19 || ^22.12 || >=24`).
  - Como `Apex_Gestor/package-lock.json` foi regenerado para `npm ci` estrito sem `--legacy-peer-deps`, caches de `node_modules` antigos no CI serão invalidados automaticamente pelo hash do lockfile.
- **Rollback:**
  - Como todo o trabalho está isolado na branch `upgrade/angular-secure-major` a partir de `a1679a60`, o rollback completo antes de merge consiste em simplesmente retornar para `integration/reconcile-main-fase-4-1` (`git checkout integration/reconcile-main-fase-4-1`) ou reverter o commit `8100de9b` (`git revert 8100de9b`), seguido de `npm --prefix Apex_Gestor ci`.
