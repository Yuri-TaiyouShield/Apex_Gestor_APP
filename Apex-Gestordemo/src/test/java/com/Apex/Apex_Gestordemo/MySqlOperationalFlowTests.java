package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import Service.JwtTokenService;
import Service.PlanoContasService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

@Tag("mysql-integration")
@ActiveProfiles("local")
@SpringBootTest(properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "apex.jwt.secret=mysql-integration-test-secret-32-chars",
        "apex.jwt.issuer=apex-gestor-test",
        "apex.jwt.audience=apex-api-test"
})
@AutoConfigureMockMvc
class MySqlOperationalFlowTests {
    static final MySQLContainer<?> MYSQL;

    static {
        if (!DockerClientFactory.instance().isDockerAvailable()) {
            throw new IllegalStateException(
                    "Docker daemon indisponivel para executar testes @Tag(\"mysql-integration\"). "
                            + "Fail-fast ativo: inicie o Docker antes de rodar o perfil mysql-integration.");
        }
        MYSQL = new MySQLContainer<>("mysql:8.4.0")
                .withDatabaseName("apex_test")
                .withUsername("apex")
                .withPassword("apex_test_only");
        MYSQL.start();
    }

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtTokenService jwtTokenService;
    @Autowired PlanoContasService planoContasService;
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void mysqlValidaFlywayTenantRbacVendaCaixaFinanceiroEstoqueDevolucaoELgpd() throws Exception {
        Integer migrations = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version IN ('2','3','4','5','6','7','8','9','10','11','12','13','14','15','16','17','18','19','20','21','22')",
                Integer.class);
        assertThat(migrations).isEqualTo(21);

        mvc.perform(get("/api/caixa/atual"))
                .andExpect(status().isUnauthorized());
        String expiredToken = jwtTokenService.issueAccessToken(6L, "Vendedor Homologacao", "v5_vendedor",
                List.of("ROLE_VENDEDOR"), 1L, 1L, Duration.ofSeconds(-1));
        mvc.perform(get("/api/caixa/atual").header("Authorization", bearer(expiredToken)))
                .andExpect(status().isUnauthorized());

        String seller = login("v5_vendedor");
        String cashier = login("v5_caixa");
        String manager = login("v5_gerente");

        mvc.perform(get("/api/caixa/atual").header("Authorization", bearer(seller)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/produtos").header("Authorization", bearer(cashier))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/operacional/contas-receber").header("Authorization", bearer(seller)))
                .andExpect(status().isForbidden());

        Long productId = id("SELECT id_produto FROM produtos WHERE codigo_barras='7890000001001'");
        Long categoryId = id("SELECT categoria_id FROM produtos WHERE id_produto=" + productId);
        jdbc.update("""
                INSERT INTO produtos (descricao,custo,codigo_barras,codigo_interno,quantidade_estoque,estoque_minimo,
                  valor_venda,status,categoria_id,empresa_id,filial_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """, "PRODUTO FORA DO TENANT", new BigDecimal("1.00"), "7890000099999", "TENANT-2", 9, 1,
                new BigDecimal("2.00"), 1, categoryId, 2L, 2L);
        mvc.perform(get("/api/produtos").header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigoBarras == '7890000099999')]").isEmpty());

        Long clientId = id("SELECT id_cliente FROM cliente WHERE empresa_id=1 AND filial_id=1 ORDER BY id_cliente LIMIT 1");
        Long conditionId = id("SELECT id_condicao_pagamento FROM condicoes_pagamento WHERE nome='A vista' AND empresa_id=1 LIMIT 1");
        Long cashId = id("SELECT id_forma_pagamento FROM formas_pagamento WHERE nome='Dinheiro' AND empresa_id=1 LIMIT 1");
        Long pixId = id("SELECT id_forma_pagamento FROM formas_pagamento WHERE nome='PIX' AND empresa_id=1 LIMIT 1");
        BigDecimal stockBefore = jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?", BigDecimal.class, productId);

        String saleBody = json.writeValueAsString(Map.of(
                "clienteId", clientId, "desconto", 0, "condicaoPagamentoId", conditionId,
                "itens", new Object[] { Map.of("produtoId", productId, "quantidade", 2) },
                "pagamentos", new Object[] {}));
        String saleResponse = mvc.perform(post("/api/vendas").header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(saleBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CAIXA"))
                .andReturn().getResponse().getContentAsString();
        JsonNode sale = json.readTree(saleResponse);
        long saleId = sale.get("idVenda").asLong();
        BigDecimal total = sale.get("valorTotal").decimalValue();
        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?", BigDecimal.class, productId))
                .isEqualByComparingTo(stockBefore);

        mvc.perform(post("/api/caixa/abrir").header("Authorization", bearer(cashier))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":100.00,\"observacao\":\"Tentativa Caixa\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/caixa/operacao/abrir").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"observacao\":\"Abertura MySQL\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/caixa/abrir").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":100.00,\"operadorLogin\":\"v5_caixa\",\"observacao\":\"Teste MySQL\"}"))
                .andExpect(status().isOk());

        BigDecimal cashPart = new BigDecimal("20.00");
        String receiveBody = json.writeValueAsString(Map.of("pagamentos", new Object[] {
                Map.of("formaPagamentoId", cashId, "valor", cashPart, "numeroParcelas", 1),
                Map.of("formaPagamentoId", pixId, "valor", total.subtract(cashPart), "numeroParcelas", 1)
        }));
        mvc.perform(post("/api/caixa/vendas/{id}/receber", saleId).header("Authorization", bearer(cashier))
                        .contentType(MediaType.APPLICATION_JSON).content(receiveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.pagamentos.length()").value(2));

        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?", BigDecimal.class, productId))
                .isEqualByComparingTo(stockBefore.subtract(BigDecimal.valueOf(2)));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conta_receber WHERE venda_id=? AND status='PAGO'", Integer.class, saleId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(saldo), 0) FROM conta_receber WHERE venda_id=?", BigDecimal.class, saleId))
                .isEqualByComparingTo(BigDecimal.ZERO);

        String invalidReturn = json.writeValueAsString(Map.of("tipo", "TOTAL", "motivo", "",
                "itens", new Object[] { Map.of("produtoOriginalId", productId, "quantidade", 1) }));
        mvc.perform(post("/api/vendas/{id}/devolucoes", saleId).header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content(invalidReturn))
                .andExpect(status().isBadRequest());
        String validReturn = json.writeValueAsString(Map.of("tipo", "PARCIAL", "motivo", "Homologação Testcontainers",
                "itens", new Object[] { Map.of("produtoOriginalId", productId, "quantidade", 1) }));
        mvc.perform(post("/api/vendas/{id}/devolucoes", saleId).header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content(validReturn))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM credito_cliente WHERE venda_origem_id=? AND saldo>0", Integer.class, saleId))
                .isEqualTo(1);

        Long creditId = id("SELECT id_credito FROM credito_cliente WHERE venda_origem_id=" + saleId + " LIMIT 1");
        Long creditMethodId = id("SELECT id_forma_pagamento FROM formas_pagamento WHERE nome='Credito/Vale' AND empresa_id=1 LIMIT 1");
        String creditSaleBody = json.writeValueAsString(Map.of(
                "clienteId", clientId, "desconto", 0, "condicaoPagamentoId", conditionId,
                "itens", new Object[] { Map.of("produtoId", productId, "quantidade", 1) },
                "pagamentos", new Object[] {}));
        String creditSaleResponse = mvc.perform(post("/api/vendas").header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON).content(creditSaleBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CAIXA"))
                .andReturn().getResponse().getContentAsString();
        JsonNode creditSale = json.readTree(creditSaleResponse);
        long creditSaleId = creditSale.get("idVenda").asLong();
        BigDecimal creditSaleTotal = creditSale.get("valorTotal").decimalValue();
        String creditReceiveBody = json.writeValueAsString(Map.of("pagamentos", new Object[] {
                Map.of("formaPagamentoId", creditMethodId, "valor", creditSaleTotal,
                        "numeroParcelas", 1, "creditoId", creditId)
        }));
        mvc.perform(post("/api/caixa/vendas/{id}/receber", creditSaleId).header("Authorization", bearer(cashier))
                        .contentType(MediaType.APPLICATION_JSON).content(creditReceiveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"))
                .andExpect(jsonPath("$.pagamentos[0].creditoId").value(creditId));
        assertThat(jdbc.queryForObject("SELECT status FROM credito_cliente WHERE id_credito=?", String.class, creditId))
                .isEqualTo("UTILIZADO");
        assertThat(jdbc.queryForObject("SELECT saldo FROM credito_cliente WHERE id_credito=?", BigDecimal.class, creditId))
                .isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM credito_movimentacao WHERE credito_id=? AND venda_id=? AND tipo='USO'",
                Integer.class, creditId, creditSaleId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM auditoria_log WHERE empresa_id=1 AND filial_id=1", Integer.class))
                .isGreaterThan(0);

        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"idle\"}"))
                .andExpect(status().isNoContent());
        Map<String, Object> logoutAudit = jdbc.queryForMap("""
                SELECT usuario_login, valor_novo, justificativa
                  FROM auditoria_log
                 WHERE acao='LOGOUT' AND entidade='SESSAO'
                 ORDER BY id_auditoria DESC LIMIT 1
                """);
        assertThat(logoutAudit.get("usuario_login")).isEqualTo("v5_gerente");
        assertThat(logoutAudit.get("valor_novo").toString()).isEqualTo("reason=INATIVIDADE");
        assertThat(logoutAudit.toString()).doesNotContain("Bearer", "refresh", "accessToken", "Apex@2026");

        String clients = mvc.perform(get("/api/clientes").header("Authorization", bearer(seller)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(clients).doesNotContain("99999999999");

        // Confirmar que o token revogado pelo logout e rejeitado com HTTP 401
        mvc.perform(get("/api/usuarios").header("Authorization", bearer(manager)))
                .andExpect(status().isUnauthorized());

        // Realizar novo login para o gerente e confirmar acesso normal com o novo token ativo
        String managerActive = login("v5_gerente");
        assertThat(managerActive).isNotEqualTo(manager);
        String users = mvc.perform(get("/api/usuarios").header("Authorization", bearer(managerActive)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(users).doesNotContain("senha", "hash", "refreshToken", "accessToken");

        // Sublote 5.1 (V18): Smoke HTTP completo em MySQL 8.4 real (criacao, submissao, aprovacao SoD, comparativo, exportacao)
        String owner = login("v5_dono");
        jdbc.update("""
                UPDATE empresa_plano_licenca
                   SET features_habilitadas = CONCAT(features_habilitadas, ',ADVANCED_FINANCE')
                 WHERE empresa_id = 1
                   AND features_habilitadas NOT LIKE '%ADVANCED_FINANCE%'
                """);
        planoContasService.inicializarPadrao(1L, 1L, null);
        Long contaReceitaId = id("SELECT id_plano_conta FROM plano_contas_gerencial WHERE empresa_id=1 AND filial_id=1 AND codigo='1.01' LIMIT 1");
        YearMonth ym = YearMonth.now();
        String orcBody = json.writeValueAsString(Map.of(
                "codigo", "ORC-MYSQL-V18",
                "nome", "Orcamento MySQL 8.4 Smoke",
                "periodicidade", "MENSAL",
                "anoReferencia", ym.getYear(),
                "periodoReferencia", ym.getMonthValue(),
                "escopoMultifilial", false,
                "itens", List.of(Map.of(
                        "planoContaId", contaReceitaId,
                        "competenciaAnoMes", ym.toString(),
                        "valorOrcado", new BigDecimal("15000.00")))));
        String orcResp = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", bearer(managerActive))
                        .header("Idempotency-Key", "mysql-v18-create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orcBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andReturn().getResponse().getContentAsString();
        JsonNode orcNode = json.readTree(orcResp);
        long orcId = orcNode.get("orcamento").get("idOrcamento").asLong();
        long verId = orcNode.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long verNum = orcNode.get("versaoSelecionada").get("version").asLong();

        String subResp = mvc.perform(post("/api/financeiro/orcamentos/{id}/versoes/{vid}/transicao", orcId, verId)
                        .header("Authorization", bearer(managerActive))
                        .header("Idempotency-Key", "mysql-v18-sub")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verNum, "acao", "SUBMETIDO", "parecer", "Submissao em MySQL 8.4 real"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("SUBMETIDO"))
                .andReturn().getResponse().getContentAsString();
        long verNum2 = json.readTree(subResp).get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/financeiro/orcamentos/{id}/versoes/{vid}/transicao", orcId, verId)
                        .header("Authorization", bearer(owner))
                        .header("Idempotency-Key", "mysql-v18-apr")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verNum2, "acao", "APROVADO", "parecer", "Aprovacao SoD em MySQL 8.4 real"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("APROVADO"))
                .andExpect(jsonPath("$.versaoSelecionada.snapshotHash").isNotEmpty());

        mvc.perform(get("/api/financeiro/orcamentos/{id}/comparativo", orcId)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.receitaBrutaOrcada").value(15000.0));
        mvc.perform(get("/api/financeiro/orcamentos/{id}/exportar", orcId)
                        .param("formato", "JSON")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orcamento_versao_aud WHERE orcamento_id=?", Integer.class, orcId))
                .isGreaterThanOrEqualTo(3);

        // Escrita e trilha Envers de PoliticaSegregacaoAprovacao (validando V20 exigir_aprovador_diferente)
        mvc.perform(put("/api/financeiro/governanca/politicas-sod")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dominioOperacao", "ORCAMENTO",
                                "exigirAprovadorDistinto", true,
                                "permitirExcecaoUnipessoal", false,
                                "exigirJustificativa", true,
                                "alcadaGerenteMaximo", new BigDecimal("50000.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exigirAprovadorDistinto").value(true));
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM politica_segregacao_aprovacao_aud WHERE dominio_operacao = 'ORCAMENTO' AND exigir_aprovador_diferente = 1",
                Integer.class)).isGreaterThanOrEqualTo(1);

        // Sublote 5.2 Forecast HTTP escrita + leitura + Envers em MySQL 8.4 real
        mvc.perform(get("/api/financeiro/forecast/opcoes")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filiais").isArray());
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", bearer(owner))
                        .header("Idempotency-Key", "mysql-v19-forecast-create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("codigo", "FCST-MYSQL-V19"),
                                Map.entry("nome", "Forecast MySQL 8.4 Smoke"),
                                Map.entry("anoReferencia", 2026),
                                Map.entry("competenciaInicio", ym.toString()),
                                Map.entry("horizonteMeses", 6),
                                Map.entry("tipoCenario", "REALISTA"),
                                Map.entry("metodoPrincipal", "MEDIA_MOVEL"),
                                Map.entry("janelaHistoricaMeses", 6),
                                Map.entry("orcamentoReferenciaId", orcId),
                                Map.entry("versaoOrcamentoRefId", verId),
                                Map.entry("escopoMultifilial", false),
                                Map.entry("permitirRebaixamentoMetodo", true),
                                Map.entry("premissasCenario", Map.of(
                                        "variacaoReceitaPct", new BigDecimal("5.00"),
                                        "pmrFallbackDias", new BigDecimal("30.00"),
                                        "pmeFallbackDias", new BigDecimal("25.00"),
                                        "pmpFallbackDias", new BigDecimal("20.00")))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planejamento.codigo").value("FCST-MYSQL-V19"));
        mvc.perform(get("/api/financeiro/forecast")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").value("FCST-MYSQL-V19"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM forecast_versao_aud", Integer.class))
                .isGreaterThanOrEqualTo(1);

        // Regressao DRE drill-down sem numeroLinha em MySQL 8.4 real
        mvc.perform(get("/api/financeiro/dre/lancamentos")
                        .param("tipoPeriodo", "MENSAL")
                        .param("competencia", ym.toString())
                        .param("compararPeriodoAnterior", "true")
                        .param("consolidarFiliais", "false")
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroLinhaFiltro").doesNotExist())
                .andExpect(jsonPath("$.lancamentos").isArray());
    }

    private String login(String login) throws Exception {
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("login", login, "senha", "Apex@2026",
                                "acceptedPrivacyTerms", true, "consentVersion", "v1"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("accessToken").asText();
    }

    private Long id(String sql) { return jdbc.queryForObject(sql, Long.class); }
    private String bearer(String token) { return "Bearer " + token; }
}
