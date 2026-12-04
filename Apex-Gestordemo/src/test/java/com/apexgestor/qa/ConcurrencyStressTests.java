package com.apexgestor.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.apexgestor.pagamentos.pix.PixWebhookSignatureVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Testes reais de estresse e concorrencia multi-thread com ExecutorService + CountDownLatch.
 * Prova ausencia de deadlocks AB-BA, unicidade de abertura de caixa/sessao,
 * precisao decimal em baixas fracionadas de estoque e idempotencia sob corrida.
 */
@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_qa_conc;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false",
                "apex.pagamentos.pix.webhook-hmac-secret=test-only-pix-webhook-hmac-key-32"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class ConcurrencyStressTests {

    private static final AtomicInteger TENANT_SEQ = new AtomicInteger(1);

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private PixWebhookSignatureVerifier pixWebhookSignatureVerifier;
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
    void concurrentCaixaOperacaoFilialAndSessaoOpening_tenThreads_exactlyOneSucceedsZeroDeadlocks() throws Exception {
        TenantFixture fixture = createIsolatedTenant("OPCAIXA");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");

        // 1) 10 threads calling POST /api/caixa/operacao/abrir concurrently
        List<Integer> opStatuses = runConcurrently(10, idx -> mvc.perform(
                post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Concorrencia filial " + idx + "\"}"))
                .andReturn()
                .getResponse()
                .getStatus());

        long opSuccess = opStatuses.stream().filter(s -> s == 201).count();
        long opConflicts = opStatuses.stream().filter(s -> s == 409).count();
        assertThat(opSuccess).as("Exact 1 operacao filial open must succeed: %s", opStatuses).isEqualTo(1L);
        assertThat(opConflicts).as("Remaining 9 operacao filial opens must get 409 Conflict: %s", opStatuses).isEqualTo(9L);
        Integer openOps = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_operacao_filial WHERE empresa_id=? AND filial_id=? AND status='ABERTA'",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial());
        assertThat(openOps).isEqualTo(1);

        // 2) Create 1 terminal and 10 distinct cashier operators; 10 threads open session on same terminal concurrently
        String termResp = mvc.perform(post("/api/caixa/terminais")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"TERM-CONC-1\",\"nome\":\"Terminal Concorrente\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long terminalId = json.readTree(termResp).get("idCaixaTerminal").asLong();

        Perfil perfilCaixa = ensurePerfil("CAIXA");
        List<String> operatorLogins = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Usuario opUser = createUsuario(
                    "conc_cx_" + fixture.tag() + "_" + i,
                    "Operador Concorrente " + i,
                    perfilCaixa,
                    fixture.empresa().getIdEmpresa(),
                    fixture.filial().getIdFilial());
            operatorLogins.add(opUser.getLogin());
        }

        List<Integer> sessaoStatuses = runConcurrently(10, idx -> mvc.perform(
                post("/api/caixa/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("150.00"),
                                "operadorLogin", operatorLogins.get(idx),
                                "terminalId", terminalId,
                                "observacao", "Abertura concorrente " + idx))))
                .andReturn()
                .getResponse()
                .getStatus());

        long sessaoSuccess = sessaoStatuses.stream().filter(s -> s == 200).count();
        long sessaoConflicts = sessaoStatuses.stream().filter(s -> s == 409 || s == 400).count();
        assertThat(sessaoSuccess).as("Exact 1 caixa session open must succeed: %s", sessaoStatuses).isEqualTo(1L);
        assertThat(sessaoConflicts).as("Remaining 9 session opens must receive controlled conflict: %s", sessaoStatuses).isEqualTo(9L);
        Integer openSessions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_sessao WHERE empresa_id=? AND filial_id=? AND terminal_id=? AND status='ABERTO'",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), terminalId);
        assertThat(openSessions).isEqualTo(1);
    }

    @Test
    void concurrentSwappedOrderVendaAndFractionalStockDeduction_zeroAbBaDeadlocksAndExactBigDecimalStock() throws Exception {
        TenantFixture fixture = createIsolatedTenant("SWAPSTOCK");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");
        String vendedorToken = tokenFor(fixture.vendedor(), "ROLE_VENDEDOR");

        Produto prodA = createFractionalProduct(fixture, "Tecido Linho A", "7899911000011", "INT-A-" + fixture.tag(), new BigDecimal("100.0000"), new BigDecimal("20.00"));
        Produto prodB = createFractionalProduct(fixture, "Cabo Flexivel B", "7899911000022", "INT-B-" + fixture.tag(), new BigDecimal("100.0000"), new BigDecimal("10.00"));
        assertThat(prodA.getIdProduto()).isLessThan(prodB.getIdProduto());

        // Open branch operation and 8 dedicated cashier sessions (1 per thread) so all 8 receiving transactions
        // contend simultaneously on Produto A and Produto B locks in opposite input order.
        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Operacao Swapped Stock\"}"))
                .andExpect(status().isCreated());

        int threadCount = 8;
        Perfil perfilCaixa = ensurePerfil("CAIXA");
        List<String> caixaTokens = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            Usuario cx = createUsuario(
                    "cx_swap_" + fixture.tag() + "_" + i,
                    "Caixa Swap " + i,
                    perfilCaixa,
                    fixture.empresa().getIdEmpresa(),
                    fixture.filial().getIdFilial());
            mvc.perform(post("/api/caixa/abrir")
                            .header("Authorization", bearer(gerenteToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "valor", new BigDecimal("100.00"),
                                    "operadorLogin", cx.getLogin(),
                                    "observacao", "Sessao " + i))))
                    .andExpect(status().isOk());
            caixaTokens.add(tokenFor(cx, "ROLE_CAIXA"));
        }

        List<String> outcomes = runConcurrently(threadCount, idx -> {
            boolean orderAB = (idx % 2 == 0);
            List<Map<String, Object>> items = orderAB
                    ? List.of(
                            Map.of("produtoId", prodA.getIdProduto(), "quantidade", new BigDecimal("1.5000"), "unidadeVenda", "M"),
                            Map.of("produtoId", prodB.getIdProduto(), "quantidade", new BigDecimal("2.2500"), "unidadeVenda", "M"))
                    : List.of(
                            Map.of("produtoId", prodB.getIdProduto(), "quantidade", new BigDecimal("0.7500"), "unidadeVenda", "M"),
                            Map.of("produtoId", prodA.getIdProduto(), "quantidade", new BigDecimal("0.5000"), "unidadeVenda", "M"));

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
            while (recvStatus == 409 && retries < 15) {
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

        // 4 * 1.5000 + 4 * 0.5000 = 8.0000 deducted from A => 92.0000 remaining
        // 4 * 2.2500 + 4 * 0.7500 = 12.0000 deducted from B => 88.0000 remaining
        BigDecimal stockA = produtoRepository.findById(prodA.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        BigDecimal stockB = produtoRepository.findById(prodB.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        assertThat(stockA).isEqualByComparingTo("92.0000");
        assertThat(stockB).isEqualByComparingTo("88.0000");

        Integer movimentos = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE empresa_id=? AND filial_id=? AND produto_id IN (?,?)",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(),
                prodA.getIdProduto(), prodB.getIdProduto());
        assertThat(movimentos).isEqualTo(16);
    }

    @Test
    void concurrentIdempotency_vendaEmissaoFiscalAndPixWebhook_eightThreadsSameKey_singlePersistedRecord() throws Exception {
        TenantFixture fixture = createIsolatedTenant("IDEMP8");
        String gerenteToken = tokenFor(fixture.gerente(), "ROLE_GERENTE");
        String vendedorToken = tokenFor(fixture.vendedor(), "ROLE_VENDEDOR");
        String caixaToken = tokenFor(fixture.caixa(), "ROLE_CAIXA");

        Produto prod = createFractionalProduct(fixture, "Item Idempotente", "7899922000011", "IDP-" + fixture.tag(), new BigDecimal("50.0000"), new BigDecimal("25.00"));

        // --- A) 8 concurrent Venda creations with identical Idempotency-Key ---
        String vendaKey = "qa-venda-idemp-" + UUID.randomUUID();
        String vendaPayload = json.writeValueAsString(Map.of(
                "clienteId", fixture.cliente().getIdCliente(),
                "desconto", BigDecimal.ZERO,
                "condicaoPagamentoId", fixture.condicaoVista().getIdCondicaoPagamento(),
                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.0000"))),
                "pagamentos", List.of()));

        List<Integer> vendaStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/vendas")
                        .header("Authorization", bearer(vendedorToken))
                        .header("Idempotency-Key", vendaKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vendaPayload))
                .andReturn().getResponse().getStatus());

        assertThat(vendaStatuses.stream().filter(s -> s == 201).count()).isGreaterThanOrEqualTo(1L);
        assertThat(vendaStatuses).allMatch(s -> s == 201 || s == 409);
        Integer vendaCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda WHERE empresa_id=? AND filial_id=? AND idempotency_key=?",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), vendaKey);
        assertThat(vendaCount).isEqualTo(1);

        // --- B) 8 concurrent EmissaoFiscal calls with identical Idempotency-Key ---
        String cfgBody = json.writeValueAsString(Map.ofEntries(
                Map.entry("crt", 1),
                Map.entry("uf", "SP"),
                Map.entry("codigoMunicipioIbge", "3550308"),
                Map.entry("cidade", "Sao Paulo"),
                Map.entry("logradouro", "Av Paulista"),
                Map.entry("numero", "100"),
                Map.entry("bairro", "Centro"),
                Map.entry("cep", "01310100"),
                Map.entry("ambienteFiscal", "HOMOLOGACAO"),
                Map.entry("provedorFiscal", "HOMOLOGACAO_SIMULADA"),
                Map.entry("qrcodeVersao", "3.00"),
                Map.entry("habilitarReformaTributaria", false)));
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(gerenteToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cfgBody))
                .andExpect(status().isOk());

        byte[] p12Bytes = generateSelfSignedP12Bytes(
                "FILIAL CONC:" + fixture.filial().getCnpj(), "apex_test_only_pwd", 90);
        MockMultipartFile pfxPart = new MockMultipartFile("file", "cert.p12", "application/x-pkcs12", p12Bytes);
        mvc.perform(multipart("/api/v1/fiscal/certificados/a1")
                        .file(pfxPart)
                        .param("senha", "apex_test_only_pwd")
                        .header("Authorization", bearer(gerenteToken)))
                .andExpect(status().isCreated());

        String fiscalKey = "qa-nfe-idemp-" + UUID.randomUUID();
        String nfePayload = json.writeValueAsString(Map.ofEntries(
                Map.entry("modelo", "55"),
                Map.entry("naturezaOperacao", "VENDA DE MERCADORIA"),
                Map.entry("idempotencyKey", fiscalKey),
                Map.entry("destinatario", Map.of(
                        "cpfCnpj", "12345678909",
                        "nomeRazao", "Consumidor Concorrencia",
                        "indIeDest", 9,
                        "uf", "SP",
                        "codigoMunicipioIbge", "3550308",
                        "cidade", "Sao Paulo",
                        "logradouro", "Rua Teste",
                        "numero", "10",
                        "bairro", "Centro",
                        "cep", "01001000")),
                Map.entry("itens", List.of(Map.of(
                        "produtoId", prod.getIdProduto(),
                        "codigoProduto", prod.getCodigoInterno(),
                        "descricao", prod.getDescricao(),
                        "ncm", "61091000",
                        "cfop", "5102",
                        "unidade", "M",
                        "quantidade", new BigDecimal("1.0000"),
                        "valorUnitario", new BigDecimal("25.0000")))),
                Map.entry("pagamentos", List.of(Map.of(
                        "meioPagamentoSefaz", "01",
                        "valorPago", new BigDecimal("25.00"))))));

        List<Integer> fiscalStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/v1/fiscal/notas/emitir")
                        .header("Authorization", bearer(gerenteToken))
                        .header("Idempotency-Key", fiscalKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nfePayload))
                .andReturn().getResponse().getStatus());

        assertThat(fiscalStatuses.stream().filter(s -> s == 201).count()).isGreaterThanOrEqualTo(1L);
        assertThat(fiscalStatuses).allMatch(s -> s == 201 || s == 409);
        Integer fiscalCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM nota_fiscal_saida WHERE empresa_id=? AND filial_id=? AND idempotency_key=?",
                Integer.class, fixture.empresa().getIdEmpresa(), fixture.filial().getIdFilial(), fiscalKey);
        assertThat(fiscalCount).isEqualTo(1);

        // --- C) 8 concurrent PixWebhook calls with identical webhookIdempotencyKey ---
        String pixCreateBody = json.writeValueAsString(Map.of(
                "chavePix", "11999998888",
                "nomeRecebedor", "Apex Concorrencia",
                "cidadeRecebedor", "Brasilia",
                "valor", new BigDecimal("49.90"),
                "provedor", "SANDBOX",
                "idempotencyKey", "qa-pix-create-" + UUID.randomUUID()));
        String pixResp = mvc.perform(post("/api/v1/pagamentos/pix/cobrancas")
                        .header("Authorization", bearer(caixaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pixCreateBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode pixNode = json.readTree(pixResp);
        long pixId = pixNode.get("id").asLong();
        String txid = pixNode.get("txid").asText();

        String e2eId = "E" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        String webhookKey = "qa-pix-wh-" + UUID.randomUUID();
        String canonical = txid + "|" + e2eId + "|49.90";
        String signature = "sha256=" + pixWebhookSignatureVerifier.computeHmacHex("test-only-pix-webhook-hmac-key-32", canonical);
        String webhookBody = json.writeValueAsString(Map.of(
                "txid", txid,
                "e2eId", e2eId,
                "valorPago", new BigDecimal("49.90"),
                "pagadorNome", "Pagador Concorrente",
                "pagadorDocumento", "12345678909",
                "webhookIdempotencyKey", webhookKey));

        List<Integer> whStatuses = runConcurrently(8, idx -> mvc.perform(
                post("/api/v1/pagamentos/pix/webhook")
                        .header("Authorization", bearer(caixaToken))
                        .header("X-Pix-Signature", signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andReturn().getResponse().getStatus());

        assertThat(whStatuses.stream().filter(s -> s == 200).count()).isGreaterThanOrEqualTo(1L);
        assertThat(whStatuses).allMatch(s -> s == 200 || s == 409);

        String pixStatus = jdbc.queryForObject(
                "SELECT status FROM pix_cobranca WHERE id_pix_cobranca=?",
                String.class, pixId);
        Long pixVersion = jdbc.queryForObject(
                "SELECT version FROM pix_cobranca WHERE id_pix_cobranca=?",
                Long.class, pixId);
        String persistedE2eId = jdbc.queryForObject(
                "SELECT e2e_id FROM pix_cobranca WHERE id_pix_cobranca=?",
                String.class, pixId);
        assertThat(pixStatus).isEqualTo("CONCLUIDA");
        assertThat(pixVersion).isEqualTo(1L);
        assertThat(persistedE2eId).isEqualTo(e2eId);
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
                results.add(f.get(30, TimeUnit.SECONDS));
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
        String cnpjSuffix = String.format("%06d", 100000 + seq);

        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa QA " + tag);
        emp.setNomeFantasia("QA " + tag);
        emp.setCnpj("99" + cnpjSuffix + "000181");
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Filial QA " + tag);
        fil.setCodigo("QA-" + seq);
        fil.setCnpj("99" + cnpjSuffix + "000181");
        fil.setRazaoSocial("Filial QA " + tag);
        fil.setNomeFantasia("Filial QA " + tag);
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
        cli.setCpfCnpj("11122233" + String.format("%03d", seq % 1000));
        cli.setTelefone("61999990000");
        cli.setEmail("cli." + tag.toLowerCase() + "@example.invalid");
        cli.setDataCadastro(LocalDateTime.now());
        cli.setStatus(1);
        cli.setEmpresaId(emp.getIdEmpresa());
        cli.setFilialId(fil.getIdFilial());
        cli = clienteRepository.save(cli);

        FormaPagamento fp = new FormaPagamento();
        fp.setNome("Dinheiro");
        fp.setDescricao("Dinheiro QA");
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
        cp.setRestricoes("QA");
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

    private static byte[] generateSelfSignedP12Bytes(String cnWithCnpj, String password, int validityDays) throws Exception {
        Path tempDir = Files.createTempDirectory("apex-qa-p12-");
        Path p12File = tempDir.resolve("test-cert.p12");
        Files.deleteIfExists(p12File);
        try {
            String keytoolBin = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
            Process process = new ProcessBuilder(
                    keytoolBin, "-genkeypair", "-alias", "apex-a1-test", "-keyalg", "RSA", "-keysize", "2048",
                    "-sigalg", "SHA256withRSA", "-dname", "CN=" + cnWithCnpj + ", O=Apex Gestor Teste, C=BR",
                    "-validity", String.valueOf(Math.max(1, validityDays)), "-storetype", "PKCS12",
                    "-keystore", p12File.toAbsolutePath().toString(), "-storepass", password, "-keypass", password)
                    .redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            if (process.waitFor() != 0) {
                throw new IllegalStateException("keytool falhou: " + output);
            }
            return Files.readAllBytes(p12File);
        } finally {
            Files.deleteIfExists(p12File);
            Files.deleteIfExists(tempDir);
        }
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
