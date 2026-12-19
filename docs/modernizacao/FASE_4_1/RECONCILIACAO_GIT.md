# Reconciliação Git Controlada e Resolução Semântica dos 15 Conflitos — Fase 4.1 (Onda 1)

- **Branch de Integração:** `integration/reconcile-main-fase-4-1`
- **Commit #1 (`DIAGNOSTICO_INICIAL.md`):** `dcf4ef10f5ce936f7827bfc7cd16c4bcce22ec54` (`docs(fase-4-1): registrar diagnostico inicial e plano de reconciliacao`)
- **Commit #2 (Merge Semântico de `main`):** `bf5090a7f65d5b0b270e6ab543e4ed1451ac8858` (`merge(git): reconciliar main em integration/reconcile-main-fase-4-1 com resolucao semantica`)
- **Status Pós-Merge vs. `main` (`git merge-tree --write-tree main HEAD`):** **`EXIT 0` (`0` conflitos)** | `git rev-list --left-right --count main...HEAD` = **`0 | 85`**

---

## 1. Topologia Git e Preservação de Branches

| Referência Git | Commit Hash | Papel e Estado |
|---|---|---|
| `backup/modernizacao-fase4-pre-reconcile` | `1a87f91b` (`1a87f91be930f8be90150d428376ff49a5c296c0`) | Backup imutável pré-reconciliação — **intocado** |
| `feat/modernizacao-integral-apex-gestor` | `1a87f91b` | Branch consolidada da Fase 4 — **intocada** |
| `main` (local) | `a78e8f7d` (`a78e8f7d2e1b692d5a8c7b5ddc588b6121f1d05d`) | Branch base local (`ahead 4, behind 4` vs `origin/main`) — **intocada** |
| `origin/main` (remoto) | `00036415` (`00036415325f3777378d56d239959dbaf53cfade`) | Já era ancestral de `HEAD` (`0 | 79` antes mesmo do merge) — **intocada** |
| `integration/reconcile-main-fase-4-1` | Commit #3 (`HEAD`) | Branch isolada contendo `DIAGNOSTICO_INICIAL.md`, o merge semântico `bf5090a7` e este documento |

---

## 2. Os 4 Commits Locais de `main` Preservados na Ancestralidade

Todos os 4 commits locais de `main` além do `merge-base` (`39ba7094`) foram incorporados ao grafo de ancestralidade da branch `integration/reconcile-main-fase-4-1` pelo merge `bf5090a7` sem reintroduzir regressões inseguras:

1. `592baccc` — `feat: adiciona hardening enterprise e auditoria automatizada`
2. `ea0e3aa1` — `fix: declara BOM do Spring AI no backend`
3. `df05db6a` — `fix: estabiliza dependencias e imports enterprise`
4. `a78e8f7d` — `feat: adiciona deploy publico web e blueprint api`

---

## 3. Tabela Completa dos 15 Conflitos e Resoluções Semânticas

| # | Arquivo em Conflito | Causa do Conflito (`main` vs `HEAD`) | Decisão Semântica Aplicada | Justificativa de Segurança e Arquitetura |
|---|---|---|---|---|
| 1 | `.github/workflows/main.yml` | `main` adicionou `pages-web-client` com `git push --force`; `HEAD` evoluiu com pipeline completo Fase 3/4 + `pages-web-client` endurecido. | **Manter `HEAD`** | Preserva deploy `gh-pages` (`/branches/`, `--force-with-lease`, `permissions: {}`, actions por SHA) sem `git push --force` nem perda dos gates de segurança e testes. |
| 2 | `.gitignore` | `main` reescreveu padrões iniciais de Maven/Node/Android/logs; `HEAD` adicionou `+34/-2` padrões críticos. | **Manter `HEAD`** | Superconjunto estrito: cobre 100% de `main` e protege dumps SQL, `*.pem`/`*.p12`/`*.pfx`/`*.jks`, `.env.*`, `playwright-report/`, `.electron-package/` e `assets/public/`. |
| 3 | `Apex-Gestordemo/Dockerfile` | `main` usou Temurin 25 sem pinagem SHA com `apt-get install curl`; `HEAD` endureceu multi-stage. | **Manter `HEAD`** | Mantém base Temurin 25 Jammy pinada por SHA-256, `USER 10001:10001`, `HealthProbe` Java puro (sem `curl`), tuning de RAM e `HEALTHCHECK` isolado (`INF-02-DF`). |
| 4 | `Apex-Gestordemo/pom.xml` | `main` incluiu `spring-ai-bom` 1.0.2, `starter-mail` e Java 21; `HEAD` evoluiu para Java 25 / Boot 4.0.0. | **Manter `HEAD`** | Já contém `spring-ai-bom` `1.0.2`, `spring-boot-starter-mail`, `actuator`, `validation` e adiciona OTel, Bucket4j, Caffeine, OpenPDF e JaCoCo `0.78/0.52`. |
| 5 | `Apex-Gestordemo/.../SecurityConfig.java` | `main` trazia rascunho antigo de RBAC/CORS com `require-auth:false`. | **Manter `HEAD`** | Preserva JWT + HttpOnly refresh cookie + CSRF, `require-auth=true` fail-closed, paridade `/api`+`/api/v1`, webhook PIX HMAC/mTLS e RBAC/SoD granular. |
| 6 | `Apex-Gestordemo/.../web/ApiExceptionHandler.java` | `main` (`add/add`) tinha handler inicial de 83 linhas mapeando `RuntimeException` genérica para `400`. | **Manter `HEAD`** | Handler RFC 7807 completo (`251L+`) com mascaramento PII/JDBC, `traceId` e exceções tipadas de domínio/SoD/licença sem engolir `RuntimeException`. |
| 7 | `Apex-Gestordemo/.../web/RequestTraceFilter.java` | `main` (`add/add`) introduziu filtro inicial de 58 linhas de `X-Trace-Id`. | **Manter `HEAD`** | Superconjunto com sanitização contra log-injection, validação regex de traceId, MDC tenant/filial/usuário e limpeza garantida de MDC. |
| 8 | `Apex-Gestordemo/src/main/resources/application.properties` | `main` definiu `PORT`, `DB_USERNAME:root`, `ddl-auto:update` e `require-auth:false`. | **Manter `HEAD`** | Mantém `${SERVER_PORT:${PORT:8080}}` (compatível com Railway/Render `PORT`), eliminando `root`, `update` e `require-auth=false` em favor de `apex_app`, `validate` e `true`. |
| 9 | `Apex-Gestordemo/.../SecurityConfigTests.java` | `main` (`add/add`) continha apenas 1 teste de `passwordEncoder` para construtor legado. | **Manter `HEAD`** | Preserva o teste de `BCryptPasswordEncoder` atualizado para `new SecurityConfig(null)` e adiciona verificações de `@EnableMethodSecurity` e CORS prod. |
| 10 | `docker-compose.yml` | `modify/delete`: `main` ajustou arquivo legado de 45 linhas; `HEAD` substituiu pela arquitetura modular. | **Remover (`git rm -f docker-compose.yml`)** | Elimina arquivo legado evitando deriva de configuração frente a `compose.yaml` + `compose.{dev,prod,test,observability}.yaml`. |
| 11 | `docs/DEPLOY_PROFESSORA.md` | `main` (`add/add`) instruía `JPA_DDL_AUTO=update` e `APEX_SECURITY_REQUIRE_AUTH=false`. | **Manter `HEAD`** | Preserva todos os links públicos e passo a passo de demo/staging com variáveis seguras (`prod`, `validate`, `APEX_SECURITY_REQUIRE_AUTH=true`, `APEX_JWT_SECRET`). |
| 12 | `railway.toml` | `main` (`add/add`) usava `update`, `require-auth=false` e URL hardcoded. | **Manter `HEAD`** | Preserva blueprint Dockerfile Railway com `prod`, `validate`, `APEX_SECURITY_REQUIRE_AUTH=true`, tuning JVM e segredos via env. |
| 13 | `render.yaml` | `main` (`add/add`) definia `plan: free`, `default`, `update`, `require-auth=false`. | **Manter `HEAD`** | Preserva blueprint Render com `plan: starter`, `prod`, `validate`, `true` e `sync: false` para JWT/pepper/CORS/DB. |
| 14 | `tools/audit/apex-enterprise-audit.ps1` | `main` (`add/add`) tinha auditoria PS1 inicial de 89 linhas. | **Manter `HEAD`** | Superconjunto com paridade Flyway H2/MySQL, detecção de versões duplicadas e cobertura recursiva `@Entity` em `com.apexgestor` e `Model`. |
| 15 | `tools/audit/check-spring-data-repositories.ps1` | `main` (`add/add`) proibia qualquer `@Query` em script PS1 isolado. | **Manter `HEAD`** | Delega ao `scripts/audit-spring-data-jpa.cjs` canônico, compatível com os repositórios analíticos read-only permitidos na Fase 3/4. |

---

## 4. Evidências de Validação Pós-Resolução (Antes do Commit `bf5090a7`)

- **Higiene Git & Marcadores de Conflito:** `git diff --check` limpo; busca `git grep -nE "^(<<<<<<<|=======|>>>>>>>)" -- .` = **0 ocorrências**; `Test-Path docker-compose.yml` = `False`; scan explícito de regressões (`APEX_SECURITY_REQUIRE_AUTH=false`, `JPA_DDL_AUTO=update`, `DB_USERNAME:root`, `plan: free`, `git push --force`) = **0 ocorrências**.
- **Auditoria de Segredos (`node scripts/audit-no-secrets.cjs`):** **PASS** (`exit 0`).
- **Auditoria Spring Data JPA (`node scripts/audit-spring-data-jpa.cjs`):** **PASS** (`exit 0`).
- **Infra Node (`node --test scripts/infra/apex-infra.test.mjs`):** **17/17 PASS** (`0` falhas, `0` skips, `1490.11ms`).
- **Backend Compilação (`mvn -f Apex-Gestordemo/pom.xml -B test-compile`):** **BUILD SUCCESS** (`753` arquivos main + `69` arquivos de teste compilados com Java 25 em `36.829 s`).
- **Frontend Lint (`npm --prefix Apex_Gestor run lint -- --quiet`):** **PASS** (`exit 0`, `0` erros).
