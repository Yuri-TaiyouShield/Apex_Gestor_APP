# Auditoria de Segurança Complementar & LGPD — Fase 4

- **Branch:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Escopo:** Fechamento de `BUG-1..12`, achados `SEC-F4-01..06`, LGPD (`LGPD-GAP` + `LGPD-SCAN`), isolamento multi-tenant / multi-filial, auditorias estáticas e supply chain.

---

## 1. Achados Críticos/Altos de Segurança e LGPD Resolvidos na Fase 4

| ID | Problema Diagnosticado (Onda 0) | Correção Implementada e Verificada | Commit / Evidência |
|---|---|---|---|
| **SEC-F4-01 / ARC-04** | Matchers de `SecurityConfig`, `RateLimitFilter` e `LicenseEnforcementFilter` cobriam apenas `/api/...`, deixando `/api/v1/**` sem RBAC de URL/rate-limit; 5 controllers sem `/api/v1`. | `SecurityConfig.api(...)` expande `/api` + `/api/v1`; `RateLimitFilter` e `LicenseEnforcementFilter` normalizam `/api/v1/` -> `/api/`; `AuthController`, `PerfilController`, `MenuController`, `PrivacyConsentController` e `NotificacaoController` dual-mapeados. | `713b035f`, `SecurityConfigTests`, `#130` PASS |
| **SEC-F4-02** | `login.page.ts` enviava `POST /api/privacy/consents` pré-login sem JWT (`401` silenciado -> `0%` gravado) e exibia TOTP inativo no backend. | Removido pré-login quebrado e campo TOTP ilusório; `login.page.ts` exige aceite e envia `acceptedPrivacyTerms: true` + `consentVersion: '1.0'`; `AuthService.login()` grava consentimento `ACESSO_SISTEMA` atomicamente na mesma transação/fluxo. | `713b035f`, `5171aa0c`, `Onda1Fase4SecurityRegressionTests` |
| **SEC-F4-03** | Webhook PIX bloqueado por JWT (`401`) e licença (`402`); headers `X-SSL-Client-Verify`/`Fingerprint` permitiam bypass de HMAC-SHA256; `PixCobrancaService` não checava tenant de `vendaId`/`clienteId`. | `POST /api{/v1}/pagamentos/pix/webhook` liberado em `SecurityConfig` e `LicenseEnforcementFilter`; `PixWebhookSignatureVerifier` exige HMAC-SHA256 em tempo constante (`MessageDigest.isEqual`) e restringe mTLS a `mtlsTrustedProxy=true` + allowlist; `PixCobrancaService` valida tenant via `txid`/`vendaId`/`clienteId`. | `713b035f`, `#130` PASS |
| **SEC-F4-04** | `ADMIN_MASTER` (papel por tenant) conseguia mutar `Perfil` e `Menu` globais cross-tenant. | Mutações em `PerfilController` e `MenuController` restritas exclusivamente a `ROLE_SYSADMIN` (`@PreAuthorize` + checagem explícita). | `713b035f`, `#130` PASS |
| **SEC-F4-06** | `RateLimitFilter` consumia `InputStream` sem wrapper em bodies `>16KB`. | Adicionado `ReplayPrefixHttpServletRequest` preservando prefixo de leitura em bodies grandes. *(Ressalva arquitetural mantida: rate-limit/denylist em Caffeine é single-node; escala horizontal multi-réplica requer Redis/Valkey).* | `713b035f`, `#130` PASS |
| **LGPD-GAP + LGPD-SCAN** | Sem endpoint de revogação, sem `@Scheduled` de retenção/expurgo e scan inicial de `LgpdRetentionJob` fazia `findAll()` ignorando índice V29. | Implementado `POST /api{/v1}/privacy/consents/{id}/revogar`, `@EnableScheduling` + `LgpdRetentionJob` (respeitando retenção fiscal/contábil) e query derivada `ConsentimentoPrivacidadeRepository.findByStatusAndRevogadoEmBefore("REVOGADO", cutoff)` usando `idx_consentimento_privacidade_revogacao` (`EXPLAIN` validado no MySQL 8.4). | `713b035f`, `1c9bcf73`, `ed365800` |
| **FE-12** | `SecureStorageService` usava `Capacitor.Plugins` legado no Capacitor 8. | Migrado para `registerPlugin<ApexSecureStoragePlugin>('ApexSecureStorage')` fail-closed em plataforma nativa (sem fallback `localStorage`). | `5171aa0c` |

---

## 2. Auditorias Estáticas e Supply Chain

- **`node scripts/audit-no-secrets.cjs`:** **PASS (`exit 0`)** após correção na Onda 4 (`4bccb2e1`) para ignorar apenas pastas locais não rastreadas de tooling (`.agents/{agents,workflows,skills,plugins,rules,scripts}/` e `.ua/`), mantendo varredura completa nos arquivos rastreados no Git e em `.agents/memory/`.
- **`node scripts/audit-spring-data-jpa.cjs`:** **PASS (`exit 0`)** — zero padrões proibidos de query manual.
- **`npm --prefix Apex_Gestor run test:electron`:** **11/11 PASS (`exit 0`)** — valida allowlist de esquema URL, origem exata de navegação, guard de path traversal, integridade por manifesto, recusa de fallback plaintext no `safeStorage` em produção, origem IPC, isolamento `empresaId + filialId` no SQLite, validação de updater HTTPS/SHA-512, gating de assinatura Authenticode e CSP dinâmica para servidor LAN (`BUG-12`).

---

## 3. Achados Abertos de Segurança e Isolamento (Bloqueios / Pré-Piloto)

1. **`SEC-F4-05` — Vulnerabilidades de Produção em `@angular/*` (`CRÍTICO` de CI / `ALTO` de Segurança):**
   - `npm --prefix Apex_Gestor audit --omit=dev` retorna **`EXIT 1`** com **8 vulnerabilidades (4 high, 4 moderate)** em `@angular/{animations,common,compiler,core,forms,platform-browser,platform-browser-dynamic,router} <=19.2.25` (incl. `GHSA-jfgx-762w-99vr` XSRF Token Leakage, `GHSA-58w9-8g37-x9v5` XSS Two-Way Binding, `GHSA-jj27-h5hq-8x99` i18n XSS, `GHSA-hh8m-fm6v-7cvg` Directive Sanitization Bypass, `GHSA-rgjc-h3x7-9mwg` Client Hydration DOM Clobbering, `GHSA-48r7-hpm6-gfxm`, `GHSA-p3vc-36g9-x9gr`, `GHSA-39pv-4j6c-2g6v`, `GHSA-q6f4-qqrg-jv6x`, `GHSA-jhpw-976m-542j`, `GHSA-p297-fm68-3q8c`).
   - Impacto direto no CI: os jobs `web-client` (`npm audit --omit=dev --audit-level=high` em `.github/workflows/main.yml:303`) e `supply-chain-security` (Trivy em `main.yml:242-254`) falharão até upgrade de versão maior (`@angular/*` `20.x`/`22.3.2`) ou atualização de patch se publicado pela equipe Angular.
2. **Isolamento de Header `X-Filial-Id` em `GET /api/produtos` (Descoberto no Playwright E2E Live — `#136`):**
   - O teste `e2e/multifilial-isolation.spec.ts:56-67` (`bloqueia tentativa forjada de troca para filial não pertencente ao tenant com 403/400`) falhou ao vivo contra Spring Boot + MySQL `8.4.9`: `GET /api/produtos` com header forjado `X-Filial-Id: 999999` retornou HTTP **`200`** em vez de `400`/`403`/`404`.
   - Inspeção estática confirma que `X-Filial-Id` não é lido nem validado em `Apex-Gestordemo/src/main` (o contexto de filial é derivado do JWT via `/api/auth/trocar-filial`). Antes do piloto multi-filial, implementar validação/rejeição explícita de `X-Filial-Id` incompatível ou alinhar o contrato de segurança entre header e claim `filialId` do JWT.
3. **Hardening Recomendado Pós-Go-Live Imediato:**
   - Em ambientes multi-instância (load balancer com >=2 réplicas API), migrar `JwtSessionDenylistService` e `RateLimitFilter` de Caffeine in-memory para Redis/Valkey compartilhado, e configurar `server.forward-headers-strategy` com `internal-proxies` restrito à sub-rede do proxy reverso.
