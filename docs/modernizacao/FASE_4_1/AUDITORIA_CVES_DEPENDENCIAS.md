# Auditoria de CVEs e Dependências — Fase 4.1 (`Apex_Gestor`)

- **Escopo:** `Apex_Gestor` (`package.json` + `package-lock.json`)
- **Comparação:** Baseline `a1679a60` (`Angular 19.2.22`) vs. Estado Migrado `8100de9b` (`Angular 21.2.27 LTS` na branch `upgrade/angular-secure-major`)
- **Política Aplicada:** Nenhuma vulnerabilidade foi suprimida manualmente e `npm audit fix --force` **não** foi utilizado.

---

## 1. Resumo Comparativo (Antes vs. Depois)

| Escopo do Audit | Métrica | Antes (`a1679a60`) | Depois (`8100de9b`) | Variação |
|---|---|---|---|---|
| **Produção (`npm audit --omit=dev`)** | **Total de pacotes vulneráveis** | **8** | **0** | **-8 (-100%)** |
| Produção (`--omit=dev`) | `critical` | `0` | **`0`** | `0` |
| Produção (`--omit=dev`) | `high` | `4` | **`0`** | **`-4 (-100%)`** |
| Produção (`--omit=dev`) | `moderate` | `4` | **`0`** | **`-4 (-100%)`** |
| Produção (`--omit=dev`) | `low` | `0` | **`0`** | `0` |
| Produção (`--audit-level=high`) | Exit code (gate CI) | `EXIT 1` (BLOQUEADO) | **`EXIT 0` (APROVADO)** | Desbloqueado |
| **Audit Completo (`npm audit`)** | **Total de pacotes vulneráveis** | **101** | **39** | **-62 (-61,4%)** |
| Audit Completo (`prod + dev`) | `critical` | `8` | **`1`** | `-7` |
| Audit Completo (`prod + dev`) | `high` | `44` | **`12`** | `-32` |
| Audit Completo (`prod + dev`) | `moderate` | `45` | **`26`** | `-19` |
| Audit Completo (`prod + dev`) | `low` | `4` | **`0`** | `-4` |
| **Somente Dev (`completo - prod`)** | **Total dev-only** | **93** (`8C / 40H / 41M / 4L`) | **39** (`1C / 12H / 26M / 0L`) | **-54 (-58,1%)** |

---

## 2. Detalhamento das Vulnerabilidades de Produção Eliminadas

No baseline `a1679a60`, **100%** dos 8 pacotes vulneráveis em produção (`--omit=dev`) pertenciam ao Angular `19.2.22` (cujo suporte LTS terminou em maio/2026; o último patch `19.2.25` permanecia afetado por 10 dos 12 GHSAs):

| Pacote | Severidade Anterior | GHSAs Eliminados | Correção Aplicada | Status em `8100de9b` |
|---|---|---|---|---|
| `@angular/common` | `HIGH` | `GHSA-48r7-hpm6-gfxm`, `GHSA-39pv-4j6c-2g6v`, `GHSA-p3vc-36g9-x9gr`, `GHSA-q6f4-qqrg-jv6x`, `GHSA-jhpw-976m-542j`, `GHSA-p297-fm68-3q8c`, `GHSA-jfgx-762w-99vr` | Upgrade para `21.2.27` | **0 CVEs** |
| `@angular/compiler` | `HIGH` | `GHSA-jj27-h5hq-8x99`, `GHSA-58w9-8g37-x9v5`, `GHSA-hh8m-fm6v-7cvg` | Upgrade para `21.2.27` | **0 CVEs** |
| `@angular/core` | `HIGH` | `GHSA-rgjc-h3x7-9mwg`, `GHSA-jj27-h5hq-8x99`, `GHSA-hh8m-fm6v-7cvg` | Upgrade para `21.2.27` | **0 CVEs** |
| `@angular/router` | `HIGH` | `GHSA-ff3f-86qr-9cv3`, `GHSA-62vg-58rm-qff7` | Upgrade para `21.2.27` | **0 CVEs** |
| `@angular/forms` | `MODERATE` | Propagação transitiva de `@angular/core`/`common` | Upgrade para `21.2.27` | **0 CVEs** |
| `@angular/platform-browser` | `MODERATE` | Propagação transitiva de `@angular/core`/`common` | Upgrade para `21.2.27` | **0 CVEs** |
| `@angular/animations` | `MODERATE` | Propagação transitiva (`0` usos em `src/`) | **Removido** de `package.json` | **Removido** |
| `@angular/platform-browser-dynamic` | `MODERATE` | Propagação transitiva (`0` usos em `src/`) | **Removido** de `package.json` | **Removido** |

---

## 3. Resumo Separado do Audit de `devDependencies` (Pós-Migração)

A substituição de `@angular-devkit/build-angular@19.2.26` por `@angular/build@21.2.32` e a atualização de `@angular/cli` (`21.2.32`) e `@capacitor/*` (`8.6.3`) eliminaram `54` pacotes vulneráveis de desenvolvimento (incluindo `webpack-dev-server`, `webpack-dev-middleware`, `vite <=6.4.3`, `cross-spawn`, `piscina`, `proxy-addr`, `shell-quote`, `websocket-driver`).

Os **39** pacotes restantes aparecem **exclusivamente em `devDependencies`** (nenhum entra no bundle de produção `dist/apex-gestor/browser` nem na imagem Nginx final):

- **`critical` (`1` pacote):** `tar` (cadeia transitiva de tooling dev/Empacotamento; protegido para builds sem instalação em runtime).
- **`high` (`12` pacotes):** `@angular/cli`, `electron`, `electron-builder`, `app-builder-lib`, `builder-util`, `builder-util-runtime`, `dmg-builder`, `electron-builder-squirrel-windows`, `electron-publish`, `extract-zip`, `pacote`, `sigstore` (cadeia de CLI/Empacotamento Electron/npm).
- **`moderate` (`26` pacotes):** `@angular/build`, `@capacitor/cli`, `@electron/asar`, `@electron/universal`, `@npmcli/package-json`, `@npmcli/run-script`, `@sigstore/*`, `@tufjs/models`, `cacache`, `electron-winstaller`, `glob`, `ignore-walk`, `karma`, `karma-jasmine`, `karma-jasmine-html-reporter`, `make-fetch-happen`, `minimatch`, `node-gyp`, `npm-packlist`, `npm-registry-fetch`, `rimraf`, `temp`, `tuf-js`.
- **`low` (`0` pacotes):** nenhum.

---

## 4. Higiene de Build e Imagem Docker (`Apex_Gestor/Dockerfile`)

- Imagem de build atualizada para `node:22-bookworm-slim@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb` (garante Node `>=22.12` exigido pelo Angular 21).
- Removido `--legacy-peer-deps` do `RUN --mount=type=cache,target=/root/.npm npm ci`: validação local confirmou `npm --prefix Apex_Gestor ci` com resolução estrita de peer dependencies (`EXIT 0`).
- Runtime de produção mantém `nginxinc/nginx-unprivileged:1.27-alpine` servindo apenas os artefatos estáticos compilados em `dist/apex-gestor/browser`.
