package com.apexgestor.estoque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Controller.ProdutoController;
import DTO.CaixaAbrirSessaoRequestDTO;
import DTO.CaixaOperacaoAbrirRequestDTO;
import DTO.NfeXmlEfetivacaoRequestDTO;
import DTO.NfeXmlItemEfetivacaoDTO;
import DTO.ProdutoRequestDTO;
import DTO.RecebimentoVendaRequestDTO;
import DTO.VendaDevolucaoRequestDTO;
import Model.*;
import Repository.*;
import Service.*;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_estoque_fracionado_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "apex.license.enforcement.enabled=false",
                "spring.flyway.enabled=true",
                "spring.jpa.hibernate.ddl-auto=validate",
                "apex.security.require-auth=true",
                "apex.jwt.secret=estoque-fracionado-test-secret-with-32-chars"
        })
@ActiveProfiles("test")
@AutoConfigureMockMvc
class EstoqueFracionadoConversaoUnidadesTests {

    private static final AtomicLong SEQ = new AtomicLong(85000L);

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private CategoriaRepository categoriaRepository;
    @Autowired private FornecedorRepository fornecedorRepository;
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;
    @Autowired private ProdutoRepository produtoRepository;
    @Autowired private ProdutoUnidadeConversaoRepository conversaoRepository;
    @Autowired private EstoqueMovimentacaoRepository movRepository;
    @Autowired private VendaService vendaService;
    @Autowired private CaixaService caixaService;
    @Autowired private EstoqueMovimentacaoService estoqueMovimentacaoService;
    @Autowired private NfeCustoConversaoCalculator custoCalculator;
    @Autowired private NfeImportacaoService nfeImportacaoService;
    @Autowired private UnidadeMedidaConversaoService unidadeMedidaConversaoService;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void vendeFracionadoMetrosMetroQuadradoEKiloComPrecisaoQuatroCasas() {
        TenantFixture t = criarTenantBase("FRAC1", "11222333000181");
        Produto prodMetro = criarProduto(t, "Cabo Eletrico 2.5mm", "M", true, 3,
                new BigDecimal("10.0000"), new BigDecimal("5.00"), new BigDecimal("12.00"));
        Produto prodM2 = criarProduto(t, "Porcelanato Polido", "M2", true, 4,
                new BigDecimal("20.0000"), new BigDecimal("40.00"), new BigDecimal("80.00"));
        Produto prodKg = criarProduto(t, "Tempero Artesanal", "KG", true, 3,
                new BigDecimal("5.0000"), new BigDecimal("30.00"), new BigDecimal("100.00"));

        abrirCaixaPara(t);

        // Envia itens fora de ordem (prodKg > prodM2 > prodMetro) para validar ordenacao de lock deterministica.
        Venda venda = new Venda();
        venda.setCliente(t.cliente);
        venda.setUsuario(t.gerente);
        venda.setDesconto(BigDecimal.ZERO);
        venda.setItens(new ArrayList<>(List.of(
                itemVenda(prodKg.getIdProduto(), new BigDecimal("0.350"), "KG"),
                itemVenda(prodM2.getIdProduto(), new BigDecimal("12.75"), "M2"),
                itemVenda(prodMetro.getIdProduto(), new BigDecimal("2.5"), "M"))));

        MockHttpServletRequest req = mockRequest(t, "ROLE_GERENTE");
        Venda criada = vendaService.realizarVenda(venda, t.empresaId, t.filialId, req);

        // Total esperado: (0.350 * 100 = 35.00) + (12.75 * 80 = 1020.00) + (2.5 * 12 = 30.00) = 1085.00
        assertThat(criada.getValorTotal()).isEqualByComparingTo("1085.00");

        Venda finalizada = vendaService.receberNoCaixa(
                criada.getIdVenda(),
                new RecebimentoVendaRequestDTO(t.dinheiro.getIdFormaPagamento(), new BigDecimal("1085.00"), 1),
                t.empresaId,
                t.filialId,
                req);
        assertThat(finalizada.getStatusOperacional()).isEqualTo(VendaStatus.FINALIZADA);

        assertThat(produtoRepository.findById(prodMetro.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("7.5000");
        assertThat(produtoRepository.findById(prodM2.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("7.2500");
        assertThat(produtoRepository.findById(prodKg.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("4.6500");

        List<EstoqueMovimentacao> movsM2 = movRepository.findByProdutoIdProdutoAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                prodM2.getIdProduto(), t.empresaId, t.filialId);
        assertThat(movsM2).hasSize(1);
        assertThat(movsM2.get(0).getQuantidade()).isEqualByComparingTo("12.7500");
        assertThat(movsM2.get(0).getSaldoAnterior()).isEqualByComparingTo("20.0000");
        assertThat(movsM2.get(0).getSaldoPosterior()).isEqualByComparingTo("7.2500");

        // Devolucao parcial fracionada de 1.2500 m2 devolve exatamente 1.2500 ao estoque (7.2500 -> 8.5000).
        VendaDevolucao dev = vendaService.registrarDevolucao(
                finalizada.getIdVenda(),
                new VendaDevolucaoRequestDTO("PARCIAL", "Sobra de obra",
                        List.of(new VendaDevolucaoRequestDTO.ItemDTO(prodM2.getIdProduto(), null, new BigDecimal("1.2500")))),
                t.empresaId,
                t.filialId,
                req,
                "dev-frac-1");
        assertThat(dev.getValorAjuste()).isEqualByComparingTo("100.00");
        assertThat(produtoRepository.findById(prodM2.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("8.5000");
    }

    @Test
    void converteCaixaParaMetroQuadradoSemPerdaSilenciosaECalculaNfeFracionada() {
        TenantFixture t = criarTenantBase("FRAC2", "22333444000160");
        Produto pisoM2 = criarProduto(t, "Piso Retificado 60x60", "M2", true, 4,
                new BigDecimal("10.0000"), new BigDecimal("35.00"), new BigDecimal("55.00"));

        ProdutoUnidadeConversao conv = new ProdutoUnidadeConversao();
        conv.setEmpresaId(t.empresaId);
        conv.setFilialId(t.filialId);
        conv.setProduto(pisoM2);
        conv.setUnidadeOrigem("CX");
        conv.setUnidadeDestino("M2");
        conv.setContexto("VENDA");
        conv.setFatorConversao(new BigDecimal("2.400000"));
        conv.setPrecoVendaEspecifico(new BigDecimal("120.00"));
        conv.setPadraoContexto(true);
        conv.setAtivo(true);
        conversaoRepository.save(conv);

        abrirCaixaPara(t);
        MockHttpServletRequest req = mockRequest(t, "ROLE_GERENTE");

        // Vende 2 CX (= 4.8000 M2 no estoque base, ao preco especifico de R$ 120.00/CX = R$ 240.00).
        Venda venda = new Venda();
        venda.setCliente(t.cliente);
        venda.setUsuario(t.gerente);
        venda.setDesconto(BigDecimal.ZERO);
        venda.setItens(new ArrayList<>(List.of(itemVenda(pisoM2.getIdProduto(), new BigDecimal("2"), "CX"))));

        Venda criada = vendaService.realizarVenda(venda, t.empresaId, t.filialId, req);
        assertThat(criada.getValorTotal()).isEqualByComparingTo("240.00");
        assertThat(criada.getItens().get(0).getFatorConversaoVenda()).isEqualByComparingTo("2.400000");
        assertThat(criada.getItens().get(0).getQuantidadeEstoqueBaixada()).isEqualByComparingTo("4.8000");

        vendaService.receberNoCaixa(
                criada.getIdVenda(),
                new RecebimentoVendaRequestDTO(t.dinheiro.getIdFormaPagamento(), new BigDecimal("240.00"), 1),
                t.empresaId,
                t.filialId,
                req);

        assertThat(produtoRepository.findById(pisoM2.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("5.2000");

        // NfeCustoConversaoCalculator nao rejeita mais conversao fracionada (ex: 2 CX * 1.25 = 2.5000 M2).
        NfeCustoConversaoCalculator.ResultadoConversaoCusto res = custoCalculator.calcular(
                new BigDecimal("2.0000"),
                new BigDecimal("1.250000"),
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                new BigDecimal("10.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("5.2000"),
                new BigDecimal("35.00"));
        assertThat(res.quantidadeEstoqueEntrada()).isEqualByComparingTo("2.5000");
        assertThat(res.custoAquisicaoTotal()).isEqualByComparingTo("110.00");
        assertThat(res.custoUnitarioEfetivo()).isEqualByComparingTo("44.0000");

        // Ajuste manual fracionado preserva escala 4.
        EstoqueMovimentacao ajuste = estoqueMovimentacaoService.aplicar(
                pisoM2.getIdProduto(),
                TipoMovimentacaoEstoque.INVENTARIO,
                null,
                new BigDecimal("6.3750"),
                "Inventario",
                null,
                "Contagem fisica fracionada",
                t.empresaId,
                t.filialId,
                t.gerente.getIdUsuario());
        assertThat(ajuste.getSaldoPosterior()).isEqualByComparingTo("6.3750");
    }

    @Test
    void rejeitaQuantidadeFracionadaParaUnidadeInteiraUn() {
        TenantFixture t = criarTenantBase("FRAC3", "33444555000148");
        Produto prodUn = criarProduto(t, "Mouse USB", "UN", false, 0,
                new BigDecimal("10.0000"), new BigDecimal("20.00"), new BigDecimal("50.00"));

        assertThatThrownBy(() -> unidadeMedidaConversaoService.validarQuantidadeParaProduto(
                t.empresaId, t.filialId, prodUn, "UN", new BigDecimal("1.5")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("UN");

        Venda venda = new Venda();
        venda.setCliente(t.cliente);
        venda.setUsuario(t.gerente);
        venda.setDesconto(BigDecimal.ZERO);
        venda.setItens(new ArrayList<>(List.of(itemVenda(prodUn.getIdProduto(), new BigDecimal("1.5"), "UN"))));
        MockHttpServletRequest req = mockRequest(t, "ROLE_GERENTE");

        assertThatThrownBy(() -> vendaService.realizarVenda(venda, t.empresaId, t.filialId, req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("UN");

        assertThatThrownBy(() -> estoqueMovimentacaoService.aplicar(
                prodUn.getIdProduto(),
                TipoMovimentacaoEstoque.ENTRADA,
                new BigDecimal("0.5"),
                null,
                "Ajuste",
                null,
                "Tentativa fracionada em UN",
                t.empresaId,
                t.filialId,
                t.gerente.getIdUsuario()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("UN");
    }

    @Test
    void produtoControllerExigeStockAdjustNaAlteracaoDeEstoqueEPreservaQuandoNulo() throws Exception {
        TenantFixture t = criarTenantBase("FRAC4", "44555666000120");
        Produto prod = criarProduto(t, "Fio Rigido", "M", true, 3,
                new BigDecimal("12.5000"), new BigDecimal("3.00"), new BigDecimal("7.50"));

        String gerenteTok = token(t.gerente.getIdUsuario(), t.gerente.getLogin(), "ROLE_GERENTE", t.empresaId, t.filialId);

        // PUT com quantidadeEstoque=null NAO zera o estoque (mantem 12.5000).
        Map<String, Object> bodySemEstoque = new LinkedHashMap<>();
        bodySemEstoque.put("descricao", "Fio Rigido Atualizado");
        bodySemEstoque.put("custo", new BigDecimal("3.00"));
        bodySemEstoque.put("codigoBarras", prod.getCodigoBarras());
        bodySemEstoque.put("codigoInterno", prod.getCodigoInterno());
        bodySemEstoque.put("unidadeMedida", "M");
        bodySemEstoque.put("valorVenda", new BigDecimal("7.50"));
        bodySemEstoque.put("permiteVendaFracionada", true);
        bodySemEstoque.put("casasDecimaisQuantidade", 3);
        bodySemEstoque.put("status", 1);
        bodySemEstoque.put("fornecedor", Map.of("idFornecedor", t.fornecedor.getIdFornecedor()));
        bodySemEstoque.put("categoria", Map.of("idCategoria", t.categoria.getIdCategoria()));

        mvc.perform(put("/api/produtos/{id}", prod.getIdProduto())
                        .header("Authorization", gerenteTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(bodySemEstoque)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeEstoque").value(12.5));

        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("12.5000");

        // Guard unitario direto: quem tem PRODUCT_UPDATE mas NAO tem STOCK_ADJUST e bloqueado ao alterar estoque.
        ProdutoController controller = new ProdutoController();
        ProdutoService mockProdService = mock(ProdutoService.class);
        AuthorizationService mockAuth = mock(AuthorizationService.class);
        PrivacyGuardService mockPrivacy = mock(PrivacyGuardService.class);
        AuditTrailService mockAudit = mock(AuditTrailService.class);
        TenantScopeService mockTenant = mock(TenantScopeService.class);
        ReflectionTestUtils.setField(controller, "produtoService", mockProdService);
        ReflectionTestUtils.setField(controller, "authorizationService", mockAuth);
        ReflectionTestUtils.setField(controller, "privacyGuardService", mockPrivacy);
        ReflectionTestUtils.setField(controller, "auditTrailService", mockAudit);
        ReflectionTestUtils.setField(controller, "tenantScopeService", mockTenant);

        when(mockTenant.empresaId(any())).thenReturn(t.empresaId);
        when(mockTenant.filialId(any())).thenReturn(t.filialId);
        when(mockProdService.buscarPorId(prod.getIdProduto(), t.empresaId, t.filialId)).thenReturn(Optional.of(prod));
        doNothing().when(mockAuth).require(any(), eq(ApexPermission.PRODUCT_UPDATE), any(), any());
        doThrow(new AccessDeniedException("Permissao insuficiente: stock.adjust"))
                .when(mockAuth).require(any(), eq(ApexPermission.STOCK_ADJUST), any(), any());

        ProdutoRequestDTO dtoComNovoEstoque = new ProdutoRequestDTO(
                prod.getDescricao(), prod.getCusto(), prod.getCodigoBarras(), prod.getCodigoInterno(),
                null, null, null, null, "M", null, null, new BigDecimal("99.0000"),
                BigDecimal.ONE, prod.getValorVenda(), null, null, null, null, null,
                null, null, null, null, null, 1,
                new ProdutoRequestDTO.RefDTO(t.fornecedor.getIdFornecedor(), null, null),
                new ProdutoRequestDTO.RefDTO(null, t.categoria.getIdCategoria(), null),
                t.empresaId, t.filialId);

        assertThatThrownBy(() -> controller.atualizar(prod.getIdProduto(), dtoComNovoEstoque, new MockHttpServletRequest()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("stock.adjust");
    }

    @Test
    void notaFiscalBloqueiaXmlAcimaDe2MbECategoriaDeOutroTenant() throws Exception {
        TenantFixture tA = criarTenantBase("FRAC5A", "55666777000105");
        TenantFixture tB = criarTenantBase("FRAC5B", "66777888000199");
        String gerenteTokA = token(tA.gerente.getIdUsuario(), tA.gerente.getLogin(), "ROLE_GERENTE", tA.empresaId, tA.filialId);

        // 1. Upload XML > 2 MB deve retornar 413 Payload Too Large.
        byte[] oversizedXml = ("<NFe>" + "A".repeat(2 * 1024 * 1024 + 64) + "</NFe>").getBytes(StandardCharsets.UTF_8);
        MockMultipartFile oversizedFile = new MockMultipartFile(
                "file", "gigante.xml", MediaType.APPLICATION_XML_VALUE, oversizedXml);
        mvc.perform(multipart("/api/nfs/xml/pre-analisar")
                        .file(oversizedFile)
                        .header("Authorization", gerenteTokA))
                .andExpect(status().isPayloadTooLarge());

        String bigJsonPayload = json.writeValueAsString(Map.of("xml", new String(oversizedXml, StandardCharsets.UTF_8)));
        mvc.perform(post("/api/nfs/xml/pre-analisar")
                        .header("Authorization", gerenteTokA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bigJsonPayload))
                .andExpect(status().isPayloadTooLarge());

        // 2. Efetivacao NF-e com categoriaContaPagarId pertencente ao tenant B deve ser bloqueada.
        String chave = validChaveNfe("352611" + tB.filial.getCnpj() + "55001000000901100000901");
        String xml = buildSampleNfeXml(chave, "901", "1", tB.filial.getCnpj(), tA.filial.getCnpj(),
                "M2-FORN", "SEM GTIN", "M2", "2.5000", "20.0000", "50.00");

        NfeXmlEfetivacaoRequestDTO bodyCrossTenantCat = new NfeXmlEfetivacaoRequestDTO(
                chave,
                xml,
                "901",
                "1",
                "55",
                "COMPRA",
                LocalDateTime.of(2026, 11, 20, 10, 0),
                tB.filial.getCnpj(),
                tA.filial.getCnpj(),
                tA.fornecedor.getIdFornecedor(),
                null,
                new BigDecimal("50.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("50.00"),
                Boolean.TRUE,
                tB.categoria.getIdCategoria(),
                "Teste IDOR categoria",
                List.of(),
                List.of(new NfeXmlItemEfetivacaoDTO(
                        1, "M2-FORN", "Porcelanato M2", "SEM GTIN", "69072100", "5102",
                        "M2", new BigDecimal("2.5000"), new BigDecimal("20.0000"),
                        "M2", new BigDecimal("2.5000"), new BigDecimal("50.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        "CRIAR_NOVO", null, BigDecimal.ONE, "M2", "Porcelanato M2",
                        tA.categoria.getIdCategoria(), new BigDecimal("40.00"), "APEX", BigDecimal.ONE, "NOVO_PRODUTO", true)));

        MockHttpServletRequest reqA = mockRequest(tA, "ROLE_GERENTE");
        assertThatThrownBy(() -> nfeImportacaoService.efetivar(bodyCrossTenantCat, tA.empresaId, tA.filialId, reqA, "nfe-cat-idor-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nao encontrada no tenant");
    }

    @Test
    void caixaServiceConverteConflitoEm409Conflict() {
        TenantFixture t = criarTenantBase("FRAC6", "77888999000112");
        MockHttpServletRequest req = mockRequest(t, "ROLE_GERENTE");

        caixaService.abrirOperacaoFilial(new CaixaOperacaoAbrirRequestDTO("Abertura 1"), req);
        assertThatThrownBy(() -> caixaService.abrirOperacaoFilial(new CaixaOperacaoAbrirRequestDTO("Abertura 2"), req))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    private void abrirCaixaPara(TenantFixture t) {
        MockHttpServletRequest req = mockRequest(t, "ROLE_GERENTE");
        caixaService.abrirOperacaoFilial(new CaixaOperacaoAbrirRequestDTO("Operacao Frac"), req);
        caixaService.abrir(new CaixaAbrirSessaoRequestDTO(new BigDecimal("100.00"), new BigDecimal("100.00"),
                null, t.gerente.getLogin(), "Caixa Frac"), req);
    }

    private ProdutoVenda itemVenda(Long produtoId, BigDecimal qtd, String unidadeVenda) {
        Produto ref = new Produto();
        ref.setIdProduto(produtoId);
        ProdutoVenda item = new ProdutoVenda();
        item.setProduto(ref);
        item.setQuantidade(qtd);
        item.setUnidadeVenda(unidadeVenda);
        return item;
    }

    private Produto criarProduto(
            TenantFixture t,
            String desc,
            String unidade,
            boolean fracionado,
            int casas,
            BigDecimal estoque,
            BigDecimal custo,
            BigDecimal venda) {
        long seq = SEQ.incrementAndGet();
        Produto p = new Produto();
        p.setDescricao(desc);
        p.setCodigoBarras("78900" + seq);
        p.setCodigoInterno("FR-" + seq);
        p.setUnidadeMedida(unidade);
        p.setUnidadeVenda(unidade);
        p.setUnidadeCompra(unidade);
        p.setPermiteVendaFracionada(fracionado);
        p.setCasasDecimaisQuantidade(casas);
        p.setQuantidadeEstoque(estoque);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setCusto(custo);
        p.setValorVenda(venda);
        p.setStatus(1);
        p.setEmpresaId(t.empresaId);
        p.setFilialId(t.filialId);
        p.setCategoria(t.categoria);
        p.setFornecedor(t.fornecedor);
        return produtoRepository.save(p);
    }

    private TenantFixture criarTenantBase(String prefix, String cnpjFilial) {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + prefix + " " + seq);
        emp.setNomeFantasia(prefix);
        emp.setCnpj(cnpjFilial);
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setNome("Matriz " + prefix);
        fil.setCodigo("M-" + seq);
        fil.setCnpj(cnpjFilial);
        fil.setMatriz(true);
        fil.setStatus(1);
        fil.setCriadoEm(LocalDateTime.now());
        fil = filialRepository.save(fil);

        Perfil perfil = perfilRepository.findByNome("GERENTE").orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome("GERENTE");
            p.setStatus(1);
            return perfilRepository.save(p);
        });

        Usuario u = new Usuario();
        u.setNome("Gerente " + prefix);
        u.setLogin((prefix + "_" + seq).toLowerCase());
        u.setSenha("$2a$12$test");
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(emp.getIdEmpresa());
        u.setFilialId(fil.getIdFilial());
        u.setPerfil(perfil);
        u = usuarioRepository.save(u);

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente " + prefix);
        cli.setTelefone("61999990000");
        cli.setTipoDocumento(1);
        cli.setCpfCnpj(String.format("%011d", seq));
        cli.setDataCadastro(LocalDateTime.now());
        cli.setStatus(1);
        cli.setEmpresaId(emp.getIdEmpresa());
        cli.setFilialId(fil.getIdFilial());
        cli = clienteRepository.save(cli);

        Categoria cat = new Categoria();
        cat.setDescricao("Cat " + prefix + " " + seq);
        cat.setStatus(1);
        cat.setEmpresaId(emp.getIdEmpresa());
        cat.setFilialId(fil.getIdFilial());
        cat = categoriaRepository.save(cat);

        Endereco end = new Endereco();
        end.setCep("71000100");
        end.setCidade("Brasilia");
        end.setUf("DF");
        end.setEmpresaId(emp.getIdEmpresa());
        end.setFilialId(fil.getIdFilial());

        Fornecedor forn = new Fornecedor();
        forn.setRazaoSocial("Fornecedor " + prefix);
        forn.setNomeFantasia("Forn " + prefix);
        forn.setCnpj(String.format("%014d", seq + 90000000000000L).substring(0, 14));
        forn.setTelefone("6133334444");
        forn.setStatus(1);
        forn.setEmpresaId(emp.getIdEmpresa());
        forn.setFilialId(fil.getIdFilial());
        forn.setDataCadastro(LocalDateTime.now());
        forn.setEndereco(end);
        forn = fornecedorRepository.save(forn);

        FormaPagamento fp = new FormaPagamento();
        fp.setNome("Dinheiro");
        fp.setDescricao("Dinheiro a vista");
        fp.setStatus(1);
        fp.setTipoPagamento(1);
        fp.setBaixaAutomatica(true);
        fp.setGeraRecebivel(false);
        fp.setPermiteParcelamento(false);
        fp.setEmpresaId(emp.getIdEmpresa());
        fp.setFilialId(fil.getIdFilial());
        fp = formaPagamentoRepository.save(fp);

        return new TenantFixture(emp.getIdEmpresa(), fil.getIdFilial(), fil, u, cli, cat, forn, fp);
    }

    private MockHttpServletRequest mockRequest(TenantFixture t, String role) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", token(t.gerente.getIdUsuario(), t.gerente.getLogin(), role, t.empresaId, t.filialId));
        return req;
    }

    private String token(Long uid, String login, String role, Long empresaId, Long filialId) {
        return "Bearer " + jwtTokenService.issueAccessToken(
                uid, login, login, List.of(role), empresaId, filialId, Duration.ofMinutes(15));
    }

    private static String validChaveNfe(String base43) {
        int peso = 2;
        int soma = 0;
        for (int i = base43.length() - 1; i >= 0; i--) {
            soma += Character.getNumericValue(base43.charAt(i)) * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int mod = soma % 11;
        int dv = (mod == 0 || mod == 1) ? 0 : 11 - mod;
        return base43 + dv;
    }

    private static String buildSampleNfeXml(
            String chave44, String numero, String serie, String emitCnpj, String destCnpj,
            String codForn, String ean, String uCom, String qCom, String vUnCom, String vProd) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00">
                  <NFe>
                    <infNFe Id="NFe%s" versao="4.00">
                      <ide>
                        <cUF>35</cUF>
                        <natOp>COMPRA PARA COMERCIALIZACAO</natOp>
                        <mod>55</mod>
                        <serie>%s</serie>
                        <nNF>%s</nNF>
                        <dhEmi>2026-11-20T10:00:00-03:00</dhEmi>
                      </ide>
                      <emit>
                        <CNPJ>%s</CNPJ>
                        <xNome>Fornecedor XML LTDA</xNome>
                        <enderEmit><xMun>Sao Paulo</xMun><UF>SP</UF><CEP>01001000</CEP></enderEmit>
                      </emit>
                      <dest>
                        <CNPJ>%s</CNPJ>
                        <xNome>Destinatario Teste LTDA</xNome>
                      </dest>
                      <det nItem="1">
                        <prod>
                          <cProd>%s</cProd>
                          <cEAN>%s</cEAN>
                          <xProd>Porcelanato M2</xProd>
                          <NCM>69072100</NCM>
                          <CFOP>5102</CFOP>
                          <uCom>%s</uCom>
                          <qCom>%s</qCom>
                          <vUnCom>%s</vUnCom>
                          <vProd>%s</vProd>
                          <uTrib>%s</uTrib>
                          <qTrib>%s</qTrib>
                        </prod>
                      </det>
                      <total>
                        <ICMSTot>
                          <vProd>%s</vProd>
                          <vFrete>0.00</vFrete>
                          <vSeg>0.00</vSeg>
                          <vDesc>0.00</vDesc>
                          <vOutro>0.00</vOutro>
                          <vIPI>0.00</vIPI>
                          <vST>0.00</vST>
                          <vNF>%s</vNF>
                        </ICMSTot>
                      </total>
                    </infNFe>
                  </NFe>
                </nfeProc>
                """.formatted(chave44, serie, numero, emitCnpj, destCnpj, codForn, ean, uCom, qCom, vUnCom, vProd, uCom, qCom, vProd, vProd);
    }

    private record TenantFixture(
            Long empresaId,
            Long filialId,
            Filial filial,
            Usuario gerente,
            Cliente cliente,
            Categoria categoria,
            Fornecedor fornecedor,
            FormaPagamento dinheiro) {
    }
}
