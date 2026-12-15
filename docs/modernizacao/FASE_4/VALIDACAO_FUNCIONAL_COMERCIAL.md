# Validação Funcional e Comercial — Fase 4

- **Branch:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Escopo:** Fluxo comercial de 17 passos (Orçamentos vs. Rascunhos vs. Vendas), Caixa, Estoque, Conversão de Unidades, Pagamentos/Entregas, PDV Offline e execução ao vivo de Playwright E2E.

---

## 1. Fluxo Varejo Completo (17 Passos): Separação Conceitual e Execução

Na Fase 4 (`25614ed2`, `f6f0eabe`, `ed365800`), foi implementada a separação arquitetural e visual exigida entre três estados distintos no ciclo comercial:

1. **Rascunho Local (PDV):** 1 por terminal/operador em IndexedDB (`LocalStoreService`) / SQLite (`local-db.cjs`), focado em recuperação após queda/reload sem tocar estoque ou financeiro do servidor.
2. **Orçamento Comercial (`/quotes` e "Salvar como Orçamento" no `/pos`):** Múltiplos orçamentos persistidos no servidor com numeração própria, validade, **zero baixa de estoque/financeiro/fiscal**, edição via `PUT /api/v1/comercial/orcamentos/{id}` (permitida em `RASCUNHO`/`ENVIADO`; bloqueada com `409` em `CONVERTIDO`/`CANCELADO`/`EXPIRADO`/`APROVADO`/`RECUSADO`), aprovação/recusa (`POST .../aprovar`, `POST .../recusar`) e alçada de desconto derivada estritamente no servidor (`SELLER_MAX_DESCONTO_PCT=10%`, exigindo `ApexPermission.DISCOUNT_APPROVE` para excedente e ignorando `descontoAutorizadoPct` enviado pelo cliente).
3. **Pré-venda / Venda (`/pos` -> `/cashier` e `POST .../converter-venda`):** Conversão transacional idempotente (`VendaService.realizarVenda` com `orc-{id}` e snapshot congelado de `descricaoItem`, `unidadeMedida`, `valorUnitario`, `codigoItem` e preservação integral do `valorFrete` no `Venda.valorTotal` após correção `ORC-FRETE` em `ed365800`). Na UI, `quote-detail` redireciona para `/cashier?vendaId=...` com trava contra duplo clique.

---

## 2. Correções Operacionais, Offline e Contratos (`ARC-05/06/08`, `FE-02/03/04/08/09`)

| Frente | O Que Foi Corrigido e Validado | Referência / Commit |
|---|---|---|
| **Contrato Fiscal (`FE-02 / ARC-01`)** | `FiscalApiService` + `fiscal.models.ts` alinhados 1:1 com `FiscalController` (`/api/v1/fiscal/notas/emitir`, `/notas`, `/notas/{id}/cancelar`, `/carta-correcao`, `/danfe`, `/escpos`, `/xml`, `/configuracao`, `/certificados`, `/contingencia/outbox`, `/sefaz/status`, `/obrigacoes/*`, `/portal-contador/pacote`). | `5171aa0c` |
| **PDV Offline (`FE-03`, `FE-04`, `local-store`)** | `CatalogCacheService` agora cacheia `clients`, `paymentConditions` e `paymentMethods` junto a `products` por tenant+filial, com fallback `"Consumidor Final"` offline no `/pos`. `addToCart` corrigido para `Math.min(qty, stock)` com aviso; restauração de rascunho fracionado `< 1` preservada; `IndexedDbLocalStoreAdapter.appendHistory` corrigido para usar `autoIncrement` nativo do IndexedDB sem `ConstraintError`. | `f6f0eabe`, `3f6789fd` |
| **Paginação & Estoque (`ARC-06`)** | `CatalogApiService` conectado a `/api/produtos/paginado`, `/api/clientes/paginado` e `/api/fornecedores/paginado`; `listEstoqueMovimentacoes` corrigido para `GET /api/estoque/movimentacoes/produto/{produtoId}` e `GET /api/estoque/movimentacoes/paginado?size=100` (1:1 com `EstoqueMovimentacaoController`, zero 405). | `ed365800` |
| **Cancelamento Seguro & Troco (`ARC-05/08`)** | `VendaService.cancelarVenda(Long id)` sem `empresaId` e `empresaId`/`filialId` nulos agora falham fechados com `TenantContextMissingException`; estorno de dinheiro no cancelamento abate corretamente `valorTroco` sem super-estornar a gaveta (testado com `valorPago` bruto e líquido). | `ed365800` |
| **UoM, Entregas & Métricas (`ARC-03/11`)** | `UnidadeMedidaController` (`/api{/v1}/unidades-medida` e `/api{/v1}/produtos/{produtoId}/conversoes-unidade`); `EntregaPedidoService` valida `vendaId`/`orcamentoId`/`clienteId`/`produtoId` no tenant com filtros `prazoInicio`/`prazoFim`/`rotaCodigo`/`responsavel` e `@EventListener` `EntregaIntegracaoListener` gravando trilha + `Venda_Evento`; `ApexBusinessMetrics` registra `apex_orcamento_convertido_total` e contadores operacionais. | `25614ed2` |
| **Higiene UI (`FE-08/09`, Guards)** | `unsavedChangesGuard` aplicado nas rotas de `/quotes` (e corrigido `inject(DialogService)` antes de `await`); banners de erro com "Tentar novamente" no PDV, Caixa e Histórico; botão morto `settings.page.ts:45` resolvido com roteamento para `/users` aos perfis gestores. | `f6f0eabe`, `3f6789fd` |

---

## 3. Resultados Ao Vivo de Playwright E2E (`Apex_Gestor/e2e/`)

Executado por `@git-steward` (`#136`) contra Spring Boot (`dev`, `APEX_SEED_HOMOLOGACAO=true`, MySQL `8.4.9` schema isolado `apex_e2e_live_tmp`) + `ng serve` + Google Chrome (`PLAYWRIGHT_CHANNEL=chrome`):

- **Execução completa (`24` testes em 9 specs):** **`13 passed`, `8 failed`, `3 did not run`** (`2.2m`):
  - **PASS (13):** `crud-catalog-suppliers-expenses.spec.ts` (1/1), `finance-end-to-end.spec.ts` (2/2 — inclui postura somente leitura `ROLE_AUDITOR`), `frontend-ui-a11y.spec.ts` (10/10 — responsividade, tokens `--apex-*`, foco teclado, WCAG/login).
  - **FAIL/SKIP (11):** `finance-ux-scroll.spec.ts` passou no viewport Desktop (8 rotas) e falhou ao abrir novo contexto Tablet/Dark no `/login` (`API_UNAVAILABLE` via `net::ERR_ABORTED` no navegador para `GET /actuator/health` apesar de backend responder `200 UP`), causando cascata nos specs seguintes no mesmo worker.
- **Execução sem `finance-ux-scroll.spec.ts` (`--grep-invert "UX/UI, Scroll"`, `22` testes):** **`14 passed`, `5 failed`, `3 did not run`** (`2.6m`), isolando os **3 defeitos reais** fora da cascata de navegador:
  1. **`multifilial-isolation.spec.ts`:** Teste 1 (troca de filial e header `X-Filial-Id`) **PASS**; Teste 2 (`bloqueia tentativa forjada de troca para filial não pertencente ao tenant com 403/400`) **FAIL** — `GET /api/produtos` com `X-Filial-Id: 999999` retornou HTTP `200` (backend não lê/valida `X-Filial-Id`).
  2. **`nfe-xml-import.spec.ts`:** **FAIL** — `POST /api/nfs/xml/pre-analisar` retornou HTTP `400` (`Pré-análise da NF-e #101 concluída` não ficou visível).
  3. **`operational-flow.spec.ts`:** Logou com sucesso (`GET /api/produtos` e `/api/clientes` `200`), falhou no timeout de `90s` aguardando `getByRole('button', { name: /Cimento HML 50kg/ })` (linha 52; outros 3 testes do bloco `serial` marcados como não executados `-`).
  4. `pdv-shortcuts-offline.spec.ts` e `returns-and-credit.spec.ts` falharam no `/login` por `net::ERR_ABORTED` em `/actuator/health` logo após o timeout de 90s de `operational-flow.spec.ts`.

---

## 4. Pendências Comerciais Residuais Documentadas (Pós-Fase 4 / Pré-Piloto)

- **`ARC-05/07` residuais não tocados no escopo da Fase 4:** estorno de pagamentos eletrônicos (PIX/Cartão) no `CaixaSessao` durante cancelamento de venda, movimentações de estoque `PERDA`/`AVARIA`, crédito automático no destino em `TRANSFERENCIA` inter-filial, contagem acumulada em `devolucaoIntegral` após devoluções parciais e liquidação financeira de diferença na troca, além da separação de `findLockedBy...` em `ProdutoRepository` (`ARC-08`).
- **UIs ainda não implementadas no Angular:** telas dedicadas para Entregas/Romaneio, Crediário, Comissões, Movimentações de Estoque e CRUD de Unidades de Medida/Conversões pelo lojista (APIs backend já existem).
