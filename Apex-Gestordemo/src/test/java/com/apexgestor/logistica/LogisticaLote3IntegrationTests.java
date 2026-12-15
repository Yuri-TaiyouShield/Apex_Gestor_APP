package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import Model.Usuario;
import Repository.CategoriaRepository;
import Repository.ClienteRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.EnderecoRepository;
import Repository.FilialRepository;
import Repository.FormaPagamentoRepository;
import Repository.FornecedorRepository;
import Repository.PerfilRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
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
                "spring.datasource.url=jdbc:h2:mem:apex_logistica_lote3;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LogisticaLote3IntegrationTests {

    private static final AtomicInteger SEQ = new AtomicInteger(500);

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

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cenario4_agrupamentoMultiPedidoPorClienteRomaneioConsolidadoESemDuplaBaixa() throws Exception {
        TenantFixture fx = criarTenant("L3C4", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokDespachante = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto p1 = criarProduto(fx, "Cimento CP-II 50kg", new BigDecimal("100.0000"),
                new BigDecimal("50.0000"), new BigDecimal("0.040000"), "7893004000011");
        Produto p2 = criarProduto(fx, "Argamassa AC-III 20kg", new BigDecimal("100.0000"),
                new BigDecimal("20.0000"), new BigDecimal("0.020000"), "7893004000028");

        // Dois pedidos separados do mesmo cliente para o mesmo destino
        VendaAgendamento va1 = criarVendaEAgendamento(fx, tokGerente, p1.getIdProduto(), new BigDecimal("4.0000"),
                new BigDecimal("25.00"), LocalDate.now().plusDays(2));
        VendaAgendamento va2 = criarVendaEAgendamento(fx, tokGerente, p2.getIdProduto(), new BigDecimal("5.0000"),
                new BigDecimal("15.00"), LocalDate.now().plusDays(2));

        BigDecimal estoqueP1Antes = produtoRepository.findById(p1.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        BigDecimal estoqueP2Antes = produtoRepository.findById(p2.getIdProduto()).orElseThrow().getQuantidadeEstoque();

        // Gera 1 Ordem de Entrega agrupando os 2 agendamentos do mesmo cliente (com Idempotency-Key)
        String idempOrdem = "c4-oe-" + UUID.randomUUID();
        MvcResult oeRes = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", idempOrdem)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoIds", List.of(va1.agendamentoId, va2.agendamentoId),
                                "quantidadeVolumes", 3,
                                "observacaoMotorista", "Entregar na obra portao lateral"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantidadeVolumes").value(3))
                .andExpect(jsonPath("$.vendaIds.length()").value(2))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.volumes.length()").value(3))
                .andExpect(jsonPath("$.documentos.length()").value(2))
                .andReturn();
        JsonNode oeNode = json.readTree(oeRes.getResponse().getContentAsString());
        long ordemId = oeNode.get("id").asLong();
        String qrToken = oeNode.get("qrToken").asText();

        // Repetir com a mesma Idempotency-Key retorna exatamente a mesma ordem
        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", idempOrdem)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(va1.agendamentoId, va2.agendamentoId)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ordemId));

        // Estoque NAO sofreu segunda baixa ao emitir ordem de entrega
        assertThat(produtoRepository.findById(p1.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo(estoqueP1Antes);
        assertThat(produtoRepository.findById(p2.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo(estoqueP2Antes);

        // Consulta via QR opaco autenticado funciona no tenant dono
        mvc.perform(get("/api/v1/logistica/ordens-entrega/qr/" + qrToken)
                        .header("Authorization", bearer(tokDespachante)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ordemId));

        // Cria carga e consulta romaneio consolidado por cliente + PDF agrupado
        long veiculoId = criarVeiculo(tokGerente, "ABC4D01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 10);
        long motoristaId = criarMotorista(tokGerente, "Carlos Silva C4", "44455566601", LocalDate.now().plusYears(2));

        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(2).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paradas.length()").value(1))
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/v1/logistica/cargas/" + cargaId + "/romaneio-clientes")
                        .header("Authorization", bearer(tokDespachante)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalClientes").value(1))
                .andExpect(jsonPath("$.totalOrdens").value(1))
                .andExpect(jsonPath("$.totalPedidos").value(2))
                .andExpect(jsonPath("$.clientes[0].vendaIds.length()").value(2))
                .andExpect(jsonPath("$.clientes[0].itensConsolidados.length()").value(2));

        byte[] pdfBytes = mvc.perform(get("/api/v1/logistica/cargas/" + cargaId + "/romaneio/pdf")
                        .param("agruparPorCliente", "true")
                        .header("Authorization", bearer(tokDespachante)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();

        PdfReader reader = new PdfReader(pdfBytes);
        String pdfText = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertThat(pdfText).contains("CONSOLIDADO POR CLIENTE").contains("Cimento CP-II 50kg").contains("Argamassa AC-III 20kg");

        // Reimpressao incrementada e auditada
        mvc.perform(get("/api/v1/logistica/cargas/" + cargaId)
                        .header("Authorization", bearer(tokDespachante)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reimpressoesCount").value(1));
    }

    @Test
    void cenario7_capacidadeExcedidaBloqueadaEOverrideAutorizadoComAuditoria() throws Exception {
        TenantFixture fx = criarTenant("L3C7", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokDespachante = token(fx.despachante, "ROLE_DESPACHANTE");

        // Produto pesado: 400 kg por unidade * 3 = 1200 kg (excede veiculo de 1000 kg)
        Produto pPesado = criarProduto(fx, "Bloco Estrutural Pallet", new BigDecimal("50.0000"),
                new BigDecimal("400.0000"), new BigDecimal("1.000000"), "7893007000012");
        VendaAgendamento va = criarVendaEAgendamento(fx, tokGerente, pPesado.getIdProduto(), new BigDecimal("3.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(3));

        long ordemId = emitirOrdemSimples(tokDespachante, va.agendamentoId, 2);
        long veiculoId = criarVeiculo(tokGerente, "OVR7D01", new BigDecimal("1000.0000"), new BigDecimal("10.000000"), 10);
        long motoristaId = criarMotorista(tokGerente, "Joao C7", "77755566601", LocalDate.now().plusYears(2));

        // 1. Sem autorizacao de sobrecarga -> bloqueia com 422
        mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(3).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isUnprocessableEntity());

        // 2. Com autorizarSobrecarga=true MAS sem justificativa -> 422
        mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(3).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId),
                                "autorizarSobrecarga", true))))
                .andExpect(status().isUnprocessableEntity());

        // 3. Com autorizarSobrecarga=true + justificativa + permissao DISPATCH_AUTHORIZE -> 201 + auditado
        MvcResult okRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(3).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId),
                                "autorizarSobrecarga", true,
                                "sobrecargaJustificativa", "Trajeto urbano curto autorizado pela diretoria"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacidade.sobrecargaDetectada").value(true))
                .andExpect(jsonPath("$.capacidade.sobrecargaAutorizada").value(true))
                .andExpect(jsonPath("$.capacidade.sobrecargaJustificativa").value("Trajeto urbano curto autorizado pela diretoria"))
                .andReturn();
        long cargaId = json.readTree(okRes.getResponse().getContentAsString()).get("id").asLong();

        Integer auditCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM auditoria_log WHERE acao = 'AUTORIZAR_SOBRECARGA_CARGA' AND entidade_id = ?",
                Integer.class, cargaId);
        assertThat(auditCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    void cenario10_expedicaoChecklist9ItensCarregamentoESaidaIdempotentes() throws Exception {
        TenantFixture fx = criarTenant("L3C10", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokEstoquista = token(fx.estoquista, "ROLE_ESTOQUISTA");
        String tokDespachante = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto prod = criarProduto(fx, "Caixa Ceramica 10kg", new BigDecimal("80.0000"),
                new BigDecimal("10.0000"), new BigDecimal("0.030000"), "7893010000019");
        VendaAgendamento va = criarVendaEAgendamento(fx, tokGerente, prod.getIdProduto(), new BigDecimal("5.0000"),
                new BigDecimal("30.00"), LocalDate.now().plusDays(1));

        // Gera ordem com 2 volumes
        MvcResult oeRes = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoId", va.agendamentoId,
                                "quantidadeVolumes", 2))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode oeNode = json.readTree(oeRes.getResponse().getContentAsString());
        long ordemId = oeNode.get("id").asLong();
        String etiquetaVol1 = oeNode.get("volumes").get(0).get("etiquetaCodigo").asText();
        long vol2Id = oeNode.get("volumes").get(1).get("id").asLong();

        long veiculoId = criarVeiculo(tokGerente, "EXP10A1", new BigDecimal("1500.0000"), new BigDecimal("12.000000"), 10);
        long motoristaId = criarMotorista(tokGerente, "Marcos C10", "10155566601", LocalDate.now().plusYears(2));

        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(1).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        // Checklist de 9 itens aprovado
        mvc.perform(get("/api/v1/logistica/cargas/" + cargaId + "/checklist-saida")
                        .header("Authorization", bearer(tokDespachante)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aptoParaSaida").value(true))
                .andExpect(jsonPath("$.itens.length()").value(9));

        // Inicia carregamento (ESTOQUISTA tem LOADING_CONFIRM)
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/iniciar")
                        .header("Authorization", bearer(tokEstoquista)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_CARREGAMENTO"));

        // Registra bipagem do volume 1 por etiqueta com Idempotency-Key (repete 2x -> NAO duplica registro)
        String idempVol1 = "carreg-v1-" + UUID.randomUUID();
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/registrar")
                        .header("Authorization", bearer(tokEstoquista))
                        .header("Idempotency-Key", idempVol1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("codigoBarrasLido", etiquetaVol1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrosCarregamento.length()").value(1));

        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/registrar")
                        .header("Authorization", bearer(tokEstoquista))
                        .header("Idempotency-Key", idempVol1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("codigoBarrasLido", etiquetaVol1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registrosCarregamento.length()").value(1));

        // Registra volume 2 por volumeId -> marca parada e ordem como CARREGADA
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/registrar")
                        .header("Authorization", bearer(tokEstoquista))
                        .header("Idempotency-Key", "carreg-v2-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("ordemEntregaId", ordemId, "volumeId", vol2Id))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paradas[0].carregada").value(true))
                .andExpect(jsonPath("$.registrosCarregamento.length()").value(2));

        // Finaliza carregamento
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokEstoquista))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CARREGADA"));

        // ESTOQUISTA NAO tem DISPATCH_AUTHORIZE -> 403
        String idempSaida = "saida-c10-" + UUID.randomUUID();
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokEstoquista))
                        .header("Idempotency-Key", idempSaida)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // DESPACHANTE autoriza saida -> carga EM_TRANSITO, ordem EM_TRANSPORTE, agendamento EM_ROTA, custodia EM_TRANSITO
        MvcResult saida1 = mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", idempSaida)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Saida liberada na portaria\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_TRANSITO"))
                .andExpect(jsonPath("$.saidaEm").isNotEmpty())
                .andReturn();
        String saidaEm1 = json.readTree(saida1.getResponse().getContentAsString()).get("saidaEm").asText();

        // Replay com a MESMA Idempotency-Key retorna exatamente o mesmo saidaEm sem duplicar custodia/auditoria
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokDespachante))
                        .header("Idempotency-Key", idempSaida)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observacao\":\"Saida liberada na portaria\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_TRANSITO"))
                .andExpect(jsonPath("$.saidaEm").value(saidaEm1));

        // Verifica status sincronizados no banco
        String statusOrdem = jdbc.queryForObject(
                "SELECT status FROM logistica_ordem_entrega WHERE id_logistica_ordem_entrega = ?",
                String.class, ordemId);
        String statusAg = jdbc.queryForObject(
                "SELECT status FROM logistica_agendamento WHERE id_logistica_agendamento = ?",
                String.class, va.agendamentoId);
        Integer custodiaTransitoCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM logistica_custodia_movimento WHERE venda_id = ? AND status_custodia = 'EM_TRANSITO'",
                Integer.class, va.vendaId);

        assertThat(statusOrdem).isEqualTo("EM_TRANSPORTE");
        assertThat(statusAg).isEqualTo("EM_ROTA");
        assertThat(custodiaTransitoCount).isEqualTo(1);
    }

    @Test
    void cenario11_alteracaoPosOrdemAuditadaSincronizaAgendamentoEValidaCargaTransito() throws Exception {
        TenantFixture fx = criarTenant("L3C11", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGerente = token(fx.gerente, "ROLE_GERENTE");
        String tokDespachante = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto prod = criarProduto(fx, "Tinta Acrilica 18L", new BigDecimal("50.0000"),
                new BigDecimal("22.0000"), new BigDecimal("0.025000"), "7893011000016");
        LocalDate dataOriginal = LocalDate.now().plusDays(2);
        LocalDate dataNova = LocalDate.now().plusDays(4);
        VendaAgendamento va = criarVendaEAgendamento(fx, tokGerente, prod.getIdProduto(), new BigDecimal("2.0000"),
                BigDecimal.ZERO, dataOriginal);

        long ordemId = emitirOrdemSimples(tokDespachante, va.agendamentoId, 1);

        // 1. Alteracao fora de carga sincroniza agendamento e grava valorAnterior -> valorNovo na auditoria
        mvc.perform(put("/api/v1/logistica/ordens-entrega/" + ordemId + "/reagendar-destino")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novaDataProgramada", dataNova.toString(),
                                "novoEnderecoResumo", "Rua Nova Obra, 999 - Taguatinga/DF",
                                "motivo", "Cliente solicitou entrega no novo endereco da obra"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataProgramada").value(dataNova.toString()))
                .andExpect(jsonPath("$.enderecoEntregaResumo").value("Rua Nova Obra, 999 - Taguatinga/DF"))
                .andExpect(jsonPath("$.impactoAlteracao.emCargaAtiva").value(false));

        String endAgend = jdbc.queryForObject(
                "SELECT endereco_resumo FROM logistica_agendamento WHERE id_logistica_agendamento = ?",
                String.class, va.agendamentoId);
        assertThat(endAgend).isEqualTo("Rua Nova Obra, 999 - Taguatinga/DF");

        Integer auditReag = jdbc.queryForObject(
                "SELECT COUNT(*) FROM auditoria_log WHERE acao = 'REAGENDAR_DESTINO_ORDEM_ENTREGA' AND entidade_id = ?",
                Integer.class, ordemId);
        assertThat(auditReag).isEqualTo(1);

        // 2. Vincula ordem a uma carga -> reagendar-destino detecta emCargaAtiva=true e sincroniza parada
        long veiculoId = criarVeiculo(tokGerente, "RGD11A1", new BigDecimal("1000.0000"), new BigDecimal("10.000000"), 10);
        long motoristaId = criarMotorista(tokGerente, "Rafael C11", "11155566601", LocalDate.now().plusYears(2));

        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDespachante))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", dataNova.toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(put("/api/v1/logistica/ordens-entrega/" + ordemId + "/reagendar-destino")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novoEnderecoResumo", "Quadra 205 Lote 10 - Aguas Claras/DF",
                                "motivo", "Ajuste de portaria antes do carregamento"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.impactoAlteracao.emCargaAtiva").value(true))
                .andExpect(jsonPath("$.impactoAlteracao.cargaId").value(cargaId));

        // 3. Apos saida EM_TRANSITO, alteracao pos-ordem direta e bloqueada com 409
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmarPendentes\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokGerente))
                        .header("Idempotency-Key", "saida-c11-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mvc.perform(put("/api/v1/logistica/ordens-entrega/" + ordemId + "/reagendar-destino")
                        .header("Authorization", bearer(tokGerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novoEnderecoResumo", "Outro endereco",
                                "motivo", "Tentativa apos carga em transito"))))
                .andExpect(status().isConflict());
    }

    @Test
    void antiConflitoVeiculoMotoristaOrdemLifoReordenacaoIdorRbacELicenca() throws Exception {
        TenantFixture fxA = criarTenant("L3SEC_A", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture fxB = criarTenant("L3SEC_B", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture fxSemLic = criarTenant("L3NOLIC", "STARTER", "BASIC_PRICING");

        String tokGerA = token(fxA.gerente, "ROLE_GERENTE");
        String tokVendA = token(fxA.vendedor, "ROLE_VENDEDOR");
        String tokGerB = token(fxB.gerente, "ROLE_GERENTE");
        String tokSemLic = token(fxSemLic.gerente, "ROLE_GERENTE");

        // Licenca: tenant sem LOGISTICS_DELIVERY recebe 403
        mvc.perform(get("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokSemLic)))
                .andExpect(status().isForbidden());

        // RBAC: VENDEDOR nao pode emitir ordem de entrega (403)
        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokVendA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vendaId\":1}"))
                .andExpect(status().isForbidden());

        Produto prod = criarProduto(fxA, "Piso Laminado", new BigDecimal("100.0000"),
                new BigDecimal("15.0000"), new BigDecimal("0.020000"), "7893099000011");
        LocalDate data = LocalDate.now().plusDays(5);
        long oe1 = emitirOrdemSimples(tokGerA, criarVendaEAgendamento(fxA, tokGerA, prod.getIdProduto(), BigDecimal.ONE, BigDecimal.ZERO, data).agendamentoId, 1);
        long oe2 = emitirOrdemSimples(tokGerA, criarVendaEAgendamento(fxA, tokGerA, prod.getIdProduto(), BigDecimal.ONE, BigDecimal.ZERO, data).agendamentoId, 1);
        long oe3 = emitirOrdemSimples(tokGerA, criarVendaEAgendamento(fxA, tokGerA, prod.getIdProduto(), BigDecimal.ONE, BigDecimal.ZERO, data).agendamentoId, 1);

        long veicId = criarVeiculo(tokGerA, "CNF99A1", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);
        long motId = criarMotorista(tokGerA, "Paulo AntiConflito", "99955566601", LocalDate.now().plusYears(2));
        long veic2Id = criarVeiculo(tokGerA, "CNF99A2", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);

        // Cria carga com 3 ordens -> FIFO 1,2,3 e LIFO 3,2,1
        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokGerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", data.toString(),
                                "veiculoId", veicId,
                                "motoristaId", motId,
                                "ordemEntregaIds", List.of(oe1, oe2, oe3)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paradas[0].ordemEntregaId").value(oe1))
                .andExpect(jsonPath("$.paradas[0].sequenciaEntregaFifo").value(1))
                .andExpect(jsonPath("$.paradas[0].ordemCarregamentoLifo").value(3))
                .andExpect(jsonPath("$.paradas[2].ordemEntregaId").value(oe3))
                .andExpect(jsonPath("$.paradas[2].sequenciaEntregaFifo").value(3))
                .andExpect(jsonPath("$.paradas[2].ordemCarregamentoLifo").value(1))
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        // Reordena paradas para [oe3, oe1, oe2] -> LIFO passa a [3, 2, 1]
        mvc.perform(put("/api/v1/logistica/cargas/" + cargaId + "/paradas/reordenar")
                        .header("Authorization", bearer(tokGerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "paradas", List.of(
                                        Map.of("ordemEntregaId", oe3),
                                        Map.of("ordemEntregaId", oe1),
                                        Map.of("ordemEntregaId", oe2))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paradas[0].ordemEntregaId").value(oe3))
                .andExpect(jsonPath("$.paradas[0].sequenciaEntregaFifo").value(1))
                .andExpect(jsonPath("$.paradas[0].ordemCarregamentoLifo").value(3))
                .andExpect(jsonPath("$.paradas[2].ordemEntregaId").value(oe2))
                .andExpect(jsonPath("$.paradas[2].ordemCarregamentoLifo").value(1));

        // PDF de carregamento LIFO incrementa reimpressoesCount
        mvc.perform(get("/api/v1/logistica/cargas/" + cargaId + "/carregamento/pdf")
                        .header("Authorization", bearer(tokGerA)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        // Anti-conflito: mesmo veiculo na mesma data -> 409
        mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokGerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", data.toString(),
                                "veiculoId", veicId))))
                .andExpect(status().isConflict());

        // Anti-conflito: mesmo motorista com outro veiculo na mesma data -> 409
        mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokGerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", data.toString(),
                                "veiculoId", veic2Id,
                                "motoristaId", motId))))
                .andExpect(status().isConflict());

        // Multitenant / IDOR: Tenant B nao consegue ver ordem nem carga do Tenant A (404)
        mvc.perform(get("/api/v1/logistica/ordens-entrega/" + oe1)
                        .header("Authorization", bearer(tokGerB)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/logistica/cargas/" + cargaId)
                        .header("Authorization", bearer(tokGerB)))
                .andExpect(status().isNotFound());

        // Dual mapping /api/logistica/... funciona identico a /api/v1/logistica/...
        mvc.perform(get("/api/logistica/cargas/" + cargaId)
                        .header("Authorization", bearer(tokGerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reimpressoesCount").value(1));
    }

    @Test
    void integracaoFiscalPropagaValorFreteEModFreteRetrocompativel() throws Exception {
        TenantFixture fx = criarTenant("L3FISC", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");

        // Configura fiscal em HOMOLOGACAO_SIMULADA
        mvc.perform(put("/api/v1/fiscal/configuracao")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.ofEntries(
                                Map.entry("crt", 1),
                                Map.entry("uf", "SP"),
                                Map.entry("codigoMunicipioIbge", "3550308"),
                                Map.entry("cidade", "Sao Paulo"),
                                Map.entry("logradouro", "Av Paulista"),
                                Map.entry("numero", "1000"),
                                Map.entry("bairro", "Bela Vista"),
                                Map.entry("cep", "01310100"),
                                Map.entry("ambienteFiscal", "HOMOLOGACAO"),
                                Map.entry("provedorFiscal", "HOMOLOGACAO_SIMULADA"),
                                Map.entry("qrcodeVersao", "3.00"),
                                Map.entry("habilitarReformaTributaria", false)))))
                .andExpect(status().isOk());

        Produto prod = criarProduto(fx, "Telha Ceramica", new BigDecimal("50.0000"),
                new BigDecimal("4.0000"), new BigDecimal("0.010000"), "7893055000014");
        prod.setNcm("69051000");
        prod.setCfop("5102");
        produtoRepository.save(prod);

        // Venda com ENTREGA_DOMICILIO e valorFrete = 35.50
        VendaAgendamento va = criarVendaEAgendamento(fx, tokGer, prod.getIdProduto(), new BigDecimal("2.0000"),
                new BigDecimal("35.50"), LocalDate.now().plusDays(2));

        MvcResult nfRes = mvc.perform(post("/api/v1/fiscal/notas/emitir")
                        .header("Authorization", bearer(tokGer))
                        .header("Idempotency-Key", "nf-frete-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", va.vendaId,
                                "modelo", "55",
                                "naturezaOperacao", "VENDA DE MERCADORIA"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusSefaz").value("AUTORIZADA"))
                .andReturn();
        long nfId = json.readTree(nfRes.getResponse().getContentAsString()).get("idNfSaida").asLong();

        BigDecimal freteNota = jdbc.queryForObject(
                "SELECT valor_frete FROM nota_fiscal_saida WHERE id_nf_saida = ?",
                BigDecimal.class, nfId);
        String xmlNota = jdbc.queryForObject(
                "SELECT xml_envio FROM nota_fiscal_saida WHERE id_nf_saida = ?",
                String.class, nfId);

        assertThat(freteNota).isEqualByComparingTo("35.50");
        assertThat(xmlNota).contains("<modFrete>0</modFrete>").contains("<vFrete>35.50</vFrete>");

        // Ao emitir ordem de entrega para essa venda, a NF-e existente e vinculada automaticamente!
        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoId", va.agendamentoId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentos[?(@.tipoDocumento=='NFE')]").isNotEmpty());
    }

    @Test
    void regressaoHigh3_bloqueiaSaidaEmConferenciaRetornoConflitoTransitoECancelarCargaLimpaVolumes() throws Exception {
        TenantFixture fx = criarTenant("L3H3", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto p = criarProduto(fx, "Tinta Acrilica 18L", new BigDecimal("50.0000"),
                new BigDecimal("20.0000"), new BigDecimal("0.050000"), "7893099000011");
        VendaAgendamento va1 = criarVendaEAgendamento(fx, tokGer, p.getIdProduto(), new BigDecimal("2.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(1));
        VendaAgendamento va2 = criarVendaEAgendamento(fx, tokGer, p.getIdProduto(), new BigDecimal("2.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(2));

        long ordem1 = emitirOrdemSimples(tokDesp, va1.agendamentoId, 2);
        long ordem2 = emitirOrdemSimples(tokDesp, va2.agendamentoId, 1);
        long veiculoId = criarVeiculo(tokGer, "H3X1A01", new BigDecimal("2000.0000"), new BigDecimal("20.000000"), 20);
        long motoristaId = criarMotorista(tokGer, "Motorista H3", "33344455501", LocalDate.now().plusYears(2));

        // 1. Cria carga1, carrega ordem1 completamente e cancela carga1 -> volumes e itens devem ser resetados
        MvcResult c1Res = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(1).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordem1)))))
                .andExpect(status().isCreated())
                .andReturn();
        long carga1Id = json.readTree(c1Res.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/cargas/" + carga1Id + "/carregamento/iniciar")
                        .header("Authorization", bearer(tokDesp)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/cargas/" + carga1Id + "/carregamento/registrar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "ordemEntregaId", ordem1,
                                "carregarOrdemCompleta", true))))
                .andExpect(status().isOk());

        // MEDIUM-3: remover documento de ordem CARREGADA deve ser bloqueado (409)
        MvcResult oeCarregada = mvc.perform(get("/api/v1/logistica/ordens-entrega/" + ordem1)
                        .header("Authorization", bearer(tokDesp)))
                .andExpect(status().isOk())
                .andReturn();
        long docId = json.readTree(oeCarregada.getResponse().getContentAsString())
                .get("documentos").get(0).get("id").asLong();
        mvc.perform(delete("/api/v1/logistica/ordens-entrega/" + ordem1 + "/documentos/" + docId)
                        .header("Authorization", bearer(tokDesp)))
                .andExpect(status().isConflict());

        // Cancela carga1 -> deve resetar carregado=false e quantidadeCarregada=0
        mvc.perform(post("/api/v1/logistica/cargas/" + carga1Id + "/cancelar")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("motivo", "Reprogramacao de frota"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADA"));

        mvc.perform(get("/api/v1/logistica/ordens-entrega/" + ordem1)
                        .header("Authorization", bearer(tokDesp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_CARREGAMENTO"))
                .andExpect(jsonPath("$.volumes[0].carregado").value(false))
                .andExpect(jsonPath("$.volumes[1].carregado").value(false))
                .andExpect(jsonPath("$.itens[0].quantidadeCarregada").value(0));

        // Regerar volumes funciona apos cancelamento da carga (nao ha mais volumes carregado=true)
        mvc.perform(post("/api/v1/logistica/ordens-entrega/" + ordem1 + "/volumes/gerar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeVolumes", 3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeVolumes").value(3));

        // 2. Cria carga2 (dia+1) e carga3 (dia+2) com o mesmo veiculo/motorista; despacha carga2 -> carga3 deve falhar no checklist/saida por conflito EM_TRANSITO
        MvcResult c2Res = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(1).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordem1)))))
                .andExpect(status().isCreated())
                .andReturn();
        long carga2Id = json.readTree(c2Res.getResponse().getContentAsString()).get("id").asLong();

        MvcResult c3Res = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(2).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordem2)))))
                .andExpect(status().isCreated())
                .andReturn();
        long carga3Id = json.readTree(c3Res.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/cargas/" + carga2Id + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("confirmarPendentes", true))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/cargas/" + carga3Id + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("confirmarPendentes", true))))
                .andExpect(status().isOk());

        // Autoriza saida da carga2 -> EM_TRANSITO
        mvc.perform(post("/api/v1/logistica/cargas/" + carga2Id + "/autorizar-saida")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("observacao", "Saida carga2"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_TRANSITO"));

        // Carga3 com mesmo veiculo/motorista deve reprovar checklist e falhar em autorizar-saida (422)
        mvc.perform(get("/api/v1/logistica/cargas/" + carga3Id + "/checklist-saida")
                        .header("Authorization", bearer(tokDesp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aptoParaSaida").value(false));
        mvc.perform(post("/api/v1/logistica/cargas/" + carga3Id + "/autorizar-saida")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("observacao", "Tentativa concorrente"))))
                .andExpect(status().isUnprocessableEntity());

        // 3. Carga em EM_CONFERENCIA_RETORNO nao pode receber autorizar-saida (409)
        jdbc.update("UPDATE logistica_carga SET status = 'EM_CONFERENCIA_RETORNO' WHERE id_logistica_carga = ?", carga2Id);
        mvc.perform(post("/api/v1/logistica/cargas/" + carga2Id + "/autorizar-saida")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("observacao", "Re-despacho indevido"))))
                .andExpect(status().isConflict());
    }

    @Test
    void regressaoHigh4_sobrecargaExigeAutorizacaoExplicitaEmAtualizarAdicionarOrdensEVolumes() throws Exception {
        TenantFixture fx = criarTenant("L3H4", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto pPesado = criarProduto(fx, "Bloco 600kg", new BigDecimal("50.0000"),
                new BigDecimal("600.0000"), new BigDecimal("1.000000"), "7893094000015");
        VendaAgendamento va1 = criarVendaEAgendamento(fx, tokGer, pPesado.getIdProduto(), new BigDecimal("2.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(4));
        VendaAgendamento va2 = criarVendaEAgendamento(fx, tokGer, pPesado.getIdProduto(), new BigDecimal("1.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(4));

        long ordem1 = emitirOrdemSimples(tokDesp, va1.agendamentoId, 2);
        long ordem2 = emitirOrdemSimples(tokDesp, va2.agendamentoId, 1);

        // Veiculo com 1000kg e max 3 volumes
        long veiculoId = criarVeiculo(tokGer, "H4V1A01", new BigDecimal("1000.0000"), new BigDecimal("10.000000"), 3);
        long motoristaId = criarMotorista(tokGer, "Motorista H4", "44433322201", LocalDate.now().plusYears(2));

        // Cria carga com sobrecarga autorizada (1200kg > 1000kg)
        MvcResult cRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().plusDays(4).toString(),
                                "veiculoId", veiculoId,
                                "motoristaId", motoristaId,
                                "ordemEntregaIds", List.of(ordem1),
                                "autorizarSobrecarga", true,
                                "sobrecargaJustificativa", "Primeira autorizacao valida"))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cRes.getResponse().getContentAsString()).get("id").asLong();

        // Adicionar nova ordem SEM autorizarSobrecarga=true explicito deve bloquear (422) mesmo ja tendo override anterior
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/ordens")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("ordemEntregaIds", List.of(ordem2)))))
                .andExpect(status().isUnprocessableEntity());

        // Atualizar carga sem autorizarSobrecarga=true explicito tambem bloqueia (422)
        mvc.perform(put("/api/v1/logistica/cargas/" + cargaId)
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("observacoes", "Tentativa sem re-autorizar"))))
                .andExpect(status().isUnprocessableEntity());

        // Gerar 5 volumes na ordem1 alocada em carga cujo limite e 3 volumes deve bloquear (422)
        mvc.perform(post("/api/v1/logistica/ordens-entrega/" + ordem1 + "/volumes/gerar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("quantidadeVolumes", 5))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void regressaoHigh5_rejeitaAgendamentoRetiradaConcluidoELoteDivergenteUsaConferidaEstrita() throws Exception {
        TenantFixture fx = criarTenant("L3H5", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto p = criarProduto(fx, "Porcelanato H5", new BigDecimal("50.0000"),
                new BigDecimal("15.0000"), new BigDecimal("0.040000"), "7893095000018");

        // 1. Agendamento com modalidade RETIRADA_EXPEDICAO -> 409 ao gerar ordem
        MvcResult vendaRetRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "valorFrete", BigDecimal.ZERO,
                                "tipoEntrega", "RETIRADA_EXPEDICAO",
                                "itens", List.of(Map.of(
                                        "produtoId", p.getIdProduto(),
                                        "quantidade", new BigDecimal("2.0000"),
                                        "modalidadeEntrega", "RETIRADA_EXPEDICAO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaRetId = json.readTree(vendaRetRes.getResponse().getContentAsString()).get("idVenda").asLong();

        MvcResult agRetRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaRetId,
                                "modalidade", "RETIRADA_EXPEDICAO",
                                "dataAgendada", LocalDate.now().plusDays(1).toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", p.getIdProduto(),
                                        "quantidade", new BigDecimal("2.0000"),
                                        "modalidade", "RETIRADA_EXPEDICAO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long agRetId = json.readTree(agRetRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoId", agRetId))))
                .andExpect(status().isConflict());

        // 2. Agendamento CONCLUIDO -> 409 ao gerar ordem
        VendaAgendamento vaConc = criarVendaEAgendamento(fx, tokGer, p.getIdProduto(), new BigDecimal("2.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(1));
        jdbc.update("UPDATE logistica_agendamento SET status = 'CONCLUIDO' WHERE id_logistica_agendamento = ?",
                vaConc.agendamentoId);
        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoId", vaConc.agendamentoId))))
                .andExpect(status().isConflict());

        // 3. Lote de separacao COM_DIVERGENCIA -> 409 ao gerar ordem
        VendaAgendamento vaSep = criarVendaEAgendamento(fx, tokGer, p.getIdProduto(), new BigDecimal("3.0000"),
                BigDecimal.ZERO, LocalDate.now().plusDays(2));
        MvcResult loteRes = mvc.perform(post("/api/v1/logistica/separacoes")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoIds", List.of(vaSep.agendamentoId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long loteId = json.readTree(loteRes.getResponse().getContentAsString()).get("id").asLong();

        jdbc.update("UPDATE logistica_separacao_lote SET status = 'COM_DIVERGENCIA' WHERE id_logistica_separacao_lote = ?",
                loteId);
        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("separacaoLoteId", loteId))))
                .andExpect(status().isConflict());

        // 4. Lote com conferencia CONCLUIDA e quantidade_conferida_rateada = 0 NAO pode cair em fallback de separada/rateada -> 409 sem saldo
        jdbc.update("UPDATE logistica_separacao_lote SET status = 'SEPARACAO_CONCLUIDA' WHERE id_logistica_separacao_lote = ?",
                loteId);
        jdbc.update("UPDATE logistica_separacao_item SET quantidade_separada = 3.0000, quantidade_conferida = 0.0000 WHERE lote_id = ?",
                loteId);
        jdbc.update("UPDATE logistica_separacao_rateio SET quantidade_separada_rateada = 3.0000, quantidade_conferida_rateada = 0.0000 WHERE agendamento_id = ?",
                vaSep.agendamentoId);
        jdbc.update(
                "INSERT INTO logistica_conferencia (empresa_id, filial_id, lote_id, status, conferente_usuario_id, iniciado_em, concluido_em, criado_em, version) "
                        + "VALUES (?, ?, ?, 'CONCLUIDA', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                fx.empresa.getIdEmpresa(), fx.filial.getIdFilial(), loteId, fx.gerente.getIdUsuario());

        mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("separacaoLoteId", loteId))))
                .andExpect(status().isConflict());
    }

    // --- Helpers ---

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
                                "modelo", "Caminhao Teste",
                                "tipoVeiculo", "CAMINHAO_TOCO",
                                "taraKg", new BigDecimal("2500.0000"),
                                "capacidadePesoKg", capPeso,
                                "capacidadeVolumeM3", capVol,
                                "capacidadePaletes", paletes))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    private long criarMotorista(String token, String nome, String cpf, LocalDate validadeCnh) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/motoristas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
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
        p.setCodigoInterno("L3-" + System.nanoTime());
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
        emp.setCnpj(String.format("97%012d", seq));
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
        Usuario estoquista = criarUsuario("est_" + tag, "Estoquista " + tag, ensurePerfil("ESTOQUISTA"), emp.getIdEmpresa(), fil.getIdFilial());
        Usuario vendedor = criarUsuario("ven_" + tag, "Vendedor " + tag, ensurePerfil("VENDEDOR"), emp.getIdEmpresa(), fil.getIdFilial());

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
        forn.setCnpj(String.format("86%012d", seq));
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
        cli.setCpfCnpj(String.format("32345678%03d", seq % 1000));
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

        return new TenantFixture(tag, emp, fil, gerente, despachante, estoquista, vendedor, cat, forn, cli, fp);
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
            Usuario estoquista,
            Usuario vendedor,
            Categoria categoria,
            Fornecedor fornecedor,
            Cliente cliente,
            FormaPagamento formaDinheiro) {
    }
}
