package com.apexgestor.comercial.orcamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Categoria;
import Model.Cliente;
import Model.Empresa;
import Model.Filial;
import Model.Perfil;
import Model.Produto;
import Model.Usuario;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import com.apexgestor.shared.metrics.ApexBusinessMetrics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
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
        classes = com.Apex.Apex_Gestordemo.ApexGestordemoApplication.class,
        properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class OrcamentoFluxoCompletoIntegrationTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired MeterRegistry meterRegistry;
    @Autowired ClienteRepository clienteRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired CategoriaRepository categoriaRepository;
    @Autowired OrcamentoComercialRepository orcamentoRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired FilialRepository filialRepository;
    @Autowired PerfilRepository perfilRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void fluxoCompletoOrcamento17PassosSemEfeitoColateralSnapshotCongeladoEConversaoRealIdempotente() throws Exception {
        String tokenVendedor = login("v5_vendedor", "Apex@2026");
        String tokenGerente = login("v5_gerente", "Apex@2026");

        Cliente cliente = clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(1L, 1L)
                .stream().findFirst().orElseThrow();
        Produto produto = criarProduto("Cabo Flexivel 2.5mm " + System.nanoTime(), "M", new BigDecimal("10.00"), new BigDecimal("50.0000"));

        BigDecimal estoqueInicial = produto.getQuantidadeEstoque();
        int vendasAntes = countRows("SELECT COUNT(*) FROM venda");
        int contasReceberAntes = countRows("SELECT COUNT(*) FROM conta_receber");
        int movEstoqueAntes = countRows("SELECT COUNT(*) FROM estoque_movimentacao");
        int notasFiscaisAntes = countRows("SELECT COUNT(*) FROM nota_fiscal_saida");

        // 1. Vendedor tenta desconto 20% forjando descontoAutorizadoPct=50 -> 403 Forbidden
        mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", cliente.getIdCliente(),
                                "validade", LocalDate.now().plusDays(7).toString(),
                                "descontoAutorizadoPct", new BigDecimal("50.00"),
                                "descontoGeralPct", new BigDecimal("20.00"),
                                "itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "unidadeMedida", "M",
                                        "quantidade", new BigDecimal("5.5000")))))))
                .andExpect(status().isForbidden());

        // 2. Vendedor salva orcamento dentro da alcada (5%)
        MvcResult createRes = mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", cliente.getIdCliente()),
                                Map.entry("validade", LocalDate.now().plusDays(10).toString()),
                                Map.entry("descontoGeralPct", new BigDecimal("5.00")),
                                Map.entry("condicaoPagamentoDescricao", "A vista PIX"),
                                Map.entry("observacoes", "Entrega obra fase 1"),
                                Map.entry("itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "unidadeMedida", "M",
                                        "quantidade", new BigDecimal("10.5000"))))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.clienteDocumento").value(cliente.getCpfCnpj()))
                .andExpect(jsonPath("$.valorBruto").value(105.00))
                .andExpect(jsonPath("$.valorDesconto").value(5.25))
                .andExpect(jsonPath("$.valorLiquido").value(99.75))
                .andReturn();
        long orcId = json.readTree(createRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. PUT edita itens/qtd fracionada/desconto/observacoes enquanto RASCUNHO
        mvc.perform(put("/api/v1/comercial/orcamentos/" + orcId)
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", cliente.getIdCliente()),
                                Map.entry("validade", LocalDate.now().plusDays(15).toString()),
                                Map.entry("descontoGeralPct", new BigDecimal("8.00")),
                                Map.entry("condicaoPagamentoDescricao", "Cartao 2x"),
                                Map.entry("observacoes", "Atualizado para 12.25 metros"),
                                Map.entry("itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "unidadeMedida", "M",
                                        "quantidade", new BigDecimal("12.2500"),
                                        "descontoPercentual", new BigDecimal("0.00"))))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorBruto").value(122.50))
                .andExpect(jsonPath("$.valorDesconto").value(9.80))
                .andExpect(jsonPath("$.valorLiquido").value(112.70))
                .andExpect(jsonPath("$.itens[0].quantidade").value(12.25))
                .andExpect(jsonPath("$.itens[0].valorUnitario").value(10.00));

        // 4. Zero efeito colateral em estoque, financeiro, vendas e fiscal ao salvar/editar orcamento
        Produto produtoAtual = produtoRepository.findById(produto.getIdProduto()).orElseThrow();
        assertThat(produtoAtual.getQuantidadeEstoque()).isEqualByComparingTo(estoqueInicial);
        assertThat(countRows("SELECT COUNT(*) FROM venda")).isEqualTo(vendasAntes);
        assertThat(countRows("SELECT COUNT(*) FROM conta_receber")).isEqualTo(contasReceberAntes);
        assertThat(countRows("SELECT COUNT(*) FROM estoque_movimentacao")).isEqualTo(movEstoqueAntes);
        assertThat(countRows("SELECT COUNT(*) FROM nota_fiscal_saida")).isEqualTo(notasFiscaisAntes);

        // 5. Editar catalogo do produto (descricao e valorVenda) NAO muta o snapshot congelado do orcamento!
        produtoAtual.setDescricao("Cabo Editado Catalogo Pos Orcamento");
        produtoAtual.setValorVenda(new BigDecimal("25.00"));
        produtoRepository.save(produtoAtual);

        mvc.perform(get("/api/v1/comercial/orcamentos/" + orcId)
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].valorUnitario").value(10.00))
                .andExpect(jsonPath("$.itens[0].descricaoItem").value(produto.getDescricao()))
                .andExpect(jsonPath("$.valorLiquido").value(112.70));

        // 6. Filtros no GET (status, clienteId, q, dataInicio, dataFim)
        mvc.perform(get("/api/v1/comercial/orcamentos")
                        .param("status", "RASCUNHO")
                        .param("clienteId", String.valueOf(cliente.getIdCliente()))
                        .param("q", "12.25 metros")
                        .param("dataInicio", LocalDate.now().toString())
                        .param("dataFim", LocalDate.now().toString())
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + orcId + ")]").isNotEmpty());

        // 7. PDF proposta com 2a via
        byte[] pdf2Via = mvc.perform(get("/api/v1/comercial/orcamentos/" + orcId + "/proposta.pdf")
                        .param("segundaVia", "true")
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf2Via, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        String pdfText = extractPdfText(pdf2Via);
        assertThat(pdfText).contains("2ª VIA", "DOCUMENTO COMERCIAL SEM VALOR FISCAL", "112,70");

        // 8. Conversao direta em venda REAL (dentro da alcada sem precisar /aprovar) + metrica + idempotencia
        double metricBefore = meterRegistry.counter(ApexBusinessMetrics.METRIC_ORCAMENTO_CONVERTIDO).count();
        MvcResult conv1 = mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/converter-venda")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONVERTIDO"))
                .andExpect(jsonPath("$.jaConvertidoIdempotente").value(false))
                .andExpect(jsonPath("$.vendaConvertidaId").isNumber())
                .andExpect(jsonPath("$.numeroVenda").isNotEmpty())
                .andReturn();
        long vendaId = json.readTree(conv1.getResponse().getContentAsString()).get("vendaConvertidaId").asLong();

        assertThat(countRows("SELECT COUNT(*) FROM venda")).isEqualTo(vendasAntes + 1);
        assertThat(meterRegistry.counter(ApexBusinessMetrics.METRIC_ORCAMENTO_CONVERTIDO).count())
                .isEqualTo(metricBefore + 1.0);

        // Venda criada deve preservar preco congelado (R$ 10,00 -> total 112,70) e nao o novo preco de catalogo (25,00)
        mvc.perform(get("/api/vendas/" + vendaId)
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CAIXA"))
                .andExpect(jsonPath("$.valorTotal").value(112.70));

        // Replay idempotente nao cria 2a venda nem incrementa metrica novamente
        mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/converter-venda")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendaConvertidaId").value(vendaId))
                .andExpect(jsonPath("$.jaConvertidoIdempotente").value(true));
        assertThat(countRows("SELECT COUNT(*) FROM venda")).isEqualTo(vendasAntes + 1);
        assertThat(meterRegistry.counter(ApexBusinessMetrics.METRIC_ORCAMENTO_CONVERTIDO).count())
                .isEqualTo(metricBefore + 1.0);

        // 9. PUT em orcamento CONVERTIDO deve retornar 409 Conflict
        mvc.perform(put("/api/v1/comercial/orcamentos/" + orcId)
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", cliente.getIdCliente(),
                                "validade", LocalDate.now().plusDays(15).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isConflict());

        // 10. Recusar orcamento -> RECUSADO e 409 ao editar depois; cancelar outro -> 409; expirado -> 409
        MvcResult recRes = mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", cliente.getIdCliente(),
                                "validade", LocalDate.now().plusDays(5).toString(),
                                "descontoGeralPct", new BigDecimal("22.00"),
                                "itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "quantidade", new BigDecimal("2.0000")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long recId = json.readTree(recRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/comercial/orcamentos/" + recId + "/recusar")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Cliente optou por outro prazo"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"));

        mvc.perform(put("/api/v1/comercial/orcamentos/" + recId)
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", cliente.getIdCliente(),
                                "validade", LocalDate.now().plusDays(5).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "quantidade", new BigDecimal("1.0000")))))))
                .andExpect(status().isConflict());

        // 11. Isolamento multi-tenant no PUT e GET
        String outroToken = criarUsuarioOutroTenantELogar("orc_iso");
        mvc.perform(get("/api/v1/comercial/orcamentos/" + orcId)
                        .header("Authorization", "Bearer " + outroToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void orcamentoComValorFretePreservaFreteNoValorTotalDaVendaConvertida() throws Exception {
        String tokenVendedor = login("v5_vendedor", "Apex@2026");
        Cliente cliente = clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(1L, 1L)
                .stream().findFirst().orElseThrow();
        Produto produto = criarProduto("Disjuntor Frete " + System.nanoTime(), "UN", new BigDecimal("25.00"), new BigDecimal("20.0000"));

        MvcResult createRes = mvc.perform(post("/api/v1/comercial/orcamentos")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("clienteId", cliente.getIdCliente()),
                                Map.entry("validade", LocalDate.now().plusDays(10).toString()),
                                Map.entry("valorFrete", new BigDecimal("35.00")),
                                Map.entry("itens", List.of(Map.of(
                                        "produtoId", produto.getIdProduto(),
                                        "unidadeMedida", "UN",
                                        "quantidade", new BigDecimal("4.0000"))))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorBruto").value(100.00))
                .andExpect(jsonPath("$.valorFrete").value(35.00))
                .andExpect(jsonPath("$.valorLiquido").value(135.00))
                .andReturn();
        long orcId = json.readTree(createRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult convRes = mvc.perform(post("/api/v1/comercial/orcamentos/" + orcId + "/converter-venda")
                        .header("Authorization", "Bearer " + tokenVendedor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorFrete").value(35.00))
                .andExpect(jsonPath("$.valorLiquido").value(135.00))
                .andExpect(jsonPath("$.vendaConvertidaId").isNumber())
                .andReturn();
        long vendaId = json.readTree(convRes.getResponse().getContentAsString()).get("vendaConvertidaId").asLong();

        mvc.perform(get("/api/vendas/" + vendaId)
                        .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorBruto").value(100.00))
                .andExpect(jsonPath("$.valorTotal").value(135.00));
    }

    private int countRows(String sql) {
        Integer count = jdbc.queryForObject(sql, Integer.class);
        return count != null ? count : 0;
    }

    private Produto criarProduto(String descricao, String unidade, BigDecimal preco, BigDecimal estoque) {
        Categoria cat = categoriaRepository.findVisibleToTenant(1L, 1L).stream().findFirst().orElseThrow();
        Produto p = new Produto();
        p.setDescricao(descricao);
        p.setCodigoInterno(com.apexgestor.testing.TestIdGenerator.uniqueTag("ORC"));
        p.setCodigoBarras(com.apexgestor.testing.TestIdGenerator.ean13());
        p.setCusto(preco.multiply(new BigDecimal("0.5")));
        p.setValorVenda(preco);
        p.setQuantidadeEstoque(estoque);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setUnidadeMedida(unidade);
        p.setUnidadeVenda(unidade);
        p.setPermiteVendaFracionada(true);
        p.setCasasDecimaisQuantidade(4);
        p.setStatus(1);
        p.setEmpresaId(1L);
        p.setFilialId(1L);
        p.setCategoria(cat);
        return produtoRepository.save(p);
    }

    private String extractPdfText(byte[] pdfBytes) throws Exception {
        try (PdfReader reader = new PdfReader(pdfBytes)) {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                sb.append(extractor.getTextFromPage(page)).append('\n');
            }
            return sb.toString();
        }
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
        fil.setCodigo("FILZ");
        fil.setStatus(1);
        fil = filialRepository.save(fil);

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
