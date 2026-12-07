package com.apexgestor.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import DTO.RecebimentoVendaRequestDTO;
import Model.Categoria;
import Model.Cliente;
import Model.CondicaoPagamento;
import Model.Empresa;
import Model.Filial;
import Model.FormaPagamento;
import Model.Perfil;
import Model.Produto;
import Model.Usuario;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.CondicaoPagamentoRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FormaPagamentoRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Service.FilialAccessGuardService;
import Service.JwtTokenService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;

/**
 * Provas reais de concorrencia, locks InnoDB, fracionamento DECIMAL(15,4),
 * idempotencia e atomicidade de rollback em MySQL 8.4 real (Testcontainers ou
 * instancia local via APEX_MYSQL_IT_JDBC_URL).
 */
@Tag("mysql-integration")
@ActiveProfiles("local")
@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false",
                "spring.jpa.hibernate.ddl-auto=validate",
                "apex.jwt.secret=mysql-integration-test-secret-32-chars",
                "apex.jwt.issuer=apex-gestor-test",
                "apex.jwt.audience=apex-api-test",
                "apex.pagamentos.pix.webhook-hmac-secret=test-only-pix-webhook-hmac-key-32"
        })
@AutoConfigureMockMvc
class MySql84OperationalConcurrencyIT {

    private static final String JDBC_URL;
    private static final String JDBC_USER;
    private static final String JDBC_PASS;
    private static final MySQLContainer<?> MYSQL_CONTAINER;
    private static final AtomicInteger TENANT_SEQ = new AtomicInteger(100);

    static {
        String externalUrl = resolvePropOrEnv("apex.mysql.it.jdbcUrl", "APEX_MYSQL_IT_JDBC_URL");
        if (externalUrl != null && !externalUrl.isBlank()) {
            JDBC_URL = externalUrl.trim();
            JDBC_USER = resolvePropOrEnv("apex.mysql.it.username", "APEX_MYSQL_IT_USERNAME");
            JDBC_PASS = resolvePropOrEnv("apex.mysql.it.password", "APEX_MYSQL_IT_PASSWORD");
            MYSQL_CONTAINER = null;
        } else {
            if (!DockerClientFactory.instance().isDockerAvailable()) {
                throw new IllegalStateException(
                        "Docker daemon indisponivel e APEX_MYSQL_IT_JDBC_URL nao definido para @Tag(\"mysql-integration\").");
            }
            MYSQL_CONTAINER = new MySQLContainer<>("mysql:8.4.0")
                    .withDatabaseName("apex_qa_conc_it")
                    .withUsername("apex")
                    .withPassword("apex_test_only");
            MYSQL_CONTAINER.start();
            JDBC_URL = MYSQL_CONTAINER.getJdbcUrl();
            JDBC_USER = MYSQL_CONTAINER.getUsername();
            JDBC_PASS = MYSQL_CONTAINER.getPassword();
        }
    }

    private static String resolvePropOrEnv(String sysProp, String envVar) {
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.isBlank()) {
            return prop;
        }
        return System.getenv(envVar);
    }

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> JDBC_URL);
        registry.add("spring.datasource.username", () -> JDBC_USER);
        registry.add("spring.datasource.password", () -> JDBC_PASS);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration-mysql");
    }

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private FilialAccessGuardService filialAccessGuardService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private VendaService vendaService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;
    @Autowired private CondicaoPagamentoRepository condicaoPagamentoRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void mysql84ConcurrentSalesAndFractionalStockDeduction_zeroDeadlocksExactDecimal15Scale4() throws Exception {
        TenantFixture fixture = createIsolatedTenant("MYSTOCK");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");
        String vendedorToken = tokenFor(fixture.vendedor(), "ROLE_VENDEDOR");

        Produto prodA = createFractionalProduct(
                fixture, "Cabo Eletrico A", uniqueBarcode("78981"), "MY-A-" + fixture.tag(),
                new BigDecimal("50.0000"), new BigDecimal("20.00"));
        Produto prodB = createFractionalProduct(
                fixture, "Tubulacao Pex B", uniqueBarcode("78982"), "MY-B-" + fixture.tag(),
                new BigDecimal("50.0000"), new BigDecimal("12.00"));
        assertThat(prodA.getIdProduto()).isLessThan(prodB.getIdProduto());

        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"MySQL 8.4 Concorrencia Estoque\"}"))
                .andExpect(status().isCreated());

        int threadCount = 8;
        Perfil perfilCaixa = ensurePerfil("CAIXA");
        List<String> caixaTokens = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            Usuario cx = createUsuario(
                    "my_cx_" + fixture.tag() + "_" + i,
                    "Caixa MySQL " + i,
                    perfilCaixa,
                    fixture.empresa().getIdEmpresa(),
                    fixture.filial().getIdFilial());
            mvc.perform(post("/api/caixa/abrir")
                            .header("Authorization", bearer(gerenteToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "valor", new BigDecimal("100.00"),
                                    "operadorLogin", cx.getLogin(),
                                    "observacao", "Sessao MySQL " + i))))
                    .andExpect(status().isOk());
            caixaTokens.add(tokenFor(cx, "ROLE_CAIXA"));
        }

        // 4 threads sell [prodA: 1.2500, prodB: 0.7500], 4 threads sell [prodB: 1.2500, prodA: 0.7500]
        // Total deducted on each product = 4 * 1.2500 + 4 * 0.7500 = 8.0000 => 42.0000 remaining.
        List<String> outcomes = runConcurrently(threadCount, idx -> {
            boolean orderAB = (idx % 2 == 0);
            List<Map<String, Object>> items = orderAB
                    ? List.of(
                            Map.of("produtoId", prodA.getIdProduto(), "quantidade", new BigDecimal("1.2500"), "unidadeVenda", "M"),
                            Map.of("produtoId", prodB.getIdProduto(), "quantidade", new BigDecimal("0.7500"), "unidadeVenda", "M"))
                    : List.of(
                            Map.of("produtoId", prodB.getIdProduto(), "quantidade", new BigDecimal("1.2500"), "unidadeVenda", "M"),
                            Map.of("produtoId", prodA.getIdProduto(), "quantidade", new BigDecimal("0.7500"), "unidadeVenda", "M"));

            String saleBody = json.writeValueAsString(Map.of(
                    "clienteId", fixture.cliente().getIdCliente(),
                    "desconto", BigDecimal.ZERO,
                    "condicaoPagamentoId", fixture.condicaoVista().getIdCondicaoPagamento(),
                    "itens", items,
                    "pagamentos", List.of()));

            MvcResult createRes = mvc.perform(post("/api/vendas")
                            .header("Authorization", bearer(vendedorToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(saleBody))
                    .andReturn();
            if (createRes.getResponse().getStatus() != 201) {
                return "CREATE_FAIL:" + createRes.getResponse().getStatus() + ":" + createRes.getResponse().getContentAsString();
            }
            JsonNode saleJson = json.readTree(createRes.getResponse().getContentAsString());
            long saleId = saleJson.get("idVenda").asLong();
            BigDecimal total = saleJson.get("valorTotal").decimalValue();

            String receiveBody = json.writeValueAsString(Map.of(
                    "pagamentos", List.of(Map.of(
                            "formaPagamentoId", fixture.formaDinheiro().getIdFormaPagamento(),
                            "valor", total,
                            "numeroParcelas", 1))));
            MvcResult recvRes = mvc.perform(post("/api/caixa/vendas/{id}/receber", saleId)
                            .header("Authorization", bearer(caixaTokens.get(idx)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(receiveBody))
                    .andReturn();
            int recvStatus = recvRes.getResponse().getStatus();
            int retries = 0;
            while (recvStatus == 409 && retries < 20) {
                retries++;
                Thread.sleep(25L * retries);
                recvRes = mvc.perform(post("/api/caixa/vendas/{id}/receber", saleId)
                                .header("Authorization", bearer(caixaTokens.get(idx)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(receiveBody))
                        .andReturn();
                recvStatus = recvRes.getResponse().getStatus();
            }
            if (recvStatus != 200) {
                return "RECV_FAIL:" + recvStatus + ":" + recvRes.getResponse().getContentAsString();
            }
            return json.readTree(recvRes.getResponse().getContentAsString()).get("status").asText();
        });

        assertThat(outcomes).allMatch("FINALIZADA"::equals);

        BigDecimal stockA = jdbc.queryForObject(
                "SELECT quantidade_estoque FROM produtos WHERE id_produto = ?",
                BigDecimal.class, prodA.getIdProduto());
        BigDecimal stockB = jdbc.queryForObject(
                "SELECT quantidade_estoque FROM produtos WHERE id_produto = ?",
                BigDecimal.class, prodB.getIdProduto());
        assertThat(stockA).isEqualByComparingTo("42.0000");
        assertThat(stockB).isEqualByComparingTo("42.0000");

        Integer movCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE empresa_id=? AND filial_id=? AND produto_id IN (?,?)",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(),
                prodA.getIdProduto(), prodB.getIdProduto());
        assertThat(movCount).isEqualTo(16);

        Integer contasReceber = jdbc.queryForObject(
                "SELECT COUNT(*) FROM conta_receber WHERE empresa_id=? AND filial_id=? AND status='PAGO'",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());
        assertThat(contasReceber).isEqualTo(threadCount);
    }

    @Test
    void mysql84ConcurrentCaixaOpening_readCommittedAndLock_exactlyOneSucceedsWithoutDeadlock() throws Exception {
        TenantFixture fixture = createIsolatedTenant("MYCAIXA");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");

        // 1) 8 threads attempt to open branch caixa_operacao_filial simultaneously
        List<Integer> opStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"MySQL Op Concorrente " + idx + "\"}"))
                .andReturn().getResponse().getStatus());

        assertThat(opStatuses.stream().filter(s -> s == 201).count())
                .as("Exact 1 caixa_operacao_filial open must succeed: %s", opStatuses)
                .isEqualTo(1L);
        assertThat(opStatuses.stream().filter(s -> s == 409).count())
                .as("Remaining 7 opens must fail with 409 Conflict (no 500/deadlock): %s", opStatuses)
                .isEqualTo(7L);
        Integer openOps = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_operacao_filial WHERE empresa_id=? AND filial_id=? AND status='ABERTA'",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());
        assertThat(openOps).isEqualTo(1);

        // 2) 8 distinct operators race to open caixa_sessao on the SAME terminal concurrently
        String termResp = mvc.perform(post("/api/caixa/terminais")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"MY-TERM-1\",\"nome\":\"Terminal MySQL 84\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long terminalId = json.readTree(termResp).get("idCaixaTerminal").asLong();

        Perfil perfilCaixa = ensurePerfil("CAIXA");
        List<String> operatorLogins = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Usuario opUser = createUsuario(
                    "my_op_" + fixture.tag() + "_" + i,
                    "Operador MySQL " + i,
                    perfilCaixa,
                    fixture.empresa().getIdEmpresa(),
                    fixture.filial().getIdFilial());
            operatorLogins.add(opUser.getLogin());
        }

        List<Integer> sessaoStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/caixa/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("200.00"),
                                "operadorLogin", operatorLogins.get(idx),
                                "terminalId", terminalId,
                                "observacao", "Sessao MySQL Concorrente " + idx))))
                .andReturn().getResponse().getStatus());

        assertThat(sessaoStatuses.stream().filter(s -> s == 200).count())
                .as("Exact 1 caixa_sessao open must succeed: %s", sessaoStatuses)
                .isEqualTo(1L);
        assertThat(sessaoStatuses.stream().filter(s -> s == 409 || s == 400).count())
                .as("Remaining 7 session opens must be cleanly rejected without deadlock: %s", sessaoStatuses)
                .isEqualTo(7L);
        Integer openSessions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_sessao WHERE empresa_id=? AND filial_id=? AND terminal_id=? AND status='ABERTO'",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), terminalId);
        assertThat(openSessions).isEqualTo(1);
    }

    @Test
    void mysql84ConcurrentIdempotentSaleAndFinancialReplay_strictlyOnePersistedRecordAndZeroDuplicatePostings()
            throws Exception {
        TenantFixture fixture = createIsolatedTenant("MYIDEMP");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");
        String vendedorToken = tokenFor(fixture.vendedor(), "ROLE_VENDEDOR");
        String caixaToken = tokenFor(fixture.caixa(), "ROLE_CAIXA");

        Produto prod = createFractionalProduct(
                fixture, "Produto Idempotente MySQL", uniqueBarcode("78983"), "MY-IDP-" + fixture.tag(),
                new BigDecimal("25.0000"), new BigDecimal("40.00"));

        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"MySQL Idempotencia\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/caixa/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("50.00"),
                                "operadorLogin", fixture.caixa().getLogin(),
                                "observacao", "Caixa Idempotencia"))))
                .andExpect(status().isOk());

        // 1) 8 concurrent sale creation requests sharing the exact same Idempotency-Key
        String createKey = "my-sale-create-" + UUID.randomUUID();
        String salePayload = json.writeValueAsString(Map.of(
                "clienteId", fixture.cliente().getIdCliente(),
                "desconto", BigDecimal.ZERO,
                "condicaoPagamentoId", fixture.condicaoVista().getIdCondicaoPagamento(),
                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.5000"))),
                "pagamentos", List.of()));

        List<Integer> createStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/vendas")
                        .header("Authorization", bearer(vendedorToken))
                        .header("Idempotency-Key", createKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(salePayload))
                .andReturn().getResponse().getStatus());

        assertThat(createStatuses.stream().filter(s -> s == 201).count()).isGreaterThanOrEqualTo(1L);
        assertThat(createStatuses).allMatch(s -> s == 201 || s == 409);

        Long saleId = jdbc.queryForObject(
                "SELECT id_venda FROM venda WHERE empresa_id=? AND filial_id=? AND idempotency_key=?",
                Long.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), createKey);
        Integer totalVendasForKey = jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda WHERE empresa_id=? AND filial_id=? AND idempotency_key=?",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), createKey);
        assertThat(totalVendasForKey).isEqualTo(1);

        // 2) 8 concurrent financial settlement (receberNoCaixa) requests sharing the exact same Idempotency-Key
        String receiveKey = "my-sale-recv-" + UUID.randomUUID();
        String receivePayload = json.writeValueAsString(Map.of(
                "pagamentos", List.of(Map.of(
                        "formaPagamentoId", fixture.formaDinheiro().getIdFormaPagamento(),
                        "valor", new BigDecimal("60.00"),
                        "numeroParcelas", 1))));

        List<Integer> receiveStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/caixa/vendas/{id}/receber", saleId)
                        .header("Authorization", bearer(caixaToken))
                        .header("Idempotency-Key", receiveKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receivePayload))
                .andReturn().getResponse().getStatus());

        assertThat(receiveStatuses.stream().filter(s -> s == 200).count()).isGreaterThanOrEqualTo(1L);
        assertThat(receiveStatuses).allMatch(s -> s == 200 || s == 409);

        // Strictly 1 persisted payment, 1 conta_receber, 1 stock movement, exact 23.5000 remaining stock
        Integer pagamentosCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda_formas_pagamento WHERE venda_id=?",
                Integer.class, saleId);
        Integer contasReceberCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM conta_receber WHERE venda_id=? AND empresa_id=? AND filial_id=?",
                Integer.class, saleId, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());
        Integer movCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE referencia_id=? AND empresa_id=? AND filial_id=?",
                Integer.class, saleId, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());
        BigDecimal remainingStock = jdbc.queryForObject(
                "SELECT quantidade_estoque FROM produtos WHERE id_produto=?",
                BigDecimal.class, prod.getIdProduto());
        BigDecimal caixaTotalVendas = jdbc.queryForObject(
                "SELECT total_vendas FROM caixa_sessao WHERE operador_login=? AND empresa_id=? AND filial_id=? AND status='ABERTO'",
                BigDecimal.class, fixture.caixa().getLogin(), fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());

        assertThat(pagamentosCount).isEqualTo(1);
        assertThat(contasReceberCount).isEqualTo(1);
        assertThat(movCount).isEqualTo(1);
        assertThat(remainingStock).isEqualByComparingTo("23.5000");
        assertThat(caixaTotalVendas).isEqualByComparingTo("60.00");
    }

    @Test
    void mysql84TransactionalRollbackIntegrity_midTransactionFailureLeavesStockSaleAndFinancialUnchanged()
            throws Exception {
        TenantFixture fixture = createIsolatedTenant("MYROLLBACK");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");
        String vendedorToken = tokenFor(fixture.vendedor(), "ROLE_VENDEDOR");
        String caixaToken = tokenFor(fixture.caixa(), "ROLE_CAIXA");

        Produto prod1 = createFractionalProduct(
                fixture, "Produto Rollback 1", uniqueBarcode("78984"), "MY-RB1-" + fixture.tag(),
                new BigDecimal("10.0000"), new BigDecimal("30.00"));
        Produto prod2 = createFractionalProduct(
                fixture, "Produto Rollback 2", uniqueBarcode("78985"), "MY-RB2-" + fixture.tag(),
                new BigDecimal("10.0000"), new BigDecimal("20.00"));

        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"MySQL Rollback\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/caixa/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("100.00"),
                                "operadorLogin", fixture.caixa().getLogin(),
                                "observacao", "Caixa Rollback"))))
                .andExpect(status().isOk());

        // Part A: Natural mid-transaction failure on item 2 after item 1 already deducted stock inside baixarEstoque
        String twoItemSaleBody = json.writeValueAsString(Map.of(
                "clienteId", fixture.cliente().getIdCliente(),
                "desconto", BigDecimal.ZERO,
                "condicaoPagamentoId", fixture.condicaoVista().getIdCondicaoPagamento(),
                "itens", List.of(
                        Map.of("produtoId", prod1.getIdProduto(), "quantidade", new BigDecimal("2.5000")),
                        Map.of("produtoId", prod2.getIdProduto(), "quantidade", new BigDecimal("4.0000"))),
                "pagamentos", List.of()));
        String twoItemResp = mvc.perform(post("/api/vendas")
                        .header("Authorization", bearer(vendedorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(twoItemSaleBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long twoItemSaleId = json.readTree(twoItemResp).get("idVenda").asLong();
        BigDecimal twoItemTotal = json.readTree(twoItemResp).get("valorTotal").decimalValue();

        // Deplete prod2 below 4.0000 so item 1 succeeds in memory/InnoDB tx and item 2 fails mid-transaction
        jdbc.update("UPDATE produtos SET quantidade_estoque = 1.0000 WHERE id_produto = ?", prod2.getIdProduto());

        String receiveTwoItemBody = json.writeValueAsString(Map.of(
                "pagamentos", List.of(Map.of(
                        "formaPagamentoId", fixture.formaDinheiro().getIdFormaPagamento(),
                        "valor", twoItemTotal,
                        "numeroParcelas", 1))));
        mvc.perform(post("/api/caixa/vendas/{id}/receber", twoItemSaleId)
                        .header("Authorization", bearer(caixaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiveTwoItemBody))
                .andExpect(status().isBadRequest());

        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?",
                BigDecimal.class, prod1.getIdProduto())).isEqualByComparingTo("10.0000");
        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?",
                BigDecimal.class, prod2.getIdProduto())).isEqualByComparingTo("1.0000");
        assertThat(jdbc.queryForObject("SELECT status_operacional FROM venda WHERE id_venda=?",
                String.class, twoItemSaleId)).isEqualTo("AGUARDANDO_CAIXA");
        assertThat(jdbc.queryForObject("SELECT estoque_movimentado FROM venda WHERE id_venda=?",
                Boolean.class, twoItemSaleId)).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conta_receber WHERE venda_id=?",
                Integer.class, twoItemSaleId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM estoque_movimentacao WHERE referencia_id=?",
                Integer.class, twoItemSaleId)).isZero();

        // Part B: Simulated mid-transaction crash AFTER full receive (stock + caixa + conta_receber + venda)
        String singleSaleBody = json.writeValueAsString(Map.of(
                "clienteId", fixture.cliente().getIdCliente(),
                "desconto", BigDecimal.ZERO,
                "condicaoPagamentoId", fixture.condicaoVista().getIdCondicaoPagamento(),
                "itens", List.of(Map.of("produtoId", prod1.getIdProduto(), "quantidade", new BigDecimal("3.2500"))),
                "pagamentos", List.of()));
        String singleResp = mvc.perform(post("/api/vendas")
                        .header("Authorization", bearer(vendedorToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(singleSaleBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long singleSaleId = json.readTree(singleResp).get("idVenda").asLong();
        BigDecimal singleTotal = json.readTree(singleResp).get("valorTotal").decimalValue();

        MockHttpServletRequest cashierReq = new MockHttpServletRequest();
        cashierReq.addHeader("Authorization", bearer(caixaToken));
        RecebimentoVendaRequestDTO recvDto = new RecebimentoVendaRequestDTO(
                fixture.formaDinheiro().getIdFormaPagamento(), singleTotal, 1);

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            vendaService.receberNoCaixa(
                    singleSaleId, recvDto,
                    fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), cashierReq);
            // Force flush so InnoDB actually executes UPDATE produtos, INSERT conta_receber, caixa_movimentacao
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conta_receber WHERE venda_id=?",
                    Integer.class, singleSaleId)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?",
                    BigDecimal.class, prod1.getIdProduto())).isEqualByComparingTo("6.7500");
            throw new IllegalStateException("Simulated mid-transaction crash after financial posting");
        })).isInstanceOf(IllegalStateException.class);

        // Verify complete InnoDB rollback across stock, sale, payments, financial, and caixa tables
        assertThat(jdbc.queryForObject("SELECT quantidade_estoque FROM produtos WHERE id_produto=?",
                BigDecimal.class, prod1.getIdProduto())).isEqualByComparingTo("10.0000");
        assertThat(jdbc.queryForObject("SELECT status_operacional FROM venda WHERE id_venda=?",
                String.class, singleSaleId)).isEqualTo("AGUARDANDO_CAIXA");
        assertThat(jdbc.queryForObject("SELECT estoque_movimentado FROM venda WHERE id_venda=?",
                Boolean.class, singleSaleId)).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM venda_formas_pagamento WHERE venda_id=?",
                Integer.class, singleSaleId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM conta_receber WHERE venda_id=?",
                Integer.class, singleSaleId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM estoque_movimentacao WHERE referencia_id=?",
                Integer.class, singleSaleId)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT total_vendas FROM caixa_sessao WHERE operador_login=? AND empresa_id=? AND filial_id=? AND status='ABERTO'",
                BigDecimal.class, fixture.caixa().getLogin(), fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial()))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void mysql84BidirectionalStockTransfers_zeroDeadlocksAndExactConservation() throws Exception {
        TenantFixture fixture = createIsolatedTenant("MYXFER");
        Filial filial2 = new Filial();
        filial2.setEmpresa(fixture.empresa());
        filial2.setNome("Filial MySQL 2 " + fixture.tag());
        filial2.setCodigo("MYF2-" + fixture.tag().substring(0, Math.min(12, fixture.tag().length())));
        filial2.setCnpj(fixture.empresa().getCnpj().substring(0, 8) + "000262");
        filial2.setMatriz(false);
        filial2.setStatus(1);
        filial2 = filialRepository.save(filial2);

        filialAccessGuardService.concederAcessoFilial(
                fixture.gerente().getIdUsuario(), fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());
        filialAccessGuardService.concederAcessoFilial(
                fixture.gerente().getIdUsuario(), fixture.empresa().getIdEmpresa(), filial2.getIdFilial());

        String sharedSku = "MY-XFER-" + fixture.tag();
        String sharedEan = uniqueBarcode("78983");
        Produto prodA = createFractionalProduct(
                fixture, "Cabo Transferencia A", sharedEan, sharedSku,
                new BigDecimal("100.0000"), new BigDecimal("20.00"));

        Produto prodB = new Produto();
        prodB.setDescricao("Cabo Transferencia B");
        prodB.setCodigoBarras(sharedEan);
        prodB.setCodigoInterno(sharedSku);
        prodB.setCusto(new BigDecimal("10.0000"));
        prodB.setValorVenda(new BigDecimal("20.00"));
        prodB.setQuantidadeEstoque(new BigDecimal("100.0000"));
        prodB.setQuantidadeReservada(BigDecimal.ZERO);
        prodB.setEstoqueMinimo(BigDecimal.ONE);
        prodB.setUnidadeMedida("M");
        prodB.setUnidadeCompra("M");
        prodB.setUnidadeVenda("M");
        prodB.setFatorConversaoCompra(BigDecimal.ONE);
        prodB.setPermiteVendaFracionada(true);
        prodB.setCasasDecimaisQuantidade(4);
        prodB.setStatus(1);
        prodB.setEmpresaId(fixture.empresa().getIdEmpresa());
        prodB.setFilialId(filial2.getIdFilial());
        prodB.setCategoria(fixture.categoria());
        prodB = produtoRepository.save(prodB);
        assertThat(prodA.getIdProduto()).isLessThan(prodB.getIdProduto());

        Long prodAId = prodA.getIdProduto();
        Long prodBId = prodB.getIdProduto();
        Long filial1Id = fixture.filial().getIdFilial();
        Long filial2Id = filial2.getIdFilial();

        String tokenF1 = tokenFor(fixture.gerente(), "ROLE_GERENTE");
        String tokenF2 = jwtTokenService.issueAccessToken(
                fixture.gerente().getIdUsuario(),
                fixture.gerente().getNome(),
                fixture.gerente().getLogin(),
                List.of("ROLE_GERENTE"),
                fixture.empresa().getIdEmpresa(),
                filial2Id,
                Duration.ofMinutes(15));

        List<Integer> statuses = runConcurrently(12, idx -> {
            boolean aToB = (idx % 2 == 0);
            String body = json.writeValueAsString(Map.of(
                    "produtoId", aToB ? prodAId : prodBId,
                    "tipo", "TRANSFERENCIA",
                    "quantidade", new BigDecimal("2.5000"),
                    "filialDestinoId", aToB ? filial2Id : filial1Id,
                    "produtoDestinoId", aToB ? prodBId : prodAId,
                    "motivo", "MySQL bidirecional #" + idx));
            return mvc.perform(post("/api/estoque/movimentacoes")
                            .header("Authorization", bearer(aToB ? tokenF1 : tokenF2))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn().getResponse().getStatus();
        });

        assertThat(statuses).hasSize(12).allMatch(s -> s == 201);
        BigDecimal saldoA = jdbc.queryForObject(
                "SELECT quantidade_estoque FROM produtos WHERE id_produto = ?", BigDecimal.class, prodAId);
        BigDecimal saldoB = jdbc.queryForObject(
                "SELECT quantidade_estoque FROM produtos WHERE id_produto = ?", BigDecimal.class, prodBId);
        assertThat(saldoA.add(saldoB)).isEqualByComparingTo("200.0000");
        assertThat(saldoA).isEqualByComparingTo("100.0000");
        assertThat(saldoB).isEqualByComparingTo("100.0000");
    }

    private <T> List<T> runConcurrently(int threads, IntFunctionThrowing<T> taskFactory) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                Callable<T> task = () -> {
                    ready.countDown();
                    assertThat(start.await(15, TimeUnit.SECONDS)).isTrue();
                    return taskFactory.apply(idx);
                };
                futures.add(pool.submit(task));
            }
            assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<T> results = new ArrayList<>(threads);
            for (Future<T> f : futures) {
                results.add(f.get(45, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @FunctionalInterface
    private interface IntFunctionThrowing<T> {
        T apply(int index) throws Exception;
    }

    private TenantFixture createIsolatedTenant(String prefix) {
        int seq = TENANT_SEQ.incrementAndGet();
        String tag = prefix + "_" + seq + "_" + UUID.randomUUID().toString().substring(0, 6);
        String cnpjSuffix = String.format("%06d", 200000 + seq);

        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa MySQL QA " + tag);
        emp.setNomeFantasia("MySQL QA " + tag);
        emp.setCnpj("88" + cnpjSuffix + "000181");
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Filial MySQL QA " + tag);
        fil.setCodigo("MYQA-" + seq);
        fil.setCnpj("88" + cnpjSuffix + "000181");
        fil.setRazaoSocial("Filial MySQL QA " + tag);
        fil.setNomeFantasia("Filial MySQL QA " + tag);
        fil.setMatriz(true);
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        Perfil pGerente = ensurePerfil("GERENTE");
        Perfil pVendedor = ensurePerfil("VENDEDOR");
        Perfil pCaixa = ensurePerfil("CAIXA");

        Usuario gerente = createUsuario("ger_" + tag, "Gerente " + tag, pGerente, emp.getIdEmpresa(), fil.getIdFilial());
        Usuario vendedor = createUsuario("ven_" + tag, "Vendedor " + tag, pVendedor, emp.getIdEmpresa(), fil.getIdFilial());
        Usuario caixa = createUsuario("cxa_" + tag, "Caixa " + tag, pCaixa, emp.getIdEmpresa(), fil.getIdFilial());

        Categoria cat = new Categoria();
        cat.setDescricao("Categoria " + tag);
        cat.setStatus(1);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(fil.getIdFilial());
        cat = categoriaRepository.save(cat);

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente " + tag);
        cli.setNomeFantasia("Cliente " + tag);
        cli.setTipoDocumento(1);
        cli.setCpfCnpj("22233344" + String.format("%03d", seq % 1000));
        cli.setTelefone("61999990000");
        cli.setEmail("cli." + tag.toLowerCase() + "@example.invalid");
        cli.setDataCadastro(LocalDateTime.now());
        cli.setStatus(1);
        cli.setEmpresaId(emp.getIdEmpresa());
        cli.setFilialId(fil.getIdFilial());
        cli = clienteRepository.save(cli);

        FormaPagamento fp = new FormaPagamento();
        fp.setNome("Dinheiro");
        fp.setDescricao("Dinheiro MySQL QA");
        fp.setTipoPagamento(1);
        fp.setModalidadePadrao("DINHEIRO");
        fp.setAceitaTroco(true);
        fp.setBaixaAutomatica(true);
        fp.setGeraRecebivel(false);
        fp.setPermiteParcelamento(false);
        fp.setMaxParcelas(1);
        fp.setPrazoRepasseDias(0);
        fp.setTaxaPercentualPadrao(BigDecimal.ZERO);
        fp.setStatus(1);
        fp.setEmpresaId(emp.getIdEmpresa());
        fp.setFilialId(fil.getIdFilial());
        fp = formaPagamentoRepository.save(fp);

        CondicaoPagamento cp = new CondicaoPagamento();
        cp.setNome("A vista");
        cp.setTipoPagamento("A_VISTA");
        cp.setQuantidadeParcelas(1);
        cp.setPrazoDias(0);
        cp.setPercentual(new BigDecimal("100.0000"));
        cp.setRestricoes("MYQA");
        cp.setEmpresaId(emp.getIdEmpresa());
        cp.setFilialId(fil.getIdFilial());
        cp.setStatus(1);
        cp = condicaoPagamentoRepository.save(cp);

        return new TenantFixture(tag, emp, fil, gerente, vendedor, caixa, cat, cli, fp, cp);
    }

    private Perfil ensurePerfil(String nome) {
        return perfilRepository.findByNome(nome).orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome(nome);
            p.setStatus(1);
            return perfilRepository.save(p);
        });
    }

    private Usuario createUsuario(String login, String nome, Perfil perfil, Long empresaId, Long filialId) {
        Usuario u = new Usuario();
        u.setLogin(login.toLowerCase());
        u.setNome(nome);
        u.setSenha(passwordEncoder.encode("apex_test_only_pwd"));
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(empresaId);
        u.setFilialId(filialId);
        u.setPerfil(perfil);
        return usuarioRepository.save(u);
    }

    private Produto createFractionalProduct(
            TenantFixture fixture,
            String descricao,
            String codigoBarras,
            String codigoInterno,
            BigDecimal estoque,
            BigDecimal preco) {
        Produto p = new Produto();
        p.setDescricao(descricao);
        p.setCodigoBarras(codigoBarras);
        p.setCodigoInterno(codigoInterno);
        p.setCusto(preco.multiply(new BigDecimal("0.50")));
        p.setValorVenda(preco);
        p.setQuantidadeEstoque(estoque);
        p.setQuantidadeReservada(BigDecimal.ZERO);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setUnidadeMedida("M");
        p.setUnidadeCompra("M");
        p.setUnidadeVenda("M");
        p.setFatorConversaoCompra(BigDecimal.ONE);
        p.setPermiteVendaFracionada(true);
        p.setCasasDecimaisQuantidade(4);
        p.setStatus(1);
        p.setEmpresaId(fixture.empresa().getIdEmpresa());
        p.setFilialId(fixture.filial().getIdFilial());
        p.setCategoria(fixture.categoria());
        return produtoRepository.save(p);
    }

    private static String uniqueBarcode(String prefix5) {
        return prefix5 + String.format("%08d", Math.abs(UUID.randomUUID().hashCode()) % 100_000_000);
    }

    private String tokenFor(Usuario user, String role) {
        return jwtTokenService.issueAccessToken(
                user.getIdUsuario(),
                user.getNome(),
                user.getLogin(),
                List.of(role),
                user.getEmpresaId(),
                user.getFilialId(),
                Duration.ofMinutes(15));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private record TenantFixture(
            String tag,
            Empresa empresa,
            Filial filial,
            Usuario gerente,
            Usuario vendedor,
            Usuario caixa,
            Categoria categoria,
            Cliente cliente,
            FormaPagamento formaDinheiro,
            CondicaoPagamento condicaoVista) {
    }
}
