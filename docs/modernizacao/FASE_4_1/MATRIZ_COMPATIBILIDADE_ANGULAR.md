# Matriz de Compatibilidade Angular — Fase 4.1 (`Apex_Gestor`)

- **Branch Experimental:** `upgrade/angular-secure-major` (a partir de `a1679a60`)
- **Commit de Código:** `8100de9b` (`chore(frontend): migrar angular para 21.2.27 lts e eliminar cves de producao`)
- **Ambiente Verificado:** Node `v24.16.0` (local) / CI `NODE_VERSION: 22` (`node:22-bookworm-slim@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb`), npm `11.17.0`

---

## 1. Comparativo de Versões Candidatas (Registry & Bulk Advisories)

| Critério | Baseline (`19.2.22`) | Angular `20.3.36` (`v20-lts`) | **Angular `21.2.27` (`v21-lts`) — ADOTADO** | Angular `22.3.2` (`latest`) |
|---|---|---|---|---|
| **CVEs em Produção (`--omit=dev`)** | **8 pacotes** (`4` HIGH, `4` MOD) | **0** | **0** | **0** |
| **Janela LTS (ref. dez/2026)** | Encerrado (~mai/2026) | Fim do ciclo (~nov/2026) | **Ativo até ~mai/2027** | Ativo até ~nov/2027 |
| **CLI / Build** | `@angular/cli` + `build-angular` `19.2.26` | `20.3.43` | **`@angular/cli` + `@angular/build` `21.2.32`** | `22.3.0` |
| **TypeScript Peer** | `~5.5.4` | `>=5.8 <6.0` | **`>=5.9 <6.0`** (`~5.9.3`) | `>=6.0 <6.1` (major TS 6.0) |
| **Node Engine** | `^18.19 \|\| ^20.11 \|\| >=22` | `^20.19 \|\| ^22.12 \|\| >=24` | **`^20.19 \|\| ^22.12 \|\| >=24`** | `^22.22.3 \|\| ^24.15 \|\| >=26` |
| **`@ionic/angular`** | `8.8.6` | `8.8.21` (`>=16`) | **`8.8.21` (`v8-lts`, peer `>=16`)** | `8.8.21` / `9.0.15` (major Ionic 9) |
| **`@ionic/angular-toolkit`** | `12.3.0` | `12.3.0` | **`13.0.0` (`^13.0.0`)** | `13.0.0` |
| **`@capacitor/*`** | `8.3.4` | `8.6.3` | **`8.6.3`** (sem major Cap 9 / Gradle) | `8.6.3` / `9.1.0` |
| **`angular-eslint`** | `^19.8.1` | `20.7.0` | **`^21.4.0`** (`eslint ^9`, `ts-eslint ^8`) | `22.8.0` |
| **`rxjs` / `zone.js` / `karma`** | `~7.8` / `0.15.1` / `~6.4.0` | `~7.8` / `0.15.1` / `~6.4.0` | **`~7.8.0` / `0.15.1` / `~6.4.0`** | `~7.8` / `~0.15\|\|~0.16` |
| **Electron `42.0.1` & Playwright `1.61`** | Compatível | Compatível | **Compatível (11/11 PASS)** | Compatível |

**Justificativa da escolha (`21.2.27`):**
1. Elimina 100% dos avisos de produção (`0` CRITICAL, `0` HIGH, `0` MODERATE, `0` LOW), desbloqueando o gate de CI `npm audit --omit=dev --audit-level=high`.
2. Evita o fim imediato do LTS da linha 20 e evita os breaking changes simultâneos da linha 22 (TypeScript `6.0`, Ionic `9`, Capacitor `9`, engine Node `>=22.22.3`).
3. Preserva Zone.js (`provideZoneChangeDetection({ eventCoalescing: true, runCoalescing: true })`), Ionic 8, Capacitor 8 e toda a suíte Karma/Jasmine (`425/425` specs).

---

## 2. Matriz de Pacotes Migrados em `Apex_Gestor/package.json`

| Pacote | Tipo | Antes (`a1679a60`) | Depois (`8100de9b`) | Observação |
|---|---|---|---|---|
| `@angular/core` | `dependencies` | `19.2.22` | `21.2.27` | LTS ativo; 0 CVEs |
| `@angular/common` | `dependencies` | `19.2.22` | `21.2.27` | 0 CVEs |
| `@angular/compiler` | `dependencies` | `19.2.22` | `21.2.27` | 0 CVEs |
| `@angular/forms` | `dependencies` | `19.2.22` | `21.2.27` | 0 CVEs |
| `@angular/platform-browser` | `dependencies` | `19.2.22` | `21.2.27` | 0 CVEs |
| `@angular/router` | `dependencies` | `19.2.22` | `21.2.27` | 0 CVEs |
| `@angular/animations` | `dependencies` | `19.2.22` | *(removido)* | `0` usos em `src/`; deprecado no v20.2 |
| `@angular/platform-browser-dynamic` | `dependencies` | `19.2.22` | *(removido)* | `0` usos em `src/`; app usa `bootstrapApplication` |
| `@ionic/angular` | `dependencies` | `8.8.6` | `8.8.21` | `v8-lts` |
| `ionicons` | `dependencies` | `8.0.13` | `8.1.1` | Alinha com peer `^8.1.1` do `@ionic/angular` (remove cópia duplicada) |
| `@capacitor/core` | `dependencies` | `8.3.4` | `8.6.3` | Linha Capacitor 8 |
| `@capacitor/cli` | `devDependencies` | `8.3.4` | `8.6.3` | Linha Capacitor 8 |
| `@capacitor/android` | `devDependencies` | `8.3.4` | `8.6.3` | Compatível com AGP `8.13.0` / `compileSdk 36` |
| `@angular/cli` | `devDependencies` | `19.2.26` | `21.2.32` | CLI v21 LTS |
| `@angular-devkit/build-angular` | `devDependencies` | `19.2.26` | *(removido)* | Substituído por `@angular/build` (`21.2.32`) |
| `@angular/build` | `devDependencies` | *(ausente)* | `21.2.32` | Builders `application`, `dev-server`, `extract-i18n`, `karma` |
| `@angular/compiler-cli` | `devDependencies` | `19.2.22` | `21.2.27` | Peer TS `>=5.9 <6.1` |
| `@ionic/angular-toolkit` | `devDependencies` | `12.3.0` | `^13.0.0` (`13.0.0`) | Peer `@schematics/angular >=21 <23` |
| `angular-eslint` | `devDependencies` | `^19.8.1` | `^21.4.0` (`21.4.0`) | Compatível com `eslint ^9.39.4` e `typescript-eslint ^8.59.3` |
| `typescript` | `devDependencies` | `~5.5.4` | `~5.9.3` (`5.9.3`) | Exigido pelo Angular 21 (`>=5.9 <6.0`) |

---

## 3. Compatibilidade de Ecossistema Verificada

- **Peer Dependencies & `npm ci`:** `npm --prefix Apex_Gestor ci` executa sem `--legacy-peer-deps` (`added 1086 packages`, `EXIT 0`).
- **Tipagem Estrita (`tsconfig.json`):** `strict: true`, `noImplicitOverride: true`, `noPropertyAccessFromIndexSignature: true`, `isolatedModules: true`, `strictTemplates: true`, `0` ocorrências de `any` introduzidas.
- **ESLint (`eslint.config.cjs`):** `npm --prefix Apex_Gestor run lint -- --quiet` com `0` erros e sem desativação de regras.
- **Karma & Jasmine (`src/karma.conf.js`):** Builder migrado para `@angular/build:karma` (`@angular-devkit/build-angular` removido de `frameworks`/`plugins`), mantendo thresholds `82/69/78/84` e `425/425` specs passando.
- **Capacitor / Android (`8.6.3`):** `capacitor.config.ts` (`webDir: 'dist/apex-gestor/browser'`, `androidScheme: 'https'`, `allowMixedContent: false`), `android/variables.gradle` (`minSdkVersion = 24`, `compileSdkVersion = 36`, `targetSdkVersion = 36`), `android/build.gradle` (`com.android.tools.build:gradle:8.13.0`).
- **Electron (`42.0.1`):** `npm --prefix Apex_Gestor run test:electron` `11/11` PASS (`176.81 ms`).
