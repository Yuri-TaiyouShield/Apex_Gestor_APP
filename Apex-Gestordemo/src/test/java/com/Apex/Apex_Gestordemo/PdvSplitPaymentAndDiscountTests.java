package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class PdvSplitPaymentAndDiscountTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void descontosBidirecionaisRbacObservacoesPorVendaSplitEPagamentoParcial() throws Exception {
        String sellerToken = login("v5_vendedor");
        String managerToken = login("v5_gerente");
        String cashierToken = login("v5_caixa");

        Long clientId = queryId("SELECT id_cliente FROM cliente WHERE empresa_id=1 AND filial_id=1 LIMIT 1");
        String clientObsBefore = jdbc.queryForObject(
                "SELECT observacoes FROM cliente WHERE id_cliente=?", String.class, clientId);
        Long productId = createProduct(managerToken, "Produto Split Test " + System.nanoTime(), new BigDecimal("100.00"), 50);

        ensureOpenCashierSession(managerToken);
        Long cashId = ensurePaymentMethod("Dinheiro", "DINHEIRO", false, true);
        Long pixId = ensurePaymentMethod("PIX", "PIX", false, false);
        Long creditId = ensurePaymentMethod("Cartao Credito", "CREDITO", true, false);

        // Vendedor tentando desconto acima da alçada (>10% ou >R$50) -> 403
        String blockedDiscountSale = json.writeValueAsString(Map.of(
                "clienteId", clientId,
                "desconto", 0,
                "descontoTipo", "PERCENTUAL",
                "descontoPercentual", new BigDecimal("25.00"),
                "motivoDesconto", "Tentativa vendedor",
                "itens", List.of(Map.of("produtoId", productId, "quantidade", 2))));
        mvc.perform(post("/api/vendas").header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(blockedDiscountSale))
                .andExpect(status().isForbidden());

        // Venda com descontoTipo = "NENHUM" deve ser aceita normalmente sem desconto
        mvc.perform(post("/api/vendas").header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "descontoTipo", "NENHUM",
                                "descontoPercentual", 0,
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", 1))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desconto").value(0.00))
                .andExpect(jsonPath("$.valorTotal").value(100.00));

        // Gerente aplica desconto de item (10%) + desconto na venda (R$ 20,00) + 3 observacoes
        // Bruto = 200,00; desc item = 20,00 (subtotal 180,00); desc venda = 20,00 -> total liquido = 160,00
        String validSaleBody = json.writeValueAsString(Map.of(
                "clienteId", clientId,
                "desconto", new BigDecimal("20.00"),
                "descontoTipo", "VALOR",
                "motivoDesconto", "Campanha autorizada",
                "observacao", "Atendimento presencial loja 1",
                "observacaoEntrega", "Entregar apos 14h na portaria",
                "observacaoFinanceira", "Combinado Dinheiro + 2x Cartao",
                "itens", List.of(Map.of(
                        "produtoId", productId,
                        "quantidade", 2,
                        "descontoTipo", "PERCENTUAL",
                        "descontoPercentual", new BigDecimal("10.00")))));
        String saleJson = mvc.perform(post("/api/vendas").header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON).content(validSaleBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorBruto").value(200.00))
                .andExpect(jsonPath("$.desconto").value(40.00))
                .andExpect(jsonPath("$.valorTotal").value(160.00))
                .andExpect(jsonPath("$.observacao").value("Atendimento presencial loja 1"))
                .andExpect(jsonPath("$.observacaoEntrega").value("Entregar apos 14h na portaria"))
                .andExpect(jsonPath("$.observacaoFinanceira").value("Combinado Dinheiro + 2x Cartao"))
                .andReturn().getResponse().getContentAsString();
        long saleId = json.readTree(saleJson).get("idVenda").asLong();

        // Vendedor NAO pode editar observacoes da venda de outro usuario (403); gerente dono da venda pode (200)
        String obsPatch = json.writeValueAsString(Map.of(
                "observacao", "Observacao revisada na venda",
                "observacaoEntrega", "Entregar na loja B",
                "observacaoFinanceira", "Entrada PIX + cartao"));
        mvc.perform(patch("/api/vendas/{id}/observacoes", saleId)
                        .header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(obsPatch))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/vendas/{id}/observacoes", saleId)
                        .header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(obsPatch))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.observacao").value("Observacao revisada na venda"));
        assertThat(jdbc.queryForObject("SELECT observacoes FROM cliente WHERE id_cliente=?", String.class, clientId))
                .isEqualTo(clientObsBefore);

        // Split payment com formas repetidas (2 cartoes de credito distintos + Dinheiro + PIX)
        BigDecimal drawerCashBefore = jdbc.queryForObject(
                "SELECT total_vendas_dinheiro FROM caixa_sessao WHERE operador_login='v5_caixa' AND status='ABERTO' ORDER BY id_caixa_sessao DESC LIMIT 1",
                BigDecimal.class);
        String splitBody = json.writeValueAsString(Map.of("pagamentos", List.of(
                Map.of("formaPagamentoId", cashId, "valor", new BigDecimal("40.00"), "numeroParcelas", 1),
                Map.of("formaPagamentoId", pixId, "valor", new BigDecimal("50.00"), "numeroParcelas", 1),
                Map.of("formaPagamentoId", creditId, "valor", new BigDecimal("35.00"), "numeroParcelas", 1, "bandeira", "VISA", "taxaPercentual", new BigDecimal("2.00")),
                Map.of("formaPagamentoId", creditId, "valor", new BigDecimal("35.00"), "numeroParcelas", 2, "bandeira", "MASTERCARD"))));
        mvc.perform(post("/api/caixa/vendas/{id}/receber", saleId)
                        .header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(splitBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.pagamentos.length()").value(4));

        // Recebivel com taxa 2.00% sobre 35.00 -> valor_taxa=0.70, valor_liquido=34.30
        BigDecimal liquidoComTaxa = jdbc.queryForObject(
                "SELECT valor_liquido FROM conta_receber WHERE venda_id=? AND taxa_percentual=2.0000 LIMIT 1",
                BigDecimal.class, saleId);
        assertThat(liquidoComTaxa).isEqualByComparingTo(new BigDecimal("34.30"));

        BigDecimal drawerCashAfter = jdbc.queryForObject(
                "SELECT total_vendas_dinheiro FROM caixa_sessao WHERE operador_login='v5_caixa' AND status='ABERTO' ORDER BY id_caixa_sessao DESC LIMIT 1",
                BigDecimal.class);
        assertThat(drawerCashAfter.subtract(drawerCashBefore)).isEqualByComparingTo(new BigDecimal("40.00"));

        // Pagamento parcial + saldo pendente gerando ContaReceber em ABERTO
        String partialSaleJson = mvc.perform(post("/api/vendas").header("Authorization", bearer(sellerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clientId,
                                "desconto", 0,
                                "itens", List.of(Map.of("produtoId", productId, "quantidade", 3))))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long partialSaleId = json.readTree(partialSaleJson).get("idVenda").asLong();

        String partialReceive = json.writeValueAsString(Map.of(
                "pagamentos", List.of(Map.of("formaPagamentoId", pixId, "valor", new BigDecimal("100.00"), "numeroParcelas", 1)),
                "permitirSaldoPendente", true,
                "dataVencimentoSaldo", "2027-01-20",
                "parcelasSaldoPendente", 1,
                "observacaoRecebimento", "Saldo restante combinado"));
        mvc.perform(post("/api/caixa/vendas/{id}/receber", partialSaleId)
                        .header("Authorization", bearer(cashierToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(partialReceive))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorPagoParcial").value(100.00))
                .andExpect(jsonPath("$.valorSaldoPendente").value(200.00));

        Integer openTitles = jdbc.queryForObject(
                "SELECT COUNT(*) FROM conta_receber WHERE venda_id=? AND status='ABERTO' AND saldo=200.00",
                Integer.class, partialSaleId);
        assertThat(openTitles).isEqualTo(1);
    }

    private void ensureOpenCashierSession(String managerToken) throws Exception {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_sessao WHERE operador_login='v5_caixa' AND status='ABERTO' AND empresa_id=1 AND filial_id=1",
                Integer.class);
        if (existing != null && existing > 0) {
            return;
        }
        Integer openOp = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_operacao_filial WHERE empresa_id=1 AND filial_id=1 AND status='ABERTA'",
                Integer.class);
        if (openOp == null || openOp == 0) {
            mvc.perform(post("/api/caixa/operacao/abrir").header("Authorization", bearer(managerToken))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"observacao\":\"Turno split test\"}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/caixa/abrir").header("Authorization", bearer(managerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":150.00,\"operadorLogin\":\"v5_caixa\",\"observacao\":\"Sessao split test\"}"))
                .andExpect(status().isOk());
    }

    private Long ensurePaymentMethod(String nome, String modalidade, boolean permiteParcelamento, boolean aceitaTroco) {
        List<Long> found = jdbc.queryForList(
                "SELECT id_forma_pagamento FROM formas_pagamento WHERE empresa_id=1 AND UPPER(nome) LIKE UPPER(?) LIMIT 1",
                Long.class, "%" + nome + "%");
        if (!found.isEmpty()) {
            return found.get(0);
        }
        jdbc.update("""
                INSERT INTO formas_pagamento
                (nome, descricao, tipo_pagamento, status, empresa_id, filial_id, modalidade_padrao, gera_recebivel, baixa_automatica, permite_parcelamento, max_parcelas, prazo_repasse_dias, taxa_percentual_padrao, aceita_troco)
                VALUES (?, ?, 1, 1, 1, 1, ?, FALSE, TRUE, ?, ?, 0, 0.0000, ?)
                """, nome, nome, modalidade, permiteParcelamento, permiteParcelamento ? 12 : 1, aceitaTroco);
        return queryId("SELECT id_forma_pagamento FROM formas_pagamento WHERE empresa_id=1 AND nome='" + nome + "' LIMIT 1");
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
                "codigoBarras", String.valueOf(7890000000000L + Math.abs(desc.hashCode() % 100000000L)),
                "categoria", Map.of("idCategoria", catId),
                "fornecedor", Map.of("idFornecedor", fornId)));
        String res = mvc.perform(post("/api/produtos").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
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
}
