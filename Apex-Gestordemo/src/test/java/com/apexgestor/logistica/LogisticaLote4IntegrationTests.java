package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import Repository.UsuarioRepository;
import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.apexgestor.logistica.ports.BinaryStoragePort;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntrega;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntregaRepository;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivo;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivoRepository;
import com.apexgestor.security.LgpdRetentionJob;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_logistica_lote4;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false",
                "apex.lgpd.retention.enabled=true",
                "apex.lgpd.retention.logistica-pod-days=30"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LogisticaLote4IntegrationTests {

    private static final AtomicInteger SEQ = new AtomicInteger(800);

    private static final byte[] VALID_PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01
    };

    private static final byte[] VALID_JPEG = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    @TempDir
    static Path storageTempDir;

    @DynamicPropertySource
    static void registerStorageProps(DynamicPropertyRegistry registry) {
        registry.add("apex.logistica.storage.root-dir", () -> storageTempDir.toAbsolutePath().toString());
    }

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
    @Autowired private FormaPagamentoRepository formaPagamentoRepository;
    @Autowired private LgpdRetentionJob lgpdRetentionJob;
    @Autowired private LogisticaComprovanteEntregaRepository comprovanteRepository;
    @Autowired private LogisticaEvidenciaArquivoRepository evidenciaRepository;
    @Autowired private BinaryStoragePort binaryStoragePort;

    private final ObjectMapper json = new ObjectMapper();

    /**
     * Cenario 1 completo (20 passos reais ponta a ponta):
     * venda -> agendamento -> separacao -> conferencia -> ordem -> carga -> carregamento ->
     * saida -> minhas-cargas -> chegada -> upload assinatura/foto -> POD integral + qualidade ->
     * timeline -> outbox notificacoes -> encerramento carga + verificacao zero dupla baixa de estoque!
     */
    @Test
    void cenario1_fluxoCompleto20PassosPontaAPontaSemDuplaBaixa() throws Exception {
        TenantFixture fx = criarTenant("L4C1", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokDespachante = token(fx.despachante, "ROLE_DESPACHANTE");
        String tokSeparador = token(fx.separador, "ROLE_SEPARADOR");
        String tokConferente = token(fx.conferente, "ROLE_CONFERENTE");
        String tokMotorista = token(fx.motoristaUser, "ROLE_MOTORISTA");

        // Passo 1: Produto com estoque inicial = 50
        Produto prod = criarProduto(fx, "Porcelanato Acetinado 90x90", new BigDecimal("50.0000"),
                new BigDecimal("25.0000"), new BigDecimal("0.040000"), "7894001000017");
        BigDecimal estoqueInicial = prod.getQuantidadeEstoque();

        // Passo 2 e 3: Venda + Agendamento de entrega (5 UN)
        LocalDate dataEntrega = LocalDate.now().plusDays(2);
        VendaAgendamento va = criarVendaEAgendamento(fx, tokGerente, prod.getIdProduto(),
                new BigDecimal("5.0000"), new BigDecimal("40.00"), dataEntrega);
        BigDecimal estoqueAposVenda = produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque();

        // Passo 4 e 5: Criar lote de separacao e separar 5 UN
        MvcResult loteRes = mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokSeparador))
                        .header("Idempotency-Key", "c1-lote-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(va.agendamentoId),
                                "tipoLote", "INDIVIDUAL"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode loteNode = json.readTree(loteRes.getResponse().getContentAsString());
        long loteId = loteNode.get("id").asLong();
        long sepItemId = loteNode.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/itens/" + sepItemId + "/separar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeSeparada", new BigDecimal("5.0000")))))
                .andExpect(status().isOk());

        // Passo 6: Finalizar separacao (segue para AGUARDANDO_CONFERENCIA)
        mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/finalizar")
                        .header("Authorization", bearer(tokSeparador))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CONFERENCIA"));

        // Passo 7 e 8: Iniciar e concluir conferencia (SoD com conferente distinto)
        MvcResult confRes = mvc.perform(post("/api/v1/logistica/separacoes/" + loteId + "/conferencia/iniciar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("volumesEsperados", 2))))
                .andExpect(status().isCreated())
                .andReturn();
        long confId = json.readTree(confRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/conferencias/" + confId + "/registrar")
                        .header("Authorization", bearer(tokConferente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "volumesConferidos", 2,
                                "itens", List.of(Map.of(
                                        "codigoBarrasLido", "7894001000017",
                                        "quantidadeConferida", new BigDecimal("5.0000")))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDA"));

        // Passo 9: Emitir Ordem de Entrega vinculada ao lote
        MvcResult oeRes = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", "c1-oe-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoId", va.agendamentoId,
                                "separacaoLoteId", loteId,
                                "quantidadeVolumes", 2))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode oeNode = json.readTree(oeRes.getResponse().getContentAsString());
        long ordemId = oeNode.get("id").asLong();
        long ordemItemId = oeNode.get("itens").get(0).get("id").asLong();

        // Passo 10: Cadastrar veiculo e motorista vinculado ao usuario ROLE_MOTORISTA, criar carga
        long veiculoId = criarVeiculo(tokGerente, "L4C1A01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 10);
        long motoristaId = criarMotorista(tokGerente, "Joao Motorista C1", "44112233401",
                LocalDate.now().plusYears(2), fx.motoristaUser.getIdUsuario());

        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", dataEntrega.toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        // Passo 11 e 12: Carregamento e finalizacao
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/iniciar")
                        .header("Authorization", bearer(tokDespachante)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmarPendentes\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CARREGADA"));

        // Passo 13: Autorizar saida
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", "c1-saida-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Saida C1 autorizada\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_TRANSITO"));

        // Passo 14: Motorista consulta /minhas-cargas e visualiza a carga em FIFO
        mvc.perform(get("/api/v1/logistica/transporte/motorista/minhas-cargas")
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cargaId").value(cargaId))
                .andExpect(jsonPath("$[0].status").value("EM_TRANSITO"))
                .andExpect(jsonPath("$[0].paradas[0].ordemEntregaId").value(ordemId))
                .andExpect(jsonPath("$[0].paradas[0].sequenciaEntregaFifo").value(1))
                .andExpect(jsonPath("$[0].paradas[0].itens[0].saldoPendente").value(5.0));

        // Passo 15: Motorista registra chegada no destino (com geo + idempotencia)
        String chegadaKey = "c1-chegada-" + UUID.randomUUID();
        MvcResult chegadaRes = mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/chegada")
                        .header("Authorization", bearer(tokMotorista))
                        .header("Idempotency-Key", chegadaKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "observacao", "Portaria da obra liberada",
                                "latitude", new BigDecimal("-15.7938890"),
                                "longitude", new BigDecimal("-47.8827780"),
                                "precisaoM", new BigDecimal("8.50"),
                                "clientEventId", chegadaKey))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusOrdem").value("CHEGADA_DESTINO"))
                .andExpect(jsonPath("$.statusParada").value("CHEGADA"))
                .andExpect(jsonPath("$.replayIdempotente").value(false))
                .andReturn();
        long chegadaEventoId = json.readTree(chegadaRes.getResponse().getContentAsString()).get("eventoId").asLong();

        // Replay idempotente da chegada -> mesmo eventoId e replayIdempotente=true
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/chegada")
                        .header("Authorization", bearer(tokMotorista))
                        .header("Idempotency-Key", chegadaKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("clientEventId", chegadaKey))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventoId").value(chegadaEventoId))
                .andExpect(jsonPath("$.replayIdempotente").value(true));

        // Passo 16 e 17: Upload multipart da assinatura (PNG) e foto (JPEG) + download seguro
        MockMultipartFile assinaturaFile = new MockMultipartFile(
                "arquivo", "assinatura_recebedor.png", "image/png", VALID_PNG);
        MvcResult assRes = mvc.perform(multipart("/api/v1/logistica/transporte/evidencias")
                        .file(assinaturaFile)
                        .param("tipoEvidencia", "ASSINATURA_POD")
                        .param("referenciaTipo", "ORDEM_ENTREGA")
                        .param("referenciaId", String.valueOf(ordemId))
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/png"))
                .andExpect(jsonPath("$.sha256").isNotEmpty())
                .andReturn();
        long assinaturaId = json.readTree(assRes.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile fotoFile = new MockMultipartFile(
                "arquivo", "foto_entrega.jpg", "image/jpeg", VALID_JPEG);
        MvcResult fotoRes = mvc.perform(multipart("/api/v1/logistica/transporte/evidencias")
                        .file(fotoFile)
                        .param("tipoEvidencia", "FOTO_POD")
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mimeType").value("image/jpeg"))
                .andReturn();
        long fotoId = json.readTree(fotoRes.getResponse().getContentAsString()).get("id").asLong();

        // Download seguro pelo proprio tenant devolve os bytes exatos
        mvc.perform(get("/api/v1/logistica/transporte/evidencias/" + assinaturaId + "/conteudo")
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(VALID_PNG));

        // Passo 18: Registrar POD integral com assinatura, foto e questionario + replay idempotente
        String podKey = "c1-pod-" + UUID.randomUUID();
        Map<String, Object> podBody = Map.of(
                "recebedorNome", "Maria Recebedora",
                "recebedorDocumento", "12345678901",
                "observacoes", "Entregue sem avarias no almoxarifado",
                "assinaturaEvidenciaId", assinaturaId,
                "fotoEvidenciaId", fotoId,
                "latitude", new BigDecimal("-15.7938890"),
                "longitude", new BigDecimal("-47.8827780"),
                "clientEventId", podKey,
                "itens", List.of(Map.of(
                        "ordemEntregaItemId", ordemItemId,
                        "quantidadeEntregue", new BigDecimal("5.0000"),
                        "quantidadeNaoEntregue", BigDecimal.ZERO)),
                "questionario", Map.of(
                        "notaGeral", 5,
                        "pontualidadeOk", true,
                        "integridadeOk", true,
                        "atendimentoOk", true,
                        "comentario", "Entrega excelente!"));

        MvcResult podRes = mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/pod")
                        .header("Authorization", bearer(tokMotorista))
                        .header("Idempotency-Key", podKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(podBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoEntrega").value("INTEGRAL"))
                .andExpect(jsonPath("$.statusOrdemAtual").value("ENTREGUE"))
                .andExpect(jsonPath("$.requerConferenciaRetorno").value(false))
                .andExpect(jsonPath("$.assinaturaEvidenciaId").value(assinaturaId))
                .andExpect(jsonPath("$.fotoEvidenciaId").value(fotoId))
                .andExpect(jsonPath("$.questionario.notaGeral").value(5))
                .andReturn();
        long podId = json.readTree(podRes.getResponse().getContentAsString()).get("id").asLong();

        // Replay do POD com mesma Idempotency-Key -> mesmo podId, sem duplicar quantidades ou eventos
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/pod")
                        .header("Authorization", bearer(tokMotorista))
                        .header("Idempotency-Key", podKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(podBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(podId));

        BigDecimal qtdEntregueBanco = jdbc.queryForObject(
                "SELECT quantidade_entregue FROM logistica_ordem_entrega_item WHERE id_logistica_ordem_entrega_item = ?",
                BigDecimal.class, ordemItemId);
        assertThat(qtdEntregueBanco).isEqualByComparingTo("5.0000");

        // Passo 19: Timeline cronologica (mascarando PII para MOTORISTA sem PERSONAL_DATA_VIEW, visivel para GERENTE)
        mvc.perform(get("/api/v1/logistica/transporte/ordens/" + ordemId + "/timeline")
                        .header("Authorization", bearer(tokMotorista)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusAtual").value("ENTREGUE"))
                .andExpect(jsonPath("$.comprovantes[0].recebedorNome").value("Ma***a"))
                .andExpect(jsonPath("$.comprovantes[0].recebedorDocumento").value("***8901"))
                .andExpect(jsonPath("$.eventos[?(@.etapa=='CHEGADA_DESTINO')]").isNotEmpty())
                .andExpect(jsonPath("$.eventos[?(@.etapa=='ENTREGA_CONCLUIDA')]").isNotEmpty());

        mvc.perform(get("/api/v1/logistica/transporte/ordens/" + ordemId + "/timeline")
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comprovantes[0].recebedorNome").value("Maria Recebedora"))
                .andExpect(jsonPath("$.comprovantes[0].recebedorDocumento").value("12345678901"));

        // Outbox de notificacoes gravado e despachado (IN_APP=ENVIADA, EMAIL/WHATSAPP=IGNORADA_SEM_INTEGRACAO)
        mvc.perform(get("/api/v1/logistica/notificacoes")
                        .param("referenciaId", String.valueOf(podId))
                        .header("Authorization", bearer(tokGerente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[?(@.canal=='IN_APP')].status").value("ENVIADA"))
                .andExpect(jsonPath("$.content[?(@.canal=='EMAIL')].status").value("IGNORADA_SEM_INTEGRACAO"))
                .andExpect(jsonPath("$.content[?(@.canal=='WHATSAPP')].status").value("IGNORADA_SEM_INTEGRACAO"));

        // Passo 20: Encerramento da carga + verificacao ZERO segunda baixa fisica de estoque
        mvc.perform(post("/api/v1/logistica/transporte/cargas/" + cargaId + "/encerrar")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Rota finalizada 100% entregue\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENCERRADA"))
                .andExpect(jsonPath("$.paradasEntregues").value(1));

        BigDecimal estoqueFinal = produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        assertThat(estoqueFinal).isEqualByComparingTo(estoqueAposVenda);
        assertThat(estoqueFinal).isLessThanOrEqualTo(estoqueInicial);

        Integer custodiaEntregueCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM logistica_custodia_movimento WHERE venda_id = ? AND status_custodia = 'ENTREGUE' AND tipo_movimento = 'BAIXA_ENTREGA'",
                Integer.class, va.vendaId);
        assertThat(custodiaEntregueCount).isEqualTo(1);
    }

    @Test
    void entregaParcial_mantemOrdemParcialECargaEmConferenciaRetornoBloqueandoEncerramento() throws Exception {
        TenantFixture fx = criarTenant("L4PARC", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokDespachante = token(fx.despachante, "ROLE_DESPACHANTE");
        String tokMotorista = token(fx.motoristaUser, "ROLE_MOTORISTA");

        Produto prod = criarProduto(fx, "Caixa Piso Ceramico", new BigDecimal("100.0000"),
                new BigDecimal("15.0000"), new BigDecimal("0.020000"), "7894002000014");
        VendaAgendamento va = criarVendaEAgendamento(fx, tokGerente, prod.getIdProduto(),
                new BigDecimal("10.0000"), BigDecimal.ZERO, LocalDate.now().plusDays(1));

        long ordemId = emitirOrdemSimples(tokDespachante, va.agendamentoId, 2);
        long ordemItemId = jdbc.queryForObject(
                "SELECT id_logistica_ordem_entrega_item FROM logistica_ordem_entrega_item WHERE ordem_entrega_id = ?",
                Long.class, ordemId);
        long veiculoId = criarVeiculo(tokGerente, "PARC001", new BigDecimal("1500.0000"), new BigDecimal("12.000000"), 10);
        long motoristaId = criarMotorista(tokGerente, "Pedro Parcial", "55112233401",
                LocalDate.now().plusYears(2), fx.motoristaUser.getIdUsuario());

        long cargaId = despacharCargaSimples(tokDespachante, veiculoId, motoristaId, ordemId, LocalDate.now().plusDays(1));

        // Entrega parcial: 6 entregues, 4 nao entregues -> NUNCA marca ENTREGUE!
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/pod")
                        .header("Authorization", bearer(tokMotorista))
                        .header("Idempotency-Key", "parc-pod-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Carlos Obra",
                                "itens", List.of(Map.of(
                                        "ordemEntregaItemId", ordemItemId,
                                        "quantidadeEntregue", new BigDecimal("6.0000"),
                                        "quantidadeNaoEntregue", new BigDecimal("4.0000"),
                                        "motivoNaoEntrega", "4 caixas com avaria no transporte"))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoEntrega").value("PARCIAL"))
                .andExpect(jsonPath("$.statusOrdemAtual").value("PARCIALMENTE_ENTREGUE"))
                .andExpect(jsonPath("$.statusCargaAtual").value("EM_CONFERENCIA_RETORNO"))
                .andExpect(jsonPath("$.requerConferenciaRetorno").value(true));

        // Tentar encerrar carga sem conferencia de retorno -> bloqueado com 409 Conflict!
        mvc.perform(post("/api/v1/logistica/transporte/cargas/" + cargaId + "/encerrar")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // Questionario de qualidade avulso tambem funciona (nota 1..5)
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/qualidade")
                        .header("Authorization", bearer(tokMotorista))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "notaGeral", 3,
                                "pontualidadeOk", true,
                                "integridadeOk", false,
                                "atendimentoOk", true,
                                "comentario", "4 caixas chegaram trincadas"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notaGeral").value(3))
                .andExpect(jsonPath("$.integridadeOk").value(false));
    }

    @Test
    void segurancaEvidenciasAntiIdorLgpdRbacELicenca() throws Exception {
        TenantFixture fxA = criarTenant("L4SEGA", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture fxB = criarTenant("L4SEGB", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture fxEssential = criarTenant("L4ESS", "ESSENTIAL", "BASIC_PRICING,FINANCIAL_CORE");

        String tokGerA = token(fxA.gerente, "ROLE_GERENTE");
        String tokMotA = token(fxA.motoristaUser, "ROLE_MOTORISTA");
        String tokGerB = token(fxB.gerente, "ROLE_GERENTE");
        String tokGerEss = token(fxEssential.gerente, "ROLE_GERENTE");

        // 1. Rejeita script disfarcado de PNG via upload HTTP -> 422
        MockMultipartFile scriptDisfarcado = new MockMultipartFile(
                "arquivo", "shell.png", "image/png",
                "#!/bin/sh\nrm -rf /".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/logistica/transporte/evidencias")
                        .file(scriptDisfarcado)
                        .param("tipoEvidencia", "FOTO_POD")
                        .header("Authorization", bearer(tokMotA)))
                .andExpect(status().isUnprocessableEntity());

        // 2. Upload valido no Tenant A
        MockMultipartFile pngValido = new MockMultipartFile("arquivo", "evidencia.png", "image/png", VALID_PNG);
        MvcResult upRes = mvc.perform(multipart("/api/v1/logistica/transporte/evidencias")
                        .file(pngValido)
                        .param("tipoEvidencia", "ASSINATURA_POD")
                        .header("Authorization", bearer(tokMotA)))
                .andExpect(status().isCreated())
                .andReturn();
        long evidenciaIdA = json.readTree(upRes.getResponse().getContentAsString()).get("id").asLong();

        // 3. Anti-IDOR: Tenant B NAO pode baixar evidencia do Tenant A -> 404
        mvc.perform(get("/api/v1/logistica/transporte/evidencias/" + evidenciaIdA + "/conteudo")
                        .header("Authorization", bearer(tokGerB)))
                .andExpect(status().isNotFound());

        // 4. RBAC: ROLE_MOTORISTA acessa /minhas-cargas (200) e NAO pode alterar /parametros (403)
        mvc.perform(get("/api/v1/logistica/transporte/motorista/minhas-cargas")
                        .header("Authorization", bearer(tokMotA)))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/logistica/parametros")
                        .header("Authorization", bearer(tokMotA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "politicaEstoque", "BAIXA_CAIXA_COM_CUSTODIA",
                                "reservarPreCaixa", true))))
                .andExpect(status().isForbidden());

        // 5. Licenca: Plano ESSENTIAL sem LOGISTICS_DELIVERY bloqueado com 403
        mvc.perform(get("/api/v1/logistica/transporte/motorista/minhas-cargas")
                        .header("Authorization", bearer(tokGerEss)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/logistica/notificacoes")
                        .header("Authorization", bearer(tokGerEss)))
                .andExpect(status().isForbidden());

        // 6. LGPD Retention Job: anonimiza POD vencido e expurga evidencia vencida fisicamente
        Produto prod = criarProduto(fxA, "Item LGPD", new BigDecimal("20.0000"),
                new BigDecimal("5.0000"), new BigDecimal("0.010000"), "7894003000011");
        VendaAgendamento va = criarVendaEAgendamento(fxA, tokGerA, prod.getIdProduto(),
                new BigDecimal("1.0000"), BigDecimal.ZERO, LocalDate.now().plusDays(1));
        long ordemId = emitirOrdemSimples(tokGerA, va.agendamentoId, 1);
        long veiculoId = criarVeiculo(tokGerA, "LGPD001", new BigDecimal("1000.0000"), new BigDecimal("10.000000"), 10);
        long motId = criarMotorista(tokGerA, "Motorista LGPD", "66112233401",
                LocalDate.now().plusYears(2), fxA.motoristaUser.getIdUsuario());
        despacharCargaSimples(tokGerA, veiculoId, motId, ordemId, LocalDate.now().plusDays(1));

        MvcResult podRes = mvc.perform(post("/api/v1/logistica/transporte/ordens/" + ordemId + "/pod")
                        .header("Authorization", bearer(tokMotA))
                        .header("Idempotency-Key", "lgpd-pod-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Titular LGPD Completo",
                                "recebedorDocumento", "99988877766",
                                "assinaturaEvidenciaId", evidenciaIdA,
                                "latitude", new BigDecimal("-15.7900000"),
                                "longitude", new BigDecimal("-47.8800000")))))
                .andExpect(status().isCreated())
                .andReturn();
        long podId = json.readTree(podRes.getResponse().getContentAsString()).get("id").asLong();

        // Retroage data de entrega do POD (>30d) e retencao_ate da evidencia (<now)
        LogisticaComprovanteEntrega pod = comprovanteRepository.findById(podId).orElseThrow();
        pod.setEntregueEm(LocalDateTime.now().minusDays(45));
        comprovanteRepository.save(pod);

        LogisticaEvidenciaArquivo ev = evidenciaRepository.findById(evidenciaIdA).orElseThrow();
        String storageKey = ev.getStorageKey();
        ev.setRetencaoAte(LocalDateTime.now().minusDays(1));
        evidenciaRepository.save(ev);
        assertThat(binaryStoragePort.exists(fxA.empresa.getIdEmpresa(), fxA.filial.getIdFilial(), storageKey)).isTrue();

        LgpdRetentionJob.RetentionSummary summary = lgpdRetentionJob.executeRetentionCycle();
        assertThat(summary.anonymizedPods()).isGreaterThanOrEqualTo(1);
        assertThat(summary.purgedLogisticaEvidences()).isGreaterThanOrEqualTo(1);

        LogisticaComprovanteEntrega podReloaded = comprovanteRepository.findById(podId).orElseThrow();
        assertThat(podReloaded.getAnonimizadoEm()).isNotNull();
        assertThat(podReloaded.getRecebedorNome()).startsWith("Recebedor anonimizado #");
        assertThat(podReloaded.getRecebedorDocumento()).isNull();
        assertThat(podReloaded.getLatitude()).isNull();
        assertThat(podReloaded.getLongitude()).isNull();

        LogisticaEvidenciaArquivo evReloaded = evidenciaRepository.findById(evidenciaIdA).orElseThrow();
        assertThat(evReloaded.getExpurgadoEm()).isNotNull();
        assertThat(binaryStoragePort.exists(fxA.empresa.getIdEmpresa(), fxA.filial.getIdFilial(), storageKey)).isFalse();

        // Download apos expurgo LGPD retorna 410 GONE
        mvc.perform(get("/api/v1/logistica/transporte/evidencias/" + evidenciaIdA + "/conteudo")
                        .header("Authorization", bearer(tokGerA)))
                .andExpect(status().isGone());
    }

    // --- Helpers ---

    private long despacharCargaSimples(
            String tokDespachante, long veiculoId, long motoristaId, long ordemId, LocalDate data) throws Exception {
        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", data.toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmarPendentes\":true}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", "saida-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_TRANSITO"));
        return cargaId;
    }

    private long emitirOrdemSimples(String token, long agendamentoId, int volumes) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoId", agendamentoId,
                                "quantidadeVolumes", volumes))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarVeiculo(String token, String placa, BigDecimal capPeso, BigDecimal capVol, int paletes) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/veiculos")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "placa", placa,
                                "modelo", "Caminhao Lote4",
                                "tipoVeiculo", "CAMINHAO_TOCO",
                                "taraKg", new BigDecimal("2500.0000"),
                                "capacidadePesoKg", capPeso,
                                "capacidadeVolumeM3", capVol,
                                "capacidadePaletes", paletes))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarMotorista(String token, String nome, String cpf, LocalDate validadeCnh, Long usuarioId) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/motoristas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "usuarioId", usuarioId,
                                "nome", nome,
                                "cpf", cpf,
                                "cnh", "CNH" + cpf,
                                "categoriaCnh", "D",
                                "validadeCnh", validadeCnh.toString(),
                                "telefone", "61999990001"))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private VendaAgendamento criarVendaEAgendamento(
            TenantFixture fx, String token, Long prodId, BigDecimal qtd, BigDecimal frete, LocalDate dataEntrega) throws Exception {
        MvcResult vendaRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "valorFrete", frete,
                                "tipoEntrega", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of(
                                        "produtoId", prodId,
                                        "quantidade", qtd,
                                        "modalidadeEntrega", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();

        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", dataEntrega.toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prodId,
                                        "quantidade", qtd,
                                        "modalidade", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long agId = json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();
        return new VendaAgendamento(vendaId, agId);
    }

    private Produto criarProduto(
            TenantFixture fx, String desc, BigDecimal estoque, BigDecimal pesoKg, BigDecimal volM3, String barras) {
        Produto p = new Produto();
        p.setDescricao(desc);
        p.setCodigoInterno("L4-" + System.nanoTime());
        p.setCodigoBarras(barras);
        p.setCusto(new BigDecimal("40.00"));
        p.setValorVenda(new BigDecimal("100.00"));
        p.setQuantidadeEstoque(estoque);
        p.setQuantidadeReservada(BigDecimal.ZERO);
        p.setEstoqueMinimo(BigDecimal.ONE);
        p.setUnidadeMedida("UN");
        p.setUnidadeVenda("UN");
        p.setPesoBrutoKg(pesoKg);
        p.setVolumeM3(volM3);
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
        emp.setCnpj(String.format("94%012d", seq));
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
        Usuario despachante = criarUsuario("desp_" + tag, "Despachante " + tag, ensurePerfil("DESPACHANTE"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario separador = criarUsuario("sep_" + tag, "Separador " + tag, ensurePerfil("SEPARADOR"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario conferente = criarUsuario("conf_" + tag, "Conferente " + tag, ensurePerfil("CONFERENTE"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario motoristaUser = criarUsuario("mot_" + tag, "Motorista " + tag, ensurePerfil("MOTORISTA"), emp.getIdEmpresa(), fil.getIdFilial());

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
        forn.setCnpj(String.format("84%012d", seq));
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
        endCli.setNumero("100");
        endCli.setBairro("Centro");
        endCli.setCidade("Brasilia");
        endCli.setUf("DF");
        endCli.setPadraoEntrega(true);
        endCli.setEmpresaId(emp.getIdEmpresa());
        endCli.setFilialId(fil.getIdFilial());

        Cliente cli = new Cliente();
        cli.setNomeRazao("Cliente " + tag);
        cli.setTipoDocumento(1);
        cli.setCpfCnpj(String.format("42345678%03d", seq % 1000));
        cli.setTelefone("61999990000");
        cli.setEmail("cliente." + tag.toLowerCase() + "@exemplo.local");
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

        return new TenantFixture(tag, emp, fil, gerente, despachante, separador, conferente, motoristaUser, cat, forn, cli, fp);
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

    private record VendaAgendamento(long vendaId, long agendamentoId) {
    }

    private record TenantFixture(
            String tag,
            Empresa empresa,
            Filial filial,
            Usuario gerente,
            Usuario despachante,
            Usuario separador,
            Usuario conferente,
            Usuario motoristaUser,
            Categoria categoria,
            Fornecedor fornecedor,
            Cliente cliente,
            FormaPagamento formaDinheiro) {
    }
}
