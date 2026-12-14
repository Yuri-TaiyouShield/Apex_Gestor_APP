package com.apexgestor.comercial.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import com.apexgestor.comercial.crediario.CarnePdfGenerator;
import com.apexgestor.comercial.crediario.CrediarioContrato;
import com.apexgestor.comercial.crediario.CrediarioContratoStatus;
import com.apexgestor.comercial.crediario.CrediarioParcela;
import com.apexgestor.comercial.crediario.CrediarioParcelaStatus;
import com.apexgestor.comercial.orcamento.OrcamentoComercial;
import com.apexgestor.comercial.orcamento.OrcamentoComercialItem;
import com.apexgestor.comercial.orcamento.OrcamentoPdfGenerator;
import com.apexgestor.comercial.orcamento.OrcamentoPdfGenerator.OrcamentoPdfContext;
import com.apexgestor.comercial.orcamento.OrcamentoStatus;
import com.apexgestor.fiscal.danfe.DanfeRenderer;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class CommercialDocumentsPdfTests {

    @Autowired MockMvc mvc;
    @Autowired OrcamentoPdfGenerator orcamentoPdfGenerator;
    @Autowired CarnePdfGenerator carnePdfGenerator;
    @Autowired DanfeRenderer danfeRenderer;
    @Autowired ClienteRepository clienteRepository;
    @Autowired CategoriaRepository categoriaRepository;
    @Autowired ProdutoRepository produtoRepository;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired FilialRepository filialRepository;
    @Autowired PerfilRepository perfilRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void orcamentoPdfCarnePdfEDanfeDinamicaPtBrQrCodeEscPos() throws Exception {
        // 1. OrcamentoPdfGenerator com todos os campos obrigatorios, pt-BR, tabela multi-pagina e 2a via
        OrcamentoComercial orc = new OrcamentoComercial();
        orc.setIdOrcamentoComercial(99L);
        orc.setNumeroOrcamento("ORC-DOC-001");
        orc.setClienteNome("Construtora Alpha Ltda");
        orc.setClienteDocumento("12345678000195");
        orc.setClienteTelefone("(61) 99999-1234");
        orc.setValidade(LocalDate.now().plusDays(7));
        orc.setCriadoEm(LocalDateTime.of(2026, 12, 6, 14, 30));
        orc.setStatus(OrcamentoStatus.ENVIADO);
        orc.setDescontoAplicadoPct(new BigDecimal("5.00"));
        orc.setValorBruto(new BigDecimal("1250.00"));
        orc.setValorDesconto(new BigDecimal("62.50"));
        orc.setValorFrete(new BigDecimal("40.00"));
        orc.setValorLiquido(new BigDecimal("1227.50"));
        orc.setCondicaoPagamentoDescricao("PIX + 2x Cartao");
        orc.setObservacoes("Material sob medida");

        OrcamentoComercialItem item = new OrcamentoComercialItem();
        item.setOrdem(1);
        item.setCodigoItem("CAB-25");
        item.setDescricaoItem("Cabo Eletrico Flexivel 2.5mm");
        item.setUnidadeMedida("M");
        item.setQuantidade(new BigDecimal("12.5000"));
        item.setValorUnitario(new BigDecimal("100.0000"));
        item.setDescontoPercentual(new BigDecimal("5.0000"));
        item.setValorDesconto(new BigDecimal("62.50"));
        item.setValorTotal(new BigDecimal("1187.50"));

        byte[] orcPdf = orcamentoPdfGenerator.gerarProposta(
                orc,
                List.of(item),
                new OrcamentoPdfContext(
                        "Apex Comercial Ltda",
                        "99999999000199",
                        "Filial Matriz",
                        "Av Paulista, 1000 - Sao Paulo/SP",
                        "Carlos Vendedor",
                        true));
        String orcText = extractAllText(orcPdf);
        assertThat(orcText).contains(
                "2ª VIA",
                "DOCUMENTO COMERCIAL SEM VALOR FISCAL",
                "Apex Comercial Ltda",
                "99.999.999/0001-99",
                "12.345.678/0001-95",
                "Carlos Vendedor",
                "12,5 M",
                "R$ 1.227,50",
                "Material sob medida");

        // 2. CarnePdfGenerator com Empresa/Filial, referencia da venda, pt-BR e keepTogether
        CrediarioContrato contrato = new CrediarioContrato();
        contrato.setEmpresaId(1L);
        contrato.setFilialId(1L);
        contrato.setClienteId(1L);
        contrato.setVendaId(555L);
        contrato.setNumeroContrato("CRD-PDF-01");
        contrato.setValorPrincipal(new BigDecimal("1200.00"));
        contrato.setValorFinanciado(new BigDecimal("1200.00"));
        contrato.setQuantidadeParcelas(12);
        contrato.setMultaAtraso(new BigDecimal("2.00"));
        contrato.setJurosMora(new BigDecimal("1.00"));
        contrato.setStatus(CrediarioContratoStatus.ATIVO);

        List<CrediarioParcela> parcelas = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            CrediarioParcela p = new CrediarioParcela();
            p.setNumeroParcela(i);
            p.setTotalParcelas(12);
            p.setDataVencimento(LocalDate.now().plusMonths(i));
            p.setValorOriginal(new BigDecimal("100.00"));
            p.setSaldoDevedor(new BigDecimal("100.00"));
            p.setStatus(CrediarioParcelaStatus.ABERTA);
            parcelas.add(p);
        }

        byte[] carnePdf = carnePdfGenerator.gerarCarne(contrato, parcelas, "Maria Silva", "***.456.789-**");
        String carneText = extractAllText(carnePdf);
        assertThat(carneText).contains("Venda #555", "R$ 1.200,00", "R$ 100,00", "99.999.999/0001-99");

        // 3. DanfeRenderer NFC-e com 28 itens -> altura dinamica > 680f em 1 pagina, pt-BR, pagamentos/troco/desconto e QR Code
        NotaFiscalSaida nfce = new NotaFiscalSaida();
        nfce.setEmpresaId(1L);
        nfce.setFilialId(1L);
        nfce.setModelo("65");
        nfce.setSerie(1);
        nfce.setNumero(4321L);
        nfce.setAmbiente(AmbienteFiscal.HOMOLOGACAO.getCodigoSefaz());
        nfce.setTipoEmissao(1);
        nfce.setStatusSefaz(StatusNotaFiscal.AUTORIZADA);
        nfce.setNaturezaOperacao("VENDA AO CONSUMIDOR");
        nfce.setDataEmissao(LocalDateTime.of(2026, 12, 6, 15, 10, 0));
        nfce.setChaveAcesso("35261299999999000199650010000043211000043219");
        nfce.setNumeroProtocolo("135260000009999");
        nfce.setValorProdutos(new BigDecimal("280.00"));
        nfce.setValorDesconto(new BigDecimal("10.50"));
        nfce.setValorTotal(new BigDecimal("269.50"));
        nfce.setQrcodeVersao("3.00");
        nfce.setUrlConsultaChave("https://www.nfce.fazenda.sp.gov.br/consulta");
        nfce.setQrcodeUrl("https://www.nfce.fazenda.sp.gov.br/qrcode?p=35261299999999000199650010000043211000043219|3|2|1|ABCD");
        nfce.setXmlEnvio("<NFe><infNFe><pag><detPag><tPag>01</tPag><vPag>300.00</vPag></detPag><vTroco>30.50</vTroco></pag></infNFe></NFe>");

        List<NotaFiscalSaidaItem> nfItems = new ArrayList<>();
        for (int i = 1; i <= 28; i++) {
            NotaFiscalSaidaItem it = new NotaFiscalSaidaItem();
            it.setNotaFiscalSaida(nfce);
            it.setNumeroItem(i);
            it.setCodigoProduto("P-" + i);
            it.setDescricao("Item de Teste Térmico Nº " + i);
            it.setNcm("09012100");
            it.setCfop("5102");
            it.setUnidadeComercial("KG");
            it.setQuantidadeComercial(new BigDecimal("1.2500"));
            it.setValorUnitarioComercial(new BigDecimal("8.0000"));
            it.setValorBruto(new BigDecimal("10.00"));
            nfItems.add(it);
        }
        nfce.setItens(nfItems);

        byte[] nfcePdf = danfeRenderer.renderDanfeNfceTermicaPdf(nfce, "Apex Loja", "99999999000199", "12345678909", 80);
        try (PdfReader reader = new PdfReader(nfcePdf)) {
            assertThat(reader.getNumberOfPages()).isEqualTo(1);
            assertThat(reader.getPageSize(1).getHeight()).isGreaterThan(680f);
        }
        String nfceText = extractAllText(nfcePdf);
        assertThat(nfceText).contains(
                "1,25 KG",
                "R$ 269,50",
                "R$ 10,50",
                "Dinheiro: R$ 300,00",
                "Troco: R$ 30,50",
                "QR Code NFC-e (3.00)");

        byte[] escPos = danfeRenderer.renderEscPosPayload(nfce, "Apex Açúcar & Café", "99999999000199", "12345678909");
        String decodedCp850 = new String(escPos, Charset.forName("IBM850"));
        assertThat(decodedCp850).contains("Apex Açúcar & Café", "R$ 269,50", "Troco: R$ 30,50", "QRCODE:");
        assertThat(escPos[2]).isEqualTo((byte) 0x1B);
        assertThat(escPos[3]).isEqualTo((byte) 't');
    }

    @Test
    void comprovanteVendaEndpointsA480mm58mmSegundaViaIsolamentoEUnidadesMedidaApi() throws Exception {
        String vendedorToken = login("v5_vendedor");
        String gerenteToken = login("v5_gerente");
        String estoquistaToken = criarUsuarioRole("EST_DOC", "ESTOQUISTA", 1L, 1L);

        Cliente cliente = clienteRepository.findByEmpresaIdAndFilialIdOrderByNomeRazaoAsc(1L, 1L)
                .stream().findFirst().orElseThrow();
        Produto prod = criarProduto("Produto Doc " + System.nanoTime(), "KG", new BigDecimal("50.00"));

        // Cria venda real pelo vendedor
        MvcResult vendaRes = mvc.perform(post("/api/vendas")
                        .header("Authorization", "Bearer " + vendedorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", cliente.getIdCliente(),
                                "desconto", 0,
                                "observacao", "Retirar no balcao",
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "unidadeVenda", "KG",
                                        "quantidade", new BigDecimal("1.5000")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();

        // A4 + 2a via
        byte[] a4Bytes = mvc.perform(get("/api/v1/vendas/" + vendaId + "/comprovante.pdf")
                        .param("formato", "A4")
                        .param("segundaVia", "true")
                        .header("Authorization", "Bearer " + vendedorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(a4Bytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(extractAllText(a4Bytes)).contains("2ª VIA", "DOCUMENTO COMERCIAL SEM VALOR FISCAL", "1,5 KG", "R$ 75,00");

        // 80mm e 58mm (/api alias tambem)
        byte[] mm80 = mvc.perform(get("/api/v1/vendas/" + vendaId + "/comprovante.pdf")
                        .param("formato", "80MM")
                        .header("Authorization", "Bearer " + gerenteToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (PdfReader r80 = new PdfReader(mm80)) {
            assertThat(r80.getPageSize(1).getWidth()).isEqualTo(226f);
        }

        byte[] mm58 = mvc.perform(get("/api/vendas/" + vendaId + "/comprovante.pdf")
                        .param("formato", "58MM")
                        .header("Authorization", "Bearer " + gerenteToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (PdfReader r58 = new PdfReader(mm58)) {
            assertThat(r58.getPageSize(1).getWidth()).isEqualTo(164f);
        }

        // Isolamento horizontal vendedor e multi-tenant
        String outroVendedor = criarUsuarioRole("VEND2_DOC", "VENDEDOR", 1L, 1L);
        mvc.perform(get("/api/v1/vendas/" + vendaId + "/comprovante.pdf")
                        .header("Authorization", "Bearer " + outroVendedor))
                .andExpect(status().isForbidden());

        String outroTenant = criarUsuarioOutroTenantELogar("doc_iso");
        mvc.perform(get("/api/v1/vendas/" + vendaId + "/comprovante.pdf")
                        .header("Authorization", "Bearer " + outroTenant))
                .andExpect(status().isNotFound());

        // UnidadeMedidaController & ProdutoUnidadeConversao endpoints
        mvc.perform(get("/api/v1/unidades-medida")
                        .header("Authorization", "Bearer " + vendedorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'KG')]").isNotEmpty());

        String unitCode = com.apexgestor.testing.TestIdGenerator.shortCode("U", 10);
        mvc.perform(post("/api/v1/unidades-medida")
                        .header("Authorization", "Bearer " + vendedorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", unitCode,
                                "descricao", "Unidade Proibida Vendedor",
                                "permiteFracionado", true,
                                "casasDecimais", 2))))
                .andExpect(status().isForbidden());

        MvcResult unitRes = mvc.perform(post("/api/v1/unidades-medida")
                        .header("Authorization", "Bearer " + estoquistaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", unitCode,
                                "descricao", "Bobina Personalizada",
                                "codigoSefaz", "BOB",
                                "permiteFracionado", true,
                                "casasDecimais", 3))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value(unitCode))
                .andReturn();
        long unitId = json.readTree(unitRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(put("/api/v1/unidades-medida/" + unitId)
                        .header("Authorization", "Bearer " + estoquistaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", unitCode,
                                "descricao", "Bobina Atualizada",
                                "codigoSefaz", "BOB",
                                "permiteFracionado", true,
                                "casasDecimais", 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Bobina Atualizada"));

        MvcResult convRes = mvc.perform(post("/api/v1/produtos/" + prod.getIdProduto() + "/conversoes-unidade")
                        .header("Authorization", "Bearer " + estoquistaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "unidadeOrigem", "CX",
                                "unidadeDestino", "KG",
                                "contexto", "VENDA",
                                "fatorConversao", new BigDecimal("25.000000"),
                                "precoVendaEspecifico", new BigDecimal("1150.00"),
                                "padraoContexto", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fatorConversao").value(25.0))
                .andReturn();
        long convId = json.readTree(convRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/v1/produtos/" + prod.getIdProduto() + "/conversoes-unidade")
                        .header("Authorization", "Bearer " + vendedorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unidadeOrigem").value("CX"));

        // Outro tenant nao enxerga conversao nem unidade
        mvc.perform(get("/api/v1/produtos/" + prod.getIdProduto() + "/conversoes-unidade")
                        .header("Authorization", "Bearer " + outroTenant))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/v1/produtos/" + prod.getIdProduto() + "/conversoes-unidade/" + convId)
                        .header("Authorization", "Bearer " + estoquistaToken))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/unidades-medida/" + unitId)
                        .header("Authorization", "Bearer " + estoquistaToken))
                .andExpect(status().isNoContent());
    }

    private Produto criarProduto(String descricao, String unidade, BigDecimal preco) {
        Categoria cat = categoriaRepository.findVisibleToTenant(1L, 1L).stream().findFirst().orElseThrow();
        Produto p = new Produto();
        p.setDescricao(descricao);
        p.setCodigoInterno(com.apexgestor.testing.TestIdGenerator.uniqueTag("DOC"));
        p.setCodigoBarras(com.apexgestor.testing.TestIdGenerator.ean13());
        p.setCusto(preco.multiply(new BigDecimal("0.5")));
        p.setValorVenda(preco);
        p.setQuantidadeEstoque(new BigDecimal("100.0000"));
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

    private String extractAllText(byte[] pdfBytes) throws Exception {
        try (PdfReader reader = new PdfReader(pdfBytes)) {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                sb.append(extractor.getTextFromPage(page)).append('\n');
            }
            return sb.toString();
        }
    }

    private String login(String login) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "login", login,
                                "senha", "Apex@2026",
                                "consentVersion", "2026-01",
                                "acceptedPrivacyTerms", true))))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String criarUsuarioRole(String prefix, String roleName, Long empresaId, Long filialId) throws Exception {
        String unique = (prefix + "_" + System.nanoTime()).toLowerCase(java.util.Locale.ROOT);
        Perfil perfil = perfilRepository.findByNome(roleName).orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome(roleName);
            p.setStatus(1);
            return perfilRepository.save(p);
        });
        Usuario u = new Usuario();
        u.setNome(roleName + " " + unique);
        u.setLogin(unique);
        u.setSenha(passwordEncoder.encode("Apex@2026"));
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(empresaId);
        u.setFilialId(filialId);
        u.setPerfil(perfil);
        usuarioRepository.save(u);
        return login(unique);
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
        fil.setCodigo("FILW");
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        return criarUsuarioRole(prefix, "GERENTE", emp.getIdEmpresa(), fil.getIdFilial());
    }
}
