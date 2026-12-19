# Encerramento Funcional — Fase 4.1 (Onda 4: `DANFE-QR` e `ARC-07`)

- **Branch de Trabalho:** `swarm-f41-onda4-backend-cb526c85`
- **Escopo:** Backend `Apex-Gestordemo/` (entrega exclusiva das pendências funcionais `F41-FISC-01` / `DANFE-QR` e `F41-EST-01` / `ARC-07`)

---

## 1. Entregável 1 — `DANFE-QR` (QR Code Real ISO/IEC 18004 no DANFE NFC-e)

### 1.1 Mudanças Implementadas
- **`Apex-Gestordemo/pom.xml`:** Adicionadas dependências `com.google.zxing:core:3.5.3` e `com.google.zxing:javase:3.5.3` (licença Apache-2.0).
- **`Apex-Gestordemo/src/main/java/com/apexgestor/fiscal/danfe/DanfeRenderer.java`:**
  - Removido o gerador sintético baseado em hash SHA-256 (`desenharMatrizQrVisual`, `isFinderZone`, `isFinderPixel`, `inFinderSquare`, `isDataModuleBlack`, `sha256`).
  - Adicionado `gerarQrCodePng(String qrUrl, int pixelSize)` usando `QRCodeWriter`, `BarcodeFormat.QR_CODE`, `ErrorCorrectionLevel.M`, `EncodeHintType.CHARACTER_SET = UTF-8`, `EncodeHintType.MARGIN = 4`, renderizado em PNG monocromático nítido (`MatrixToImageConfig(0xFF000000, 0xFFFFFFFF)`).
  - Embutida a imagem PNG via OpenPDF `Image.getInstance(qrPngBytes)` em `criarBlocoVisualQrCode`:
    - **80mm (`widthPt = 226f`):** tabela 2 colunas `{1.35f, 1.65f}`, `qrSizePt = 84f`, `pixelSize = 340`.
    - **58mm (`widthPt = 164f`):** tabela empilhada 1 coluna, `qrSizePt = 76f`, `pixelSize = 280`.
  - Atualizado `calcularAlturaTermicaPt` para reservar altura dinâmica adequada (`115f` em 80mm e `145f` em 58mm + linhas da URL) sem recorte.

### 1.2 Evidência de Decodificação Round-Trip
- **`Apex-Gestordemo/src/test/java/com/apexgestor/fiscal/DanfeQrCodeRealTests.java` (`2/2` PASS):**
  - Gera PDFs DANFE NFC-e reais em **80mm** e **58mm** para URLs NFC-e **v2.00** e **v3.00**.
  - Extrai o `PDImageXObject` embutido do PDF com Apache PDFBox `3.0.3` (`Loader.loadPDF`) e também renderiza a página inteira via `PDFRenderer` a `260 DPI`.
  - Valida quiet zone branca nas 4 bordas e decodifica com ZXing `MultiFormatReader`, comprovando `BarcodeFormat.QR_CODE` e igualdade exata com `nota.getQrcodeUrl()`.
- Regressões fiscais mantidas verdes (`CommercialDocumentsPdfTests` e `EmissaoFiscalAndDanfeTests`).

---

## 2. Entregável 2 — `ARC-07` (`PERDA`, `AVARIA`, `TRANSFERENCIA` Atômica + `ESTORNO` + `V30`)

### 2.1 Banco de Dados (`Flyway V30`)
- Criadas com paridade completa:
  - H2: `Apex-Gestordemo/src/main/resources/db/migration/V30__estoque_perda_avaria_transferencia_estorno.sql`
  - MySQL 8.4+: `Apex-Gestordemo/src/main/resources/db/migration-mysql/V30__estoque_perda_avaria_transferencia_estorno.sql` (guards idempotentes em `information_schema.COLUMNS`, `STATISTICS` e `TABLE_CONSTRAINTS`).
- Colunas adicionadas em `estoque_movimentacao`:
  - `filial_destino_id BIGINT NULL`
  - `produto_destino_id BIGINT NULL`
  - `movimentacao_relacionada_id BIGINT NULL`
  - `estornada BOOLEAN NOT NULL DEFAULT FALSE`
  - `estornada_em DATETIME NULL`
  - `estornada_por_usuario_id BIGINT NULL`
- Índices e FKs:
  - `idx_estoque_mov_relacionada (movimentacao_relacionada_id)`
  - `idx_estoque_mov_filial_destino (filial_destino_id, empresa_id, criado_em)` (coluna líder `filial_destino_id` para não competir com `idx_estoque_movimentacao_tenant_data` no otimizador do MySQL 8.4)
  - `fk_estoque_mov_filial_destino -> filial(id_filial) ON DELETE RESTRICT`
  - `fk_estoque_mov_produto_destino -> produtos(id_produto) ON DELETE RESTRICT`
- Atualizadas asserções de versão Flyway (`V2..V30` = `29` scripts) em `FlywayRuntimeTests`, `MySqlSchemaValidationProbeTests` e `MySql84SchemaAndQueryIT`.

### 2.2 Domínio, API e Controle Transacional
- **`TipoMovimentacaoEstoque`:** adicionados `TRANSFERENCIA_ENTRADA`, `PERDA`, `AVARIA`, `ESTORNO_MOVIMENTACAO`.
- **`EstoqueMovimentacao`, `EstoqueMovimentacaoRequest`, `EstoqueMovimentacaoResponseDTO`, `EstornarEstoqueMovimentacaoRequestDTO`:** mapeamento completo dos novos campos mantendo compatibilidade com os construtores existentes.
- **`ProdutoRepository` e `EstoqueMovimentacaoRepository`:** projeções pré-lock (`ProdutoSkuProjection`, `EstoqueMovimentacaoLinkProjection`) para evitar poluição do cache L1 do Hibernate antes de adquirir `PESSIMISTIC_WRITE` (eliminando `OptimisticLockingFailureException` sob concorrência) e locks `findWithLockBy...` — 100% em conformidade com `scripts/audit-spring-data-jpa.cjs`.
- **`EstoqueMovimentacaoService` & `EstoqueMovimentacaoController`:**
  - `PERDA` e `AVARIA`: exigem `motivo` (`>= 5` caracteres após `trim()`), aplicam lock `PESSIMISTIC_WRITE`, bloqueiam saldo negativo, isolam por `(empresaId, filialId)` e auditam `ESTOQUE_PERDA` / `ESTOQUE_AVARIA`.
  - `TRANSFERENCIA`: bloqueia lançamento manual de `TRANSFERENCIA_ENTRADA`/`ESTORNO_MOVIMENTACAO`, valida filial destino na mesma `empresaId` e diferente da origem, valida autorização via `FilialAccessGuardService`, adquire `PESSIMISTIC_WRITE` em **ordem crescente de `idProduto`**, debita origem, credita destino em perna pareada `TRANSFERENCIA_ENTRADA` vinculada por `movimentacaoRelacionadaId`, recalcula custo médio ponderado do destino e garante rollback atômico em saldo insuficiente.
  - `POST /api/estoque/movimentacoes/{id}/estornar` e `/api/v1/estoque/movimentacoes/{id}/estornar`: exige `ApexPermission.STOCK_ADJUST` e `motivo` (`5..255` chars), bloqueia estorno duplicado com **409 Conflict**, bloqueia estorno direto de movimentações de `Venda`/`NotaFiscalEntrada`, adquire locks ordenados em ambas as pernas de `TRANSFERENCIA`, valida saldo disponível no destino antes de estornar e grava `ESTORNO_MOVIMENTACAO` compensatória marcando `estornada = true`, `estornadaEm` e `estornadaPorUsuarioId`.

### 2.3 Testes e Estresse Concorrente
- **`EstoquePerdaAvariaTransferenciaTests` (`3/3` PASS):** cobre `PERDA`, `AVARIA` (válido + motivo curto/vazio + saldo insuficiente + auditoria), `TRANSFERENCIA` (sucesso + custo médio + permissão de filial + mesma filial + cross-tenant + rollback), `estornar` (simples + transferência 2 pernas + saldo destino insuficiente + duplo estorno `409`), e estresse concorrente bidirecional `A -> B` vs `B -> A` (`12` threads paralelas via `ExecutorService` + `CountDownLatch`: `12/12` `201 Created`, `0` deadlocks, conservação exata `100.0000 + 100.0000 = 200.0000`).

---

## 3. Gates de Qualidade Executados (Após Edição Final)

| Gate | Comando / Escopo | Resultado |
|---|---|---|
| Auditoria Spring Data JPA | `node scripts/audit-spring-data-jpa.cjs` | **PASS (`EXIT 0`)** |
| Auditoria de Segredos | `node scripts/audit-no-secrets.cjs` | **PASS (`EXIT 0`)** |
| Suíte Backend + JaCoCo | `mvn -f Apex-Gestordemo/pom.xml -B clean verify` | **BUILD SUCCESS — `225/225` testes (`0` falhas, `0` skips)** |
| Cobertura JaCoCo (`866` classes) | `target/site/jacoco/jacoco.xml` | **LINE `79.99%` (`29624/37033` >= `78%`), BRANCH `54.14%` (`10250/18934` >= `52%`), INSTRUCTION `79.61%`, METHOD `78.03%`, CLASS `95.15%`** |
| MySQL `8.4.9` Real (`apex_f41_onda4_tmp`) | `MySql84SchemaAndQueryIT` (`V2..V30` = `29` migrations + FKs + `EXPLAIN`) e `MySql84OperationalConcurrencyIT` (incl. `mysql84BidirectionalStockTransfers_zeroDeadlocksAndExactConservation`) | **BUILD SUCCESS — `6/6` ITs PASS (`0` falhas, `0` skips, `0` deadlocks); banco temporário removido com `DROP DATABASE IF EXISTS apex_f41_onda4_tmp`** |
