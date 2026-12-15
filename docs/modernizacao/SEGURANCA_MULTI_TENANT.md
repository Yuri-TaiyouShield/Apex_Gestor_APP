# Seguranca Multi-Tenant, Auth e Hardening — Apex Gestor

## 1. Isolamento Multi-Tenant e Multi-Filial (Fail-Closed)

- `TenantScopeService` e `FilialAccessGuardService` extraem `empresaId` e `filialId` exclusivamente do contexto autenticado (`JwtTokenService` / `UsuarioFilial`), rejeitando contexto ausente com `TenantContextMissingException` (HTTP `403`) — zero fallbacks silenciosos para `1L`.
- Entidades globais (`PerfilController`, `MenuController`) tiveram mutacoes restritas a `ROLE_SYSADMIN` e `ROLE_ADMIN_MASTER` (`@PreAuthorize`, `AuthorizationService`, `SecurityConfig`).
- `LicenseEnforcementFilter` valida vinculacao da chave de licenca ao `empresaId` do JWT (`LICENSE_TENANT_MISMATCH`), `ProdSecurityConfigValidator` impede subida em `prod` com `APEX-DEMO-2026` ou cookies inseguros, e `LicenseResponseSanitizerAdvice` redige metadados de plano em respostas invalidas nao autenticadas.
- Repositorios `VendaRepository`, `DespesaRepository`, `ClienteRepository`, `FornecedorRepository` e serviços associados (`EnderecoService`, `FinanceiroService`, `HomologacaoDataSeeder`) usam metodos escopados por `empresaId` e `filialId`.

## 2. Autenticacao, Sessao, CSRF e Rate Limiting

- **BCrypt incondicional:** `UsuarioService` aplica BCrypt em toda senha nao vazia, removendo o antigo bypass para prefixo `$2a$`.
- **Anti-enumeracao:** `AuthService` executa verificacao BCrypt dummy em tempo constante para usuarios inexistentes/inativos.
- **Revogacao imediata:** `JwtSessionDenylistService` (Caffeine TTL) invalida access tokens imediatamente apos `logout` ou desativacao do usuario; `trocarFilial` revoga o refresh token anterior e preserva `filial_id`.
- **Web Cookie + CSRF:** `AuthCookieService` emite `refreshToken` em cookie `HttpOnly; SameSite=Strict` (com `Secure=true` em `prod` e fallback em body para Electron/Mobile/testes), suportado por `CookieCsrfTokenRepository` e `X-XSRF-TOKEN` em `auth.interceptor.ts`.
- **Bucket4j (`RateLimitFilter`):** limites por IP e por conta em `/api/auth/login`, `/api/auth/refresh`, `/api/licenses/validate` e `/api/privacy/consents`, respondendo HTTP `429 Too Many Requests` + `Retry-After` em RFC 7807.

## 3. Hardening de Clientes, Configuracao e Logs

- **Web/Angular:** `auth.service.ts` nunca grava `accessToken` ou `refreshToken` em `localStorage['apex.authUser']`; `SecureStorageService` nao faz fallback para `localStorage` em Electron/Android; `auth.interceptor.ts` anexa credenciais somente quando `apiConfig.isApiRequest()` e verdadeiro.
- **Electron (`electron/security.cjs`):** validacao canonica de `origin`, allowlist `https:`/`http:`, bloqueio de traversal com `path.relative`, manifesto SHA-256 e `safeStorage` fail-closed em builds empacotados.
- **Android:** `allowBackup="false"`, `usesCleartextTraffic="false"`, `network_security_config.xml` separado para debug/release, ProGuard com `minifyEnabled true` e `ApexSecureStoragePlugin.java` (Android Keystore AES-256-GCM).
- **Producao & Logs:** `application-prod.properties` com `sslMode=VERIFY_IDENTITY&allowPublicKeyRetrieval=false` e CORS sem `localhost`; `logback-spring.xml` mascara Bearer/JWT/senhas/CPF/CNPJ em JSON (`LogstashEncoder`).
