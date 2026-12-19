package com.apexgestor.pdvsync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.license.auto-trial-enabled=true"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class PdvOfflineSyncTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void batchSyncGaranteIdempotenciaReplaySemDuplicacaoEPoliticaOfflineLegal() throws Exception {
        String sellerToken = login("v5_vendedor");
        String managerToken = login("v5_gerente");
        Long clientId = queryId("SELECT id_cliente FROM cliente WHERE empresa_id=1 AND filial_id=1 LIMIT 1");
        Long productId = createProduct(managerToken, "Produto Sync Idem " + System.nanoTime(), new BigDecimal("50.00"), 10);

        // 1. Consultar politica oficial (ambos prefixos /api/v1/pdv/sync e /api/pdv/sync)
        mvc.perform(get("/api/v1/pdv/sync/policy").header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.operationType=='PDV_PRE_VENDA')].capability").value("OFFLINE_CAPABLE"))
                .andExpect(jsonPath("$[?(@.operationType=='NFE_55_STANDARD')].capability").value("ONLINE_ONLY"))
                .andExpect(jsonPath("$[?(@.operationType=='CONTINGENCIA_NFCE')].capability").value("CONTINGENCY_CONDITIONAL"));

        mvc.perform(get("/api/pdv/sync/policy").header("Authorization", bearer(sellerToken)))
                .andExpect(status().isOk());

        // 2. Lote com 1 venda valida + 1 operacao ONLINE_ONLY bloqueada + 1 NFC-e contingencia sem config A1/CSC
        String idemValid = UUID.randomUUID().toString();
        String idemOnlineOnly = UUID.randomUUID().toString();
        String idemContingencyMissing = UUID.randomUUID().toString();

        Map<String, Object> validSalePayload = Map.of(
                "clienteId", clientId,
                "desconto", 0,
                "descontoTipo", "NENHUM",
                "observacao", "Venda offline terminal CX-01",
                "itens", List.of(Map.of("produtoId", productId, "quantidade", 2)));

        String batchBody = json.writeValueAsString(Map.of(
                "terminalCodigo", "PDV-T01",
                "operations", List.of(
                        Map.of(
                                "idempotencyKey", idemValid,
                                "operationType", "PDV_PRE_VENDA",
                                "offlineCreatedAt", LocalDateTime.now().minusMinutes(5).toString(),
                                "venda", validSalePayload),
                        Map.of(
                                "idempotencyKey", idemOnlineOnly,
                                "operationType", "NFE_55_STANDARD",
                                "venda", validSalePayload),
                        Map.of(
                                "idempotencyKey", idemContingencyMissing,
                                "operationType", "CONTINGENCIA_NFCE",
                                "nfceContingenciaConfigurada", false,
                                "venda", validSalePayload))));

        String batchRes = mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReceived").value(3))
                .andExpect(jsonPath("$.syncedCount").value(1))
                .andExpect(jsonPath("$.conflictCount").value(2))
                .andExpect(jsonPath("$.receipts[0].outcome").value("SYNCED"))
                .andExpect(jsonPath("$.receipts[0].receiptCode").isNotEmpty())
                .andExpect(jsonPath("$.receipts[1].outcome").value("CONFLICT"))
                .andExpect(jsonPath("$.receipts[1].conflictCode").value("ONLINE_ONLY_OPERATION_BLOCKED"))
                .andExpect(jsonPath("$.receipts[2].outcome").value("CONFLICT"))
                .andExpect(jsonPath("$.receipts[2].conflictCode").value("NFCE_CONTINGENCY_NOT_CONFIGURED"))
                .andReturn().getResponse().getContentAsString();

        long vendaId = json.readTree(batchRes).get("receipts").get(0).get("vendaId").asLong();
        String receiptCode = json.readTree(batchRes).get("receipts").get(0).get("receiptCode").asText();

        // 3. Replay idempotente com mesma chave e mesmo payload -> DUPLICATE_ALREADY_PROCESSED, sem duplicar venda
        String replayBody = json.writeValueAsString(Map.of(
                "terminalCodigo", "PDV-T01",
                "operations", List.of(Map.of(
                        "idempotencyKey", idemValid,
                        "operationType", "PDV_PRE_VENDA",
                        "venda", validSalePayload))));
        mvc.perform(post("/api/pdv/sync/batch")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(replayBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicateCount").value(1))
                .andExpect(jsonPath("$.syncedCount").value(0))
                .andExpect(jsonPath("$.receipts[0].outcome").value("DUPLICATE_ALREADY_PROCESSED"))
                .andExpect(jsonPath("$.receipts[0].vendaId").value(vendaId))
                .andExpect(jsonPath("$.receipts[0].receiptCode").value(receiptCode));

        Integer vendasComChave = jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda WHERE empresa_id=1 AND idempotency_key=?",
                Integer.class, idemValid);
        assertThat(vendasComChave).isEqualTo(1);

        // 4. Replay da mesma chave com payload divergente -> CONFLICT IDEMPOTENCY_PAYLOAD_MISMATCH
        String mutatedReplay = json.writeValueAsString(Map.of(
                "terminalCodigo", "PDV-T01",
                "operations", List.of(Map.of(
                        "idempotencyKey", idemValid,
                        "operationType", "PDV_PRE_VENDA",
                        "venda", Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", 5)))))));
        mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mutatedReplay))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictCount").value(1))
                .andExpect(jsonPath("$.receipts[0].outcome").value("CONFLICT"))
                .andExpect(jsonPath("$.receipts[0].conflictCode").value("IDEMPOTENCY_PAYLOAD_MISMATCH"));
    }

    @Test
    void detectaConflitosDeEstoqueSessaoCaixaEResolveExplicitamenteComAuditoria() throws Exception {
        String managerToken = login("v5_gerente");
        String cashierToken = login("v5_caixa");
        Long clientId = queryId("SELECT id_cliente FROM cliente WHERE empresa_id=1 AND filial_id=1 LIMIT 1");
        Long productId = createProduct(managerToken, "Produto Conflito Estoque " + System.nanoTime(), new BigDecimal("80.00"), 2);
        Long cashMethodId = ensureDinheiroPaymentMethod();
        Long activeSessionId = ensureOpenCashierSession(managerToken);

        // 1. Conflito de estoque insuficiente (solicitado 5, estoque 2)
        String stockConflictKey = UUID.randomUUID().toString();
        String stockBody = json.writeValueAsString(Map.of(
                "terminalCodigo", "PDV-T02",
                "operations", List.of(Map.of(
                        "idempotencyKey", stockConflictKey,
                        "operationType", "PDV_PRE_VENDA",
                        "venda", Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", 5)))))));

        String stockRes = mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictCount").value(1))
                .andExpect(jsonPath("$.receipts[0].conflictCode").value("INSUFFICIENT_STOCK"))
                .andReturn().getResponse().getContentAsString();
        long stockOpId = json.readTree(stockRes).get("receipts").get(0).get("operacaoId").asLong();

        // Resolver explicitamente via RETRY ajustando quantidade para 2
        String retryBody = json.writeValueAsString(Map.of(
                "action", "RETRY",
                "reason", "Quantidade ajustada para saldo disponivel em loja",
                "updatedVenda", Map.of(
                        "clienteId", clientId,
                        "desconto", 0,
                        "itens", List.of(Map.of("produtoId", productId, "quantidade", 2)))));
        mvc.perform(post("/api/v1/pdv/sync/operations/{id}/resolve", stockOpId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(retryBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("SYNCED"))
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.vendaId").isNumber());

        // Verificar trilha de auditoria da operacao
        mvc.perform(get("/api/v1/pdv/sync/operations/{id}/audit", stockOpId)
                        .header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].evento").value("CONFLICT"))
                .andExpect(jsonPath("$[1].evento").value("RESOLVED"));

        // 2. Conflito de sessao de caixa divergente (expectedCashierSessionId != sessao aberta)
        long saleId = createPendingSale(managerToken, clientId, productId, 1);
        String cashierMismatchKey = UUID.randomUUID().toString();
        String mismatchBody = json.writeValueAsString(Map.of(
                "terminalCodigo", "CX-01",
                "operations", List.of(Map.of(
                        "idempotencyKey", cashierMismatchKey,
                        "operationType", "CAIXA_RECEBIMENTO_DINHEIRO",
                        "expectedCashierSessionId", activeSessionId + 9999L,
                        "targetVendaId", saleId,
                        "recebimento", Map.of(
                                "pagamentos", List.of(Map.of(
                                        "formaPagamentoId", cashMethodId,
                                        "valor", new BigDecimal("80.00"),
                                        "numeroParcelas", 1)))))));

        String mismatchRes = mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mismatchBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictCount").value(1))
                .andExpect(jsonPath("$.receipts[0].conflictCode").value("CASHIER_SESSION_MISMATCH"))
                .andReturn().getResponse().getContentAsString();
        long mismatchOpId = json.readTree(mismatchRes).get("receipts").get(0).get("operacaoId").asLong();

        // Descartar conflito explicitamente com motivo obrigatorio
        mvc.perform(post("/api/v1/pdv/sync/operations/{id}/resolve", mismatchOpId)
                        .header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "action", "DISCARD",
                                "reason", "Sessao antiga encerrada pelo supervisor"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCARDED"));
    }

    @Test
    void enforcesRbacMultiTenantEMultiFilialIsolation() throws Exception {
        String donoToken = login("v5_dono");
        String sellerToken = login("v5_vendedor");
        String managerToken = login("v5_gerente");
        Long clientId = queryId("SELECT id_cliente FROM cliente WHERE empresa_id=1 AND filial_id=1 LIMIT 1");
        Long productId = createProduct(managerToken, "Produto Isolamento " + System.nanoTime(), new BigDecimal("100.00"), 10);

        // Vendedor tentando desconto > 10% no sync offline -> 403 Forbidden
        String blockedDiscount = json.writeValueAsString(Map.of(
                "terminalCodigo", "PDV-T01",
                "operations", List.of(Map.of(
                        "idempotencyKey", UUID.randomUUID().toString(),
                        "operationType", "PDV_PRE_VENDA",
                        "venda", Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "descontoTipo", "PERCENTUAL",
                                "descontoPercentual", new BigDecimal("25.00"),
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", 1)))))));
        mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(blockedDiscount))
                .andExpect(status().isForbidden());

        // Criar operacao na Filial 1
        String branch1Key = UUID.randomUUID().toString();
        String branch1Payload = json.writeValueAsString(Map.of(
                "terminalCodigo", "PDV-F1",
                "operations", List.of(Map.of(
                        "idempotencyKey", branch1Key,
                        "operationType", "PDV_PRE_VENDA",
                        "venda", Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", 1)))))));
        String resF1 = mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(branch1Payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.syncedCount").value(1))
                .andReturn().getResponse().getContentAsString();
        long opIdF1 = json.readTree(resF1).get("receipts").get(0).get("operacaoId").asLong();

        // Criar Filial 2 e trocar contexto do dono para Filial 2
        String cnpjF2 = validCnpj("556677880002");
        String createdF2 = mvc.perform(post("/api/filiais")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nome", "Filial Sync Test",
                                "codigo", com.apexgestor.testing.TestIdGenerator.shortCode("SYN-", 12),
                                "cnpj", cnpjF2,
                                "razaoSocial", "Apex Sync Filial 2",
                                "nomeFantasia", "Apex Sync F2",
                                "matriz", false,
                                "status", 1))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long filial2Id = json.readTree(createdF2).get("idFilial").asLong();

        String switched = mvc.perform(post("/api/auth/trocar-filial")
                        .header("Authorization", bearer(donoToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("filialId", filial2Id))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String donoF2Token = json.readTree(switched).get("accessToken").asText();

        // Filial 2 NAO pode ver operacoes da Filial 1 nem consultar auditoria dela
        String listF2 = mvc.perform(get("/api/v1/pdv/sync/operations")
                        .header("Authorization", bearer(donoF2Token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(listF2).doesNotContain(branch1Key);

        mvc.perform(get("/api/v1/pdv/sync/operations/{id}/audit", opIdF1)
                        .header("Authorization", bearer(donoF2Token)))
                .andExpect(status().isBadRequest());

        // Tentativa de reuso da mesma Idempotency-Key da Filial 1 na Filial 2 -> CROSS_BRANCH_IDEMPOTENCY_REUSE
        mvc.perform(post("/api/v1/pdv/sync/batch")
                        .header("Authorization", bearer(donoF2Token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(branch1Payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictCount").value(1))
                .andExpect(jsonPath("$.receipts[0].conflictCode").value("CROSS_BRANCH_IDEMPOTENCY_REUSE"));
    }

    private long createPendingSale(String token, Long clientId, Long productId, int qty) throws Exception {
        String res = mvc.perform(post("/api/vendas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", qty))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("idVenda").asLong();
    }

    private Long ensureOpenCashierSession(String managerToken) throws Exception {
        List<Long> existing = jdbc.queryForList(
                "SELECT id_caixa_sessao FROM caixa_sessao WHERE operador_login='v5_caixa' AND status='ABERTO' AND empresa_id=1 AND filial_id=1 ORDER BY id_caixa_sessao DESC LIMIT 1",
                Long.class);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        Integer openOp = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_operacao_filial WHERE empresa_id=1 AND filial_id=1 AND status='ABERTA'",
                Integer.class);
        if (openOp == null || openOp == 0) {
            mvc.perform(post("/api/caixa/operacao/abrir")
                            .header("Authorization", bearer(managerToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"observacao\":\"Turno offline sync test\"}"))
                    .andExpect(status().isCreated());
        }
        String res = mvc.perform(post("/api/caixa/abrir")
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":100.00,\"operadorLogin\":\"v5_caixa\",\"observacao\":\"Sessao sync test\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("idCaixaSessao").asLong();
    }

    private Long ensureDinheiroPaymentMethod() {
        List<Long> found = jdbc.queryForList(
                "SELECT id_forma_pagamento FROM formas_pagamento WHERE empresa_id=1 AND UPPER(nome) LIKE '%DINHEIRO%' LIMIT 1",
                Long.class);
        if (!found.isEmpty()) {
            return found.get(0);
        }
        jdbc.update("""
                INSERT INTO formas_pagamento
                (nome, descricao, tipo_pagamento, status, empresa_id, filial_id, modalidade_padrao, gera_recebivel, baixa_automatica, permite_parcelamento, max_parcelas, prazo_repasse_dias, taxa_percentual_padrao, aceita_troco)
                VALUES ('Dinheiro', 'Dinheiro', 1, 1, 1, 1, 'DINHEIRO', FALSE, TRUE, FALSE, 1, 0, 0.0000, TRUE)
                """);
        return queryId("SELECT id_forma_pagamento FROM formas_pagamento WHERE empresa_id=1 AND nome='Dinheiro' LIMIT 1");
    }

    private Long createProduct(String token, String desc, BigDecimal price, int stock) throws Exception {
        Long catId = queryId("SELECT id_categoria FROM categoria WHERE empresa_id=1 LIMIT 1");
        Long fornId = queryId("SELECT id_fornecedor FROM fornecedor WHERE empresa_id=1 LIMIT 1");
        String body = json.writeValueAsString(Map.of(
                "descricao", desc,
                "custo", price.multiply(new BigDecimal("0.50")),
                "valorVenda", price,
                "quantidadeEstoque", stock,
                "estoqueMinimo", 1,
                "unidadeMedida", "UN",
                "codigoBarras", String.valueOf(7891000000000L + Math.abs(desc.hashCode() % 100000000L)),
                "categoria", Map.of("idCategoria", catId),
                "fornecedor", Map.of("idFornecedor", fornId)));
        String res = mvc.perform(post("/api/produtos")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("idProduto").asLong();
    }

    private Long queryId(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    private String login(String username) throws Exception {
        String res = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", username,
                                "senha", "Apex@2026",
                                "consentVersion", "2026-01",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(res);
        return node.get("accessToken").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String validCnpj(String base12) {
        int d1 = cnpjDigit(base12, new int[] {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
        int d2 = cnpjDigit(base12 + d1, new int[] {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
        return base12 + d1 + d2;
    }

    private int cnpjDigit(String digits, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += Character.getNumericValue(digits.charAt(i)) * weights[i];
        }
        int rem = sum % 11;
        return rem < 2 ? 0 : 11 - rem;
    }
}
