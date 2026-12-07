# Relatório de Testes de Carga Reais (`k6 v2.4.0`) — Fase 4.1 (Antes × Depois)

- **Branch:** `integration/reconcile-main-fase-4-1`
- **Scripts:** [`tests/load/k6/pdv-checkout-load.js`](../../../tests/load/k6/pdv-checkout-load.js) (resolução dinâmica de `clienteId`, `condicaoPagamentoId` e `produtoId` no `setup()`), [`finance-reports-load.js`](../../../tests/load/k6/finance-reports-load.js), [`auth-spike.js`](../../../tests/load/k6/auth-spike.js)
- **Ferramenta:** `k6.exe v2.4.0` (`commit/dd9395906d, go1.26.11, windows/amd64`), extraída fora do repositório com SHA-256 validado:
  - `aaa90b3afc336faf90172c7addf45c4f41305f6f188e3d564f79466e80ac68e3`
- **Stack Live Alvo:** Spring Boot (`Apex-Gestordemo 0.0.1-SNAPSHOT`, Java 25, `SPRING_PROFILES_ACTIVE=dev`, `APEX_SEED_HOMOLOGACAO=true`, `DB_POOL_MAX_SIZE=25`, porta `8080`) + MySQL `8.4.9` Win64 (banco temporário isolado `apex_k6_f41_tmp`, descartado ao final)
- **Ordem de Execução:** `1) pdv-checkout-load.js` → `2) finance-reports-load.js` (`-e APEX_K6_COMPETENCIA=2026-12`) → `3) auth-spike.js`

---

## 1. Comparativo ANTES vs DEPOIS (Correção do Deadlock HikariCP × `REQUIRES_NEW`)

| Cenário | Execução | Reqs (req/s) | p50 (med) | p95 | p99 / max | Erros | Thresholds |
|---|---|---|---|---|---|---|---|
| **`pdv-checkout-load.js`** (`10→50→100→0` VUs, 2m) | **ANTES** (baseline) | `1439` (`9.71/s`) | `18.36 ms` | `44301.54 ms` | `60000.31 ms` / `60000.73 ms` | **`5.70%` (`82/1439`)** | **FAIL (exit 99)** |
| **`pdv-checkout-load.js`** (`10→50→100→0` VUs, 2m) | **DEPOIS** (pós-fix) | **`8962` (`74.38/s`)** | **`16.21 ms`** | **`549.77 ms`** | `1691.54 ms` / `2227.10 ms` | **`0.00%` (`0/8962`)** | **exit 99** (`rate<1%` **PASS**, `p95<500ms` excedido em `49.77 ms`) |
| **`finance-reports-load.js`** (`10→30→0` VUs, 1m) | **ANTES** (~1.353 vendas no DB) | `3949` (`65.44/s`) | `45.43 ms` | **`131.93 ms`** | `195.22 ms` / `457.15 ms` | `0.00%` (`0/3949`) | **PASS (exit 0)** |
| **`finance-reports-load.js`** (`10→30→0` VUs, 1m) | **DEPOIS** (~8.958 vendas no DB) | `925` (`15.20/s`) | `664.93 ms` | `1985.42 ms` | `2579.08 ms` / `3347.43 ms` | `0.00%` (`0/925`) | **exit 99** (`rate<1%` **PASS**, `p95<1500ms` excedido com 6,6× mais linhas) |
| **`auth-spike.js`** (`5→30→60` req/s, 35s) | **ANTES** | `1149` (`32.83/s`) | `0.72 ms` | `1.32 ms` | `58.43 ms` / `83.46 ms` | `0` 5xx (`1118` HTTP `429`) | **PASS (exit 0)** |
| **`auth-spike.js`** (`5→30→60` req/s, 35s) | **DEPOIS** | `1150` (`32.81/s`) | `0.74 ms` | `1.80 ms` | `59.41 ms` / `74.57 ms` | `0` 5xx (`1119` HTTP `429`) | **PASS (exit 0)** |

---

## 2. Causa-Raiz Capturada na Execução Baseline (ANTES) e Correção Aplicada

### 2.1 Gargalo Real Detectado no Baseline
- Às `14:08:16` da execução baseline, ao atingir ≥ `25` requisições concorrentes (`DB_POOL_MAX_SIZE=25`), `VendaService.realizarVenda()` (`@Transactional`, `VendaService.java:142`) segurava uma conexão Hikari (`C1`) + lock InnoDB `PESSIMISTIC_WRITE` (`ProdutoRepository.java:16-17`) na linha `produtos(id=2)` e invocava `AuditTrailService.registrarPrivacidade()` (`AuditTrailService.java:74`), anotado com **`@Transactional(propagation = Propagation.REQUIRES_NEW)`**.
- `C1` ficava bloqueada aguardando uma **2ª conexão** no `HikariPool-1` para abrir a transação `REQUIRES_NEW`, enquanto `C2..C25` ocupavam as 24 conexões restantes aguardando o lock InnoDB em `produtos` mantido por `C1`.
- Logs observados: `HikariPool-1 - Connection is not available, request timed out after 30000ms (total=25, active=25, idle=0, waiting=45..69)` → `CannotCreateTransactionException` e `MySQLTransactionRollbackException` (`ErrorCode: 1205, SQLState: 40001 - Lock wait timeout exceeded` após 50s).

### 2.2 Correção Cirúrgica Aplicada
1. **`Apex-Gestordemo/src/main/java/Service/AuditTrailService.java`:**
   - Extraído helper privado `savePrivacyAuditLog(...)` compartilhado.
   - Mantido `@Transactional(propagation = Propagation.REQUIRES_NEW)` em `registrarPrivacidade(...)` exclusivamente para fluxos que exigem persistência mesmo após rollback de rejeições de segurança (`AuthorizationService`, `SegregacaoFuncoesService`, `TenantFeatureGuardService`).
   - Adicionado `@Transactional(propagation = Propagation.REQUIRED) registrarPrivacidadeNaTransacaoAtual(...)` para fluxos transacionais de negócio, reutilizando a transação e a conexão HikariCP ativas.
2. **Fluxos PDV/Caixa/Crédito (`VendaService.java`, `CaixaService.java`, `CreditoClienteService.java`):**
   - Substituídas as chamadas de auditoria de sucesso dentro de `@Transactional` por `registrarPrivacidadeNaTransacaoAtual(...)`, preservando integralmente todos os locks de estoque/concorrência (`PESSIMISTIC_WRITE`).
3. **Regressão & Auditoria:**
   - Adicionados testes em `VendaServiceOperationalTests.java` e `AdmCalcAndComplianceLote1Tests.java`.
   - `node scripts/audit-spring-data-jpa.cjs` → **PASS**.
   - `mvn -f Apex-Gestordemo/pom.xml -B test` → **`226/226 PASS` (`0` falhas, `0` skips)**.

---

## 3. Resultados Detalhados Pós-Correção (DEPOIS) e Telemetria `/actuator/metrics`

### 3.1 Snapshots `/actuator/metrics` (Pós-Correção)

| Momento | `hikaricp.connections.active` | `hikaricp.connections.max` | `jvm.memory.used` | `process.cpu.usage` |
|---|---|---|---|---|
| `baseline` (ANTES / DEPOIS) | `0.0` / `0.0` | `25.0` | `526.0 MB` / `433.2 MB` | `-1.0` |
| `after-pdv` (ANTES / DEPOIS) | `0.0` / `0.0` | `25.0` | `401.0 MB` / *(não impresso após cleanup rápido)* | `-1.0` |
| `after-finance` (ANTES / DEPOIS) | `0.0` / `0.0` | `25.0` | `1,035.8 MB` / `2,357.7 MB` | `-1.0` |
| `after-auth` (ANTES / DEPOIS) | `0.0` / `0.0` | `25.0` | `1,088.5 MB` / `2,443.1 MB` | `-1.0` |

### 3.2 Análise dos Resultados Pós-Correção
1. **`pdv-checkout-load.js`:**
   - **Zero deadlocks, zero timeouts HikariCP e zero falhas HTTP (`0.00%` em `8.962` requisições, `17.920/17.920` checks OK)** — throughput saltou de `9.71 req/s` para **`74.38 req/s` (+666%)** e `p95` caiu **98,76%** (`44.30 s` → `549.77 ms`, com `p50=16.21 ms` e `p90=118.17 ms`).
   - O resíduo de `49.77 ms` acima da meta `p95 < 500 ms` ocorre exclusivamente no patamar de `100 VUs` (`sleep(0.5)`) porque todos os 100 VUs concorrem pelo mesmo `produtoId = 2` protegido por `@Lock(LockModeType.PESSIMISTIC_WRITE)`.
2. **`finance-reports-load.js` (`APEX_K6_COMPETENCIA=2026-12`):**
   - `0.00%` de erros (`925/925` checks OK). O aumento de `p95` de `131.93 ms` (ANTES, 1.353 vendas no DB) para `1.985,42 ms` (DEPOIS, 8.958 vendas no DB) e `jvm.memory.used = 2.36 GB` reflete diretamente a carga de 6,6× mais vendas acumuladas pelo Cenário 1 sobre consultas financeiras em memória/DTOs.
3. **`auth-spike.js`:**
   - **PASS (`3.388/3.388` checks OK)**, `p95 = 1.80 ms` (`< 500 ms`), `1.119` respostas HTTP `429` com `Retry-After` e `application/problem+json`, `0` respostas `5xx`.

---

## 4. Recomendações Evolutivas (Sem Alterar Locks de Segurança em Produção)

1. **Multi-SKU no `pdv-checkout-load.js`:** distribuir os 100 VUs entre os múltiplos produtos seedados (`7890000001001..1003`) ou usar banco dedicado para `finance-reports-load.js` evita contenção artificial de 100 VUs em 1 única linha ou contaminação de volume entre cenários.
2. **Paginação/agregação em banco nos relatórios financeiros:** otimizar consultas de DRE/Fluxo de Caixa/Indicadores (`@Query` agregadas / projeções DTO sem carregar listas completas de vendas no heap) para manter `p95 < 500 ms` e `jvm.memory.used` enxuto mesmo com >10k vendas na competência.

---

## 5. Limpeza Pós-Execução

- Zero processos Java/Node remanescentes nas portas `8080` e `4200`.
- Banco temporário `apex_k6_f41_tmp` removido via `DROP DATABASE IF EXISTS apex_k6_f41_tmp` em MySQL `8.4.9`.
