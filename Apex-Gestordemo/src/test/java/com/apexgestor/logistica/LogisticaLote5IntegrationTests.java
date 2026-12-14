package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.apexgestor.logistica.relatorio.TipoRelatorioLogistico;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
                "spring.datasource.url=jdbc:h2:mem:apex_logistica_lote5;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=30000;DB_CLOSE_DELAY=-1",
                "spring.datasource.hikari.maximum-pool-size=30",
                "apex.seed.homologacao=true",
                "apex.security.require-auth=true",
                "apex.security.rate-limit.enabled=false",
                "apex.license.enforcement.enabled=false"
        })
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LogisticaLote5IntegrationTests {

    private static final AtomicInteger SEQ = new AtomicInteger(700);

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

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cenario6_recusaOcorrenciaRetornoTriagemFisicaEstoqueControladoSemEstornoFinanceiroEEncerramentoCarga() throws Exception {
        TenantFixture fx = criarTenant("L5C6", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");
        String tokMot = token(fx.motorista, "ROLE_MOTORISTA");

        Produto pIntegro = criarProduto(fx, "Porcelanato Integro 60x60", new BigDecimal("50.0000"),
                new BigDecimal("20.0000"), new BigDecimal("0.040000"), "7895006000011");
        Produto pAvariado = criarProduto(fx, "Espelho Decorativo Fragil", new BigDecimal("30.0000"),
                new BigDecimal("10.0000"), new BigDecimal("0.050000"), "7895006000028");

        // Cria venda com 2 produtos (baixa inicial de estoque na venda)
        MvcResult vendaRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "valorFrete", new BigDecimal("45.00"),
                                "tipoEntrega", "ENTREGA_DOMICILIO",
                                "itens", List.of(
                                        Map.of("produtoId", pIntegro.getIdProduto(), "quantidade", new BigDecimal("4.0000"),
                                                "modalidadeEntrega", "ENTREGA_DOMICILIO"),
                                        Map.of("produtoId", pAvariado.getIdProduto(), "quantidade", new BigDecimal("2.0000"),
                                                "modalidadeEntrega", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();
        BigDecimal valorVenda = new BigDecimal(json.readTree(vendaRes.getResponse().getContentAsString()).get("valorTotal").asText());
        abrirCaixaELiquidarVenda(fx, tokGer, vendaId, valorVenda);

        BigDecimal estoqueIntegroPosVenda = produtoRepository.findById(pIntegro.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        BigDecimal estoqueAvariadoPosVenda = produtoRepository.findById(pAvariado.getIdProduto()).orElseThrow().getQuantidadeEstoque();
        Integer devolucoesFinAntes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda_devolucao WHERE empresa_id = ?", Integer.class, fx.empresa.getIdEmpresa());
        Integer lancamentosFinAntes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM movimentacao_financeira WHERE empresa_id = ?", Integer.class, fx.empresa.getIdEmpresa());

        // Agendamento -> Ordem -> Carga -> Carregamento -> Saida EM_TRANSITO
        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", LocalDate.now().toString(),
                                "itens", List.of(
                                        Map.of("produtoId", pIntegro.getIdProduto(), "quantidade", new BigDecimal("4.0000"), "modalidade", "ENTREGA_DOMICILIO"),
                                        Map.of("produtoId", pAvariado.getIdProduto(), "quantidade", new BigDecimal("2.0000"), "modalidade", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long agId = json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult oeRes = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("agendamentoId", agId, "quantidadeVolumes", 2))))
                .andExpect(status().isCreated())
                .andReturn();
        long ordemId = json.readTree(oeRes.getResponse().getContentAsString()).get("id").asLong();

        long veicId = criarVeiculo(tokGer, "L5C6A01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);
        long motId = criarMotorista(tokGer, "Motorista C6", "60655544401", LocalDate.now().plusYears(2));

        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().toString(),
                                "veiculoId", veicId,
                                "motoristaId", motId,
                                "ordemEntregaIds", List.of(ordemId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("confirmarPendentes", true))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("observacao", "Saida rota C6"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_TRANSITO"));

        // 1. Motorista registra ocorrencia de RECUSA_TOTAL com encaminhamento RETORNAR_FILIAL (idempotente)
        String idempOcorr = "c6-ocorr-" + UUID.randomUUID();
        MvcResult ocRes = mvc.perform(post("/api/v1/logistica/ocorrencias")
                        .header("Authorization", bearer(tokMot))
                        .header("Idempotency-Key", idempOcorr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "ordemEntregaId", ordemId,
                                "cargaId", cargaId,
                                "tipoCodigo", "RECUSA_TOTAL",
                                "descricao", "Cliente recusou entrega: espelho trincado e porcelanato devolvido intacto",
                                "encaminhamento", "RETORNAR_FILIAL"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ABERTA"))
                .andExpect(jsonPath("$.retornoGeradoId").isNumber())
                .andReturn();
        JsonNode ocNode = json.readTree(ocRes.getResponse().getContentAsString());
        long ocorrenciaId = ocNode.get("id").asLong();
        long retornoId = ocNode.get("retornoGeradoId").asLong();

        // Retry idempotente retorna mesma ocorrencia
        mvc.perform(post("/api/v1/logistica/ocorrencias")
                        .header("Authorization", bearer(tokMot))
                        .header("Idempotency-Key", idempOcorr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "ordemEntregaId", ordemId,
                                "cargaId", cargaId,
                                "tipoCodigo", "RECUSA_TOTAL",
                                "descricao", "Retry",
                                "encaminhamento", "RETORNAR_FILIAL"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ocorrenciaId));

        // Consulta retorno aberto e identifica os 2 itens
        MvcResult retGet = mvc.perform(get("/api/v1/logistica/retornos/" + retornoId)
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCarga").value("EM_CONFERENCIA_RETORNO"))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andReturn();
        JsonNode retItens = json.readTree(retGet.getResponse().getContentAsString()).get("itens");
        long itemIntegroId = retItens.get(0).get("produtoId").asLong() == pIntegro.getIdProduto()
                ? retItens.get(0).get("id").asLong() : retItens.get(1).get("id").asLong();
        long itemAvariadoId = retItens.get(0).get("produtoId").asLong() == pAvariado.getIdProduto()
                ? retItens.get(0).get("id").asLong() : retItens.get(1).get("id").asLong();

        // 2. Tentativa invalida: devolver item AVARIADO para estoque vendavel -> 422
        mvc.perform(post("/api/v1/logistica/retornos/" + retornoId + "/conferir")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(
                                        Map.of("retornoItemId", itemIntegroId, "condicaoFisica", "INTEGRO_COMERCIALIZAVEL", "acaoDestino", "DEVOLVER_ESTOQUE"),
                                        Map.of("retornoItemId", itemAvariadoId, "condicaoFisica", "AVARIADO", "acaoDestino", "DEVOLVER_ESTOQUE"))))))
                .andExpect(status().isUnprocessableEntity());

        // 3. RBAC: MOTORISTA tentando aprovar DEVOLVER_ESTOQUE -> 403
        mvc.perform(post("/api/v1/logistica/retornos/" + retornoId + "/conferir")
                        .header("Authorization", bearer(tokMot))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(
                                        Map.of("retornoItemId", itemIntegroId, "condicaoFisica", "INTEGRO_COMERCIALIZAVEL", "acaoDestino", "DEVOLVER_ESTOQUE"),
                                        Map.of("retornoItemId", itemAvariadoId, "condicaoFisica", "AVARIADO", "acaoDestino", "REGISTRAR_AVARIA"))))))
                .andExpect(status().isForbidden());

        // 4. Triagem fisica valida pelo GERENTE (idempotente)
        String idempConf = "c6-conf-" + UUID.randomUUID();
        mvc.perform(post("/api/v1/logistica/retornos/" + retornoId + "/conferir")
                        .header("Authorization", bearer(tokGer))
                        .header("Idempotency-Key", idempConf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "observacoes", "Conferencia de retorno concluida na doca 2",
                                "itens", List.of(
                                        Map.of("retornoItemId", itemIntegroId, "condicaoFisica", "INTEGRO_COMERCIALIZAVEL", "acaoDestino", "DEVOLVER_ESTOQUE", "observacao", "Embalagem lacrada"),
                                        Map.of("retornoItemId", itemAvariadoId, "condicaoFisica", "AVARIADO", "acaoDestino", "REGISTRAR_AVARIA", "observacao", "Vidro trincado"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"))
                .andExpect(jsonPath("$.cargaEncerrada").value(true))
                .andExpect(jsonPath("$.statusCarga").value("ENCERRADA"))
                .andExpect(jsonPath("$.pendenciaFinanceiraIndicada").value(true));

        // Retry idempotente da conferencia retorna mesmo estado sem duplicar estoque
        mvc.perform(post("/api/v1/logistica/retornos/" + retornoId + "/conferir")
                        .header("Authorization", bearer(tokGer))
                        .header("Idempotency-Key", idempConf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(
                                        Map.of("retornoItemId", itemIntegroId, "condicaoFisica", "INTEGRO_COMERCIALIZAVEL", "acaoDestino", "DEVOLVER_ESTOQUE"),
                                        Map.of("retornoItemId", itemAvariadoId, "condicaoFisica", "AVARIADO", "acaoDestino", "REGISTRAR_AVARIA"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"));

        // Verifica invariantes de estoque:
        // P1 (INTEGRO -> DEVOLVER_ESTOQUE): voltou exatamente +4.0000 para estoque vendavel
        assertThat(produtoRepository.findById(pIntegro.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo(estoqueIntegroPosVenda.add(new BigDecimal("4.0000")));
        // P2 (AVARIADO -> REGISTRAR_AVARIA): estoque vendavel NAO foi inflado nem baixado em duplicidade
        assertThat(produtoRepository.findById(pAvariado.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo(estoqueAvariadoPosVenda);

        // Verifica movimentacao de auditoria AVARIA e DEVOLUCAO gravadas
        Integer movDevolCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE empresa_id = ? AND produto_id = ? AND tipo = 'DEVOLUCAO'",
                Integer.class, fx.empresa.getIdEmpresa(), pIntegro.getIdProduto());
        Integer movAvariaCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE empresa_id = ? AND produto_id = ? AND tipo = 'AVARIA'",
                Integer.class, fx.empresa.getIdEmpresa(), pAvariado.getIdProduto());
        assertThat(movDevolCount).isEqualTo(1);
        assertThat(movAvariaCount).isEqualTo(1);

        // INVARIANTE CRITICO: ZERO estorno financeiro automatico!
        Integer devolucoesFinDepois = jdbc.queryForObject(
                "SELECT COUNT(*) FROM venda_devolucao WHERE empresa_id = ?", Integer.class, fx.empresa.getIdEmpresa());
        Integer lancamentosFinDepois = jdbc.queryForObject(
                "SELECT COUNT(*) FROM movimentacao_financeira WHERE empresa_id = ?", Integer.class, fx.empresa.getIdEmpresa());
        assertThat(devolucoesFinDepois).isEqualTo(devolucoesFinAntes);
        assertThat(lancamentosFinDepois).isEqualTo(lancamentosFinAntes);

        // Pendencia financeira registrada no audit_log
        Integer pendAudit = jdbc.queryForObject(
                "SELECT COUNT(*) FROM auditoria_log WHERE acao = 'PENDENCIA_FINANCEIRA_DEVOLUCAO_LOGISTICA' AND entidade_id = ?",
                Integer.class, retornoId);
        assertThat(pendAudit).isGreaterThanOrEqualTo(1);

        // Tratar ocorrencia -> RESOLVIDA
        mvc.perform(post("/api/v1/logistica/ocorrencias/" + ocorrenciaId + "/tratar")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novoStatus", "RESOLVIDA",
                                "resolucaoObservacao", "Triagem concluida e encaminhada ao financeiro"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVIDA"))
                .andExpect(jsonPath("$.resolvidoEm").isNotEmpty());

        // Timeline da ordem contem eventos de ocorrencia/retorno
        mvc.perform(get("/api/v1/logistica/transporte/ordens/" + ordemId + "/timeline")
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventos").isNotEmpty());
    }

    @Test
    void dashboard15ContadoresIndicadoresOtifFillRateLeadTimeE20RelatoriosComExportCsvPdfERbacIdor() throws Exception {
        TenantFixture fx = criarTenant("L5KPI", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        TenantFixture fxOutro = criarTenant("L5OUT", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");
        String tokMot = token(fx.motorista, "ROLE_MOTORISTA");
        String tokOutroGer = token(fxOutro.gerente, "ROLE_GERENTE");

        Produto prod = criarProduto(fx, "Cimento CP-II 50kg", new BigDecimal("200.0000"),
                new BigDecimal("50.0000"), new BigDecimal("0.040000"), "7895099000019");

        LocalDate hoje = LocalDate.now();
        LocalDate ontem = hoje.minusDays(1);

        // Ordem 1: ENTREGUE INTEGRAL no prazo (OTIF = true, On-Time = true, In-Full = true, 4/4 unidades)
        long oe1 = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("4.0000"), new BigDecimal("40.00"), hoje);
        // Ordem 2: PARCIALMENTE_ENTREGUE atrasada (programada ontem, entregue hoje, 2/4 unidades -> OTIF = false)
        long oe2 = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("4.0000"), new BigDecimal("60.00"), ontem);
        // Ordem 3: CANCELADA (excluida do denominador!)
        long oe3 = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("2.0000"), new BigDecimal("20.00"), hoje);

        // DESPACHANTE nao pode cancelar ordem via ocorrencia (403); GERENTE pode (201)
        mvc.perform(post("/api/v1/logistica/ocorrencias")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "ordemEntregaId", oe3,
                                "tipoCodigo", "OUTROS",
                                "descricao", "Cancelamento solicitado",
                                "encaminhamento", "CANCELAR_ORDEM"))))
                .andExpect(status().isForbidden());

        MvcResult ocCancelRes = mvc.perform(post("/api/v1/logistica/ocorrencias")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "ordemEntregaId", oe3,
                                "tipoCodigo", "OUTROS",
                                "descricao", "Cancelamento autorizado pelo gerente",
                                "encaminhamento", "CANCELAR_ORDEM"))))
                .andExpect(status().isCreated())
                .andReturn();
        long ocId = json.readTree(ocCancelRes.getResponse().getContentAsString()).get("id").asLong();

        // IDOR: Tenant B nao enxerga ocorrencia do Tenant A (404)
        mvc.perform(get("/api/v1/logistica/ocorrencias/" + ocId)
                        .header("Authorization", bearer(tokOutroGer)))
                .andExpect(status().isNotFound());

        // Cria carga para oe1 e oe2 (capacidade 1000kg, peso 400kg => 40% ocupacao peso)
        long veicId = criarVeiculo(tokGer, "KPI5A01", new BigDecimal("1000.0000"), new BigDecimal("10.000000"), 20);
        long motId = criarMotorista(tokGer, "Motorista KPI", "80877766601", LocalDate.now().plusYears(2));
        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", hoje.toString(),
                                "veiculoId", veicId,
                                "motoristaId", motId,
                                "ordemEntregaIds", List.of(oe1, oe2)))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();

        // Simula entrega integral no prazo (oe1) e entrega parcial atrasada (oe2) via DB para datas deterministicas
        LocalDateTime agora = LocalDateTime.now().withNano(0);
        jdbc.update("UPDATE logistica_carga SET status = 'ENCERRADA', saida_em = ?, encerrada_em = ? WHERE id_logistica_carga = ?",
                agora.minusHours(2), agora, cargaId);
        jdbc.update("UPDATE logistica_ordem_entrega SET status = 'ENTREGUE', emitida_em = ? WHERE id_logistica_ordem_entrega = ?",
                agora.minusHours(4), oe1);
        jdbc.update("UPDATE logistica_ordem_entrega_item SET quantidade_entregue = 4.0000 WHERE ordem_entrega_id = ?", oe1);
        jdbc.update(
                "INSERT INTO logistica_comprovante_entrega (empresa_id, filial_id, ordem_entrega_id, carga_id, tipo_entrega, recebedor_nome, entregue_em, criado_em, version) "
                        + "VALUES (?, ?, ?, ?, 'INTEGRAL', 'Recebedor 1', ?, ?, 0)",
                fx.empresa.getIdEmpresa(), fx.filial.getIdFilial(), oe1, cargaId, agora, agora);

        jdbc.update("UPDATE logistica_ordem_entrega SET status = 'PARCIALMENTE_ENTREGUE', emitida_em = ? WHERE id_logistica_ordem_entrega = ?",
                agora.minusHours(10), oe2);
        jdbc.update("UPDATE logistica_ordem_entrega_item SET quantidade_entregue = 2.0000 WHERE ordem_entrega_id = ?", oe2);
        jdbc.update(
                "INSERT INTO logistica_comprovante_entrega (empresa_id, filial_id, ordem_entrega_id, carga_id, tipo_entrega, recebedor_nome, entregue_em, criado_em, version) "
                        + "VALUES (?, ?, ?, ?, 'PARCIAL', 'Recebedor 2', ?, ?, 0)",
                fx.empresa.getIdEmpresa(), fx.filial.getIdFilial(), oe2, cargaId, agora, agora);

        // 1. Dashboard: valida os 15 contadores + series + percentuais + tempos medios
        mvc.perform(get("/api/v1/logistica/dashboard")
                        .param("dataInicio", hoje.minusDays(5).toString())
                        .param("dataFim", hoje.plusDays(5).toString())
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contadores.hoje").value(1))
                .andExpect(jsonPath("$.contadores.atrasadas").value(1))
                .andExpect(jsonPath("$.contadores.concluidas").value(1))
                .andExpect(jsonPath("$.contadores.parciais").value(1))
                .andExpect(jsonPath("$.contadores.canceladas").value(1))
                .andExpect(jsonPath("$.contadores.pedidosSemAgendamento").isNumber())
                .andExpect(jsonPath("$.contadores.prioritarias").isNumber())
                .andExpect(jsonPath("$.series.porDia").isArray())
                .andExpect(jsonPath("$.series.porMotorista").isArray())
                .andExpect(jsonPath("$.percentuais.concluidas").value(50.00))
                .andExpect(jsonPath("$.temposMedios.vendaEntregaMin").isNumber());

        // 2. Indicadores: valida matematica exata de OTIF, Fill Rate, Ocupacao, Custo Medio e exclusao de canceladas
        mvc.perform(get("/api/v1/logistica/indicadores")
                        .param("dataInicio", hoje.minusDays(5).toString())
                        .param("dataFim", hoje.plusDays(5).toString())
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEntregasConsideradas").value(2))
                .andExpect(jsonPath("$.totalCanceladasExcluidasDenominador").value(1))
                .andExpect(jsonPath("$.otifPercent").value(50.00))
                .andExpect(jsonPath("$.onTimePercent").value(50.00))
                .andExpect(jsonPath("$.inFullPercent").value(50.00))
                .andExpect(jsonPath("$.orderFillRatePercent").value(50.00))
                .andExpect(jsonPath("$.lineFillRatePercent").value(50.00))
                .andExpect(jsonPath("$.unitFillRatePercent").value(75.00))
                .andExpect(jsonPath("$.taxaParciaisPercent").value(50.00))
                .andExpect(jsonPath("$.ocupacaoPesoMediaPercent").value(40.00))
                .andExpect(jsonPath("$.ocupacaoEfetivaMediaPercent").value(40.00))
                .andExpect(jsonPath("$.custoLogisticoMedioPorEntrega").value(50.00));

        // 3. RBAC: MOTORISTA nao pode acessar indicadores nem relatorios (403)
        mvc.perform(get("/api/v1/logistica/indicadores")
                        .header("Authorization", bearer(tokMot)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/logistica/relatorios/ENTREGAS_PERIODO")
                        .header("Authorization", bearer(tokMot)))
                .andExpect(status().isForbidden());

        // 4. Catalogo dos 20 relatorios
        mvc.perform(get("/api/v1/logistica/relatorios")
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(20));

        // 5. Smoke de TODOS os 20 relatorios obrigatorios
        for (TipoRelatorioLogistico tipo : TipoRelatorioLogistico.values()) {
            mvc.perform(get("/api/v1/logistica/relatorios/" + tipo.name())
                            .param("dataInicio", hoje.minusDays(5).toString())
                            .param("dataFim", hoje.plusDays(5).toString())
                            .header("Authorization", bearer(tokGer)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.tipo").value(tipo.name()))
                    .andExpect(jsonPath("$.colunas").isNotEmpty());
        }

        // 6. Exportacao CSV e PDF
        byte[] csvBytes = mvc.perform(get("/api/v1/logistica/relatorios/SLA_OTIF_PERIODO/export")
                        .param("formato", "CSV")
                        .param("dataInicio", hoje.minusDays(5).toString())
                        .param("dataFim", hoje.plusDays(5).toString())
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String csvText = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csvText).contains("Indicador;Valor;Unidade").contains("OTIF;50.00;%");

        byte[] pdfBytes = mvc.perform(get("/api/v1/logistica/relatorios/SLA_OTIF_PERIODO/export")
                        .param("formato", "PDF")
                        .param("dataInicio", hoje.minusDays(5).toString())
                        .param("dataFim", hoje.plusDays(5).toString())
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        PdfReader reader = new PdfReader(pdfBytes);
        String pdfText = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertThat(pdfText).contains("SLA, OTIF E LEAD TIME").contains("OTIF");
    }

    @Test
    void regressaoHigh1_bloqueiaSegundoRetornoEValidacoesVinculoSaldoEEstornoDuplo() throws Exception {
        TenantFixture fx = criarTenant("L5RH1", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto prod = criarProduto(fx, "Argamassa AC-III 20kg", new BigDecimal("50.0000"),
                new BigDecimal("20.0000"), new BigDecimal("0.020000"), "7895007000011");

        long oe1 = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("4.0000"), BigDecimal.ZERO, LocalDate.now(), true);
        long oe2 = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("2.0000"), BigDecimal.ZERO, LocalDate.now(), true);
        BigDecimal estoquePosVendas = produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque();

        long veicId1 = criarVeiculo(tokGer, "RH1A01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);
        long motId1 = criarMotorista(tokGer, "Motorista RH1-A", "60155544401", LocalDate.now().plusYears(2));
        long veicId2 = criarVeiculo(tokGer, "RH1A02", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);
        long motId2 = criarMotorista(tokGer, "Motorista RH1-B", "60155544402", LocalDate.now().plusYears(2));

        long carga1 = criarCargaEDespachar(tokGer, tokDesp, veicId1, motId1, List.of(oe1));
        long carga2 = criarCargaEDespachar(tokGer, tokDesp, veicId2, motId2, List.of(oe2));

        // Entrega integral em oe2 -> status ENTREGUE
        Long oe2ItemId = jdbc.queryForObject(
                "SELECT id_logistica_ordem_entrega_item FROM logistica_ordem_entrega_item WHERE ordem_entrega_id = ?",
                Long.class, oe2);
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oe2 + "/pod")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Cliente Entregue",
                                "itens", List.of(Map.of(
                                        "ordemEntregaItemId", oe2ItemId,
                                        "quantidadeEntregue", new BigDecimal("2.0000"),
                                        "quantidadeNaoEntregue", BigDecimal.ZERO))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusOrdemAtual").value("ENTREGUE"));

        // Ordem ENTREGUE nao pode abrir retorno (409)
        mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("cargaId", carga2, "ordemEntregaId", oe2))))
                .andExpect(status().isConflict());

        // Ordem de outra carga nao vinculada a carga1 -> 422
        long oe3 = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("1.0000"), BigDecimal.ZERO, LocalDate.now());
        mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("cargaId", carga1, "ordemEntregaId", oe3))))
                .andExpect(status().isUnprocessableEntity());

        // Item de outra ordem no modo explicito -> 422
        mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "cargaId", carga1,
                                "ordemEntregaId", oe1,
                                "itens", List.of(Map.of(
                                        "ordemEntregaItemId", oe2ItemId,
                                        "produtoId", prod.getIdProduto(),
                                        "quantidadeRetornada", new BigDecimal("1.0000")))))))
                .andExpect(status().isUnprocessableEntity());

        // 1o retorno automatico de oe1 (4.0000) -> 201
        MvcResult ret1Res = mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("cargaId", carga1, "ordemEntregaId", oe1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].quantidadeRetornada").value(4.0))
                .andReturn();
        JsonNode ret1Node = json.readTree(ret1Res.getResponse().getContentAsString());
        long ret1Id = ret1Node.get("id").asLong();
        long ret1ItemId = ret1Node.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/retornos/" + ret1Id + "/conferir")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "retornoItemId", ret1ItemId,
                                        "condicaoFisica", "INTEGRO_COMERCIALIZAVEL",
                                        "acaoDestino", "DEVOLVER_ESTOQUE"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"));

        // 2o retorno automatico e explicito de oe1 devem ser bloqueados (422) -> sem dupla entrada de estoque!
        mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("cargaId", carga1, "ordemEntregaId", oe1))))
                .andExpect(status().isUnprocessableEntity());

        Long oe1ItemId = jdbc.queryForObject(
                "SELECT id_logistica_ordem_entrega_item FROM logistica_ordem_entrega_item WHERE ordem_entrega_id = ?",
                Long.class, oe1);
        mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "cargaId", carga1,
                                "ordemEntregaId", oe1,
                                "itens", List.of(Map.of(
                                        "ordemEntregaItemId", oe1ItemId,
                                        "produtoId", prod.getIdProduto(),
                                        "quantidadeRetornada", new BigDecimal("1.0000")))))))
                .andExpect(status().isUnprocessableEntity());

        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeEstoque())
                .isEqualByComparingTo(estoquePosVendas.add(new BigDecimal("4.0000")));
        Integer movDevol = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE empresa_id = ? AND produto_id = ? AND tipo = 'DEVOLUCAO'",
                Integer.class, fx.empresa.getIdEmpresa(), prod.getIdProduto());
        assertThat(movDevol).isEqualTo(1);
    }

    @Test
    void regressaoHigh2EMedium1_encerramentoPrematuroRetorna409EConferenciaParcialPreservaParadaParcial() throws Exception {
        TenantFixture fx = criarTenant("L5RH2", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto prod = criarProduto(fx, "Piso Ceramico 45x45", new BigDecimal("80.0000"),
                new BigDecimal("15.0000"), new BigDecimal("0.030000"), "7895007000028");

        long oeParcial = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("4.0000"), BigDecimal.ZERO, LocalDate.now());
        long oeAberta = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("2.0000"), BigDecimal.ZERO, LocalDate.now());

        long veicId = criarVeiculo(tokGer, "RH2A01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);
        long motId = criarMotorista(tokGer, "Motorista RH2", "60255544401", LocalDate.now().plusYears(2));
        long cargaId = criarCargaEDespachar(tokGer, tokDesp, veicId, motId, List.of(oeParcial, oeAberta));

        Long oeParcialItemId = jdbc.queryForObject(
                "SELECT id_logistica_ordem_entrega_item FROM logistica_ordem_entrega_item WHERE ordem_entrega_id = ?",
                Long.class, oeParcial);
        Long oeAbertaItemId = jdbc.queryForObject(
                "SELECT id_logistica_ordem_entrega_item FROM logistica_ordem_entrega_item WHERE ordem_entrega_id = ?",
                Long.class, oeAberta);

        // POD parcial em oeParcial (2 de 4 entregues -> Carga vai para EM_CONFERENCIA_RETORNO)
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oeParcial + "/pod")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Recebedor Parcial",
                                "itens", List.of(Map.of(
                                        "ordemEntregaItemId", oeParcialItemId,
                                        "quantidadeEntregue", new BigDecimal("2.0000"),
                                        "quantidadeNaoEntregue", new BigDecimal("2.0000"),
                                        "motivoNaoEntrega", "Faltou espaco"))))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoEntrega").value("PARCIAL"))
                .andExpect(jsonPath("$.statusCargaAtual").value("EM_CONFERENCIA_RETORNO"));

        // HIGH-2: Encerrar carga com parada aberta (oeAberta ainda EM_TRANSITO) e sem triagem -> 409
        mvc.perform(post("/api/v1/logistica/retornos/cargas/" + cargaId + "/encerrar")
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isConflict());

        // Conclui oeAberta com POD integral -> agora todas paradas fechadas, mas oeParcial ainda nao tem retorno CONCLUIDO
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oeAberta + "/pod")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "recebedorNome", "Recebedor Integral",
                                "itens", List.of(Map.of(
                                        "ordemEntregaItemId", oeAbertaItemId,
                                        "quantidadeEntregue", new BigDecimal("2.0000"),
                                        "quantidadeNaoEntregue", BigDecimal.ZERO))))))
                .andExpect(status().isCreated());

        // HIGH-2: Ainda 409 porque oeParcial (PARCIAL) possui saldo nao entregue (2 un.) sem retorno CONCLUIDO
        mvc.perform(post("/api/v1/logistica/retornos/cargas/" + cargaId + "/encerrar")
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isConflict());

        // Abre retorno das 2 un. restantes e confere -> MEDIUM-1 preserva ParadaStatus.PARCIAL + encerra carga
        MvcResult retRes = mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("cargaId", cargaId, "ordemEntregaId", oeParcial))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].quantidadeRetornada").value(2.0))
                .andReturn();
        JsonNode retNode = json.readTree(retRes.getResponse().getContentAsString());
        long retId = retNode.get("id").asLong();
        long retItemId = retNode.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/retornos/" + retId + "/conferir")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "retornoItemId", retItemId,
                                        "condicaoFisica", "INTEGRO_COMERCIALIZAVEL",
                                        "acaoDestino", "DEVOLVER_ESTOQUE"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"))
                .andExpect(jsonPath("$.cargaEncerrada").value(true))
                .andExpect(jsonPath("$.statusCarga").value("ENCERRADA"));

        String statusParadaParcial = jdbc.queryForObject(
                "SELECT status_parada FROM logistica_carga_parada WHERE carga_id = ? AND ordem_entrega_id = ?",
                String.class, cargaId, oeParcial);
        String statusOrdemParcial = jdbc.queryForObject(
                "SELECT status FROM logistica_ordem_entrega WHERE id_logistica_ordem_entrega = ?",
                String.class, oeParcial);
        assertThat(statusParadaParcial).isEqualTo("PARCIAL");
        assertThat(statusOrdemParcial).isEqualTo("PARCIALMENTE_ENTREGUE");
    }

    @Test
    void regressaoMedium2_devolverEstoqueVendaPreCaixaSemBaixaFisicaNaoGeraDevolucaoFisica() throws Exception {
        TenantFixture fx = criarTenant("L5RM2", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        Produto prod = criarProduto(fx, "Bloco Estrutural", new BigDecimal("30.0000"),
                new BigDecimal("10.0000"), new BigDecimal("0.010000"), "7895007000035");

        // Venda pre-caixa com reserva ativa (estoque_movimentado = false, quantidade_reservada = 3.0000)
        MvcResult vendaRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clienteId", fx.cliente.getIdCliente(),
                                "desconto", BigDecimal.ZERO,
                                "valorFrete", BigDecimal.ZERO,
                                "reservarEstoque", true,
                                "tipoEntrega", "ENTREGA_DOMICILIO",
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("3.0000"),
                                        "modalidadeEntrega", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendaId = json.readTree(vendaRes.getResponse().getContentAsString()).get("idVenda").asLong();
        assertThat(produtoRepository.findById(prod.getIdProduto()).orElseThrow().getQuantidadeReservada())
                .isEqualByComparingTo("3.0000");

        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", LocalDate.now().toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prod.getIdProduto(),
                                        "quantidade", new BigDecimal("3.0000"),
                                        "modalidade", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long agId = json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult oeRes = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoId", agId,
                                "dataProgramada", LocalDate.now().toString(),
                                "quantidadeVolumes", 1))))
                .andExpect(status().isCreated())
                .andReturn();
        long oeId = json.readTree(oeRes.getResponse().getContentAsString()).get("id").asLong();

        long veicId = criarVeiculo(tokGer, "RM2A01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);
        long motId = criarMotorista(tokGer, "Motorista RM2", "60355544401", LocalDate.now().plusYears(2));
        long cargaId = criarCargaEDespachar(tokGer, tokDesp, veicId, motId, List.of(oeId));

        MvcResult retRes = mvc.perform(post("/api/v1/logistica/retornos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("cargaId", cargaId, "ordemEntregaId", oeId))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode retNode = json.readTree(retRes.getResponse().getContentAsString());
        long retId = retNode.get("id").asLong();
        long retItemId = retNode.get("itens").get(0).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/retornos/" + retId + "/conferir")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "itens", List.of(Map.of(
                                        "retornoItemId", retItemId,
                                        "condicaoFisica", "INTEGRO_COMERCIALIZAVEL",
                                        "acaoDestino", "DEVOLVER_ESTOQUE"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"))
                .andExpect(jsonPath("$.pendenciaFinanceiraIndicada").value(false));

        // Estoque fisico NAO inflado (continua 30.0000), reserva liberada (0.0000) e zero DEVOLUCAO fisica
        Produto prodDepois = produtoRepository.findById(prod.getIdProduto()).orElseThrow();
        assertThat(prodDepois.getQuantidadeEstoque()).isEqualByComparingTo("30.0000");
        assertThat(prodDepois.getQuantidadeReservada()).isEqualByComparingTo("0.0000");
        Integer movDevol = jdbc.queryForObject(
                "SELECT COUNT(*) FROM estoque_movimentacao WHERE empresa_id = ? AND produto_id = ? AND tipo = 'DEVOLUCAO'",
                Integer.class, fx.empresa.getIdEmpresa(), prod.getIdProduto());
        assertThat(movDevol).isEqualTo(0);
    }

    @Test
    void regressaoMedium3Low2ELote4Low1_ocorrenciaOrdemEntregueKpiECargaMotorista() throws Exception {
        TenantFixture fx = criarTenant("L5RM3", "GROWTH", "BASIC_PRICING,FINANCIAL_CORE,LOGISTICS_DELIVERY");
        String tokGer = token(fx.gerente, "ROLE_GERENTE");
        String tokDesp = token(fx.despachante, "ROLE_DESPACHANTE");

        // Cria dois motoristas distintos vinculados a usuarios
        Usuario motUserA = criarUsuario("motA_" + fx.tag, "Motorista A", ensurePerfil("MOTORISTA"),
                fx.empresa.getIdEmpresa(), fx.filial.getIdFilial());
        Usuario motUserB = criarUsuario("motB_" + fx.tag, "Motorista B", ensurePerfil("MOTORISTA"),
                fx.empresa.getIdEmpresa(), fx.filial.getIdFilial());
        String tokMotA = token(motUserA, "ROLE_MOTORISTA");
        String tokMotB = token(motUserB, "ROLE_MOTORISTA");

        long motAId = criarMotoristaComUsuario(tokGer, "Motorista A", "60455544401", motUserA.getIdUsuario());
        long veicId = criarVeiculo(tokGer, "RM3A01", new BigDecimal("2000.0000"), new BigDecimal("15.000000"), 20);

        Produto prod = criarProduto(fx, "Telha PVC", new BigDecimal("40.0000"),
                new BigDecimal("5.0000"), new BigDecimal("0.010000"), "7895007000042");
        long oeId = criarOrdemParaTeste(fx, tokGer, tokDesp, prod.getIdProduto(), new BigDecimal("2.0000"), BigDecimal.ZERO, LocalDate.now());
        criarCargaEDespachar(tokGer, tokDesp, veicId, motAId, List.of(oeId));

        // Motorista A registra chegada e POD com Idempotency-Key; Motorista B tentando replay recebe 403 (Lote 4 LOW-1)
        String keyChegada = "reg-cheg-" + UUID.randomUUID();
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oeId + "/chegada")
                        .header("Authorization", bearer(tokMotA))
                        .header("Idempotency-Key", keyChegada)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("clientEventId", keyChegada))))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oeId + "/chegada")
                        .header("Authorization", bearer(tokMotB))
                        .header("Idempotency-Key", keyChegada)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("clientEventId", keyChegada))))
                .andExpect(status().isForbidden());

        Long oeItemId = jdbc.queryForObject(
                "SELECT id_logistica_ordem_entrega_item FROM logistica_ordem_entrega_item WHERE ordem_entrega_id = ?",
                Long.class, oeId);
        String keyPod = "reg-pod-" + UUID.randomUUID();
        Map<String, Object> podPayload = Map.of(
                "recebedorNome", "Cliente M3",
                "clientEventId", keyPod,
                "itens", List.of(Map.of(
                        "ordemEntregaItemId", oeItemId,
                        "quantidadeEntregue", new BigDecimal("2.0000"),
                        "quantidadeNaoEntregue", BigDecimal.ZERO)));
        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oeId + "/pod")
                        .header("Authorization", bearer(tokMotA))
                        .header("Idempotency-Key", keyPod)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(podPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusOrdemAtual").value("ENTREGUE"));

        mvc.perform(post("/api/v1/logistica/transporte/ordens/" + oeId + "/pod")
                        .header("Authorization", bearer(tokMotB))
                        .header("Idempotency-Key", keyPod)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(podPayload)))
                .andExpect(status().isForbidden());

        // MEDIUM-3: Ocorrencia em ordem ENTREGUE rejeita REAGENDAR, NOVA_SEPARACAO e CANCELAR_ORDEM (409)
        for (String enc : List.of("REAGENDAR", "NOVA_SEPARACAO", "CANCELAR_ORDEM")) {
            mvc.perform(post("/api/v1/logistica/ocorrencias")
                            .header("Authorization", bearer(tokGer))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "ordemEntregaId", oeId,
                                    "tipoCodigo", "OUTROS",
                                    "descricao", "Tentativa indevida " + enc,
                                    "encaminhamento", enc))))
                    .andExpect(status().isConflict());
        }

        // Ocorrencia RESOLVIDA_NO_LOCAL e aceita, mas tratar para CANCELAR_ORDEM tambem rejeita 409
        MvcResult ocRes = mvc.perform(post("/api/v1/logistica/ocorrencias")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "ordemEntregaId", oeId,
                                "tipoCodigo", "OUTROS",
                                "descricao", "Observacao pos-entrega",
                                "encaminhamento", "RESOLVIDA_NO_LOCAL"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RESOLVIDA"))
                .andReturn();
        long ocId = json.readTree(ocRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(post("/api/v1/logistica/ocorrencias/" + ocId + "/tratar")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "novoStatus", "CANCELADA",
                                "encaminhamento", "CANCELAR_ORDEM",
                                "resolucaoObservacao", "Tentativa de cancelar ordem entregue"))))
                .andExpect(status().isConflict());

        // LOW-2: Unica ocorrencia existente esta RESOLVIDA -> contadores.comOcorrencia deve ser 0 (sem fallback para total)
        mvc.perform(get("/api/v1/logistica/dashboard")
                        .param("dataInicio", LocalDate.now().minusDays(1).toString())
                        .param("dataFim", LocalDate.now().plusDays(1).toString())
                        .header("Authorization", bearer(tokGer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contadores.comOcorrencia").value(0));
    }

    private long criarCargaEDespachar(
            String tokGer, String tokDesp, long veicId, long motId, List<Long> ordemIds) throws Exception {
        MvcResult cargaRes = mvc.perform(post("/api/v1/logistica/cargas")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "dataProgramada", LocalDate.now().toString(),
                                "veiculoId", veicId,
                                "motoristaId", motId,
                                "ordemEntregaIds", ordemIds))))
                .andExpect(status().isCreated())
                .andReturn();
        long cargaId = json.readTree(cargaRes.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/carregamento/finalizar")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("confirmarPendentes", true))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/logistica/cargas/" + cargaId + "/autorizar-saida")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("observacao", "Saida teste"))))
                .andExpect(status().isOk());
        return cargaId;
    }

    private long criarMotoristaComUsuario(String token, String nome, String cpf, Long usuarioId) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/motoristas")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nome", nome,
                                "cpf", cpf,
                                "cnh", "CNH" + cpf,
                                "categoriaCnh", "D",
                                "validadeCnh", LocalDate.now().plusYears(2).toString(),
                                "telefone", "61999990001",
                                "usuarioId", usuarioId))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("id").asLong();
    }

    // --- Helpers ---

    private long criarOrdemParaTeste(
            TenantFixture fx, String tokGer, String tokDesp, Long prodId,
            BigDecimal qtd, BigDecimal frete, LocalDate dataProg) throws Exception {
        return criarOrdemParaTeste(fx, tokGer, tokDesp, prodId, qtd, frete, dataProg, false);
    }

    private long criarOrdemParaTeste(
            TenantFixture fx, String tokGer, String tokDesp, Long prodId,
            BigDecimal qtd, BigDecimal frete, LocalDate dataProg, boolean liquidarCaixa) throws Exception {
        MvcResult vendaRes = mvc.perform(post("/api/v1/vendas")
                        .header("Authorization", bearer(tokGer))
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
        JsonNode vendaNode = json.readTree(vendaRes.getResponse().getContentAsString());
        long vendaId = vendaNode.get("idVenda").asLong();
        if (liquidarCaixa) {
            abrirCaixaELiquidarVenda(fx, tokGer, vendaId, new BigDecimal(vendaNode.get("valorTotal").asText()));
        }

        MvcResult agRes = mvc.perform(post("/api/v1/logistica/agendamentos")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "vendaId", vendaId,
                                "modalidade", "ENTREGA_DOMICILIO",
                                "dataAgendada", dataProg.toString(),
                                "itens", List.of(Map.of(
                                        "produtoId", prodId,
                                        "quantidade", qtd,
                                        "modalidade", "ENTREGA_DOMICILIO"))))))
                .andExpect(status().isCreated())
                .andReturn();
        long agId = json.readTree(agRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult oeRes = mvc.perform(post("/api/v1/logistica/ordens-entrega")
                        .header("Authorization", bearer(tokDesp))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "agendamentoId", agId,
                                "dataProgramada", dataProg.toString(),
                                "quantidadeVolumes", 1))))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(oeRes.getResponse().getContentAsString()).get("id").asLong();
    }

    private void abrirCaixaELiquidarVenda(TenantFixture fx, String tokGer, long vendaId, BigDecimal valorTotal) throws Exception {
        Integer sessoesAbertas = jdbc.queryForObject(
                "SELECT COUNT(*) FROM caixa_sessao WHERE empresa_id = ? AND filial_id = ? AND status = 'ABERTO'",
                Integer.class, fx.empresa.getIdEmpresa(), fx.filial.getIdFilial());
        if (sessoesAbertas == null || sessoesAbertas == 0) {
            mvc.perform(post("/api/caixa/operacao/abrir")
                            .header("Authorization", bearer(tokGer))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"observacao\":\"Op Teste L5\"}"))
                    .andExpect(status().isCreated());
            mvc.perform(post("/api/caixa/abrir")
                            .header("Authorization", bearer(tokGer))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "valor", new BigDecimal("100.00"),
                                    "operadorLogin", fx.gerente.getLogin(),
                                    "observacao", "Sessao Teste L5"))))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/caixa/vendas/" + vendaId + "/receber")
                        .header("Authorization", bearer(tokGer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "pagamentos", List.of(Map.of(
                                        "formaPagamentoId", fx.formaDinheiro.getIdFormaPagamento(),
                                        "valor", valorTotal,
                                        "numeroParcelas", 1))))))
                .andExpect(status().isOk());
    }

    private long criarVeiculo(String token, String placa, BigDecimal capPeso, BigDecimal capVol, int paletes) throws Exception {
        MvcResult res = mvc.perform(post("/api/v1/logistica/veiculos")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "placa", placa,
                                "modelo", "Caminhao L5",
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

    private Produto criarProduto(
            TenantFixture fx, String desc, BigDecimal estoque, BigDecimal pesoKg, BigDecimal volM3, String barras) {
        Produto p = new Produto();
        p.setDescricao(desc);
        p.setCodigoInterno("L5-" + System.nanoTime());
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
        emp.setCnpj(String.format("95%012d", seq));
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
        Usuario motorista = criarUsuario("mot_" + tag, "Motorista " + tag, ensurePerfil("MOTORISTA"), emp.getIdEmpresa(), fil.getIdFilial());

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
        cli.setCpfCnpj(String.format("52345678%03d", seq % 1000));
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

        return new TenantFixture(tag, emp, fil, gerente, despachante, motorista, cat, forn, cli, fp);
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

    private record TenantFixture(
            String tag,
            Empresa empresa,
            Filial filial,
            Usuario gerente,
            Usuario despachante,
            Usuario motorista,
            Categoria categoria,
            Fornecedor fornecedor,
            Cliente cliente,
            FormaPagamento formaDinheiro) {
    }
}
