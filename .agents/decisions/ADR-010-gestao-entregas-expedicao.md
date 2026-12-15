# ADR-010: Arquitetura do Modulo de Gestao de Entregas, Expedicao, Custodia Logistica e Retiradas

- **Status:** Aceito (Lote 1 — Fundacao Logistica)
- **Data:** 2026-12-07
- **Relacionamentos:** `ADR-002` (RBAC e Licenciamento), `ADR-005` (Isolamento Multi-Filial), `ADR-007` (Dual-Mapping `/api/v1` e Repositorios Analiticos), `ADR-008` (Idempotencia), `ADR-009` (`Orcamento != Venda` preservando frete)

---

## 1. Contexto e Problema

O nucleo comercial atual (`VendaService`, `OrcamentoComercialService`, `V27` `EntregaPedidoService`) apresentava cinco lacunas criticas para operacoes de varejo de construcao (MatCon) e distribuicao:

1. **Risco de dupla baixa de estoque:** `VendaService.receberNoCaixa()` ja executa a baixa fisica definitiva em `produtos.quantidade_estoque` (`estoque_movimentado = true`), enquanto `V27` (`EntregaPedidoService`) mantinha uma flag oca `estoque_reservado_baixado` sem movimentacao real nem ledger logistico.
2. **Reserva pre-caixa inerte:** `produtos.quantidade_reservada` existia no schema sem ser incrementada em vendas pre-caixa (`AGUARDANDO_CAIXA`), permitindo sobrevenda concorrente antes do pagamento ou do agendamento.
3. **Ausencia de 3 modalidades e splits por item:** `produto_venda` e `venda` nao possuiam `valor_frete`, `tipo_entrega`, `endereco_entrega_id` nem quantidades divididas entre retirada imediata, retirada na expedicao e entrega em domicilio. Ademais, `OrcamentoComercialService` embutia `valor_frete` em `venda.valor_total` sem campo proprio na `Venda`, distorcendo `fatorLiquidoVenda` em devolucoes parciais.
4. **Acoplamento `1:0..1` e defeitos em `V27`:** `EntregaPedidoService` possuía N+1 em `listar()`, ausencia de `@Lock(PESSIMISTIC_WRITE)` e `Idempotency-Key` em despacho/confirmacao/cancelamento, sobrescrita de entregas parciais e ausencia de validacao de teto contra o saldo vendido.
5. **Catalogo sem cubagem/peso/regras logisticas:** `produtos` nao possuía peso bruto/liquido, volume (`m3`), dimensoes (`cm`), fragilidade, restricao de area de venda, lote/serie/validade, nem existia controle de janelas/capacidade diaria e cadastros de frota/rotas.

---

## 2. Decisoes Arquiteturais

### 2.1 Politica Unica de Estoque Sem Dupla Baixa (SSOT + Custodia Logistica)

- **Venda Pre-Caixa (`estoque_movimentado = false`):**
  - Quando a venda possui agendamento futuro vinculado ou solicitacao explicita de reserva (`reservarEstoque = true` ou parametro `logistica_parametro_filial.reservar_pre_caixa`), `VendaService` adquire lock pessimista (`findLockedBy...`) **ordenado por `produtoId`** (prevencao de deadlock AB-BA) e incrementa `produtos.quantidade_reservada`.
  - O saldo vendavel e definido estritamente por:
    $$\text{saldoVendavel} = \text{quantidadeEstoque} - \text{quantidadeReservada}$$
  - Ao liquidar em `VendaService.receberNoCaixa()`:
    1. A reserva pre-caixa pendente da venda (`RESERVA_PRE_CAIXA` nao liberada) e liberada atomicamente em `produtos.quantidade_reservada` (registrando `LIBERACAO_RESERVA_PRE_CAIXA` no ledger `logistica_custodia_movimento`).
    2. A baixa fisica definitiva em `produtos.quantidade_estoque` ocorre **uma unica vez** em `receberNoCaixa()` (`estoque_movimentado = true`).
  - Ao cancelar venda pre-caixa (`cancelarVenda()`), qualquer reserva pendente e liberada atomicamente em `produtos.quantidade_reservada`.

- **Venda Paga no Caixa (`estoque_movimentado = true`):**
  - O estoque vendido entra em **custodia logistica** (`logistica_custodia_movimento` com `UNIQUE(empresa_id, idempotency_key)`).
  - Nenhuma operacao logistica (agendamento, separacao, conferencia, manifesto, despacho ou entrega) executa nova baixa em `produtos.quantidade_estoque`.
  - Cancelamentos ou retornos pos-caixa reconciliam o ledger de custodia (`ESTORNO_CANCELAMENTO` / `RETORNO_CUSTODIA`) sem duplicar devolucao fisica.

### 2.2 As 3 Modalidades de Atendimento e Pedidos Hibridos (Split por Item)

Cada `ProdutoVenda` e cada item de agendamento suportam classificacao e divisao entre 3 modalidades:

1. **`RETIRADA_IMEDIATA`** (balcao / area de venda):
   - Cliente retira imediatamente apos o pagamento no caixa.
   - `receberNoCaixa()` registra automaticamente movimento de custodia `ENTREGUE_NO_ATO` (`status_custodia = ENTREGUE`).
2. **`RETIRADA_EXPEDICAO`** (doca / deposito / itens pesados ou volumosos):
   - Quando um item `exige_expedicao = true` ou `!disponivel_area_venda` ou excede os limites de peso/volume da filial (`logistica_parametro_filial`), a classificacao orienta para `RETIRADA_EXPEDICAO` ou `ENTREGA_DOMICILIO`.
   - `receberNoCaixa()` gera entrada expressa em custodia/agendamento com `status_custodia = PRONTO_RETIRADA` e `codigo_retirada` unico para retirada na expedicao.
3. **`ENTREGA_DOMICILIO`** (entrega agendada / roteirizada):
   - Vinculada a endereco de entrega, regiao/rota, data e janela de atendimento (`logistica_janela_atendimento`), consumindo slot em `logistica_capacidade_dia` sob lock pessimista (`PESSIMISTIC_WRITE`) e validando `logistica_bloqueio_calendario`.
   - Pedidos hibridos (ex.: split `40% RETIRADA_IMEDIATA / 30% RETIRADA_EXPEDICAO / 30% ENTREGA_DOMICILIO` por item) sao suportados garantindo que a soma das modalidades nunca exceda a quantidade vendida nem o saldo vendavel/disponivel.

### 2.3 Maquinas de Estado Estritamente Desacopladas

Fica proibido concentrar o ciclo logistico em um unico `status` da tabela `venda`. Os ciclos sao independentes:

- **Comercial (`VendaStatus`):** `RASCUNHO` -> `AGUARDANDO_CAIXA` -> `EM_PAGAMENTO` -> `PAGA` -> `FINALIZADA` / `CANCELADA` / `DEVOLVIDA` / `TROCA_*`.
- **Agendamento (`AgendamentoStatus`):** `AGENDADO` -> `REAGENDADO` -> `EM_SEPARACAO` -> `PRONTO_RETIRADA` -> `EM_ROTA` -> `CONCLUIDO` / `CANCELADO`.
- **Custodia (`CustodiaStatus`):** `RESERVADO` -> `EM_CUSTODIA` -> `PRONTO_RETIRADA` -> `EM_ROTA` -> `ENTREGUE` / `ESTORNADO`.
- **Separacao (`SeparacaoStatus`) & Conferencia (`ConferenciaStatus`):** `AGUARDANDO` -> `EM_SEPARACAO` -> `SEPARADO` / `DIVERGENCIA` -> `CONFERIDO` (`V32` — execucao detalhada nos Lotes 2+).

### 2.4 Frete em Venda e Orcamento (`ADR-009`)

- `venda` passa a persistir `valor_frete`, `tipo_entrega` e `endereco_entrega_id`.
- `OrcamentoComercialService.converterParaVenda()` propaga `orcamento.valor_frete` para `venda.valor_frete`.
- `VendaService.realizarVenda()` soma `valor_frete` em `venda.valor_total` (`valorLiquidoMercadoria + valorFrete`).
- `VendaService.registrarDevolucao()` calcula `fatorLiquidoVenda` sobre `(venda.valorTotal - venda.valorFrete) / somaLiquidaItens`, evitando que o frete distorca o valor unitario reembolsado em devolucoes parciais.

### 2.5 Evolucao Retrocompativel de `V27` (`/api[/v1]/comercial/entregas`)

- Mantemos os endpoints `/api/v1/comercial/entregas` e `/api/comercial/entregas` e o modelo `EntregaPedido` (`V27`) totalmente funcionais para consumidores legados.
- Corrigimos em `EntregaPedidoService`:
  - **Eliminacao de N+1** em `listar()` via busca em lote (`findByEntregaIdInAndEmpresaIdAndFilialId...`) agrupada por `entregaId`.
  - **Lock pessimista** (`findLockedByIdEntregaPedidoAndEmpresaIdAndFilialId`) em `despacharRota`, `registrarOcorrencia`, `confirmarEntrega` e `cancelarEntrega`.
  - **Validacao de teto de quantidades:** a soma das quantidades nas entregas nao-canceladas de uma mesma `venda` nao pode ultrapassar a quantidade vendida por produto nem o total da venda.
  - **Suporte real a entregas parciais:** `ConfirmarEntregaRequest` aceita lista opcional de `itensEntregues` (`entregaItemId`/`produtoId`, `quantidadeEntregue`), preservando comportamento integral quando omitido para retrocompatibilidade.
  - **Idempotencia:** suporte a `Idempotency-Key` tambem em `despacharRota`, `confirmarEntrega` e `cancelarEntrega`.

### 2.6 Seguranca, Governanca e Qualidade

- **Licenciamento (`ADR-002`):** `ApexFeature.LOGISTICS_DELIVERY` habilitado por padrao nos planos `GROWTH` e `PREMIUM` e verificado via `TenantFeatureGuardService.requireFeature(...)`.
- **RBAC Granular:** `ROLE_MOTORISTA`, `ROLE_SEPARADOR` e `ROLE_CONFERENTE` + 20 permissoes granulares em `ApexPermission` mapeadas em `AuthorizationService`.
- **Anti-IDOR & Multi-Filial (`ADR-005`):** Toda tabela logistica possui `empresa_id` e `filial_id`; todo controller resolve escopo via `ComercialTenantSupport.requireScope(request)`.
- **Auditoria Spring Data JPA (`scripts/audit-spring-data-jpa.cjs`):** Repositorios transacionais usam exclusivamente derived methods (`findLockedBy...` com `@Lock(PESSIMISTIC_WRITE)` separado de `findBy...`) e `JpaSpecificationExecutor`.

---

## 3. Consequencias

- **Positivas:** Zero risco de dupla baixa de estoque; suporte nativo a pedidos hibridos (3 modalidades) e capacidade por janela/regiao sem overselling sob concorrencia; retrocompatibilidade integral com PDV, Orcamentos, Caixa e API V27.
- **Cuidados:** Toda evolucao em `Venda`, `ProdutoVenda` e `Produtos` exige atualizacao sincronizada das tabelas `*_aud` (Hibernate Envers) e paridade estrita entre migrations H2 (`db/migration/`) e MySQL 8.4 (`db/migration-mysql/`).
