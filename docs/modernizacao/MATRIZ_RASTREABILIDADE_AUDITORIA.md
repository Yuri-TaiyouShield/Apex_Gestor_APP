# Matriz de Rastreabilidade — Auditoria -> Codigo -> Testes

| ID / Tema | Origem (Auditoria 03/12) | Implementacao / Commit | Evidencia de Teste Automatizado |
|---|---|---|---|
| `SEC-01` | Fallback `1L` e overloads sem `empresaId` | `ClienteService`, `FornecedorService`, `UsuarioService`, `EnderecoService` (`bbe83178`) | `MultiTenantIdorSecurityTests` (`204/204` Maven PASS) |
| `SEC-02` | `Perfil`/`Menu` mutaveis por `ROLE_DONO` | `PerfilController`, `MenuController`, `SecurityConfig` (`bbe83178`) | `MultiTenantIdorSecurityTests` (403 validado) |
| `SEC-03` | Sem rate limit / `$2a$` bypass / JWT pos-logout | `RateLimitFilter`, `UsuarioService`, `JwtSessionDenylistService`, `AuthCookieService` (`bbe83178`) | `AuthAndRbacSecurityTests` (6 testes PASS, 429 + Retry-After) |
| `SEC-04` | Electron RCE/traversal & Android cleartext/backup | `electron/security.cjs`, `ApexSecureStoragePlugin.java`, `AndroidManifest.xml` (`3c6e4120`) | `Apex_Gestor/scripts/electron-security.test.mjs` (`10/10` PASS) |
| `SEC-05` | CSV formula injection & tenant checks em Financeiro | `CsvSanitizer` em DRE/Orcamento, checks em Orcamento/Forecast/FluxoCaixa (`6095caec`) | `TenantCacheAndSecurityFixTests` (PASS) |
| `DB-01` | Paridade H2/MySQL, `@Data`, FKs, 21+ indices, `V23..V24` | `V23..V24` + 66 `Model/*.java` (`727c1a18`) | `FlywayRuntimeTests` + `MySql84SchemaAndQueryIT` (MySQL `8.4.9` `V2..V28` + `EXPLAIN`) |
| `DB-02` | Estoque fracionado (`DECIMAL(15,4)`) & conversao UoM | `V25`, `UnidadeMedida`, `UnidadeMedidaConversaoService`, `PdvSyncService` (`727c1a18`, `7f19086b`, `c09a2471`) | `EstoqueFracionadoConversaoUnidadesTests` + `ConcurrencyStressTests` |
| `DB-03` | Contencao `SERIALIZABLE` em `CaixaService` / deadlocks | `READ_COMMITTED` + `PESSIMISTIC_WRITE` + ordenacao por `produtoId` (`727c1a18`) | `ConcurrencyStressTests` (10 threads Caixa, AB-BA venda, 8 threads idempotencia) |
| `ARCH-01` | 7 God Services + `0` paginacao + `/api/v1` + DI + cache | `com.apexgestor.financeiro.*`, 34 controllers, 11 `/paginado`, `@Cacheable` (`6095caec`) | `AnalyticalSqlEquivalenceTests`, `ApiV1PaginationAndProblemDetailTests`, `OpenApiContractTests` |
| `FISC-01` | Emissao NF-e 55/NFC-e 65, cofre A1, DANFE, SPED, RTC | `V26` + `com.apexgestor.fiscal.*` (`962d7d2c`, `7f19086b`) | `ChaveAcessoAndXmlBuilderTests`, `CertificadoVaultAndXmlDsigTests`, `EmissaoFiscalAndDanfeTests`, `SpedSintegraValidatorTests` |
| `PAY-01` | PIX, TEF, Boleto/CNAB, Crediario, Comissoes, Orcamentos, Entregas | `V27` + `com.apexgestor.{pagamentos,comercial}.*` (`8200fe85`) | `PagamentosComercialFlywayV27Tests`, `Pix/Tef/Boleto/Crediario/Comissao/OrcamentoEntregaIntegrationTests` |
| `PDV-01` | PDV Offline-First, SQLite/IndexedDB, atalhos, hardware | `V28`, `com.apexgestor.pdvsync.*`, `core/{offline,pdv,hardware}/*` (`f39ca3fc`, `c09a2471`) | `PdvOfflineSyncTests` + Karma specs `378/378` PASS |
| `SRE-01` | TLS Caddy, MySQL PITR, OTel/Grafana, backup AES-256-GCM, CI | `infra/*`, `scripts/*-mysql.*`, `.github/workflows/*` (`0b503b89`) | `scripts/infra/apex-infra.test.mjs` (`15/15` PASS) |
