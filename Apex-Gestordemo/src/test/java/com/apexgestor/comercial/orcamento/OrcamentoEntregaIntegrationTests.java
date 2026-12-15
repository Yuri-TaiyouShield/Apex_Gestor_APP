package com.apexgestor.comercial.orcamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Categoria;
import Model.Cliente;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Filial;
import Model.Perfil;
import Model.Produto;
import Model.Usuario;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import com.apexgestor.comercial.config.ComercialEnvironmentGuard;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class,
        properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class OrcamentoEntregaIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrcamentoComercialRepository orcamentoRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private EmpresaPlanoLicencaRepository planoRepository;

    @Autowired
    private FilialRepository filialRepository;

    @Autowired
    private PerfilRepository perfilRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private CategoriaRepository categoriaRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void whatsappSandboxBloqueadoEmProd() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        ComercialEnvironmentGuard guard = new ComercialEnvironmentGuard(prodEnv);
        assertThatThrownBy(() -> guard.assertSandboxAllowed("WhatsApp"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void orcamentoFracionadoDescontoValidadePdfWhatsAppEConversaoIdempotente() throws Exception {
        String tokenVendedor = login("v5_vendedor", "Apex@2026");
        String tokenGerente = login("v5_gerente", "Apex@2026");

        Long clienteId = clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(1L, 1L)
                .stream().findFirst().orElseThrow().getIdCliente();
        Long produtoId = criarProdutoFracionado("Areia Fina Ensacada " + System.nanoTime(), "KG", new BigDecimal("100.00"));

        // 1. Vendedor tentando desconto acima da alcada (20% > 10%), mesmo enviando descontoAutorizadoPct=99 -> 403
        mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "clienteNome", "Construtora Horizonte",
                                "validade", LocalDate.now().plusDays(7).toString(),
                                "descontoAutorizadoPct", new BigDecimal("99.00"),
                                "descontoGeralPct", new BigDecimal("20.00"),
                                "itens", List.of(Map.of(
                                        "produtoId", produtoId,
                                        "descricaoItem", "Areia Fina Ensacada",
                                        "unidadeMedida", "KG",
                                        "quantidade", new BigDecimal("2.5000"),
                                        "valorUnitario", new BigDecimal("100.0000")))))))
                .andExpect(status().isForbidden());

        // 2. Cria orcamento valido com quantidade fracionada dentro da alcada do vendedor (5% <= 10%)
        MvcResult orcRes = mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", clienteId),
                                Map.entry("clienteNome", "Construtora Horizonte"),
                                Map.entry("clienteTelefone", "5561999998888"),
                                Map.entry("validade", LocalDate.now().plusDays(10).toString()),
                                Map.entry("descontoGeralPct", new BigDecimal("5.00")),
                                Map.entry("valorFrete", new BigDecimal("25.00")),
                                Map.entry("idempotencyKey", "orc-idem-" + System.nanoTime()),
                                Map.entry("itens", List.of(Map.of(
                                        "produtoId", produtoId,
                                        "descricaoItem", "Areia Fina Ensacada",
                                        "unidadeMedida", "KG",
                                        "quantidade", new BigDecimal("2.5000"),
                                        "valorUnitario", new BigDecimal("100.0000"))))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.valorBruto").value(250.00))
                .andExpect(jsonPath("$.valorDesconto").value(12.50))
                .andExpect(jsonPath("$.valorLiquido").value(262.50))
                .andReturn();

        long orcId = json.readTree(orcRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Envio oficial WhatsApp Cloud API (sandbox)
        mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/enviar-whatsapp")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENVIADO"))
                .andExpect(jsonPath("$.whatsappMensagemId").isNotEmpty());

        // 4. PDF proposta (%PDF-)
        MvcResult pdfRes = mvc.perform(get("/api/v1/comercial/orcamentos/" + orcId + "/proposta.pdf")
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new String(pdfRes.getResponse().getContentAsByteArray(), 0, 5, StandardCharsets.US_ASCII))
                .isEqualTo("%PDF-");

        // 5. VENDEDOR nao pode aprovar (403); GERENTE aprova (200)
        mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/aprovar")
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/aprovar")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"));

        // 6. Conversao idempotente em venda REAL (sem depender de vendaConvertidaId do caller)
        MvcResult convRes = mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/converter-venda")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONVERTIDO"))
                .andExpect(jsonPath("$.vendaConvertidaId").isNumber())
                .andExpect(jsonPath("$.numeroVenda").isNotEmpty())
                .andExpect(jsonPath("$.jaConvertidoIdempotente").value(false))
                .andReturn();

        long vendaId = json.readTree(convRes.getResponse().getContentAsString()).get("vendaConvertidaId").asLong();

        mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/converter-venda")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendaConvertidaId").value(vendaId))
                .andExpect(jsonPath("$.jaConvertidoIdempotente").value(true));

        // 7. Validade expirada bloqueia aprovacao
        MvcResult expRes = mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteNome", "Cliente Expiracao",
                                "validade", LocalDate.now().plusDays(1).toString(),
                                "itens", List.of(Map.of(
                                        "descricaoItem", "Item Teste",
                                        "quantidade", new BigDecimal("1.0000"),
                                        "valorUnitario", new BigDecimal("50.0000")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long expId = json.readTree(expRes.getResponse().getContentAsString()).get("id").asLong();
        OrcamentoComercial expEntity = orcamentoRepository.findById(expId).orElseThrow();
        expEntity.setValidade(LocalDate.now().minusDays(2));
        orcamentoRepository.save(expEntity);

        mvc.perform(post("/api/v1/comercial/orcamentos/" + expId + "/aprovar")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isBadRequest());
    }

    @Test
    void entregaCicloCompletoRoteirizacaoOcorrenciaConfirmacaoEIsolamentoTenant() throws Exception {
        String tokenVendedor = login("v5_vendedor", "Apex@2026");
        String tokenGerente = login("v5_gerente", "Apex@2026");

        Long clienteId = clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(1L, 1L)
                .stream().findFirst().orElseThrow().getIdCliente();
        Long produtoId = criarProdutoFracionado("Porcelanato Retificado " + System.nanoTime(), "M2", new BigDecimal("80.00"));

        // Cria venda real antes de vincular entrega
        MvcResult vendaRes = mvc.perform(post("/api/vendas")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", clienteId,
                                "desconto", 0,
                                "itens", List.of(Map.of(
                                        "produtoId", produtoId,
                                        "unidadeVenda", "M2",
                                        "quantidade", new BigDecimal("18.7500")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();

        LocalDateTime prazoAlvo = LocalDateTime.now().plusDays(2).withNano(0);
        MvcResult entRes = mvc.perform(post("/api/v1/comercial/entregas")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("vendaId", vendaId),
                                Map.entry("clienteId", clienteId),
                                Map.entry("destinatarioNome", "Obra Central"),
                                Map.entry("endereco", "SQS 302 Bloco A, Brasilia-DF"),
                                Map.entry("cidade", "Brasilia"),
                                Map.entry("uf", "DF"),
                                Map.entry("cep", "70338-010"),
                                Map.entry("prazo", prazoAlvo.toString()),
                                Map.entry("idempotencyKey", "ent-idem-" + System.nanoTime()),
                                Map.entry("itens", List.of(Map.of(
                                        "produtoId", produtoId,
                                        "descricaoItem", "Porcelanato Retificado",
                                        "unidadeMedida", "M2",
                                        "quantidade", new BigDecimal("18.7500"))))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDENTE"))
                .andExpect(jsonPath("$.quantidadeTotalItens").value(18.75))
                .andReturn();

        JsonNode entNode = json.readTree(entRes.getResponse().getContentAsString());
        long entregaId = entNode.get("id").asLong();
        String rastreio = entNode.get("codigoRastreio").asText();

        // Despachar em rota (VENDEDOR nao tem STOCK_CHANGE -> 403; GERENTE despacha -> 200)
        mvc.perform(post("/api/v1/comercial/entregas/" + entregaId + "/despachar")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("responsavel", "Motorista Joao"))))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/comercial/entregas/" + entregaId + "/despachar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "responsavel", "Motorista Joao",
                                "veiculoPlaca", "ABC1D23",
                                "rotaCodigo", "ROTA-SUL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_ROTA"));

        // Filtro por rotaCodigo, responsavel e faixa de prazo
        mvc.perform(get("/api/v1/comercial/entregas")
                        .param("rotaCodigo", "ROTA-SUL")
                        .param("responsavel", "Joao")
                        .param("prazoInicio", LocalDate.now().toString())
                        .param("prazoFim", LocalDate.now().plusDays(5).toString())
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + entregaId + ")]").isNotEmpty());

        // Registra ocorrencia
        mvc.perform(post("/api/v1/comercial/entregas/" + entregaId + "/ocorrencias")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "tipo", "TENTATIVA_AUSENTE",
                                "descricao", "Portaria fechada no horario",
                                "quantidadeAfetada", new BigDecimal("18.7500")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OCORRENCIA"));

        // Confirma entrega com comprovante
        mvc.perform(post("/api/v1/comercial/entregas/" + entregaId + "/confirmar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Carlos Porteiro",
                                "recebedorDocumento", "999888777",
                                "comprovanteUrl", "https://cdn.apexgestor.local/comprovantes/ent-1.jpg"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENTREGUE"))
                .andExpect(jsonPath("$.ocorrencias.length()").value(3))
                .andExpect(jsonPath("$.itens[0].quantidadeEntregue").value(18.75));

        // EntregaIntegracaoListener deve ter gravado eventos de entrega na venda vinculada
        Integer eventosEntregaNaVenda = jdbc.queryForObject(
                "SELECT COUNT(*) FROM Venda_Evento WHERE venda_id=? AND evento IN ('ENTREGA_DESPACHADA','ENTREGA_CONCLUIDA')",
                Integer.class,
                vendaId);
        assertThat(eventosEntregaNaVenda).isEqualTo(2);

        // Consulta por codigo de rastreio
        mvc.perform(get("/api/v1/comercial/entregas/rastreio/" + rastreio)
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENTREGUE"));

        // Venda de outro tenant nao pode ser vinculada em entrega
        String tokenOutro = criarUsuarioOutroTenantELogar("ent_other");
        mvc.perform(get("/api/v1/comercial/entregas/" + entregaId)
                        .header("Authorization", "Bearer " + tokenOutro))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/v1/comercial/entregas")
                        .header("Authorization", "Bearer " + tokenOutro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "destinatarioNome", "Tentativa Cross Tenant",
                                "endereco", "Rua X",
                                "prazo", prazoAlvo.toString(),
                                "itens", List.of(Map.of(
                                        "descricaoItem", "Item",
                                        "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isBadRequest());
    }

    private Long criarProdutoFracionado(String descricao, String unidade, BigDecimal preco) {
        Categoria cat = categoriaRepository.findVisibleToTenant(1L, 1L).stream().findFirst().orElseThrow();
        Produto p = new Produto();
        p.setDescricao(descricao);
        p.setCodigoInterno("INT-" + System.nanoTime());
        p.setCodigoBarras("789" + String.valueOf(System.nanoTime()).substring(0, 10));
        p.setCusto(preco.multiply(new BigDecimal("0.60")));
        p.setValorVenda(preco);
        p.setQuantidadeEstoque(new BigDecimal("100.0000"));
        p.setEstoqueMinimo(new BigDecimal("5.0000"));
        p.setUnidadeMedida(unidade);
        p.setUnidadeVenda(unidade);
        p.setPermiteVendaFracionada(true);
        p.setCasasDecimaisQuantidade(4);
        p.setStatus(1);
        p.setEmpresaId(1L);
        p.setFilialId(1L);
        p.setCategoria(cat);
        return produtoRepository.save(p).getIdProduto();
    }

    private String login(String login, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", login,
                                "senha", password,
                                "consentVersion", "2026-01",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String criarUsuarioOutroTenantELogar(String prefix) throws Exception {
        String unique = prefix + "_" + System.nanoTime();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + unique);
        emp.setStatus(1);
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Filial " + unique);
        fil.setCodigo("FILY");
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        EmpresaPlanoLicenca plano = new EmpresaPlanoLicenca();
        plano.setEmpresaId(emp.getIdEmpresa());
        plano.setTenantCode("t-" + unique);
        plano.setTenantName(emp.getRazaoSocial());
        plano.setSubscriptionTier("GROWTH");
        plano.setFeaturesHabilitadas("BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        plano.setStatus("ATIVO");
        plano.setValidoAte(LocalDateTime.now().plusDays(30));
        plano.setUltimaValidacaoEm(LocalDateTime.now());
        plano.setGracePeriodHoras(72);
        plano.setContingenciaAte(LocalDateTime.now().plusDays(33));
        plano.setAtualizadoPor("TEST");
        planoRepository.save(plano);

        Perfil perfilGerente = perfilRepository.findByNome("GERENTE").orElseThrow();
        Usuario u = new Usuario();
        u.setNome("Gerente " + unique);
        u.setLogin(unique);
        u.setSenha(passwordEncoder.encode("Apex@2026"));
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(emp.getIdEmpresa());
        u.setFilialId(fil.getIdFilial());
        u.setPerfil(perfilGerente);
        usuarioRepository.save(u);

        return login(unique, "Apex@2026");
    }
}
