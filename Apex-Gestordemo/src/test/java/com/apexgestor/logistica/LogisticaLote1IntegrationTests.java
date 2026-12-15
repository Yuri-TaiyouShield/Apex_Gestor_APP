package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Categoria;
import Model.Cliente;
import Model.CondicaoPagamento;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Endereco;
import Model.Filial;
import Model.FormaPagamento;
import Model.Fornecedor;
import Model.Perfil;
import Model.Produto;
import Model.Usuario;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.CondicaoPagamentoRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EnderecoRepository;
import Repository.FilialRepository;
import Repository.FormaPagamentoRepository;
import Repository.FornecedorRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Repository.EmpresaRepository;
import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_logistica_lote1;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LogisticaLote1IntegrationTests {

    private static final AtomicInteger TENANT_SEQ = new AtomicInteger(100);

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private EmpresaPlanoLicencaRepository planoRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private EnderecoRepository enderecoRepository;
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;
    @Autowired private CondicaoPagamentoRepository condicaoPagamentoRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cenario3_split40_30_30_e3ModalidadesHibridasSemExcederSaldoVendido() throws Exception {
        TenantFixture fx = criarTenant("SPLIT", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");

        Produto prod = criarProduto(fx, "Porcelanato 80x80", new BigDecimal("100.0000"), new BigDecimal("120.00"),
                new BigDecimal("12.0000"), new BigDecimal("0.030000"), false, true);
        Endereco end = criarEndereco(fx, "Rua das Flores", "70000-000");

        long janelaId = criarJanela(tokGerente, "MANHA-01", "Manha 08-12", "08:00", "12:00", 5);
        long regiaoId = criarRegiao(tokGerente, "REG-CENTRO", "Centro", new BigDecimal("35.00"));
        LocalDate dataEntrega = LocalDate.now().plusDays(2);

        // Cria venda com 100 unidades (reservarEstoque=true pre-caixa)
        MvcResult vendaRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", fx.cliente.getIdCliente()),
                                Map.entry("desconto", BigDecimal.ZERO),
                                Map.entry("tipoEntrega", "HIBRIDO"),
                                Map.entry("enderecoEntregaId", end.getIdEndereco()),
                                Map.entry("reservarEstoque", true),
                                Map.entry("itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("100.0000"))))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();

        // Agendamento hibrido em chamada unica: 40 RETIRADA_IMEDIATA / 30 RETIRADA_EXPEDICAO / 30 ENTREGA_DOMICILIO
        String idempKey = "split-403030-" + UUID.randomUUID();
        String splitPayload = json.writeValueAsString(Map.ofEntries(
                Map.entry("vendaId", vendaId),
                Map.entry("dataAgendada", dataEntrega.toString()),
                Map.entry("janelaId", janelaId),
                Map.entry("regiaoId", regiaoId),
                Map.entry("enderecoEntregaId", end.getIdEndereco()),
                Map.entry("itens", List.of(
                        Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("40.0000"), "modalidade", "RETIRADA_IMEDIATA"),
                        Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("30.0000"), "modalidade", "RETIRADA_EXPEDICAO"),
                        Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("30.0000"), "modalidade", "ENTREGA_DOMICILIO")))));

        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(splitPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desdobramentos.length()").value(3))
                .andReturn();

        JsonNode agJson = json.readTree(agRes.getResponse().getContentAsString());
        List<String> modalidadesDesdobradas = new ArrayList<>();
        agJson.get("desdobramentos").forEach(node -> modalidadesDesdobradas.add(node.get("modalidade").asText()));
        assertThat(modalidadesDesdobradas)
                .containsExactlyInAnyOrder("ENTREGA_DOMICILIO", "RETIRADA_EXPEDICAO", "RETIRADA_IMEDIATA");

        // Replay com mesma Idempotency-Key retorna os mesmos 3 desdobramentos sem duplicar
        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .header("Idempotency-Key", idempKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(splitPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(agJson.get("id").asLong()))
                .andExpect(jsonPath("$.desdobramentos.length()").value(3));

        // Tentativa de agendar +1 unidade alem das 100 vendidas -> 400 Bad Request
        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "RETIRADA_IMEDIATA",
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cenario8_concorrenciaUltimoSlotEUltimoEstoqueSobLockPessimista() throws Exception {
        TenantFixture fx = criarTenant("CONC", "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");

        // Parte A: 2 threads disputam o ULTIMO slot (capacidadePedidos = 1)
        long janelaId = criarJanela(tokGerente, "LAST-SLOT", "Janela 1 Vaga", "13:00", "17:00", 1);
        long regiaoId = criarRegiao(tokGerente, "REG-LAST", "Regiao Unica", new BigDecimal("20.00"));
        LocalDate dataSlot = LocalDate.now().plusDays(3);

        Produto prodSlot = criarProduto(fx, "Cimento 50kg", new BigDecimal("100.0000"), new BigDecimal("35.00"),
                new BigDecimal("50.0000"), new BigDecimal("0.040000"), true, false);
        long venda1 = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prodSlot.getIdProduto(), new BigDecimal("2.0000"), false);
        long venda2 = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prodSlot.getIdProduto(), new BigDecimal("2.0000"), false);
        List<Long> vendasSlot = List.of(venda1, venda2);

        List<Integer> slotStatuses = runConcurrently(2, idx -> mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendasSlot.get(idx),
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", dataSlot.toString(),
                                "janelaId", janelaId,
                                "regiaoId", regiaoId,
                                "itens", List.of(Map.of(
                                        "produtoId", prodSlot.getIdProduto(),
                                        "quantidade", new BigDecimal("2.0000")))))))
                .andReturn().getResponse().getStatus());

        assertThat(slotStatuses.stream().filter(s -> s == 201).count()).isEqualTo(1L);
        assertThat(slotStatuses.stream().filter(s -> s == 409).count()).isEqualTo(1L);

        Integer alocados = jdbc.queryForObject(
                "SELECT pedidos_alocados FROM logistica_capacidade_dia WHERE empresa_id=? AND filial_id=? AND data_entrega=? AND janela_id=?",
                Integer.class, fx.empresa.getIdEmpresa(), fx.filial.getIdFilial(), dataSlot, janelaId);
        assertThat(alocados).isEqualTo(1);

        // Parte B: 2 threads disputam as ULTIMAS 5 unidades de estoque reservado pre-caixa
        Produto prodUltimo = criarProduto(fx, "Argamassa ACIII", new BigDecimal("5.0000"), new BigDecimal("42.00"),
                new BigDecimal("20.0000"), new BigDecimal("0.020000"), false, true);
        List<Integer> stockStatuses = runConcurrently(2, idx -> mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "reservarEstoque", true,
                                "itens", List.of(Map.of(
                                        "produtoId", prodUltimo.getIdProduto(),
                                        "quantidade", new BigDecimal("5.0000")))))))
                .andReturn().getResponse().getStatus());

        assertThat(stockStatuses.stream().filter(s -> s == 201).count()).isEqualTo(1L);
        assertThat(stockStatuses.stream().filter(s -> s == 400).count()).isEqualTo(1L);

        Produto prodRecarregado = produtoRepository.findById(prodUltimo.getIdProduto()).orElseThrow();
        assertThat(prodRecarregado.getQuantidadeEstoque()).isEqualByComparingTo("5.0000");
        assertThat(prodRecarregado.getQuantidadeReservada()).isEqualByComparingTo("5.0000");
    }

    @Test
    void cenario9_multitenantAntiIdorLicenciamentoERbac() throws Exception {
        TenantFixture tenantEssential = criarTenant("ESS", "ESSENTIAL", "BASIC_PRICING,FINANCIAL_CORE");
        TenantFixture tenantA = criarTenant("TA", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture tenantB = criarTenant("TB", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");

        String tokEssential = token(tenantEssential.gerente, "ROLE_GERENTE");
        String tokGerenteA = token(tenantA.gerente, "ROLE_GERENTE");
        String tokGerenteB = token(tenantB.gerente, "ROLE_GERENTE");

        Usuario motorista = criarUsuario("mot_" + tenantA.tag, "Motorista A", ensurePerfil("MOTORISTA"),
                tenantA.empresa.getIdEmpresa(), tenantA.filial.getIdFilial());
        String tokMotorista = token(motorista, "ROLE_MOTORISTA");

        // 1. Plano ESSENTIAL bloqueado com 403 FEATURE_NOT_LICENSED
        mvc.perform(get("/api/v1/logistica/parametros")
                        .header("Authorization", bearer(tokEssential)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FEATURE_NOT_LICENSED"))
                .andExpect(jsonPath("$.feature").value("LOGISTICS_DELIVERY"));

        // 2. MOTORISTA pode ver disponibilidade, mas nao pode criar veiculo (403)
        mvc.perform(get("/api/v1/logistica/disponibilidade")
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/logistica/veiculos")
                        .header("Authorization", bearer(tokMotorista))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "placa", "MOT1A23",
                                "modelo", "VUC",
                                "capacidadePesoKg", new BigDecimal("3000.00"),
                                "capacidadeVolumeM3", new BigDecimal("15.00")))))
                .andExpect(status().isForbidden());

        // 3. Tenant A cria veiculo; Tenant B nao consegue consultar nem desativar (404 anti-IDOR)
        MvcResult veicRes = mvc.perform(post("/api/v1/logistica/veiculos")
                        .header("Authorization", bearer(tokGerenteA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "placa", "APX9Z99",
                                "modelo", "Caminhao Toco",
                                "capacidadePesoKg", new BigDecimal("6000.00"),
                                "capacidadeVolumeM3", new BigDecimal("28.00")))))
                .andExpect(status().isCreated())
                .andReturn();
        long veiculoIdA = json.readTree(veicRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/v1/logistica/veiculos/" + veiculoIdA)
                        .header("Authorization", bearer(tokGerenteB)))
                .andExpect(status().isNotFound());
    }

    @Test
    void cenario12_prePosCaixaSemDuplaBaixaOrcamentoFreteECustodia3Modalidades() throws Exception {
        TenantFixture fx = criarTenant("CX12", "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");
        String tokCaixa = token(fx.caixa, "ROLE_CAIXA");

        // Abre caixa na filial
        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Op Caixa Lote 1\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/caixa/abrir")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("100.00"),
                                "operadorLogin", fx.caixa.getLogin(),
                                "observacao", "Sessao Lote 1"))))
                .andExpect(status().isOk());

        Produto prodImed = criarProduto(fx, "Torneira Inox", new BigDecimal("20.0000"), new BigDecimal("100.00"),
                new BigDecimal("1.0000"), new BigDecimal("0.002000"), false, true);
        Produto prodExp = criarProduto(fx, "Caixa Dagua 1000L", new BigDecimal("10.0000"), new BigDecimal("400.00"),
                new BigDecimal("35.0000"), new BigDecimal("1.100000"), true, false);
        Produto prodDom = criarProduto(fx, "Telha Ceramica", new BigDecimal("50.0000"), new BigDecimal("10.00"),
                new BigDecimal("2.5000"), new BigDecimal("0.005000"), false, true);

        // 1. Orcamento com valorFrete = 30.00 convertido para Venda preserva valorFrete = 30.00
        MvcResult orcRes = mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "validade", LocalDate.now().plusDays(5).toString(),
                                "valorFrete", new BigDecimal("30.00"),
                                "itens", List.of(Map.of(
                                        "produtoId", prodDom.getIdProduto(),
                                        "quantidade", new BigDecimal("10.0000"),
                                        "valorUnitario", new BigDecimal("10.0000")))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorLiquido").value(130.00))
                .andReturn();
        long orcId = json.readTree(orcRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/aprovar")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk());

        MvcResult convRes = mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/converter-venda")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        long vendaOrcId = json.readTree(convRes.getResponse().getContentAsString()).get("vendaConvertidaId").asLong();

        mvc.perform(get("/api/v1/vendas/" + vendaOrcId)
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorFrete").value(30.00))
                .andExpect(jsonPath("$.valorTotal").value(130.00));

        // 2. Venda hibrida com as 3 modalidades (pre-caixa com reserva) -> receberNoCaixa -> sem dupla baixa
        MvcResult vendaHibRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", fx.cliente.getIdCliente()),
                                Map.entry("desconto", BigDecimal.ZERO),
                                Map.entry("tipoEntrega", "HIBRIDO"),
                                Map.entry("valorFrete", new BigDecimal("25.00")),
                                Map.entry("reservarEstoque", true),
                                Map.entry("itens", List.of(
                                        Map.of("produtoId", prodImed.getIdProduto(), "quantidade", new BigDecimal("2.0000"),
                                                "modalidadeEntrega", "RETIRADA_IMEDIATA"),
                                        Map.of("produtoId", prodExp.getIdProduto(), "quantidade", new BigDecimal("1.0000"),
                                                "modalidadeEntrega", "RETIRADA_EXPEDICAO"),
                                        Map.of("produtoId", prodDom.getIdProduto(), "quantidade", new BigDecimal("5.0000"),
                                                "modalidadeEntrega", "ENTREGA_DOMICILIO")))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorTotal").value(675.00)) // 200 + 400 + 50 + 25 frete
                .andReturn();
        long vendaHibId = json.readTree(vendaHibRes.getResponse().getContentAsString()).get("idVenda").asLong();

        // Pre-caixa: estoque fisico intacto, reservado incrementado
        assertThat(produtoRepository.findById(prodImed.getIdProduto()).orElseThrow().getQuantidadeEstoque()).isEqualByComparingTo("20.0000");
        assertThat(produtoRepository.findById(prodImed.getIdProduto()).orElseThrow().getQuantidadeReservada()).isEqualByComparingTo("2.0000");
        assertThat(produtoRepository.findById(prodExp.getIdProduto()).orElseThrow().getQuantidadeReservada()).isEqualByComparingTo("1.0000");
        assertThat(produtoRepository.findById(prodDom.getIdProduto()).orElseThrow().getQuantidadeReservada()).isEqualByComparingTo("5.0000");

        // Recebe no caixa: libera reservas, baixa fisica UNICA vez, gera custodia ENTREGUE_NO_ATO + entrada expressa RETIRADA_EXPEDICAO
        mvc.perform(post("/api/v1/caixa/vendas/" + vendaHibId + "/receber")
                        .header("Authorization", bearer(tokCaixa))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "pagamentos", List.of(Map.of(
                                        "formaPagamentoId", fx.formaDinheiro.getIdFormaPagamento(),
                                        "valor", new BigDecimal("675.00"),
                                        "numeroParcelas", 1))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA"));

        assertThat(produtoRepository.findById(prodImed.getIdProduto()).orElseThrow().getQuantidadeEstoque()).isEqualByComparingTo("18.0000");
        assertThat(produtoRepository.findById(prodImed.getIdProduto()).orElseThrow().getQuantidadeReservada()).isEqualByComparingTo("0.0000");
        assertThat(produtoRepository.findById(prodExp.getIdProduto()).orElseThrow().getQuantidadeEstoque()).isEqualByComparingTo("9.0000");
        assertThat(produtoRepository.findById(prodExp.getIdProduto()).orElseThrow().getQuantidadeReservada()).isEqualByComparingTo("0.0000");
        assertThat(produtoRepository.findById(prodDom.getIdProduto()).orElseThrow().getQuantidadeEstoque()).isEqualByComparingTo("45.0000");
        assertThat(produtoRepository.findById(prodDom.getIdProduto()).orElseThrow().getQuantidadeReservada()).isEqualByComparingTo("0.0000");

        // Verifica entrada expressa de RETIRADA_EXPEDICAO com codigoRetirada e status PRONTO_RETIRADA
        mvc.perform(get("/api/v1/logistica/agendamentos")
                        .param("vendaId", String.valueOf(vendaHibId))
                        .param("modalidade", "RETIRADA_EXPEDICAO")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("PRONTO_RETIRADA"))
                .andExpect(jsonPath("$.content[0].codigoRetirada").isNotEmpty());

        // Agendar ENTREGA_DOMICILIO pos-caixa NAO executa segunda baixa fisica!
        long janelaId = criarJanela(tokGerente, "TARDE-12", "Tarde", "14:00", "18:00", 10);
        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaHibId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", LocalDate.now().plusDays(1).toString(),
                                "janelaId", janelaId,
                                "itens", List.of(Map.of(
                                        "produtoId", prodDom.getIdProduto(),
                                        "quantidade", new BigDecimal("5.0000")))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGENDADO"));

        assertThat(produtoRepository.findById(prodDom.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("45.0000");

        // 3. Entrega V27: entrega parcial + teto sem exceder vendido
        MvcResult entRes = mvc.perform(post("/api/v1/comercial/entregas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaOrcId,
                                "clienteId", fx.cliente.getIdCliente(),
                                "destinatarioNome", "Obra Teste",
                                "endereco", "Rua A, 10",
                                "prazo", LocalDateTime.now().plusDays(2).withNano(0).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prodDom.getIdProduto(),
                                        "descricaoItem", "Telha Ceramica",
                                        "quantidade", new BigDecimal("10.0000")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long entId = json.readTree(entRes.getResponse().getContentAsString()).get("id").asLong();

        // Tentar criar segunda entrega que excede as 10 vendidas -> 400
        mvc.perform(post("/api/v1/comercial/entregas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaOrcId,
                                "destinatarioNome", "Excesso",
                                "endereco", "Rua B",
                                "prazo", LocalDateTime.now().plusDays(2).withNano(0).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prodDom.getIdProduto(),
                                        "descricaoItem", "Telha Ceramica",
                                        "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isBadRequest());

        // Confirmar entrega parcial (4 de 10) -> OCORRENCIA com quantidadeEntregue = 4
        mvc.perform(post("/api/v1/comercial/entregas/" + entId + "/confirmar")
                        .header("Authorization", bearer(tokGerente))
                        .header("Idempotency-Key", "conf-parcial-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Jose Obra",
                                "itensEntregues", List.of(Map.of(
                                        "produtoId", prodDom.getIdProduto(),
                                        "quantidadeEntregue", new BigDecimal("4.0000")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OCORRENCIA"))
                .andExpect(jsonPath("$.itens[0].quantidadeEntregue").value(4.0));
    }

    @Test
    void high1_cadastroClienteComCamposLogisticosEMascaramentoPii() throws Exception {
        TenantFixture fx = criarTenant("H1", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokCaixa = token(fx.caixa, "ROLE_CAIXA");

        long regiaoId = criarRegiao(tokGerente, "REG-H1", "Zona Sul", new BigDecimal("25.00"));
        MvcResult cliRes = mvc.perform(post("/api/v1/clientes")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nomeRazao", "Maria Entrega Logistica",
                                "tipoDocumento", 1,
                                "cpfCnpj", "52998224725",
                                "telefone", "61988887777",
                                "enderecos", List.of(Map.ofEntries(
                                        Map.entry("cep", "70100-000"),
                                        Map.entry("logradouro", "SQS 302"),
                                        Map.entry("numero", "10"),
                                        Map.entry("bairro", "Asa Sul"),
                                        Map.entry("cidade", "Brasilia"),
                                        Map.entry("uf", "DF"),
                                        Map.entry("referencia", "Portao azul"),
                                        Map.entry("instrucoesAcesso", "Interfone 102"),
                                        Map.entry("regiaoEntregaId", regiaoId),
                                        Map.entry("padraoEntrega", true),
                                        Map.entry("latitude", new BigDecimal("-15.7938890")),
                                        Map.entry("longitude", new BigDecimal("-47.8827780"))))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.enderecos[0].referencia").value("Portao azul"))
                .andExpect(jsonPath("$.enderecos[0].regiaoEntregaId").value(regiaoId))
                .andExpect(jsonPath("$.enderecos[0].padraoEntrega").value(true))
                .andReturn();
        long clienteId = json.readTree(cliRes.getResponse().getContentAsString()).get("idCliente").asLong();

        // Papel sem acesso PII completo recebe campos operacionais, mas PII sensivel mascarado (null)
        mvc.perform(get("/api/v1/clientes/" + clienteId)
                        .header("Authorization", bearer(tokCaixa)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enderecos[0].regiaoEntregaId").value(regiaoId))
                .andExpect(jsonPath("$.enderecos[0].padraoEntrega").value(true))
                .andExpect(jsonPath("$.enderecos[0].referencia").isEmpty())
                .andExpect(jsonPath("$.enderecos[0].instrucoesAcesso").isEmpty())
                .andExpect(jsonPath("$.enderecos[0].latitude").isEmpty())
                .andExpect(jsonPath("$.enderecos[0].longitude").isEmpty());
    }

    @Test
    void high2_retiradaImediataCaixaDeduzidaDePedidosPendentesEBloqueiaReagendamento() throws Exception {
        TenantFixture fx = criarTenant("H2", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");
        String tokCaixa = token(fx.caixa, "ROLE_CAIXA");

        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Op H2\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/caixa/abrir")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("50.00"),
                                "operadorLogin", fx.caixa.getLogin(),
                                "observacao", "Sessao H2"))))
                .andExpect(status().isOk());

        Produto prod = criarProduto(fx, "Chave Inglesa", new BigDecimal("20.0000"), new BigDecimal("50.00"),
                new BigDecimal("1.0000"), new BigDecimal("0.002000"), false, true);

        MvcResult vendaRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "tipoEntrega", "RETIRADA_IMEDIATA",
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("4.0000"),
                                        "modalidadeEntrega", "RETIRADA_IMEDIATA"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();

        mvc.perform(post("/api/v1/caixa/vendas/" + vendaId + "/receber")
                        .header("Authorization", bearer(tokCaixa))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "pagamentos", List.of(Map.of(
                                        "formaPagamentoId", fx.formaDinheiro.getIdFormaPagamento(),
                                        "valor", new BigDecimal("200.00"),
                                        "numeroParcelas", 1))))))
                .andExpect(status().isOk());

        // Venda 100% retirada no ato NAO aparece mais em pedidos-pendentes
        mvc.perform(get("/api/v1/logistica/pedidos-pendentes")
                        .param("vendaId", String.valueOf(vendaId))
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Tentativa de agendar entrega sobre item ja entregue no ato -> 400
        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void high3_cancelarAgendamentoPreCaixaLiberaReservaERespeitaParametroFalse() throws Exception {
        TenantFixture fx = criarTenant("H3", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");

        Produto prodA = criarProduto(fx, "Tinta Acrilica 18L", new BigDecimal("15.0000"), new BigDecimal("250.00"),
                new BigDecimal("22.0000"), new BigDecimal("0.025000"), false, true);
        long vendaId = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prodA.getIdProduto(),
                new BigDecimal("5.0000"), true);
        assertThat(produtoRepository.findById(prodA.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo("5.0000");

        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of(
                                        "produtoId", prodA.getIdProduto(),
                                        "quantidade", new BigDecimal("5.0000")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long agId = json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/agendamentos/" + agId + "/cancelar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Cliente desistiu\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"));

        assertThat(produtoRepository.findById(prodA.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo("0.0000");

        // Parametro reservarPreCaixa = false impede reserva em venda e agendamento pre-caixa
        mvc.perform(put("/api/v1/logistica/parametros")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reservarPreCaixa", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservarPreCaixa").value(false));

        long vendaSemReserva = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prodA.getIdProduto(),
                new BigDecimal("3.0000"), true);
        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaSemReserva,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of(
                                        "produtoId", prodA.getIdProduto(),
                                        "quantidade", new BigDecimal("3.0000")))))))
                .andExpect(status().isCreated());
        assertThat(produtoRepository.findById(prodA.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo("0.0000");
    }

    @Test
    void high4_tetoUnificadoV27V32_idempotenciaParcialV27_reagendarConcorrente_e_splitReplayIsolado() throws Exception {
        TenantFixture fx = criarTenant("H4", "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");

        Produto prod = criarProduto(fx, "Bloco Estrutural", new BigDecimal("100.0000"), new BigDecimal("5.00"),
                new BigDecimal("10.0000"), new BigDecimal("0.010000"), false, true);
        long janelaA = criarJanela(tokGerente, "JA-H4", "Janela A", "08:00", "12:00", 5);
        long janelaB = criarJanela(tokGerente, "JB-H4", "Janela B", "13:00", "17:00", 5);
        long regiaoId = criarRegiao(tokGerente, "REG-H4", "Regiao H4", new BigDecimal("15.00"));
        LocalDate dia = LocalDate.now().plusDays(4);

        // 1. Teto unificado V27 <-> V32 + idempotencia de multiplas confirmacoes parciais
        long vendaId = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prod.getIdProduto(),
                new BigDecimal("10.0000"), false);

        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", dia.toString(),
                                "janelaId", janelaA,
                                "regiaoId", regiaoId,
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("6.0000")))))))
                .andExpect(status().isCreated());

        // Tentativa V27 de agendar 5 (> saldo 4) -> 400
        mvc.perform(post("/api/v1/comercial/entregas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "destinatarioNome", "Cliente H4",
                                "endereco", "Rua H4",
                                "prazo", LocalDateTime.now().plusDays(3).withNano(0).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "descricaoItem", "Bloco Estrutural",
                                        "quantidade", new BigDecimal("5.0000")))))))
                .andExpect(status().isBadRequest());

        MvcResult entRes = mvc.perform(post("/api/v1/comercial/entregas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "destinatarioNome", "Cliente H4",
                                "endereco", "Rua H4",
                                "prazo", LocalDateTime.now().plusDays(3).withNano(0).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "descricaoItem", "Bloco Estrutural",
                                        "quantidade", new BigDecimal("4.0000")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long entId = json.readTree(entRes.getResponse().getContentAsString()).get("id").asLong();

        // Confirmacao parcial 1 (2 de 4) + parcial 2 (1 de 4 -> acumulado 3) + replay parcial 1 (mantem 3)
        String p1Body = json.writeValueAsString(Map.of(
                "recebedorNome", "Joao",
                "itensEntregues", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidadeEntregue", new BigDecimal("2.0000")))));
        mvc.perform(post("/api/v1/comercial/entregas/" + entId + "/confirmar")
                        .header("Authorization", bearer(tokGerente))
                        .header("Idempotency-Key", "p1-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(p1Body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeEntregue").value(2.0));

        mvc.perform(post("/api/v1/comercial/entregas/" + entId + "/confirmar")
                        .header("Authorization", bearer(tokGerente))
                        .header("Idempotency-Key", "p2-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Joao",
                                "itensEntregues", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidadeEntregue", new BigDecimal("1.0000")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeEntregue").value(3.0));

        // Replay da primeira chave P1 NAO reaplica 2.0000 (mantem 3.0000)
        mvc.perform(post("/api/v1/comercial/entregas/" + entId + "/confirmar")
                        .header("Authorization", bearer(tokGerente))
                        .header("Idempotency-Key", "p1-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(p1Body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeEntregue").value(3.0));

        // 2. Reagendar concorrente cruzando Slot A <-> Slot B (zero deadlock)
        long vSwap1 = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prod.getIdProduto(), new BigDecimal("2.0000"), false);
        long vSwap2 = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prod.getIdProduto(), new BigDecimal("2.0000"), false);
        long agA = json.readTree(mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vSwap1, "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", dia.toString(), "janelaId", janelaA, "regiaoId", regiaoId,
                                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("2.0000")))))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long agB = json.readTree(mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vSwap2, "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", dia.toString(), "janelaId", janelaB, "regiaoId", regiaoId,
                                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("2.0000")))))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        List<Integer> swapStatuses = runConcurrently(2, idx -> mvc.perform(post("/api/v1/logistica/agendamentos/" + (idx == 0 ? agA : agB) + "/reagendar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novaDataAgendada", dia.toString(),
                                "novaJanelaId", idx == 0 ? janelaB : janelaA,
                                "novaRegiaoId", regiaoId,
                                "motivo", "Troca concorrente"))))
                .andReturn().getResponse().getStatus());
        assertThat(swapStatuses).containsExactlyInAnyOrder(200, 200);

        // 3. Isolamento de desdobramentos entre dois splits identicos com Idempotency-Keys distintas
        long vSplit = criarVendaSimples(tokVendedor, fx.cliente.getIdCliente(), prod.getIdProduto(), new BigDecimal("4.0000"), false);
        String payloadSplit = json.writeValueAsString(Map.of(
                "vendaId", vSplit,
                "dataAgendada", dia.toString(),
                "janelaId", janelaA,
                "regiaoId", regiaoId,
                "itens", List.of(
                        Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.0000"), "modalidade", "RETIRADA_IMEDIATA"),
                        Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.0000"), "modalidade", "ENTREGA_DOMICILIO"))));

        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .header("Idempotency-Key", "spl-iso-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadSplit))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desdobramentos.length()").value(2));

        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .header("Idempotency-Key", "spl-iso-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadSplit))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desdobramentos.length()").value(2));

        // Replay da chave 1 mantem exatamente os seus 2 desdobramentos (nao mistura com spl-iso-2)
        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .header("Idempotency-Key", "spl-iso-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadSplit))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desdobramentos.length()").value(2));
    }

    @Test
    void high5_antiIdorEnderecoCliente_validacoesCadastro_e_putBloqueioSortMotivo() throws Exception {
        TenantFixture fx = criarTenant("H5", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");

        Produto prod = criarProduto(fx, "Cano PVC 100mm", new BigDecimal("20.0000"), new BigDecimal("45.00"),
                new BigDecimal("3.0000"), new BigDecimal("0.015000"), false, true);

        // Endereco pertence a Cliente 2 do mesmo tenant -> Cliente 1 NAO pode usar em venda (403)
        Endereco endOutroCliente = new Endereco();
        endOutroCliente.setLogradouro("Rua Outro Cliente");
        endOutroCliente.setCidade("Brasilia");
        endOutroCliente.setUf("DF");
        endOutroCliente.setCep("70200-000");
        endOutroCliente.setEmpresaId(fx.empresa.getIdEmpresa());
        endOutroCliente.setFilialId(fx.filial.getIdFilial());

        Cliente cliente2 = new Cliente();
        cliente2.setNomeRazao("Cliente Dois H5");
        cliente2.setTipoDocumento(1);
        cliente2.setCpfCnpj("98765432100");
        cliente2.setTelefone("61977776666");
        cliente2.setDataCadastro(LocalDateTime.now());
        cliente2.setStatus(1);
        cliente2.setEmpresaId(fx.empresa.getIdEmpresa());
        cliente2.setFilialId(fx.filial.getIdFilial());
        cliente2.setEnderecos(Set.of(endOutroCliente));
        cliente2 = clienteRepository.save(cliente2);
        Long endOutroClienteId = cliente2.getEnderecos().iterator().next().getIdEndereco();

        mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "enderecoEntregaId", endOutroClienteId,
                                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isForbidden());

        // regiaoEntregaId inexistente em Endereco -> 400
        mvc.perform(post("/api/v1/enderecos")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "cep", "70000-000",
                                "logradouro", "Rua Teste",
                                "cidade", "Brasilia",
                                "uf", "DF",
                                "regiaoEntregaId", 999999L))))
                .andExpect(status().isBadRequest());

        // usuarioId inexistente em Motorista -> 400
        mvc.perform(post("/api/v1/logistica/motoristas")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "usuarioId", 999999L,
                                "nome", "Motorista Invalido",
                                "cpf", "52998224725",
                                "cnh", "12345678900",
                                "categoriaCnh", "D",
                                "validadeCnh", LocalDate.now().plusYears(2).toString()))))
                .andExpect(status().isBadRequest());

        // PUT /bloqueios/{id} e sort=descricao,asc em /motivos-ocorrencia
        MvcResult bloqRes = mvc.perform(post("/api/v1/logistica/bloqueios")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataBloqueio", LocalDate.now().plusDays(10).toString(),
                                "motivo", "Feriado Inicial",
                                "tipoBloqueio", "FERIADO"))))
                .andExpect(status().isCreated())
                .andReturn();
        long bloqId = json.readTree(bloqRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(put("/api/v1/logistica/bloqueios/" + bloqId)
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataBloqueio", LocalDate.now().plusDays(11).toString(),
                                "motivo", "Manutencao Programada",
                                "tipoBloqueio", "MANUTENCAO"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.motivo").value("Manutencao Programada"));

        mvc.perform(get("/api/v1/logistica/motivos-ocorrencia")
                        .param("sort", "descricao,asc")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk());
    }

    @Test
    void high6_vendedorIsoladoEmSuasVendasELicencaEmComercialEntregas() throws Exception {
        TenantFixture fxEss = criarTenant("H6E", "ESSENTIAL", "BASIC_PRICING,FINANCIAL_CORE");
        String tokEss = token(fxEss.gerente, "ROLE_GERENTE");
        mvc.perform(get("/api/v1/comercial/entregas")
                        .header("Authorization", bearer(tokEss)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FEATURE_NOT_LICENSED"));

        TenantFixture fx = criarTenant("H6V", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        Usuario vendedor2 = criarUsuario("ven2_" + fx.tag, "Vendedor 2", ensurePerfil("VENDEDOR"),
                fx.empresa.getIdEmpresa(), fx.filial.getIdFilial());
        String tokVendedor1 = token(fx.vendedor, "ROLE_VENDEDOR");
        String tokVendedor2 = token(vendedor2, "ROLE_VENDEDOR");

        Produto prod = criarProduto(fx, "Piso Ceramico", new BigDecimal("30.0000"), new BigDecimal("60.00"),
                new BigDecimal("15.0000"), new BigDecimal("0.020000"), false, true);
        long vendaVen1 = criarVendaSimples(tokVendedor1, fx.cliente.getIdCliente(), prod.getIdProduto(),
                new BigDecimal("2.0000"), false);

        // Vendedor 2 NAO enxerga venda do Vendedor 1 em pedidos-pendentes
        mvc.perform(get("/api/v1/logistica/pedidos-pendentes")
                        .param("vendaId", String.valueOf(vendaVen1))
                        .header("Authorization", bearer(tokVendedor2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        // Vendedor 1 agenda sua venda; Vendedor 2 NAO pode consultar (403) nem criar agendamento na venda do Vendedor 1 (403)
        long agVen1 = json.readTree(mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaVen1,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/v1/logistica/agendamentos/" + agVen1)
                        .header("Authorization", bearer(tokVendedor2)))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor2))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaVen1,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of("produtoId", prod.getIdProduto(), "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isForbidden());
    }

    // --- Helpers ---
    private long criarJanela(String token, String codigo, String nome, String ini, String fim, int capPedidos) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/janelas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", codigo,
                                "nome", nome,
                                "horaInicio", ini,
                                "horaFim", fim,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "capacidadePedidos", capPedidos,
                                "capacidadePesoKg", new BigDecimal("10000.0000"),
                                "capacidadeVolumeM3", new BigDecimal("50.000000")))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarRegiao(String token, String codigo, String nome, BigDecimal frete) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/regioes")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", codigo,
                                "nome", nome,
                                "valorFreteBase", frete,
                                "capacidadePadraoPedidos", 20))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarVendaSimples(String token, Long clienteId, Long produtoId, BigDecimal qtd, boolean reservar) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "desconto", BigDecimal.ZERO,
                                "reservarEstoque", reservar,
                                "itens", List.of(Map.of("produtoId", produtoId, "quantidade", qtd))))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("idVenda").asLong();
    }

    private Produto criarProduto(
            TenantFixture fx, String desc, BigDecimal estoque, BigDecimal preco,
            BigDecimal pesoKg, BigDecimal volM3, boolean exigeExp, boolean areaVenda) {
        Produto p = new Produto();
        p.setDescricao(desc);
        p.setCodigoInterno("LOG-" + System.nanoTime());
        p.setCodigoBarras("789" + String.valueOf(System.nanoTime()).substring(0, 10));
        p.setCusto(preco.multiply(new BigDecimal("0.60")));
        p.setValorVenda(preco);
        p.setQuantidadeEstoque(estoque);
        p.setQuantidadeReservada(BigDecimal.ZERO);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setUnidadeMedida("UN");
        p.setUnidadeVenda("UN");
        p.setPesoBrutoKg(pesoKg);
        p.setVolumeM3(volM3);
        p.setExigeExpedicao(exigeExp);
        p.setDisponivelAreaVenda(areaVenda);
        p.setStatus(1);
        p.setEmpresaId(fx.empresa.getIdEmpresa());
        p.setFilialId(fx.filial.getIdFilial());
        p.setCategoria(fx.categoria);
        p.setFornecedor(fx.fornecedor);
        return produtoRepository.save(p);
    }

    private Endereco criarEndereco(TenantFixture fx, String logradouro, String cep) {
        Endereco e = new Endereco();
        e.setLogradouro(logradouro);
        e.setNumero("100");
        e.setBairro("Centro");
        e.setCidade("Brasilia");
        e.setUf("DF");
        e.setCep(cep);
        e.setPadraoEntrega(true);
        e.setEmpresaId(fx.empresa.getIdEmpresa());
        e.setFilialId(fx.filial.getIdFilial());
        Endereco salvo = enderecoRepository.save(e);
        Cliente cli = clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(
                fx.cliente.getIdCliente(), fx.empresa.getIdEmpresa(), fx.filial.getIdFilial()).orElseThrow();
        Set<Endereco> enderecos = cli.getEnderecos() == null
                ? new LinkedHashSet<>() : new LinkedHashSet<>(cli.getEnderecos());
        enderecos.add(salvo);
        cli.setEnderecos(enderecos);
        clienteRepository.save(cli);
        return salvo;
    }

    private TenantFixture criarTenant(String prefix, String tier, String features) {
        int seq = TENANT_SEQ.incrementAndGet();
        String tag = prefix + seq;

        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + tag);
        emp.setNomeFantasia("Fantasia " + tag);
        emp.setCnpj(String.format("99%012d", seq));
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Filial " + tag);
        fil.setCodigo("F" + seq);
        fil.setCnpj(emp.getCnpj());
        fil.setMatriz(true);
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        EmpresaPlanoLicenca plano = new EmpresaPlanoLicenca();
        plano.setEmpresaId(emp.getIdEmpresa());
        plano.setTenantCode("t-" + tag.toLowerCase());
        plano.setTenantName(emp.getRazaoSocial());
        plano.setSubscriptionTier(tier);
        plano.setFeaturesHabilitadas(features);
        plano.setStatus("ATIVO");
        plano.setValidoAte(LocalDateTime.now().plusDays(30));
        plano.setUltimaValidacaoEm(LocalDateTime.now());
        plano.setGracePeriodHoras(72);
        plano.setContingenciaAte(LocalDateTime.now().plusDays(33));
        plano.setAtualizadoPor("TEST");
        planoRepository.save(plano);

        Usuario gerente = criarUsuario("ger_" + tag, "Gerente " + tag, ensurePerfil("GERENTE"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario vendedor = criarUsuario("ven_" + tag, "Vendedor " + tag, ensurePerfil("VENDEDOR"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario caixa = criarUsuario("cx_" + tag, "Caixa " + tag, ensurePerfil("CAIXA"), emp.getIdEmpresa(), fil.getIdFilial());

        Categoria cat = new Categoria();
        cat.setDescricao("Cat " + tag);
        cat.setStatus(1);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(fil.getIdFilial());
        cat = categoriaRepository.save(cat);

        Endereco endForn = new Endereco();
        endForn.setCep("70000-001");
        endForn.setLogradouro("Rua Fornecedor");
        endForn.setCidade("Brasilia");
        endForn.setUf("DF");
        endForn.setEmpresaId(emp.getIdEmpresa());
        endForn.setFilialId(fil.getIdFilial());

        Fornecedor forn = new Fornecedor();
        forn.setRazaoSocial("Fornecedor " + tag);
        forn.setNomeFantasia("Forn " + tag);
        forn.setCnpj(String.format("88%012d", seq));
        forn.setTelefone("61999990001");
        forn.setDataCadastro(LocalDateTime.now());
        forn.setStatus(1);
        forn.setEmpresaId(emp.getIdEmpresa());
        forn.setFilialId(fil.getIdFilial());
        forn.setEndereco(endForn);
        forn = fornecedorRepository.save(forn);

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente " + tag);
        cli.setTipoDocumento(1);
        cli.setCpfCnpj(String.format("12345678%03d", seq % 1000));
        cli.setTelefone("61999990000");
        cli.setDataCadastro(LocalDateTime.now());
        cli.setStatus(1);
        cli.setEmpresaId(emp.getIdEmpresa());
        cli.setFilialId(fil.getIdFilial());
        cli = clienteRepository.save(cli);

        FormaPagamento fp = new FormaPagamento();
        fp.setNome("Dinheiro");
        fp.setDescricao("Dinheiro Teste");
        fp.setTipoPagamento(1);
        fp.setModalidadePadrao("DINHEIRO");
        fp.setAceitaTroco(true);
        fp.setBaixaAutomatica(true);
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
        cp.setStatus(1);
        cp.setEmpresaId(emp.getIdEmpresa());
        cp.setFilialId(fil.getIdFilial());
        cp = condicaoPagamentoRepository.save(cp);

        return new TenantFixture(tag, emp, fil, gerente, vendedor, caixa, cat, forn, cli, fp, cp);
    }

    private Perfil ensurePerfil(String nome) {
        return perfilRepository.findByNome(nome).orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome(nome);
            p.setStatus(1);
            return perfilRepository.save(p);
        });
    }

    private Usuario criarUsuario(String login, String nome, Perfil perfil, Long empresaId, Long filialId) {
        Usuario u = new Usuario();
        u.setLogin(login.toLowerCase());
        u.setNome(nome);
        u.setSenha(passwordEncoder.encode("Apex@2026"));
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(empresaId);
        u.setFilialId(filialId);
        u.setPerfil(perfil);
        return usuarioRepository.save(u);
    }

    private String token(Usuario u, String role) {
        return jwtTokenService.issueAccessToken(
                u.getIdUsuario(), u.getNome(), u.getLogin(), List.of(role),
                u.getEmpresaId(), u.getFilialId(), Duration.ofMinutes(15));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private <T> List<T> runConcurrently(int n, IntTask<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch ready = new CountDownLatch(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < n; i++) {
                final int idx = i;
                futures.add(pool.submit((Callable<T>) () -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    return task.run(idx);
                }));
            }
            ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            List<T> results = new ArrayList<>(n);
            for (Future<T> f : futures) {
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @FunctionalInterface
    interface IntTask<T> {
        T run(int idx) throws Exception;
    }

    private record TenantFixture(
            String tag,
            Empresa empresa,
            Filial filial,
            Usuario gerente,
            Usuario vendedor,
            Usuario caixa,
            Categoria categoria,
            Fornecedor fornecedor,
            Cliente cliente,
            FormaPagamento formaDinheiro,
            CondicaoPagamento condicaoVista) {
    }
}
