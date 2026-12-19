# Upgrade de Segurança Spring Boot (`4.0.0` → `4.0.10`) e Hardening do Actuator

- **Commit:** `3f2d7005` (`fix(security): upgrade Spring Boot to 4.0.10 and harden Actuator`)
- **CVEs tratados:**
  - `CVE-2026-22731` (`HIGH`) — `org.springframework.boot:spring-boot-starter-actuator` `4.0.0` (corrigido em `>= 4.0.4`): bypass de autenticação via `additional-path` mal configurado em Health Groups.
  - `CVE-2026-22733` (`HIGH`) — `org.springframework.boot:spring-boot-starter-actuator` `4.0.0` (corrigido em `>= 4.0.4`): bypass de autenticação nos endpoints Actuator do CloudFoundry.

## 1. Auditoria da Árvore Maven e Versões Efetivamente Resolvidas

Consulta direta ao Maven Central confirmou `4.0.10` como o último patch estável da linha `4.0.x` (sem salto de minor/major, mantendo 100% de compatibilidade do BOM Spring Boot 4.0 e sem exclusões artificiais).

| Artefato | Versão Anterior (`4.0.0`) | Versão Resolvida (`4.0.10`) |
|---|---|---|
| `spring-boot-starter-parent` | `4.0.0` | **`4.0.10`** |
| `spring-boot-starter-actuator` / `spring-boot-actuator` | `4.0.0` | **`4.0.10`** |
| `spring-security-core` / `spring-security-web` | `7.0.x` (4.0.0 BOM) | **`7.0.9`** |
| `tomcat-embed-core` | `11.0.x` (4.0.0 BOM) | **`11.0.27`** |
| `hibernate-core` | `7.1.8.Final` | **`7.2.25.Final`** |
| `flyway-core` | `11.14.1` | **`11.14.1`** |
| `tools.jackson.core:jackson-databind` / `com.fasterxml.jackson.core:jackson-databind` | BOM `4.0.0` | **`3.1.8` / `2.21.8`** |

## 2. Hardening em Camadas (Aplicação + Proxy Reverso)

1. **Propriedades (`application.properties` e `application-prod.properties`):**
   - Adicionado `management.cloudfoundry.enabled=false` (defesa em profundidade contra `CVE-2026-22733`).
   - Adicionado `management.endpoint.health.show-components=when_authorized` em conjunto com `show-details=when_authorized` (impede vazamento de componentes internos `db`/`diskSpace` em probes anônimos).
   - Confirmado zero `management.endpoint.health.group.*.additional-path` e exposição estrita `health,info,metrics,prometheus`.
2. **Spring Security (`SecurityConfig.java`):**
   - Adicionado `.requestMatchers("/cloudfoundryapplication", "/cloudfoundryapplication/**").denyAll()` antes de qualquer regra pública.
   - Mantidos públicos exclusivamente `/actuator/health`, `/actuator/health/liveness` e `/actuator/health/readiness` (sem wildcard `/actuator/health/**`).
   - Mantido `/actuator/**` restrito a `hasAnyRole("SYSADMIN", "ADMIN_MASTER")`.
3. **Borda Nginx (`Apex_Gestor/nginx.conf.template`):**
   - Substituído o prefixo amplo `location /actuator/health/` por matches exatos `location = /actuator/health/liveness` e `location = /actuator/health/readiness`.
   - Adicionado bloqueio explícito `location /cloudfoundryapplication { return 404; }`.
   - Mantido `location /actuator/ { return 404; }` bloqueando `/actuator/metrics`, `/actuator/prometheus`, `/actuator/env`, `/actuator/beans` e qualquer grupo customizado na borda.

## 3. Testes de Segurança Dedicados

Criada a suíte `src/test/java/com/apexgestor/security/ActuatorHardeningSecurityTests.java` (`4/4 PASS`):
- Probes públicos retornam `200 UP` sem expor `components`, `details`, `database` ou `diskSpace`.
- Caminhos alternativos (`/actuator/health/custom`, `/actuator/health/db`, `/actuator/health/liveness/extra`) e endpoints administrativos (`/actuator/metrics`, `/actuator/prometheus`, `/actuator/info`, `/actuator/env`, `/actuator/beans`, `/actuator/mappings`, `/actuator/heapdump`, `/actuator/threaddump`) retornam `401` para anônimos e `403` para `VENDEDOR` e `GERENTE`.
- Todos os caminhos `/cloudfoundryapplication*` retornam `401` (anônimo) e `403` até mesmo para `SYSADMIN`.
- Validação automatizada de propriedades (`application.properties`, `application-prod.properties`) e regras exatas do `nginx.conf.template`.

## 4. Evidência Local

- `ActuatorHardeningSecurityTests`: **`4/4 PASS`**.
- `mvn clean verify` (Spring Boot `4.0.10`): **`234/234 PASS`**, JaCoCo **LINE `80.02%`**, **BRANCH `54.16%`**.
- MySQL `8.4.9` real (`MySql84SchemaAndQueryIT` + `MySql84OperationalConcurrencyIT`): **`6/6 ITs PASS`** (`0` deadlocks).
- `apex-infra.test.mjs`: **`17/17 PASS`**.
- Validação Trivy FS, SBOM e Container Images registrada no run atualizado do GitHub Actions (`CI_CD_PIPELINE_VALIDATION.md`).
