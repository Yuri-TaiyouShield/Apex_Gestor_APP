# Suite de Carga e Estresse k6 — Apex Gestor

Scripts k6 para validacao de throughput, latencia P95 e protecao contra flood/rate-limiting nas APIs criticas do backend Spring Boot (`Apex-Gestordemo`).

> **Nota de ambiente:** o binario `k6` nao estava instalado localmente durante a construcao desta suite na Wave-2C, portanto os scripts ainda nao foram executados contra uma instancia em carga real neste workspace. Todos os contratos de endpoint, headers (`Authorization`, `X-Filial-Id`, `Idempotency-Key`) e thresholds foram alinhados aos controllers atuais.

## Pre-requisitos

- `k6` >= 0.50 instalado no PATH (`winget install k6.k6` ou `choco install k6` no Windows, ou binario Linux/macOS oficial).
- Backend `Apex-Gestordemo` em execucao (`http://127.0.0.1:8080` por padrao) com perfil local/homologacao semeado (`v5_dono`, `v5_vendedor`).

## Scripts e Thresholds

| Script | Cenario | Thresholds |
|--------|---------|------------|
| `pdv-checkout-load.js` | Rampa `10 -> 50 -> 100 VUs` em `POST /api/v1/vendas` com `clienteId`, `condicaoPagamentoId`, `acceptedPrivacyTerms: true`, `consentVersion`, `Idempotency-Key` unico por iteracao e `X-Filial-Id` | `p(95) < 500ms`, erro `< 1%` |
| `finance-reports-load.js` | Leituras concorrentes em `/api/v1/financeiro/{dre,fluxo-caixa,indicadores}` com login LGPD valido | `p(95) < 1500ms`, erro `< 1%` |
| `auth-spike.js` | Pico de requisicoes em `POST /api/auth/login` (com `acceptedPrivacyTerms: true`) para validar acionamento do Bucket4j (`429`) com header `Retry-After` e resposta RFC 7807 sem erros `5xx` | `p(95) < 500ms`, `count(429) > 0`, `Retry-After > 0` |

## Comandos de Execucao

```powershell
# 1. Carga no checkout/emissao de venda PDV
k6 run -e APEX_BASE_URL=http://127.0.0.1:8080 -e APEX_K6_USER=v5_dono -e APEX_K6_PASSWORD=Apex@2026 -e APEX_K6_FILIAL_ID=1 -e APEX_K6_CLIENTE_ID=1 -e APEX_K6_CONDICAO_PAGAMENTO_ID=1 -e APEX_K6_PRODUTO_ID=1 tests/load/k6/pdv-checkout-load.js

# 2. Carga concorrente de relatorios gerenciais financeiros
k6 run -e APEX_BASE_URL=http://127.0.0.1:8080 -e APEX_K6_USER=v5_dono -e APEX_K6_PASSWORD=Apex@2026 -e APEX_K6_COMPETENCIA=2026-11 tests/load/k6/finance-reports-load.js

# 3. Teste de pico/rate-limiting em autenticacao (Bucket4j 429 + Retry-After)
k6 run -e APEX_BASE_URL=http://127.0.0.1:8080 -e APEX_K6_USER=v5_vendedor tests/load/k6/auth-spike.js
```
