# Relatório de Testes de Carga Reais (`k6 v2.4.0`) — Fase 4.1

- **Branch:** `integration/reconcile-main-fase-4-1`
- **Script Atualizado:** [`tests/load/k6/pdv-checkout-load.js`](../../../tests/load/k6/pdv-checkout-load.js) (resolução dinâmica de `clienteId`, `condicaoPagamentoId` e `produtoId` no `setup()` mantendo overrides por variáveis de ambiente e todos os thresholds intactos)
- **Ferramenta:** `k6.exe v2.4.0` (`commit/dd9395906d, go1.26.11, windows/amd64`), extraída fora do repositório com SHA-256 validado:
  - `aaa90b3afc336faf90172c7addf45c4f41305f6f188e3d564f79466e80ac68e3`
- **Stack Live Alvo:** Spring Boot (`Apex-Gestordemo 0.0.1-SNAPSHOT`, Java 25, `SPRING_PROFILES_ACTIVE=dev`, `APEX_SEED_HOMOLOGACAO=true`, `DB_POOL_MAX_SIZE=25`, porta `8080`) + MySQL `8.4.9` Win64 (banco temporário isolado `apex_k6_f41_tmp`, descartado ao final)
- **Ordem de Execução Respeitada:** `1) pdv-checkout-load.js` → `2) finance-reports-load.js` → `3) auth-spike.js` (executado por último para evitar bloqueio de rate-limit por IP nos `setup()` anteriores)

---

## 1. Resumo Executivo dos 3 Cenários

| Cenário | Alvo / Carga | Reqs (Taxa) | p50 (med) | p90 | p95 | p99 / max | Taxa de Erro | Thresholds |
|---|---|---|---|---|---|---|---|---|
| **1. `pdv-checkout-load.js`** | `POST /api/v1/vendas` (`10→50→100→0` VUs, 2m) | `1439` (`9.71 req/s`) | `18.36 ms` | `30.61 ms` | **`44301.54 ms`** | `60000.31 ms` / `60000.73 ms` | **`5.70%`** (`82/1439`) | **FAIL (exit 99)** — gargalo real detectado |
| **2. `finance-reports-load.js`** | `GET /api/v1/financeiro/{dre,fluxo-caixa,indicadores}` (`APEX_K6_COMPETENCIA=2026-12`, `10→30→0` VUs, 1m) | `3949` (`65.44 req/s`) | `45.43 ms` | `103.06 ms` | **`131.93 ms`** | `195.22 ms` / `457.15 ms` | **`0.00%`** (`0/3949`) | **PASS (exit 0)** (`p95 < 1500 ms`, `rate < 1%`) |
| **3. `auth-spike.js`** | `POST /api/auth/login` (5→30→60 req/s, 35s) | `1149` (`32.83 req/s`) | `0.72 ms` | `1.16 ms` | **`1.32 ms`** | `58.43 ms` / `83.46 ms` | `100%` HTTP 401/429 esperados (`0` 5xx) | **PASS (exit 0)** (`p95 < 500 ms`, `1118` HTTP `429` c/ `Retry-After`) |

> **Nota de transparência (Cenário 1):** As requisições bem-sucedidas (`expected_response:true`, `1357` reqs) responderam em `p50 = 18.10 ms`, `p95 = 30.07 ms`, `p99 = 41.13 ms`. O estouro de `p95 = 44.30 s` e `5.70%` de falhas deve-se a um **gargalo real de contenção/deadlock no backend** sob alta concorrência (detalhado na Seção 3). Nenhum threshold foi afrouxado.

---

## 2. Detalhamento por Cenário e Telemetria `/actuator/metrics`

### 2.1 Snapshots `/actuator/metrics` (Spring Boot)

| Momento | `hikaricp.connections.active` | `hikaricp.connections.max` | `jvm.memory.used` | `process.cpu.usage` |
|---|---|---|---|---|
| `baseline` (pós-startup/seed) | `0.0` | `25.0` | `526,041,040 B` (~501.7 MB) | `-1.0` (indisponível na JVM Windows) |
| `after-pdv` | `0.0` (pico em carga: `25/25` active, `45..69` waiting) | `25.0` | `401,006,200 B` (~382.4 MB pós-GC) | `-1.0` |
| `after-finance` | `0.0` | `25.0` | `1,035,788,168 B` (~987.8 MB) | `-1.0` |
| `after-auth` | `0.0` | `25.0` | `1,088,484,464 B` (~1038.1 MB) | `-1.0` |

### 2.2 Cenário 1 — `tests/load/k6/pdv-checkout-load.js`
- **`setup()` dinâmico:** `clienteId = 1`, `condicaoPagamentoId = 1`, `produtoId = 2` (`Argamassa HML 20kg`), todos os checks de setup `1/1 PASS`.
- **Checks:** `2710 / 2874` (`94.29%`) — `status is 200 or 201`: `1353 PASS / 82 FAIL`; `has sale id`: `1353 PASS / 82 FAIL`.
- **Métricas HTTP:** `http_req_duration` `avg=3183.57 ms`, `min=9.72 ms`, `med=18.36 ms`, `p(90)=30.61 ms`, `p(95)=44301.54 ms`, `p(99)=60000.31 ms`, `max=60000.73 ms`.
- **Métrica Customizada `pdv_checkout_duration`:** `avg=3192.52 ms`, `min=13 ms`, `med=19 ms`, `p(90)=30 ms`, `p(95)=44503.40 ms`, `p(99)=60001 ms`, `max=60001 ms`.
- **Thresholds:**
  - `http_req_duration: p(95)<500` → **FAIL** (`44.30 s`)
  - `http_req_failed: rate<0.01` → **FAIL** (`5.70%`)
  - `pdv_checkout_duration: p(95)<500` → **FAIL** (`44.50 s`)
  - `pdv_checkout_errors: rate<0.01` → **FAIL** (`5.71%`)

### 2.3 Cenário 2 — `tests/load/k6/finance-reports-load.js` (`APEX_K6_COMPETENCIA=2026-12`)
- **Checks:** `3949 / 3949` (`100.00%`): `setup login` (`1/1`), `DRE status 200` (`1316/1316`), `FluxoCaixa status 200` (`1316/1316`), `Indicadores status 200` (`1316/1316`).
- **Métricas HTTP:** `http_req_duration` `avg=60.25 ms`, `min=26.27 ms`, `med=45.43 ms`, `p(90)=103.06 ms`, `p(95)=131.93 ms`, `p(99)=195.22 ms`, `max=457.15 ms`.
- **Thresholds:** `http_req_duration: p(95)<1500` → **PASS** (`131.93 ms`); `http_req_failed: rate<0.01` → **PASS** (`0.00%`).

### 2.4 Cenário 3 — `tests/load/k6/auth-spike.js`
- **Checks:** `3385 / 3385` (`100.00%`): `returns 401 or 429 cleanly (never 5xx)` (`1149/1149`), `429 includes Retry-After header` (`1118/1118`), `429 body is problem+json` (`1118/1118`).
- **Métricas HTTP:** `http_req_duration` `avg=2.35 ms`, `min=0 ms`, `med=0.72 ms`, `p(90)=1.16 ms`, `p(95)=1.32 ms`, `p(99)=58.43 ms`, `max=83.46 ms`.
- **Contadores Rate Limit:** `auth_429_rate_limited = 1118` (`31.94/s`), `auth_429_with_retry_after = 1118` (`31.94/s`).
- **Thresholds:** `http_req_duration: p(95)<500` → **PASS** (`1.32 ms`); `auth_429_rate_limited: count>0` → **PASS**; `auth_429_with_retry_after: count>0` → **PASS**.

---

## 3. Diagnóstico de Causa-Raiz do Gargalo em `POST /api/v1/vendas`

Os logs reais do backend (`HikariPool-1` + `ApiExceptionHandler`) revelaram o mecanismo exato da degradação iniciada às `14:08:16` (quando a rampa superou ~25 requisições concorrentes):

1. **Deadlock Circular HikariCP × InnoDB Row Lock (`AuditTrailService` `REQUIRES_NEW`):**
   - `VendaService.realizarVenda()` (`Apex-Gestordemo/src/main/java/Service/VendaService.java:142`) executa dentro de `@Transactional`, adquire uma conexão Hikari (`C1`) e obtém `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE` via `ProdutoRepository.findByIdProdutoAndEmpresaIdAndFilialId`) sobre a linha do produto (`id=2`).
   - Antes de concluir a transação (`VendaService.java:287`), chama `AuditTrailService.registrarPrivacidade()` (`AuditTrailService.java:74`), que está anotado com **`@Transactional(propagation = Propagation.REQUIRES_NEW)`**.
   - Quando ≥ `25` requisições concorrentes (`DB_POOL_MAX_SIZE=25`) entram em `realizarVenda()`, `C1` mantém o lock InnoDB na tabela `produtos` enquanto solicita uma **2ª conexão Hikari** para o `REQUIRES_NEW`, e `C2..C25` ocupam as 24 conexões restantes aguardando o lock InnoDB de `C1`.
   - Resultado observado nos logs:
     - Em `+30s` (`14:08:46`): `HikariPool-1 - Connection is not available, request timed out after 30000ms (total=25, active=25, idle=0, waiting=45..69)` → `CannotCreateTransactionException`.
     - Em `+50s` (`14:09:06`): MySQL `ErrorCode: 1205, SQLState: 40001 - Lock wait timeout exceeded; try restarting transaction`.
2. **Contenção Pessimista Desnecessária em Pré-Venda (`AGUARDANDO_CAIXA`):**
   - `realizarVenda()` cria a venda com status `AGUARDANDO_CAIXA` (`estoqueMovimentado = false`), **sem baixar estoque** (a baixa real ocorre apenas em `receberNoCaixa()`), mas utiliza o método `findByIdProdutoAndEmpresaIdAndFilialId` com `@Lock(LockModeType.PESSIMISTIC_WRITE)`, serializando todos os VUs que consultam o mesmo SKU.

---

## 4. Recomendações Priorizadas

1. **Curto Prazo (Alta Prioridade — Elimina o Deadlock de Pool):**
   - Criar método `registrarPrivacidadeNaTransacaoAtual` (`Propagation.REQUIRED`) em `AuditTrailService` e utilizá-lo nos fluxos transacionais de sucesso (`VendaService.realizarVenda`, `receberNoCaixa`, etc.), reservando `REQUIRES_NEW` exclusivamente para auditoria de bloqueios de segurança (`403` / rollback intencional) ou executando auditoria pós-commit (`TransactionSynchronization` / evento assíncrono).
2. **Curto Prazo (Alta Prioridade — Remove Serialização no PDV Pré-Venda):**
   - Em `VendaService.realizarVenda()`, utilizar consulta sem `PESSIMISTIC_WRITE` para validar disponibilidade do produto na pré-venda `AGUARDANDO_CAIXA`, mantendo `PESSIMISTIC_WRITE` apenas na efetivação de baixa de estoque (`receberNoCaixa()` e movimentações de estoque).
3. **Médio Prazo (Observabilidade & Pool):**
   - Manter `hikari.maximum-pool-size >= 25` em produção com monitoramento de `hikaricp.connections.pending` e `hikaricp.connections.acquire` via Prometheus/Grafana.

---

## 5. Limpeza Pós-Execução

- Processo Java Spring Boot encerrado em bloco `finally`; confirmado **zero processos escutando** nas portas `8080` e `4200`.
- Banco temporário `apex_k6_f41_tmp` removido via `DROP DATABASE IF EXISTS apex_k6_f41_tmp` em MySQL `8.4.9`.
