package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Categoria;
import Model.Cliente;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Endereco;
import Model.Filial;
import Model.FormaPagamento;
import Model.Fornecedor;
import Model.Perfil;
import Model.Produto;
import Model.ProdutoUnidadeConversao;
import Model.Usuario;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FormaPagamentoRepository;
import Repository.FornecedorRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.ProdutoUnidadeConversaoRepository;
import Repository.UsuarioRepository;
import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_logistica_lote2;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LogisticaLote2IntegrationTests {

    private static final AtomicInteger SEQ = new AtomicInteger(200);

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
    @Autowired private ProdutoUnidadeConversaoRepository conversaoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cenario2_separacaoParcial12De20_saldo8PendenteENovaSeparacao() throws Exception {
        TenantFixture fx = criarTenant("L2C2", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");

        Produto prod = criarProduto(fx, "Porcelanato Liquido", new BigDecimal("50.0000"),
                "7891111000011", "COR-A1", true, "Manter na sombra", false, false, false);
        long agId = criarVendaEAgendamento(fx, prod.getIdProduto(), new BigDecimal("20.0000"),
                "ENTREGA_DOMICILIO", false);

        // Cria lote individual -> inicia -> separa apenas 12 de 20 com motivo e NOVA_SEPARACAO
        MvcResult loteRes = mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .header("Idempotency-Key", "c2-lote-1-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(agId),
                                "tipoLote", "INDIVIDUAL"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_SEPARACAO"))
                .andReturn();
        JsonNode loteJson = json.readTree(loteRes.getResponse().getContentAsString());
        long loteId = loteJson.get("id").asLong();
        long sepItemId = loteJson.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/itens/" + sepItemId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "quantidadeSeparada", new BigDecimal("12.0000"),
                                "motivoDivergencia", "Somente 12 caixas intactas na prateleira",
                                "encaminhamento", "NOVA_SEPARACAO",
                                "observacoes", "Solicitado reposicao de 8 caixas"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SEPARACAO_PARCIAL"))
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").value(12.0))
                .andExpect(jsonPath("$.itens[0].quantidadeFaltante").value(8.0))
                .andExpect(jsonPath("$.itens[0].status").value("PARCIAL"))
                .andExpect(jsonPath("$.itens[0].rateios[0].quantidadeSeparadaRateada").value(12.0))
                .andExpect(jsonPath("$.itens[0].rateios[0].quantidadeFaltanteRateada").value(8.0));

        // Finaliza mantendo SEPARACAO_PARCIAL (8 faltantes NUNCA marcadas como entregues)
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SEPARACAO_PARCIAL"));

        // Nova separacao automatica para o mesmo agendamento puxa EXATAMENTE as 8 unidades faltantes
        MvcResult lote2Res = mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(agId),
                                "tipoLote", "INDIVIDUAL"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].quantidadeSolicitada").value(8.0))
                .andReturn();
        assertThat(json.readTree(lote2Res.getResponse().getContentAsString()).get("id").asLong())
                .isNotEqualTo(loteId);

        // Tentativa de criar terceiro lote com saldo ja todo alocado -> 409 Conflict
        mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agId)))))
                .andExpect(status().isConflict());
    }

    @Test
    void separacaoAgrupadaConcluiRateioExato10_15_5_e_porLocalizacaoOrdenaPickingEFiltraFilas() throws Exception {
        TenantFixture fx = criarTenant("L2AG", "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");

        // Cria 2 enderecos fisicos com ordens de picking distintas (RUA-A = 10, RUA-B = 20)
        criarEnderecoDeposito(tokGerente, "RUA-B", "B", 20);
        criarEnderecoDeposito(tokGerente, "RUA-A", "A", 10);

        Produto prodPrincipal = criarProduto(fx, "Bloco Ceramico", new BigDecimal("100.0000"),
                "7892222000021", "RUA-B", false, null, false, false, false);
        Produto prodLocalPrimeiro = criarProduto(fx, "Rejunte Flexivel", new BigDecimal("100.0000"),
                "7892222000038", "RUA-A", true, "Nao empilhar", false, false, false);

        long agA = criarVendaEAgendamento(fx, prodPrincipal.getIdProduto(), new BigDecimal("10.0000"),
                "ENTREGA_DOMICILIO", false);
        long agB = criarVendaEAgendamento(fx, prodPrincipal.getIdProduto(), new BigDecimal("15.0000"),
                "ENTREGA_DOMICILIO", false);
        long agC = criarVendaEAgendamento(fx, prodPrincipal.getIdProduto(), new BigDecimal("5.0000"),
                "ENTREGA_DOMICILIO", false);

        // Onda agrupada soma 10 + 15 + 5 = 30 preservando rateio exato nos 3 pedidos
        MvcResult ondaRes = mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(agA, agB, agC),
                                "tipoLote", "AGRUPADA"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoLote").value("AGRUPADA"))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].quantidadeSolicitada").value(30.0))
                .andExpect(jsonPath("$.itens[0].rateios.length()").value(3))
                .andReturn();
        JsonNode rateios = json.readTree(ondaRes.getResponse().getContentAsString()).get("itens").get(0).get("rateios");
        List<BigDecimal> qtdsRateio = new ArrayList<>();
        rateios.forEach(r -> qtdsRateio.add(r.get("quantidadeRateada").decimalValue()));
        assertThat(qtdsRateio).usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(new BigDecimal("10.0000"), new BigDecimal("15.0000"), new BigDecimal("5.0000"));

        // Lote POR_LOCALIZACAO com 2 SKUs ordena RUA-A (ordem 10) antes de RUA-B (ordem 20)
        long agLoc = criarVendaEAgendamentoDoisItens(fx, prodPrincipal.getIdProduto(), new BigDecimal("2.0000"),
                prodLocalPrimeiro.getIdProduto(), new BigDecimal("3.0000"), "ENTREGA_DOMICILIO");
        mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(agLoc),
                                "tipoLote", "POR_LOCALIZACAO",
                                "aguardarLiberacao", true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_LIBERACAO"))
                .andExpect(jsonPath("$.itens[0].localizacaoCodigo").value("RUA-A"))
                .andExpect(jsonPath("$.itens[0].fragil").value(true))
                .andExpect(jsonPath("$.itens[1].localizacaoCodigo").value("RUA-B"));

        // Filas oficiais e filtros por localizacao/canal funcionam
        mvc.perform(get("/api/v1/logistica/separacoes/filas")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(9));

        mvc.perform(get("/api/v1/logistica/separacoes")
                        .param("localizacao", "RUA-A")
                        .param("status", "AGUARDANDO_LIBERACAO")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void bipagemEmbalagemAlternativa_conferenciaCega_sod_e_aprovacaoDivergencia() throws Exception {
        TenantFixture fx = criarTenant("L2CF", "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");
        String tokConferente = token(fx.conferente, "ROLE_CONFERENTE");

        // Ativa conferencia cega e SoD na filial
        mvc.perform(put("/api/v1/logistica/parametros")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "exigirConferenciaCega", true,
                                "exigirSodSeparacaoConferencia", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exigirConferenciaCega").value(true))
                .andExpect(jsonPath("$.exigirSodSeparacaoConferencia").value(true));

        Produto prod = criarProduto(fx, "Parafuso Sextavado", new BigDecimal("100.0000"),
                "7893333000014", "P-01", false, null, true, false, true);
        // Embalagem alternativa: caixa com 12 unidades (codigoBarrasEmbalagem = 17893333000011)
        ProdutoUnidadeConversao conv = new ProdutoUnidadeConversao();
        conv.setEmpresaId(fx.empresa.getIdEmpresa());
        conv.setFilialId(fx.filial.getIdFilial());
        conv.setProduto(prod);
        conv.setUnidadeOrigem("CX");
        conv.setUnidadeDestino("UN");
        conv.setContexto("VENDA");
        conv.setFatorConversao(new BigDecimal("12.000000"));
        conv.setCodigoBarrasEmbalagem("17893333000011");
        conv.setAtivo(true);
        conversaoRepository.save(conv);

        long agId = criarVendaEAgendamento(fx, prod.getIdProduto(), new BigDecimal("12.0000"),
                "ENTREGA_DOMICILIO", false);

        MvcResult loteRes = mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long loteId = json.readTree(loteRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/iniciar")
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isOk());

        // Produto exige lote e validade; sem lote falha (400)
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/bipar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBarras", "17893333000011",
                                "quantidadeLida", BigDecimal.ONE))))
                .andExpect(status().isBadRequest());

        // Bipa 1 caixa (codigoBarrasEmbalagem -> 12 UN) com lote e validade -> completa 12/12
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/bipar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBarras", "17893333000011",
                                "quantidadeLida", BigDecimal.ONE,
                                "loteProduto", "LOT-2026A",
                                "validadeProduto", LocalDate.now().plusMonths(12).toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").value(12.0))
                .andExpect(jsonPath("$.itens[0].status").value("SEPARADO"));

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CONFERENCIA"));

        // Mesmo usuario que separou (ESTOQUISTA/GERENTE? Aqui atribuimos separadorId=gerente ou testamos direto):
        // Vamos testar SoD criando um usuario com AMBOS papeis/permissoes ou separando com gerente e conferindo com gerente
        long agSod = criarVendaEAgendamento(fx, prod.getIdProduto(), new BigDecimal("1.0000"),
                "ENTREGA_DOMICILIO", false);
        JsonNode loteSod = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(agSod),
                                "separadorUsuarioId", fx.gerente.getIdUsuario()))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long loteSodId = loteSod.get("id").asLong();
        long itemSodId = loteSod.get("itens").get(0).get("id").asLong();
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteSodId + "/itens/" + itemSodId + "/separar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "quantidadeSeparada", BigDecimal.ONE,
                                "loteProduto", "L1",
                                "validadeProduto", LocalDate.now().plusDays(90).toString()))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteSodId + "/finalizar")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteSodId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOD_VIOLATION"));

        // Conferente distinto inicia conferencia cega -> quantidades esperadas ocultas (null) na conferencia E no lote
        MvcResult confRes = mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("volumesEsperados", 1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conferenciaCega").value(true))
                .andExpect(jsonPath("$.itens[0].quantidadeSolicitada").isEmpty())
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").isEmpty())
                .andReturn();
        long confId = json.readTree(confRes.getResponse().getContentAsString()).get("id").asLong();

        // HIGH-2: GET /separacoes/{id} pelo conferente tambem mascara quantidades esperadas durante conferencia cega
        mvc.perform(get("/api/v1/logistica/separacoes/" + loteId)
                        .header("Authorization", bearer(tokConferente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeSolicitada").isEmpty())
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").isEmpty());

        // Conferente bipa apenas 11 (divergencia de 1 unidade!) -> status COM_DIVERGENCIA com esperado ainda mascarado para conferente
        MvcResult regRes = mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "volumesConferidos", 1,
                                "itens", List.of(Map.of(
                                        "codigoBarrasLido", "7893333000014",
                                        "quantidadeConferida", new BigDecimal("11.0000"),
                                        "motivoDivergencia", "Faltou 1 unidade na caixa"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COM_DIVERGENCIA"))
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").isEmpty())
                .andExpect(jsonPath("$.divergencias.length()").value(1))
                .andExpect(jsonPath("$.divergencias[0].quantidadeEsperada").isEmpty())
                .andExpect(jsonPath("$.divergencias[0].quantidadeDiferenca").isEmpty())
                .andReturn();
        long divId = json.readTree(regRes.getResponse().getContentAsString())
                .get("divergencias").get(0).get("id").asLong();

        // HIGH-2 & HIGH-7: Conferente nao pode re-registrar em COM_DIVERGENCIA (409) nem auto-aprovar divergencia (403)
        mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "volumesConferidos", 1,
                                "itens", List.of(Map.of(
                                        "codigoBarrasLido", "7893333000014",
                                        "quantidadeConferida", new BigDecimal("12.0000")))))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/logistica/divergencias/" + divId + "/aprovar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "encaminhamento", "ENTREGA_PARCIAL",
                                "justificativa", "Tentativa indevida de auto-aprovacao"))))
                .andExpect(status().isForbidden());

        // Gerente (independente) ve quantidade esperada da divergencia e aprova -> lote avanca para AGUARDANDO_ORDEM_ENTREGA
        mvc.perform(get("/api/v1/logistica/separacoes/" + loteId)
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.divergencias[0].quantidadeEsperada").value(12.0));

        // Gerente aprova divergencia com justificativa -> lote avanca para AGUARDANDO_ORDEM_ENTREGA
        mvc.perform(post("/api/v1/logistica/divergencias/" + divId + "/aprovar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "encaminhamento", "ENTREGA_PARCIAL",
                                "justificativa", "Cliente concordou em receber 11 unidades com credito"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusResolucao").value("APROVADA"));

        mvc.perform(get("/api/v1/logistica/separacoes/" + loteId)
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_ORDEM_ENTREGA"));
    }

    @Test
    void retiradaBalcaoExpedicaoSemRomaneio_validaCodigoRetiradaESemDuplaBaixa() throws Exception {
        TenantFixture fx = criarTenant("L2EX", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");
        String tokConferente = token(fx.conferente, "ROLE_CONFERENTE");
        String tokCaixa = token(fx.caixa, "ROLE_CAIXA");

        abrirCaixa(fx, tokGerente);
        Produto prod = criarProduto(fx, "Caixa Dagua 500L", new BigDecimal("10.0000"),
                "7894444000017", "EXP-01", false, null, false, false, false);

        // Cria venda e recebe no caixa -> baixa unica para 8.0000 e gera entrada expressa RETIRADA_EXPEDICAO
        long vendaId = criarVenda(fx, tokGerente, prod.getIdProduto(), new BigDecimal("2.0000"),
                "RETIRADA_EXPEDICAO", true);
        mvc.perform(post("/api/v1/caixa/vendas/" + vendaId + "/receber")
                        .header("Authorization", bearer(tokCaixa))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "pagamentos", List.of(Map.of(
                                        "formaPagamentoId", fx.formaDinheiro.getIdFormaPagamento(),
                                        "valor", new BigDecimal("200.00"),
                                        "numeroParcelas", 1))))))
                .andExpect(status().isOk());

        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("8.0000");

        Long agExpId = jdbc.queryForObject(
                "SELECT id_logistica_agendamento FROM logistica_agendamento WHERE venda_id=? AND modalidade='RETIRADA_EXPEDICAO'",
                Long.class, vendaId);
        String codigoRetirada = jdbc.queryForObject(
                "SELECT codigo_retirada FROM logistica_agendamento WHERE id_logistica_agendamento=?",
                String.class, agExpId);

        // Cria lote RETIRADA_EXPEDICAO -> separador NAO recebe codigoRetirada (MEDIUM-1), perfil com LOADING_CONFIRM recebe
        JsonNode lote = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agExpId)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.modalidadeCanal").value("RETIRADA_EXPEDICAO"))
                .andExpect(jsonPath("$.codigoRetirada").isEmpty())
                .andReturn().getResponse().getContentAsString());
        long loteId = lote.get("id").asLong();
        long itemId = lote.get("itens").get(0).get("id").asLong();

        mvc.perform(get("/api/v1/logistica/separacoes/" + loteId)
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoRetirada").value(codigoRetirada));

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/itens/" + itemId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("2.0000")))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isOk());

        long confId = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "separacaoItemId", itemId,
                                        "quantidadeConferida", new BigDecimal("2.0000")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        // Codigo errado -> 400
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/entregar-balcao")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoRetirada", "RET-ERRADO",
                                "recebedorNome", "Marcos"))))
                .andExpect(status().isBadRequest());

        // Codigo valido -> entrega balcao conclui agendamento, registra BAIXA_RETIRADA_EXPEDICAO sem dupla baixa de estoque
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/entregar-balcao")
                        .header("Authorization", bearer(tokConferente))
                        .header("Idempotency-Key", "balcao-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoRetirada", codigoRetirada,
                                "recebedorNome", "Marcos Retirada",
                                "recebedorDocumento", "12345678900"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retiradaRecebedorNome").value("Marcos Retirada"))
                .andExpect(jsonPath("$.retiradaEntregueEm").isNotEmpty());

        assertThat(jdbc.queryForObject(
                "SELECT status FROM logistica_agendamento WHERE id_logistica_agendamento=?",
                String.class, agExpId)).isEqualTo("CONCLUIDO");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM logistica_custodia_movimento WHERE venda_id=? AND tipo_movimento='BAIXA_RETIRADA_EXPEDICAO'",
                Integer.class, vendaId)).isEqualTo(1);
        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo("8.0000");
    }

    @Test
    void cenario5_cancelamentoPosSeparacaoPreDespachoLiberaCustodiaEReserva() throws Exception {
        TenantFixture fx = criarTenant("L2C5", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");

        Produto prod = criarProduto(fx, "Telha PVC", new BigDecimal("20.0000"),
                "7895555000010", "TEL-01", false, null, false, false, false);
        long agId = criarVendaEAgendamento(fx, prod.getIdProduto(), new BigDecimal("5.0000"),
                "ENTREGA_DOMICILIO", true);
        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo("5.0000");

        JsonNode lote = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agId)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long loteId = lote.get("id").asLong();
        long itemId = lote.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/itens/" + itemId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("5.0000")))))
                .andExpect(status().isOk());

        // Cancela lote pos-picking + agendamento antes do despacho -> reserva liberada para 0
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/cancelar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "motivo", "Cliente cancelou pedido antes da expedicao",
                                "cancelarAgendamento", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"));

        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo("0.0000");
        assertThat(jdbc.queryForObject(
                "SELECT status FROM logistica_agendamento WHERE id_logistica_agendamento=?",
                String.class, agId)).isEqualTo("CANCELADO");
    }

    @Test
    void cenario8_concorrenciaCriacaoLotePicking_rbacEMultitenantIdor_e_pdfQr() throws Exception {
        TenantFixture fxEss = criarTenant("L2ES", "ESSENTIAL", "BASIC_PRICING,FINANCIAL_CORE");
        TenantFixture fxA = criarTenant("L2CA", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture fxB = criarTenant("L2CB", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");

        String tokEss = token(fxEss.gerente, "ROLE_GERENTE");
        String tokGerenteA = token(fxA.gerente, "ROLE_GERENTE");
        String tokGerenteB = token(fxB.gerente, "ROLE_GERENTE");
        Usuario motorista = criarUsuario("mot_" + fxA.tag, "Motorista", ensurePerfil("MOTORISTA"),
                fxA.empresa.getIdEmpresa(), fxA.filial.getIdFilial());
        String tokMotorista = token(motorista, "ROLE_MOTORISTA");

        // Plano ESSENTIAL bloqueado com 403; MOTORISTA bloqueado para picking com 403
        mvc.perform(get("/api/v1/logistica/separacoes/filas")
                        .header("Authorization", bearer(tokEss)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FEATURE_NOT_LICENSED"));
        mvc.perform(get("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isForbidden());

        Produto prod = criarProduto(fxA, "Tubo Esgoto 150mm", new BigDecimal("40.0000"),
                "7896666000013", "TUB-01", false, null, false, false, false);
        long agId = criarVendaEAgendamento(fxA, prod.getIdProduto(), new BigDecimal("6.0000"),
                "ENTREGA_DOMICILIO", false);

        // Concorrencia (Cenario 8): 2 threads disputam a criacao do lote para o mesmo agendamento -> 1x 201, 1x 409
        List<MvcResult> concResults = runConcurrently(2, idx -> mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGerenteA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agId)))))
                .andReturn());
        List<Integer> statuses = concResults.stream().map(r -> r.getResponse().getStatus()).toList();
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);

        long loteId = concResults.stream()
                .filter(r -> r.getResponse().getStatus() == 201)
                .findFirst().orElseThrow()
                .getResponse().getContentAsString()
                .transform(body -> {
                    try {
                        return json.readTree(body).get("id").asLong();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });

        // Cross-tenant IDOR -> 404 Not Found
        mvc.perform(get("/api/v1/logistica/separacoes/" + loteId)
                        .header("Authorization", bearer(tokGerenteB)))
                .andExpect(status().isNotFound());

        // PDF + QR endpoint retorna %PDF- valido com texto extraivel
        MvcResult pdfRes = mvc.perform(get("/api/v1/logistica/separacoes/" + loteId + "/pdf")
                        .header("Authorization", bearer(tokGerenteA)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();
        byte[] pdfBytes = pdfRes.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        try (PdfReader reader = new PdfReader(pdfBytes)) {
            assertThat(reader.getNumberOfPages()).isGreaterThanOrEqualTo(1);
            String txt = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(txt).contains("Tubo Esgoto 150mm");
            assertThat(txt).contains("TUB-01");
        }
    }

    @Test
    void high6_bipagemUnitariaIncremental3De3_e_maquinaEstados_e_conferenciaIncompleta() throws Exception {
        TenantFixture fx = criarTenant("L2H6", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");
        String tokConferente = token(fx.conferente, "ROLE_CONFERENTE");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");

        Produto prodA = criarProduto(fx, "Argamassa ACIII", new BigDecimal("50.0000"),
                "7897777000011", "ARG-01", false, null, false, false, false);
        Produto prodB = criarProduto(fx, "Espacador 2mm", new BigDecimal("50.0000"),
                "7897777000028", "ARG-02", false, null, false, false, false);

        long agId = criarVendaEAgendamentoDoisItens(
                fx, prodA.getIdProduto(), new BigDecimal("3.0000"),
                prodB.getIdProduto(), new BigDecimal("2.0000"),
                "ENTREGA_DOMICILIO");

        JsonNode lote = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agId)))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        long loteId = lote.get("id").asLong();
        long itemAId = lote.get("itens").get(0).get("id").asLong();
        long itemBId = lote.get("itens").get(1).get("id").asLong();

        // MEDIUM-2: separador sem permissao gerencial nao pode trocar separadorUsuarioId para outro usuario
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/iniciar")
                        .param("separadorUsuarioId", String.valueOf(fx.gerente.getIdUsuario()))
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isForbidden());

        // HIGH-6: 3 bips unitarios de 1 sobre quantidade 3 SEM exigir motivo nem criar divergencia
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/bipar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBarras", "7897777000011",
                                "quantidadeLida", BigDecimal.ONE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").value(1.0))
                .andExpect(jsonPath("$.itens[0].status").value("PARCIAL"))
                .andExpect(jsonPath("$.totalDivergenciasAbertas").value(0));

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/bipar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBarras", "7897777000011",
                                "quantidadeLida", BigDecimal.ONE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").value(2.0))
                .andExpect(jsonPath("$.itens[0].status").value("PARCIAL"))
                .andExpect(jsonPath("$.totalDivergenciasAbertas").value(0));

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/bipar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoBarras", "7897777000011",
                                "quantidadeLida", BigDecimal.ONE))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].quantidadeSeparada").value(3.0))
                .andExpect(jsonPath("$.itens[0].status").value("SEPARADO"))
                .andExpect(jsonPath("$.totalDivergenciasAbertas").value(0));

        // Separa item B completamente e finaliza
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/itens/" + itemBId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("2.0000")))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CONFERENCIA"));

        // HIGH-7: picking bloqueado com 409 quando lote esta AGUARDANDO_CONFERENCIA
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/itens/" + itemAId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("3.0000")))))
                .andExpect(status().isConflict());

        // HIGH-5: cancelar agendamento pelo Lote 1 bloqueado com 409 enquanto ha lote de separacao ativo
        mvc.perform(post("/api/v1/logistica/agendamentos/" + agId + "/cancelar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Tentativa cancelar com lote ativo"))))
                .andExpect(status().isConflict());

        // HIGH-1: conferencia com apenas 1 dos 2 itens ativos deve falhar com 422 (nao conclui o lote)
        long confId = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "separacaoItemId", itemAId,
                                        "quantidadeConferida", new BigDecimal("3.0000")))))))
                .andExpect(status().isUnprocessableEntity());

        // Conferindo os 2 itens conclui corretamente
        mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(
                                        Map.of("separacaoItemId", itemAId, "quantidadeConferida", new BigDecimal("3.0000")),
                                        Map.of("separacaoItemId", itemBId, "quantidadeConferida", new BigDecimal("2.0000")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        // HIGH-7: conferencia CONCLUIDA recusa novo registro com 409
        mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(
                                        Map.of("separacaoItemId", itemAId, "quantidadeConferida", new BigDecimal("3.0000")),
                                        Map.of("separacaoItemId", itemBId, "quantidadeConferida", new BigDecimal("2.0000")))))))
                .andExpect(status().isConflict());
    }

    @Test
    void hardeningBalcao_zeroConferido_preCaixaBloqueado_multiClienteBloqueado_e_cancelamentoAutorizado() throws Exception {
        TenantFixture fx = criarTenant("L2BL", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");
        String tokConferente = token(fx.conferente, "ROLE_CONFERENTE");
        String tokCaixa = token(fx.caixa, "ROLE_CAIXA");

        abrirCaixa(fx, tokGerente);
        Produto prod = criarProduto(fx, "Cimento CPII 50kg", new BigDecimal("30.0000"),
                "7898888000018", "CIM-01", false, null, false, false, false);

        // 1. HIGH-3: item conferido com 0 e aprovado com ENTREGA_PARCIAL -> balcao entrega 0 (sem fallback para separada)
        long vendaZeroId = criarVenda(fx, tokGerente, prod.getIdProduto(), new BigDecimal("2.0000"),
                "RETIRADA_EXPEDICAO", true);
        mvc.perform(post("/api/v1/caixa/vendas/" + vendaZeroId + "/receber")
                        .header("Authorization", bearer(tokCaixa))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "pagamentos", List.of(Map.of(
                                        "formaPagamentoId", fx.formaDinheiro.getIdFormaPagamento(),
                                        "valor", new BigDecimal("200.00"),
                                        "numeroParcelas", 1))))))
                .andExpect(status().isOk());
        Long agZeroId = jdbc.queryForObject(
                "SELECT id_logistica_agendamento FROM logistica_agendamento WHERE venda_id=? AND modalidade='RETIRADA_EXPEDICAO'",
                Long.class, vendaZeroId);
        String codZero = jdbc.queryForObject(
                "SELECT codigo_retirada FROM logistica_agendamento WHERE id_logistica_agendamento=?",
                String.class, agZeroId);

        JsonNode loteZero = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agZeroId)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long loteZeroId = loteZero.get("id").asLong();
        long itemZeroId = loteZero.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteZeroId + "/itens/" + itemZeroId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("2.0000")))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteZeroId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isOk());

        long confZeroId = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes/" + loteZeroId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();

        long divZeroId = json.readTree(mvc.perform(post("/api/v1/logistica/conferencias/" + confZeroId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "separacaoItemId", itemZeroId,
                                        "quantidadeConferida", BigDecimal.ZERO,
                                        "motivoDivergencia", "Sacos rasgados na conferencia"))))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("divergencias").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/divergencias/" + divZeroId + "/aprovar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "encaminhamento", "ENTREGA_PARCIAL",
                                "justificativa", "Liberacao com 0 unidades conferidas"))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteZeroId + "/entregar-balcao")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoRetirada", codZero,
                                "recebedorNome", "Cliente Zero"))))
                .andExpect(status().isOk());

        BigDecimal qtdAtendida = jdbc.queryForObject(
                "SELECT quantidade_atendida FROM logistica_agendamento_item WHERE agendamento_id=?",
                BigDecimal.class, agZeroId);
        assertThat(qtdAtendida).isEqualByComparingTo("0.0000");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM logistica_custodia_movimento WHERE venda_id=? AND tipo_movimento='BAIXA_RETIRADA_EXPEDICAO'",
                Integer.class, vendaZeroId)).isEqualTo(0);

        // 2. MEDIUM-6: venda pre-caixa NAO paga bloqueada com 409 na entrega no balcao
        long agPreCaixaId = criarVendaEAgendamento(fx, prod.getIdProduto(), new BigDecimal("1.0000"),
                "RETIRADA_EXPEDICAO", true);
        jdbc.update("UPDATE logistica_agendamento SET codigo_retirada='RET-PRE999' WHERE id_logistica_agendamento=?", agPreCaixaId);

        JsonNode lotePre = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agPreCaixaId)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long lotePreId = lotePre.get("id").asLong();
        long itemPreId = lotePre.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + lotePreId + "/itens/" + itemPreId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", BigDecimal.ONE))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + lotePreId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isOk());
        long confPreId = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes/" + lotePreId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/v1/logistica/conferencias/" + confPreId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "separacaoItemId", itemPreId,
                                        "quantidadeConferida", BigDecimal.ONE))))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/logistica/separacoes/" + lotePreId + "/entregar-balcao")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigoRetirada", "RET-PRE999",
                                "recebedorNome", "Cliente PreCaixa"))))
                .andExpect(status().isConflict());

        // 3. MEDIUM-4: CANCELAMENTO_AUTORIZADO na divergencia cancela itens, agendamento e libera reserva
        long agCancAuthId = criarVendaEAgendamento(fx, prod.getIdProduto(), new BigDecimal("3.0000"),
                "ENTREGA_DOMICILIO", true);
        BigDecimal reservaAntes = produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeReservada();
        assertThat(reservaAntes).isGreaterThanOrEqualTo(new BigDecimal("3.0000"));

        JsonNode loteCanc = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(agCancAuthId)))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long loteCancId = loteCanc.get("id").asLong();
        long itemCancId = loteCanc.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteCancId + "/itens/" + itemCancId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("3.0000")))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteCancId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador)))
                .andExpect(status().isOk());

        long confCancId = json.readTree(mvc.perform(post("/api/v1/logistica/separacoes/" + loteCancId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        long divCancId = json.readTree(mvc.perform(post("/api/v1/logistica/conferencias/" + confCancId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "separacaoItemId", itemCancId,
                                        "quantidadeConferida", BigDecimal.ONE,
                                        "danificado", true,
                                        "motivoDivergencia", "Material avariado"))))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("divergencias").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/divergencias/" + divCancId + "/aprovar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "encaminhamento", "CANCELAMENTO_AUTORIZADO",
                                "justificativa", "Cancelamento completo autorizado pelo gerente"))))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject(
                "SELECT status FROM logistica_separacao_lote WHERE id_logistica_separacao_lote=?",
                String.class, loteCancId)).isEqualTo("CANCELADA");
        assertThat(jdbc.queryForObject(
                "SELECT status FROM logistica_separacao_item WHERE id_logistica_separacao_item=?",
                String.class, itemCancId)).isEqualTo("CANCELADO");
        assertThat(jdbc.queryForObject(
                "SELECT status FROM logistica_agendamento WHERE id_logistica_agendamento=?",
                String.class, agCancAuthId)).isEqualTo("CANCELADO");
        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo(reservaAntes.subtract(new BigDecimal("3.0000")));
    }

    // --- Helpers ---
    private void criarEnderecoDeposito(String token, String codigo, String rua, int ordem) throws Exception {
        mvc.perform(post("/api/v1/logistica/enderecos-estoque")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", codigo,
                                "deposito", "PRINCIPAL",
                                "rua", rua,
                                "ordemPicking", ordem))))
                .andExpect(status().isCreated());
    }

    private long criarVendaEAgendamento(
            TenantFixture fx, Long prodId, BigDecimal qtd, String modalidade, boolean reservar) throws Exception {
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");
        long vendaId = criarVenda(fx, tokVendedor, prodId, qtd, modalidade, reservar);
        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", modalidade,
                                "dataAgendada", LocalDate.now().plusDays(2).toString(),
                                "itens", List.of(Map.of("produtoId", prodId, "quantidade", qtd, "modalidade", modalidade))))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarVendaEAgendamentoDoisItens(
            TenantFixture fx, Long p1, BigDecimal q1, Long p2, BigDecimal q2, String modalidade) throws Exception {
        String tokVendedor = token(fx.vendedor, "ROLE_VENDEDOR");
        long vendaId = json.readTree(mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "tipoEntrega", modalidade,
                                "itens", List.of(
                                        Map.of("produtoId", p1, "quantidade", q1, "modalidadeEntrega", modalidade),
                                        Map.of("produtoId", p2, "quantidade", q2, "modalidadeEntrega", modalidade))))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("idVenda").asLong();
        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokVendedor))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", modalidade,
                                "dataAgendada", LocalDate.now().plusDays(2).toString(),
                                "itens", List.of(
                                        Map.of("produtoId", p1, "quantidade", q1, "modalidade", modalidade),
                                        Map.of("produtoId", p2, "quantidade", q2, "modalidade", modalidade))))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarVenda(
            TenantFixture fx, String token, Long prodId, BigDecimal qtd, String modalidade, boolean reservar) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "tipoEntrega", modalidade,
                                "reservarEstoque", reservar,
                                "itens", List.of(Map.of(
                                        "produtoId", prodId,
                                        "quantidade", qtd,
                                        "modalidadeEntrega", modalidade))))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("idVenda").asLong();
    }

    private void abrirCaixa(TenantFixture fx, String tokGerente) throws Exception {
        mvc.perform(post("/api/caixa/operacao/abrir")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Op Caixa L2\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/caixa/abrir")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "valor", new BigDecimal("100.00"),
                                "operadorLogin", fx.caixa.getLogin(),
                                "observacao", "Sessao L2"))))
                .andExpect(status().isOk());
    }

    private Produto criarProduto(
            TenantFixture fx, String desc, BigDecimal estoque, String codigoBarras,
            String localizacao, boolean fragil, String cuidados,
            boolean controlaLote, boolean controlaSerie, boolean exigeValidade) {
        Produto p = new Produto();
        p.setDescricao(desc);
        p.setCodigoInterno("L2-" + System.nanoTime());
        p.setCodigoBarras(codigoBarras);
        p.setLocalizacao(localizacao);
        p.setFragil(fragil);
        p.setCuidadosEspeciais(cuidados);
        p.setControlaLote(controlaLote);
        p.setControlaSerie(controlaSerie);
        p.setExigeValidade(exigeValidade);
        p.setCusto(new BigDecimal("50.00"));
        p.setValorVenda(new BigDecimal("100.00"));
        p.setQuantidadeEstoque(estoque);
        p.setQuantidadeReservada(BigDecimal.ZERO);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setUnidadeMedida("UN");
        p.setUnidadeVenda("UN");
        p.setPesoBrutoKg(new BigDecimal("5.0000"));
        p.setVolumeM3(new BigDecimal("0.010000"));
        p.setStatus(1);
        p.setEmpresaId(fx.empresa.getIdEmpresa());
        p.setFilialId(fx.filial.getIdFilial());
        p.setCategoria(fx.categoria);
        p.setFornecedor(fx.fornecedor);
        return produtoRepository.save(p);
    }

    private TenantFixture criarTenant(String prefix, String tier, String features) {
        int seq = SEQ.incrementAndGet();
        String tag = prefix + seq;

        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa " + tag);
        emp.setNomeFantasia("Fantasia " + tag);
        emp.setCnpj(String.format("98%012d", seq));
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
        Usuario separador = criarUsuario("sep_" + tag, "Separador " + tag, ensurePerfil("SEPARADOR"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario conferente = criarUsuario("conf_" + tag, "Conferente " + tag, ensurePerfil("CONFERENTE"), emp.getIdEmpresa(), fil.getIdFilial());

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
        forn.setCnpj(String.format("87%012d", seq));
        forn.setTelefone("61999990001");
        forn.setDataCadastro(LocalDateTime.now());
        forn.setStatus(1);
        forn.setEmpresaId(emp.getIdEmpresa());
        forn.setFilialId(fil.getIdFilial());
        forn.setEndereco(endForn);
        forn = fornecedorRepository.save(forn);

        Endereco endCli = new Endereco();
        endCli.setCep("70000-100");
        endCli.setLogradouro("Rua Cliente");
        endCli.setCidade("Brasilia");
        endCli.setUf("DF");
        endCli.setPadraoEntrega(true);
        endCli.setEmpresaId(emp.getIdEmpresa());
        endCli.setFilialId(fil.getIdFilial());

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente " + tag);
        cli.setTipoDocumento(1);
        cli.setCpfCnpj(String.format("22345678%03d", seq % 1000));
        cli.setTelefone("61999990000");
        cli.setDataCadastro(LocalDateTime.now());
        cli.setStatus(1);
        cli.setEmpresaId(emp.getIdEmpresa());
        cli.setFilialId(fil.getIdFilial());
        cli.setEnderecos(new LinkedHashSet<>(Set.of(endCli)));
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

        return new TenantFixture(tag, emp, fil, gerente, vendedor, caixa, separador, conferente, cat, forn, cli, fp);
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
            Usuario separador,
            Usuario conferente,
            Categoria categoria,
            Fornecedor fornecedor,
            Cliente cliente,
            FormaPagamento formaDinheiro) {
    }
}
