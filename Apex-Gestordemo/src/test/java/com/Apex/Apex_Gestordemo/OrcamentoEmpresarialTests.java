package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.AuditLog;
import Model.BalancoPatrimonialGerencial;
import Model.CentroCusto;
import Model.ClassificacaoCusto;
import Model.Cliente;
import Model.ContaPagar;
import Model.Despesa;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.FinancialAuditEvent;
import Model.GrupoDreGerencial;
import Model.NaturezaContaGerencial;
import Model.OrcamentoAprovacao;
import Model.Perfil;
import Model.PlanoContasGerencial;
import Model.PoliticaSegregacaoAprovacao;
import Model.TipoCentroCusto;
import Model.TipoContaGerencial;
import Model.TipoDespesa;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.AuditLogRepository;
import Repository.BalancoPatrimonialGerencialRepository;
import Repository.CentroCustoRepository;
import Repository.ClienteRepository;
import Repository.ContaPagarRepository;
import Repository.DespesaRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FinancialAuditEventRepository;
import Repository.OrcamentoAprovacaoRepository;
import Repository.OrcamentoEmpresarialRepository;
import Repository.PerfilRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.PoliticaSegregacaoAprovacaoRepository;
import Repository.TipoDespesaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.FilialAccessGuardService;
import Service.JwtTokenService;
import Service.PlanoContasService;
import Service.SegregacaoFuncoesService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:apex_onda2_budget_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "apex.license.enforcement.enabled=false",
        "apex.license.grace-period-hours=72",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class OrcamentoEmpresarialTests {

    private static final AtomicLong SEQ = new AtomicLong(61000L);

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private FilialRepository filialRepository;
    @Autowired private EmpresaPlanoLicencaRepository planoLicencaRepository;
    @Autowired private PoliticaSegregacaoAprovacaoRepository politicaSodRepository;
    @Autowired private PerfilRepository perfilRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PlanoContasService planoContasService;
    @Autowired private PlanoContasGerencialRepository planoContasRepository;
    @Autowired private CentroCustoRepository centroCustoRepository;
    @Autowired private TipoDespesaRepository tipoDespesaRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private VendaRepository vendaRepository;
    @Autowired private DespesaRepository despesaRepository;
    @Autowired private ContaPagarRepository contaPagarRepository;
    @Autowired private BalancoPatrimonialGerencialRepository balancoRepository;
    @Autowired private OrcamentoEmpresarialRepository orcamentoRepository;
    @Autowired private OrcamentoAprovacaoRepository orcamentoAprovacaoRepository;
    @Autowired private FilialAccessGuardService filialAccessGuardService;
    @Autowired private FinancialAuditEventRepository financialAuditEventRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cicloCompletoCriacaoEdicaoSubmissaoBloqueioSodAlcadaAprovacaoImutabilidadeENovaVersao() throws Exception {
        TenantContext t = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Usuario uFin = criarUsuario(t.empresaId, t.filialId, "fin_b1_" + t.empresaId, "FINANCEIRO");
        Usuario uGer = criarUsuario(t.empresaId, t.filialId, "ger_b1_" + t.empresaId, "GERENTE");
        Usuario uDono = criarUsuario(t.empresaId, t.filialId, "dono_b1_" + t.empresaId, "DONO");

        // Configura alcada maxima do gerente em R$ 1.000,00
        PoliticaSegregacaoAprovacao pol = new PoliticaSegregacaoAprovacao();
        pol.setEmpresaId(t.empresaId);
        pol.setFilialId(t.filialId);
        pol.setDominioOperacao(SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        pol.setExigirAprovadorDistinto(true);
        pol.setPermitirExcecaoUnipessoal(false);
        pol.setExigirJustificativa(true);
        pol.setAlcadaGerenteMaximo(new BigDecimal("1000.00"));
        politicaSodRepository.save(pol);

        String finTok = token(uFin, "ROLE_FINANCEIRO");
        String gerTok = token(uGer, "ROLE_GERENTE");
        String donoTok = token(uDono, "ROLE_DONO");

        PlanoContasGerencial contaSintetica1 = conta(t.empresaId, t.filialId, "1");
        PlanoContasGerencial contaReceita101 = conta(t.empresaId, t.filialId, "1.01");
        PlanoContasGerencial contaPessoal701 = conta(t.empresaId, t.filialId, "7.01");

        YearMonth ymAtual = YearMonth.now();
        String compAtual = ymAtual.toString();

        // 1. Tentativa de lancar em conta sintetica deve falhar (prevencao de dupla contagem)
        String payloadSintetico = json.writeValueAsString(Map.of(
                "codigo", "ORC-SINT-" + t.empresaId,
                "nome", "Teste Sintetico",
                "periodicidade", "MENSAL",
                "anoReferencia", ymAtual.getYear(),
                "periodoReferencia", ymAtual.getMonthValue(),
                "itens", List.of(Map.of(
                        "planoContaId", contaSintetica1.getIdPlanoConta(),
                        "competenciaAnoMes", compAtual,
                        "valorOrcado", new BigDecimal("5000.00")))));
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadSintetico))
                .andExpect(status().isBadRequest());

        // 2. Criacao valida com Idempotency-Key
        String idemKey = "idem-create-" + t.empresaId;
        String payloadValido = json.writeValueAsString(Map.of(
                "codigo", "ORC-MENSAL-" + t.empresaId,
                "nome", "Orcamento Mensal Corrente",
                "periodicidade", "MENSAL",
                "anoReferencia", ymAtual.getYear(),
                "periodoReferencia", ymAtual.getMonthValue(),
                "escopoMultifilial", false,
                "itens", List.of(
                        Map.of("planoContaId", contaReceita101.getIdPlanoConta(), "competenciaAnoMes", compAtual,
                                "valorOrcado", new BigDecimal("10000.00")),
                        Map.of("planoContaId", contaPessoal701.getIdPlanoConta(), "competenciaAnoMes", compAtual,
                                "valorOrcado", new BigDecimal("2500.00")))));

        MvcResult createRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadValido))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.versaoSelecionada.totalReceitasOrcadas").value(10000.0))
                .andExpect(jsonPath("$.versaoSelecionada.totalDespesasOrcadas").value(2500.0))
                .andExpect(jsonPath("$.versaoSelecionada.resultadoLiquidoOrcado").value(7500.0))
                .andReturn();

        JsonNode created = json.readTree(createRes.getResponse().getContentAsString());
        long orcamentoId = created.get("orcamento").get("idOrcamento").asLong();
        long v1Id = created.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long v1Version = created.get("versaoSelecionada").get("version").asLong();

        // Reenvio com mesma Idempotency-Key e mesmo payload nao duplica
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadValido))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orcamento.idOrcamento").value(orcamentoId));

        // Reenvio com mesma Idempotency-Key e payload distinto -> 409 Conflict
        String payloadOutro = json.writeValueAsString(Map.of(
                "codigo", "ORC-OUTRO-" + t.empresaId,
                "nome", "Outro Orcamento",
                "periodicidade", "MENSAL",
                "anoReferencia", ymAtual.getYear(),
                "periodoReferencia", ymAtual.getMonthValue()));
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadOutro))
                .andExpect(status().isConflict());

        // 3. Concorrencia otimista com version desatualizada no PUT /itens -> 409 Conflict
        String updateStale = json.writeValueAsString(Map.of(
                "version", 999L,
                "itens", List.of(Map.of(
                        "planoContaId", contaReceita101.getIdPlanoConta(),
                        "competenciaAnoMes", compAtual,
                        "valorOrcado", new BigDecimal("11000.00")))));
        mvc.perform(put("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/itens")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateStale))
                .andExpect(status().isConflict());

        // Atualizacao valida dos itens em RASCUNHO
        String updateValido = json.writeValueAsString(Map.of(
                "version", v1Version,
                "itens", List.of(
                        Map.of("planoContaId", contaReceita101.getIdPlanoConta(), "competenciaAnoMes", compAtual,
                                "valorOrcado", new BigDecimal("12000.00")),
                        Map.of("planoContaId", contaPessoal701.getIdPlanoConta(), "competenciaAnoMes", compAtual,
                                "valorOrcado", new BigDecimal("3500.00")))));
        MvcResult updRes = mvc.perform(put("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/itens")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateValido))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.resultadoLiquidoOrcado").value(8500.0))
                .andReturn();
        v1Version = json.readTree(updRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // 4. Submissao pelo FINANCEIRO -> RASCUNHO -> SUBMETIDO
        MvcResult subRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/transicao")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", "sub-v1-" + t.empresaId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "SUBMETIDO",
                                "version", v1Version,
                                "parecer", "Submetendo baseline ajustado para diretoria."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("SUBMETIDO"))
                .andExpect(jsonPath("$.versaoSelecionada.submetidoPorUsuarioId").value(uFin.getIdUsuario()))
                .andReturn();
        v1Version = json.readTree(subRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // FINANCEIRO nao pode aprovar (403)
        mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/transicao")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", v1Version,
                                "parecer", "Tentativa de aprovacao pelo proprio autor financeiro."))))
                .andExpect(status().isForbidden());

        // GERENTE excede alcada (3500 > 1000) -> 403 SOD_VIOLATION
        mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/transicao")
                        .header("Authorization", gerTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", v1Version,
                                "parecer", "Tentativa de aprovacao gerencial acima da alcada."))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOD_VIOLATION"));

        // DONO distinto aprova dentro da governanca -> APROVADO + snapshotHash SHA-256
        MvcResult aprRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/transicao")
                        .header("Authorization", donoTok)
                        .header("Idempotency-Key", "apr-v1-" + t.empresaId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", v1Version,
                                "parecer", "Baseline aprovado pelo proprietario dentro das metas anuais."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("APROVADO"))
                .andExpect(jsonPath("$.versaoSelecionada.aprovadoPorUsuarioId").value(uDono.getIdUsuario()))
                .andReturn();

        JsonNode approvedNode = json.readTree(aprRes.getResponse().getContentAsString());
        String v1Hash = approvedNode.get("versaoSelecionada").get("snapshotHash").asText();
        long v1ApprovedVersion = approvedNode.get("versaoSelecionada").get("version").asLong();
        assertThat(v1Hash).hasSize(64).matches("^[0-9a-f]{64}$");
        assertThat(approvedNode.get("orcamento").get("versaoVigenteId").asLong()).isEqualTo(v1Id);

        // Idempotencia na aprovacao com mesma chave nao falha
        mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/transicao")
                        .header("Authorization", donoTok)
                        .header("Idempotency-Key", "apr-v1-" + t.empresaId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", v1ApprovedVersion,
                                "parecer", "Reenvio idempotente"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.snapshotHash").value(v1Hash));

        // 5. Imutabilidade da versao aprovada -> 409 Conflict em edicao ou reabertura direta
        mvc.perform(put("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/itens")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", v1ApprovedVersion,
                                "itens", List.of(Map.of("planoContaId", contaReceita101.getIdPlanoConta(),
                                        "competenciaAnoMes", compAtual, "valorOrcado", new BigDecimal("99999.00")))))))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v1Id + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "REABERTO",
                                "version", v1ApprovedVersion,
                                "parecer", "Tentativa de reabrir versao ja aprovada."))))
                .andExpect(status().isConflict());

        // 6. Bloqueio de autoaprovação quando DONO também submete havendo >1 aprovadores ativos
        MvcResult novaVRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/nova-versao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "versaoOrigemId", v1Id,
                                "rotuloVersao", "v2 - Revisao Diretoria",
                                "justificativaRevisao", "Ajuste teto pessoal apos contratacao"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versaoSelecionada.numeroVersao").value(2))
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.orcamento.versaoVigenteId").value(v1Id))
                .andReturn();

        JsonNode v2Node = json.readTree(novaVRes.getResponse().getContentAsString());
        long v2Id = v2Node.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long v2Version = v2Node.get("versaoSelecionada").get("version").asLong();

        // Edita v2 para R$ 4.000 em despesas (sem tocar na v1)
        MvcResult v2EdRes = mvc.perform(put("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v2Id + "/itens")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", v2Version,
                                "itens", List.of(
                                        Map.of("planoContaId", contaReceita101.getIdPlanoConta(),
                                                "competenciaAnoMes", compAtual, "valorOrcado", new BigDecimal("15000.00")),
                                        Map.of("planoContaId", contaPessoal701.getIdPlanoConta(),
                                                "competenciaAnoMes", compAtual, "valorOrcado", new BigDecimal("4000.00")))))))
                .andExpect(status().isOk())
                .andReturn();
        v2Version = json.readTree(v2EdRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // DONO submete v2 -> v1 ainda segue vigente enquanto v2 aguarda aprovacao!
        MvcResult v2SubRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v2Id + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "SUBMETIDO",
                                "version", v2Version,
                                "parecer", "Submetendo revisao v2."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueioSodMesmoUsuario").value(true))
                .andReturn();
        v2Version = json.readTree(v2SubRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // Mesmo DONO tentando autoaprovar -> 403 SOD_VIOLATION!
        mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v2Id + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", v2Version,
                                "parecer", "Autoaprovacao bloqueada por SoD."))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOD_VIOLATION"));

        // Segundo aprovador (outro DONO ou SYSADMIN) aprova v2 -> v1 vai para ARQUIVADO e v2 vira vigente!
        Usuario uDono2 = criarUsuario(t.empresaId, t.filialId, "sys_b1_" + t.empresaId, "SYSADMIN");
        mvc.perform(post("/api/financeiro/orcamentos/" + orcamentoId + "/versoes/" + v2Id + "/transicao")
                        .header("Authorization", token(uDono2, "ROLE_SYSADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", v2Version,
                                "parecer", "Aprovacao independente da revisao v2."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("APROVADO"))
                .andExpect(jsonPath("$.orcamento.versaoVigenteId").value(v2Id))
                .andExpect(jsonPath("$.versoes[1].status").value("ARQUIVADO"))
                .andExpect(jsonPath("$.versoes[1].snapshotHash").value(v1Hash));

        List<OrcamentoAprovacao> historico = orcamentoAprovacaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByCriadoEmDescIdOrcamentoAprovacaoDesc(orcamentoId, t.empresaId);
        assertThat(historico).hasSizeGreaterThanOrEqualTo(4);
    }

    @Test
    void rejeicaoReaberturaAutorizadaExcecaoUnipessoalAuditadaEPeriodosEncerrados() throws Exception {
        // Empresa unipessoal com 1 unico usuario aprovador ativo + excecao unipessoal habilitada
        TenantContext t = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Usuario uDonoUnico = criarUsuario(t.empresaId, t.filialId, "dono_uni_" + t.empresaId, "DONO");

        PoliticaSegregacaoAprovacao pol = new PoliticaSegregacaoAprovacao();
        pol.setEmpresaId(t.empresaId);
        pol.setFilialId(t.filialId);
        pol.setDominioOperacao(SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        pol.setExigirAprovadorDistinto(true);
        pol.setPermitirExcecaoUnipessoal(true);
        pol.setExigirJustificativa(true);
        politicaSodRepository.save(pol);

        String donoTok = token(uDonoUnico, "ROLE_DONO");
        PlanoContasGerencial conta101 = conta(t.empresaId, t.filialId, "1.01");
        PlanoContasGerencial conta701 = conta(t.empresaId, t.filialId, "7.01");

        YearMonth ymPassado = YearMonth.now().minusMonths(1);
        YearMonth ymAtual = YearMonth.now();

        // 1. Bloqueio de criacao em periodo historico integralmente encerrado (mes passado)
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-PASSADO-" + t.empresaId,
                                "nome", "Tentativa Retroativa",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymPassado.getYear(),
                                "periodoReferencia", ymPassado.getMonthValue()))))
                .andExpect(status().isConflict());

        // 2. Cria orcamento ANUAL corrente com item no mes anterior + mes atual
        String anualPayload = json.writeValueAsString(Map.of(
                "codigo", "ORC-ANUAL-" + t.empresaId,
                "nome", "Orcamento Anual Fluxo Unipessoal",
                "periodicidade", "ANUAL",
                "anoReferencia", ymAtual.getYear(),
                "itens", List.of(
                        Map.of("planoContaId", conta101.getIdPlanoConta(),
                                "competenciaAnoMes", ymAtual.toString(), "valorOrcado", new BigDecimal("20000.00")),
                        Map.of("planoContaId", conta701.getIdPlanoConta(),
                                "competenciaAnoMes", ymAtual.toString(), "valorOrcado", new BigDecimal("5000.00")))));

        MvcResult createRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(anualPayload))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode created = json.readTree(createRes.getResponse().getContentAsString());
        long orcId = created.get("orcamento").get("idOrcamento").asLong();
        long vId = created.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long version = created.get("versaoSelecionada").get("version").asLong();

        // Submete -> Rejeita (exigindo parecer >= 10 chars) -> Reabre
        MvcResult subRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + vId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "SUBMETIDO",
                                "version", version,
                                "parecer", "Submissao inicial para validacao."))))
                .andExpect(status().isOk())
                .andReturn();
        version = json.readTree(subRes.getResponse().getContentAsString()).get("versaoSelecionada").get("version").asLong();

        // Rejeicao com parecer curto -> 400
        mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + vId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "REJEITADO",
                                "version", version,
                                "parecer", "Curto"))))
                .andExpect(status().isBadRequest());

        MvcResult rejRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + vId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "REJEITADO",
                                "version", version,
                                "parecer", "Devolvido para revisar premissas de pessoal."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("REJEITADO"))
                .andReturn();
        version = json.readTree(rejRes.getResponse().getContentAsString()).get("versaoSelecionada").get("version").asLong();

        MvcResult reabRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + vId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "REABERTO",
                                "version", version,
                                "parecer", "Reaberto apos parecer de revisao."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andReturn();
        version = json.readTree(reabRes.getResponse().getContentAsString()).get("versaoSelecionada").get("version").asLong();

        // Nova submissao e aprovacao por EXCECAO UNIPESSOAL formalmente configurada e auditada
        MvcResult sub2Res = mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + vId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "SUBMETIDO",
                                "version", version,
                                "parecer", "Reenvio corrigido pela diretoria."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bloqueioSodMesmoUsuario").value(false))
                .andExpect(jsonPath("$.podeAprovar").value(true))
                .andReturn();
        version = json.readTree(sub2Res.getResponse().getContentAsString()).get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + vId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO",
                                "version", version,
                                "parecer", "Aprovacao unipessoal formal com registro integral de auditoria."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("APROVADO"))
                .andExpect(jsonPath("$.historicoAprovacoes[0].autoaprovacaoUnipessoal").value(true));

        List<AuditLog> logs = auditLogRepository.findAll();
        assertThat(logs.stream().anyMatch(l -> "APROVACAO_SOD_UNIPESSOAL".equals(l.getAcao())
                && t.empresaId.equals(l.getEmpresaId()))).isTrue();

        // 3. Fecha contabilmente a competencia atual via Balanco confirmado e verifica trava de alteracao
        BalancoPatrimonialGerencial balanco = new BalancoPatrimonialGerencial();
        balanco.setEmpresaId(t.empresaId);
        balanco.setFilialId(t.filialId);
        balanco.setCompetenciaAnoMes(ymAtual.toString());
        balanco.setDataReferencia(ymAtual.atEndOfMonth());
        balanco.setConfirmadoGestor(true);
        balancoRepository.save(balanco);

        // Quando todas as competencias do orcamento (ou um orcamento MENSAL de ymAtual confirmado) estao fechadas,
        // tentar alterar ou criar nova versao bloqueia com 409
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-CONF-" + t.empresaId,
                                "nome", "Tentativa em Mes Contabilmente Fechado",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymAtual.getYear(),
                                "periodoReferencia", ymAtual.getMonthValue()))))
                .andExpect(status().isConflict());
    }

    @Test
    void comparativoDreCompetenciaComprometimentoDesviosNaturezaCentroCustoFilialEBaseHistorica() throws Exception {
        TenantContext t = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Usuario uDono = criarUsuario(t.empresaId, t.filialId, "dono_c_" + t.empresaId, "DONO");
        String tok = token(uDono, "ROLE_DONO");

        // Segunda filial na mesma empresa para testar orcamento multi-filial
        Filial filial2 = criarFilial(t.empresaId, "F2-" + t.empresaId, "Filial Sul");
        planoContasService.inicializarPadrao(t.empresaId, filial2.getIdFilial(), null);

        CentroCusto ccComercial = criarCentroCusto(t.empresaId, t.filialId, "CC-COM", "Comercial");
        CentroCusto ccAdmin = criarCentroCusto(t.empresaId, t.filialId, "CC-ADM", "Administrativo");

        PlanoContasGerencial conta101 = conta(t.empresaId, t.filialId, "1.01");
        PlanoContasGerencial conta701 = conta(t.empresaId, t.filialId, "7.01");
        PlanoContasGerencial conta101F2 = conta(t.empresaId, filial2.getIdFilial(), "1.01");

        YearMonth ymAtual = YearMonth.now();
        LocalDate hoje = LocalDate.now();
        LocalDate ultimoDiaMes = ymAtual.atEndOfMonth();

        // Semear fatos reais em regime de competencia no mes corrente:
        // Receita Bruta 1.01 realizada: R$ 8.000,00 (abaixo dos 10.000 orcados -> DESFAVORAVEL!)
        Cliente cliente = criarCliente(t.empresaId, t.filialId);
        criarVendaFinalizada(t.empresaId, t.filialId, uDono, cliente, new BigDecimal("8000.00"),
                conta101.getIdPlanoConta(), ccComercial.getIdCentroCusto(), ymAtual.atDay(1));

        // Despesa Pessoal 7.01 realizada: R$ 1.800,00 (abaixo dos 3.000 orcados -> ECONOMIA / FAVORAVEL!)
        TipoDespesa td = criarTipoDespesa(t.empresaId, t.filialId);
        criarDespesa(t.empresaId, t.filialId, td, new BigDecimal("1800.00"),
                ymAtual.atDay(2), ymAtual.atDay(2), conta701.getIdPlanoConta(), ccAdmin.getIdCentroCusto());

        // Lancamento SEM classificacao -> deve ser explicitamente sinalizado nos indicadores/alertas!
        criarDespesa(t.empresaId, t.filialId, td, new BigDecimal("250.00"),
                ymAtual.atDay(3), null, null, null);

        // Titulo em aberto dentro do horizonte para compor Comprometimento em Aberto (tambem entra na DRE por competencia -> 1800 + 400 = 2200)
        criarContaPagarAberta(t.empresaId, t.filialId, new BigDecimal("400.00"),
                ultimoDiaMes, conta701.getIdPlanoConta(), ccAdmin.getIdCentroCusto());

        // Cria orcamento MENSAL multi-filial
        String payload = json.writeValueAsString(Map.of(
                "codigo", "ORC-COMP-" + t.empresaId,
                "nome", "Orcamento Comparativo DRE",
                "periodicidade", "MENSAL",
                "anoReferencia", ymAtual.getYear(),
                "periodoReferencia", ymAtual.getMonthValue(),
                "escopoMultifilial", true,
                "itens", List.of(
                        Map.of("planoContaId", conta101.getIdPlanoConta(),
                                "centroCustoId", ccComercial.getIdCentroCusto(),
                                "filialAlocacaoId", t.filialId,
                                "competenciaAnoMes", ymAtual.toString(),
                                "valorOrcado", new BigDecimal("10000.00")),
                        Map.of("planoContaId", conta701.getIdPlanoConta(),
                                "centroCustoId", ccAdmin.getIdCentroCusto(),
                                "filialAlocacaoId", t.filialId,
                                "competenciaAnoMes", ymAtual.toString(),
                                "valorOrcado", new BigDecimal("3000.00")),
                        Map.of("planoContaId", conta101F2.getIdPlanoConta(),
                                "filialAlocacaoId", filial2.getIdFilial(),
                                "competenciaAnoMes", ymAtual.toString(),
                                "valorOrcado", new BigDecimal("2000.00")))));

        MvcResult orcRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        long orcId = json.readTree(orcRes.getResponse().getContentAsString())
                .get("orcamento").get("idOrcamento").asLong();
        long versaoId = json.readTree(orcRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long versaoVersion = json.readTree(orcRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // Comparativo filtrado pela Filial 1 (Receita orcada=10000 vs real=8000 -> DESFAVORAVEL; Despesa orcada=3000 vs real=2050 (1800+250 sem classe) -> FAVORAVEL!)
        MvcResult compRes = mvc.perform(get("/api/financeiro/orcamentos/" + orcId + "/comparativo")
                        .param("filialFiltroId", String.valueOf(t.filialId))
                        .param("consolidarFiliais", "false")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.receitaLiquidaOrcada").value(10000.0))
                .andExpect(jsonPath("$.indicadores.receitaLiquidaRealizada").value(8000.0))
                .andExpect(jsonPath("$.indicadores.classificacaoDesvioReceita").value("DESFAVORAVEL"))
                .andExpect(jsonPath("$.indicadores.despesaOrcada").value(3000.0))
                .andExpect(jsonPath("$.indicadores.classificacaoDesvioDespesa").value("FAVORAVEL"))
                .andExpect(jsonPath("$.indicadores.valorComprometidoEmAberto").value(400.0))
                .andExpect(jsonPath("$.indicadores.valorComprometidoTotal").value(2450.0))
                .andExpect(jsonPath("$.indicadores.lancamentosSemClassificacao").value(1))
                .andExpect(jsonPath("$.indicadores.valorSemClassificacao").value(250.0))
                .andReturn();

        JsonNode compJson = json.readTree(compRes.getResponse().getContentAsString());
        assertThat(compJson.get("porCentroCusto")).isNotEmpty();
        assertThat(compJson.get("alertasClassificacao").toString()).contains("sem classificacao");
        // Nao ha dupla contagem de titulo em aberto da mesma competencia em serieMensal, porCentroCusto ou porFilial
        assertThat(compJson.get("serieMensal").get(0).get("despesaComprometida").decimalValue())
                .isEqualByComparingTo("2450.00");
        assertThat(compJson.get("porFilial").get(0).get("valorComprometidoTotal").decimalValue())
                .isEqualByComparingTo("2450.00");
        BigDecimal ccAdminCompTotal = null;
        for (JsonNode ccNode : compJson.get("porCentroCusto")) {
            if (ccAdmin.getIdCentroCusto().equals(ccNode.get("referenciaId").asLong())) {
                ccAdminCompTotal = ccNode.get("valorComprometidoTotal").decimalValue();
            }
        }
        assertThat(ccAdminCompTotal).isEqualByComparingTo("2200.00");

        // Verifica que na arvore hierarquica a conta sintetica "1" nao soma dobrado com "1.01"
        JsonNode linha1 = findLinhaByCodigo(compJson.get("linhasHierarquicas"), "1");
        assertThat(linha1).isNotNull();
        assertThat(linha1.get("sintetica").asBoolean()).isTrue();
        assertThat(linha1.get("valorOrcado").decimalValue()).isEqualByComparingTo("10000.00");

        // Comparativo consolidado multi-filial soma Filial 1 (10.000) + Filial 2 (2.000) = 12.000 na receita
        mvc.perform(get("/api/financeiro/orcamentos/" + orcId + "/comparativo")
                        .param("consolidarFiliais", "true")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.receitaBrutaOrcada").value(12000.0))
                .andExpect(jsonPath("$.porFilial.length()").value(2));

        // Comparativo filtrado por Centro de Custo Administrativo -> R$ 3.000 orcados vs R$ 2.200 realizados (1800 Despesa + 400 ContaPagar)
        mvc.perform(get("/api/financeiro/orcamentos/" + orcId + "/comparativo")
                        .param("filialFiltroId", String.valueOf(t.filialId))
                        .param("consolidarFiliais", "false")
                        .param("centroCustoFiltroId", String.valueOf(ccAdmin.getIdCentroCusto()))
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.despesaOrcada").value(3000.0))
                .andExpect(jsonPath("$.indicadores.despesaRealizada").value(2200.0));

        // Dashboard executivo retorna KPIs + ranking de desvios
        mvc.perform(get("/api/financeiro/orcamentos/dashboard")
                        .param("orcamentoId", String.valueOf(orcId))
                        .param("consolidarFiliais", "true")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.semOrcamentoNoFiltro").value(false))
                .andExpect(jsonPath("$.evolucaoMensal.length()").value(1));

        // Gera base historica aplicando +10% sobre a DRE do mesmo ano (usando anoHistoricoReferencia = ymAtual.getYear())
        mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + versaoId + "/gerar-base-historica")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", versaoVersion,
                                "anoHistoricoReferencia", ymAtual.getYear(),
                                "percentualAjuste", new BigDecimal("10.00"),
                                "substituirItensExistentes", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.totalReceitasOrcadas").value(8800.0))
                .andExpect(jsonPath("$.versaoSelecionada.totalDespesasOrcadas").value(2420.0));
    }

    @Test
    void rbacLicencaIsolamentoMultiTenantEExportacaoSeguraAuditada() throws Exception {
        TenantContext tA = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        TenantContext tEssential = setupTenant(true, "ESSENTIAL", "BASIC_PRICING,FINANCIAL_CORE");
        TenantContext tB = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");

        Usuario donoA = criarUsuario(tA.empresaId, tA.filialId, "dono_a_" + tA.empresaId, "DONO");
        Usuario vendA = criarUsuario(tA.empresaId, tA.filialId, "vend_a_" + tA.empresaId, "VENDEDOR");
        Usuario advA = criarUsuario(tA.empresaId, tA.filialId, "adv_a_" + tA.empresaId, "ADVOGADO");
        Usuario audA = criarUsuario(tA.empresaId, tA.filialId, "aud_a_" + tA.empresaId, "AUDITOR");
        Usuario contA = criarUsuario(tA.empresaId, tA.filialId, "cont_a_" + tA.empresaId, "CONTADOR");
        Usuario admMasterA = criarUsuario(tA.empresaId, tA.filialId, "admm_a_" + tA.empresaId, "ADMIN_MASTER");
        Usuario donoEss = criarUsuario(tEssential.empresaId, tEssential.filialId, "dono_e_" + tEssential.empresaId, "DONO");
        Usuario donoB = criarUsuario(tB.empresaId, tB.filialId, "dono_b_" + tB.empresaId, "DONO");

        // Bloqueio por ausencia de licenca ADVANCED_FINANCE
        mvc.perform(get("/api/financeiro/orcamentos")
                        .header("Authorization", token(donoEss, "ROLE_DONO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FEATURE_NOT_LICENSED"));

        // Conta personalizada com prefixo '=' para validar prevencao de CSV Formula Injection
        PlanoContasGerencial contaSintetica6 = conta(tA.empresaId, tA.filialId, "6");
        PlanoContasGerencial contaFormula = new PlanoContasGerencial();
        contaFormula.setEmpresaId(tA.empresaId);
        contaFormula.setFilialId(tA.filialId);
        contaFormula.setContaPaiId(contaSintetica6.getIdPlanoConta());
        contaFormula.setCodigo("6.99");
        contaFormula.setNome("=CMD|FormulaTeste");
        contaFormula.setTipoConta(TipoContaGerencial.DESPESA);
        contaFormula.setNatureza(NaturezaContaGerencial.DEBITO);
        contaFormula.setClassificacaoCusto(ClassificacaoCusto.FIXO);
        contaFormula.setGrupoDre(GrupoDreGerencial.DESPESA_OPERACIONAL);
        contaFormula.setAceitaLancamento(true);
        contaFormula = planoContasRepository.save(contaFormula);

        YearMonth ym = YearMonth.now();
        String donoATok = token(donoA, "ROLE_DONO");
        MvcResult cr = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoATok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-RBAC-" + tA.empresaId,
                                "nome", "Orcamento Seguranca",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ym.getYear(),
                                "periodoReferencia", ym.getMonthValue(),
                                "itens", List.of(Map.of(
                                        "planoContaId", contaFormula.getIdPlanoConta(),
                                        "competenciaAnoMes", ym.toString(),
                                        "valorOrcado", new BigDecimal("500.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcAId = json.readTree(cr.getResponse().getContentAsString())
                .get("orcamento").get("idOrcamento").asLong();

        // Matriz negativa RBAC
        mvc.perform(get("/api/financeiro/orcamentos").header("Authorization", token(vendA, "ROLE_VENDEDOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/orcamentos").header("Authorization", token(advA, "ROLE_ADVOGADO")))
                .andExpect(status().isForbidden());

        // AUDITOR e ADMIN_MASTER leem (200), mas nao criam nem exportam (403)
        mvc.perform(get("/api/financeiro/orcamentos/" + orcAId).header("Authorization", token(audA, "ROLE_AUDITOR")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/financeiro/orcamentos/" + orcAId + "/exportar")
                        .header("Authorization", token(audA, "ROLE_AUDITOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/orcamentos/" + orcAId).header("Authorization", token(admMasterA, "ROLE_ADMIN_MASTER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/financeiro/orcamentos/" + orcAId + "/exportar")
                        .header("Authorization", token(admMasterA, "ROLE_ADMIN_MASTER")))
                .andExpect(status().isForbidden());

        // CONTADOR exporta CSV (200) com neutralizacao anti formula injection, mas nao cria (403)
        String contTok = token(contA, "ROLE_CONTADOR");
        mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", contTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-NEG-" + tA.empresaId,
                                "nome", "Tentativa Contador",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ym.getYear(),
                                "periodoReferencia", ym.getMonthValue()))))
                .andExpect(status().isForbidden());

        MvcResult expRes = mvc.perform(get("/api/financeiro/orcamentos/" + orcAId + "/exportar")
                        .param("formato", "CSV")
                        .header("Authorization", contTok))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(expRes.getResponse().getContentAsString()).contains("'=CMD|FormulaTeste");

        // Exportacao JSON reutiliza ObjectMapper Spring e registra trilha; formato invalido retorna 400
        MvcResult expJsonRes = mvc.perform(get("/api/financeiro/orcamentos/" + orcAId + "/exportar")
                        .param("formato", "JSON")
                        .header("Authorization", contTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoOrcamento").value("ORC-RBAC-" + tA.empresaId))
                .andReturn();
        assertThat(expJsonRes.getResponse().getContentType()).contains("application/json");

        mvc.perform(get("/api/financeiro/orcamentos/" + orcAId + "/exportar")
                        .param("formato", "PDF")
                        .header("Authorization", contTok))
                .andExpect(status().isBadRequest());

        // Isolamento multiempresa: Empresa B nao acessa orcamento da Empresa A
        String donoBTok = token(donoB, "ROLE_DONO");
        mvc.perform(get("/api/financeiro/orcamentos")
                        .header("Authorization", donoBTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/financeiro/orcamentos/" + orcAId)
                        .header("Authorization", donoBTok))
                .andExpect(status().isNotFound());

        // Auditoria registrada
        List<FinancialAuditEvent> finEvents = financialAuditEventRepository.findAll();
        assertThat(finEvents.stream().anyMatch(e -> "EXPORTACAO_ORCAMENTO_CSV".equals(e.getTipoEvento())
                && tA.empresaId.equals(e.getEmpresaId()))).isTrue();
        assertThat(finEvents.stream().anyMatch(e -> "EXPORTACAO_ORCAMENTO_JSON".equals(e.getTipoEvento())
                && tA.empresaId.equals(e.getEmpresaId()))).isTrue();
    }

    @Test
    void regressaoHardeningIdempotenciaFilialSoDCompetenciaVaziaEInvestimento() throws Exception {
        TenantContext t = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Filial filial2 = criarFilial(t.empresaId, "F2-REG-" + t.empresaId, "Filial Regressao");
        planoContasService.inicializarPadrao(t.empresaId, filial2.getIdFilial(), null);

        Usuario donoF1 = criarUsuario(t.empresaId, t.filialId, "dono_reg1_" + t.empresaId, "DONO");
        Usuario finF1 = criarUsuario(t.empresaId, t.filialId, "fin_reg1_" + t.empresaId, "FINANCEIRO");
        Usuario gerF1 = criarUsuario(t.empresaId, t.filialId, "ger_reg1_" + t.empresaId, "GERENTE");
        filialAccessGuardService.concederAcessoFilial(gerF1.getIdUsuario(), t.empresaId, filial2.getIdFilial());
        Usuario donoF2 = criarUsuario(t.empresaId, filial2.getIdFilial(), "dono_reg2_" + t.empresaId, "DONO");

        String donoF1Tok = token(donoF1, "ROLE_DONO");
        String finF1Tok = token(finF1, "ROLE_FINANCEIRO");
        String gerF1Tok = token(gerF1, "ROLE_GERENTE");
        String donoF2Tok = token(donoF2, "ROLE_DONO");

        // Configura politica SoD restritiva apenas na Filial 2 (alcada gerente R$ 500,00)
        PoliticaSegregacaoAprovacao polF2 = new PoliticaSegregacaoAprovacao();
        polF2.setEmpresaId(t.empresaId);
        polF2.setFilialId(filial2.getIdFilial());
        polF2.setDominioOperacao(SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        polF2.setExigirAprovadorDistinto(true);
        polF2.setPermitirExcecaoUnipessoal(false);
        polF2.setExigirJustificativa(true);
        polF2.setAlcadaGerenteMaximo(new BigDecimal("500.00"));
        polF2.setAtualizadoPor("TESTE");
        politicaSodRepository.save(polF2);

        // 1. Orcamento exclusivo da Filial 2 nao pode ser acessado nem listado por token da Filial 1
        YearMonth ymAtual = YearMonth.now();
        PlanoContasGerencial conta701F2 = conta(t.empresaId, filial2.getIdFilial(), "7.01");
        MvcResult orcUnicoF2Res = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoF2Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-F2-UNICO-" + t.empresaId,
                                "nome", "Orcamento Exclusivo F2",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymAtual.getYear(),
                                "periodoReferencia", ymAtual.getMonthValue(),
                                "escopoMultifilial", false,
                                "itens", List.of(Map.of(
                                        "planoContaId", conta701F2.getIdPlanoConta(),
                                        "competenciaAnoMes", ymAtual.toString(),
                                        "valorOrcado", new BigDecimal("1200.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcUnicoF2Id = json.readTree(orcUnicoF2Res.getResponse().getContentAsString())
                .get("orcamento").get("idOrcamento").asLong();

        mvc.perform(get("/api/financeiro/orcamentos/" + orcUnicoF2Id)
                        .header("Authorization", donoF1Tok))
                .andExpect(status().isForbidden());

        MvcResult listF1ComFiltroF2 = mvc.perform(get("/api/financeiro/orcamentos")
                        .param("filialFiltroId", String.valueOf(filial2.getIdFilial()))
                        .header("Authorization", donoF1Tok))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json.readTree(listF1ComFiltroF2.getResponse().getContentAsString())).isEmpty();

        // 2. Orcamento multi-filial criado pela Filial 2 usa a politica SoD/alcada da Filial 2 mesmo quando aprovado por gerente na Filial 1
        MvcResult orcMultiF2Res = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoF2Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-F2-MULTI-" + t.empresaId,
                                "nome", "Orcamento Multi Propriedade F2",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymAtual.getYear(),
                                "periodoReferencia", ymAtual.getMonthValue(),
                                "escopoMultifilial", true,
                                "itens", List.of(Map.of(
                                        "planoContaId", conta701F2.getIdPlanoConta(),
                                        "filialAlocacaoId", filial2.getIdFilial(),
                                        "competenciaAnoMes", ymAtual.toString(),
                                        "valorOrcado", new BigDecimal("1200.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcMultiF2Id = json.readTree(orcMultiF2Res.getResponse().getContentAsString())
                .get("orcamento").get("idOrcamento").asLong();
        long verMultiId = json.readTree(orcMultiF2Res.getResponse().getContentAsString())
                .get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long verMultiVersion = json.readTree(orcMultiF2Res.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        String idemSub1 = "sub-ciclo1-" + t.empresaId;
        MvcResult sub1Res = mvc.perform(post("/api/financeiro/orcamentos/" + orcMultiF2Id + "/versoes/" + verMultiId + "/transicao")
                        .header("Authorization", donoF2Tok)
                        .header("Idempotency-Key", idemSub1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verMultiVersion,
                                "acao", "SUBMETIDO",
                                "parecer", "Submissao ciclo 1."))))
                .andExpect(status().isOk())
                .andReturn();
        verMultiVersion = json.readTree(sub1Res.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // RBAC antes da idempotencia: FINANCEIRO (sem BUDGET_APPROVE) tentando APROVADO com mesma Idempotency-Key -> 403 (nunca 200 ou 409)
        mvc.perform(post("/api/financeiro/orcamentos/" + orcMultiF2Id + "/versoes/" + verMultiId + "/transicao")
                        .header("Authorization", finF1Tok)
                        .header("Idempotency-Key", idemSub1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verMultiVersion,
                                "acao", "APROVADO",
                                "parecer", "Tentativa sem permissao com chave existente."))))
                .andExpect(status().isForbidden());

        // Gerente da Filial 1 esbarra na alcada de R$ 500 configurada na Filial 2 (1200 > 500 -> SOD_VIOLATION)
        mvc.perform(post("/api/financeiro/orcamentos/" + orcMultiF2Id + "/versoes/" + verMultiId + "/transicao")
                        .header("Authorization", gerF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verMultiVersion,
                                "acao", "APROVADO",
                                "parecer", "Gerente da Filial 1 tentando aprovar acima da alcada F2."))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SOD_VIOLATION"));

        // Rejeicao e Reabertura -> reutilizar idemSub1 na nova submissao NAO pode retornar 200 mantendo RASCUNHO (409)
        MvcResult rejRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcMultiF2Id + "/versoes/" + verMultiId + "/transicao")
                        .header("Authorization", donoF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verMultiVersion,
                                "acao", "REJEITADO",
                                "parecer", "Rejeitando ciclo 1 para testar reabertura e chave idempotente."))))
                .andExpect(status().isOk())
                .andReturn();
        verMultiVersion = json.readTree(rejRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        MvcResult reabRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcMultiF2Id + "/versoes/" + verMultiId + "/transicao")
                        .header("Authorization", donoF2Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verMultiVersion,
                                "acao", "REABERTO",
                                "parecer", "Reabrindo versao para ciclo 2."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andReturn();
        verMultiVersion = json.readTree(reabRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/financeiro/orcamentos/" + orcMultiF2Id + "/versoes/" + verMultiId + "/transicao")
                        .header("Authorization", donoF2Tok)
                        .header("Idempotency-Key", idemSub1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verMultiVersion,
                                "acao", "SUBMETIDO",
                                "parecer", "Submissao ciclo 1."))))
                .andExpect(status().isConflict());

        // 2b. Gerente delegado na Filial 2 consegue aprovar (200 OK) orcamento multi-filial dentro da alcada (R$ 400 <= R$ 500)
        MvcResult orcMultiDelegOkRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoF2Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-F2-DELEG-OK-" + t.empresaId,
                                "nome", "Orcamento Multi Delegado Na Alcada",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymAtual.getYear(),
                                "periodoReferencia", ymAtual.getMonthValue(),
                                "escopoMultifilial", true,
                                "itens", List.of(Map.of(
                                        "planoContaId", conta701F2.getIdPlanoConta(),
                                        "filialAlocacaoId", filial2.getIdFilial(),
                                        "competenciaAnoMes", ymAtual.toString(),
                                        "valorOrcado", new BigDecimal("400.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode orcDelegJson = json.readTree(orcMultiDelegOkRes.getResponse().getContentAsString());
        long orcDelegId = orcDelegJson.get("orcamento").get("idOrcamento").asLong();
        long verDelegId = orcDelegJson.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long verDelegVersion = orcDelegJson.get("versaoSelecionada").get("version").asLong();

        MvcResult subDelegRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcDelegId + "/versoes/" + verDelegId + "/transicao")
                        .header("Authorization", donoF2Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verDelegVersion,
                                "acao", "SUBMETIDO",
                                "parecer", "Submissao para aprovacao dentro da alcada delegada."))))
                .andExpect(status().isOk())
                .andReturn();
        long verDelegSubVersion = json.readTree(subDelegRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/financeiro/orcamentos/" + orcDelegId + "/versoes/" + verDelegId + "/transicao")
                        .header("Authorization", gerF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verDelegSubVersion,
                                "acao", "APROVADO",
                                "parecer", "Aprovacao delegada dentro da alcada da Filial 2."))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("APROVADO"));

        // 3. Versao inicialmente vazia NAO permite gravar item em competencia fechada + ajuste < -95% -> 400
        int proximoAno = ymAtual.getYear() + 1;
        BalancoPatrimonialGerencial balancoJan = new BalancoPatrimonialGerencial();
        balancoJan.setEmpresaId(t.empresaId);
        balancoJan.setFilialId(t.filialId);
        balancoJan.setCompetenciaAnoMes(proximoAno + "-01");
        balancoJan.setDataReferencia(LocalDate.of(proximoAno, 1, 31));
        balancoJan.setConfirmadoGestor(true);
        balancoRepository.save(balancoJan);

        MvcResult vazioRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-VAZIO-TRAVA-" + t.empresaId,
                                "nome", "Orcamento Vazio com Mes Fechado",
                                "periodicidade", "ANUAL",
                                "anoReferencia", proximoAno,
                                "escopoMultifilial", false))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcVazioId = json.readTree(vazioRes.getResponse().getContentAsString())
                .get("orcamento").get("idOrcamento").asLong();
        long verVazioId = json.readTree(vazioRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long verVazioVer = json.readTree(vazioRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        PlanoContasGerencial conta101F1 = conta(t.empresaId, t.filialId, "1.01");
        mvc.perform(put("/api/financeiro/orcamentos/" + orcVazioId + "/versoes/" + verVazioId + "/itens")
                        .header("Authorization", donoF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verVazioVer,
                                "itens", List.of(Map.of(
                                        "planoContaId", conta101F1.getIdPlanoConta(),
                                        "competenciaAnoMes", proximoAno + "-01",
                                        "valorOrcado", new BigDecimal("5000.00")))))))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/financeiro/orcamentos/" + orcVazioId + "/versoes/" + verVazioId + "/gerar-base-historica")
                        .header("Authorization", donoF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verVazioVer,
                                "anoHistoricoReferencia", ymAtual.getYear(),
                                "percentualAjuste", new BigDecimal("-100.00"),
                                "substituirItensExistentes", true))))
                .andExpect(status().isBadRequest());

        // 4. CAPEX (INVESTIMENTO) nao abate lucro orcado em indicadores/porFilial/serieMensal e CC misto preserva receita
        PlanoContasGerencial conta701F1 = conta(t.empresaId, t.filialId, "7.01");
        PlanoContasGerencial contaInvest = new PlanoContasGerencial();
        contaInvest.setEmpresaId(t.empresaId);
        contaInvest.setFilialId(t.filialId);
        contaInvest.setCodigo("9.99");
        contaInvest.setNome("CAPEX Equipamentos");
        contaInvest.setTipoConta(TipoContaGerencial.INVESTIMENTO);
        contaInvest.setNatureza(NaturezaContaGerencial.DEBITO);
        contaInvest.setClassificacaoCusto(ClassificacaoCusto.NAO_APLICAVEL);
        contaInvest.setGrupoDre(GrupoDreGerencial.NAO_APLICAVEL_DRE);
        contaInvest.setAceitaLancamento(true);
        contaInvest = planoContasRepository.save(contaInvest);

        CentroCusto ccMisto = criarCentroCusto(t.empresaId, t.filialId, "CC-MISTO", "Unidade Negocio Mista");
        MvcResult capexRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", donoF1Tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-CAPEX-MISTO-" + t.empresaId,
                                "nome", "Orcamento CAPEX e Centro Resultado",
                                "periodicidade", "MENSAL",
                                "anoReferencia", proximoAno,
                                "periodoReferencia", 2,
                                "escopoMultifilial", false,
                                "itens", List.of(
                                        Map.of("planoContaId", conta101F1.getIdPlanoConta(),
                                                "centroCustoId", ccMisto.getIdCentroCusto(),
                                                "competenciaAnoMes", proximoAno + "-02",
                                                "valorOrcado", new BigDecimal("10000.00")),
                                        Map.of("planoContaId", conta701F1.getIdPlanoConta(),
                                                "centroCustoId", ccMisto.getIdCentroCusto(),
                                                "competenciaAnoMes", proximoAno + "-02",
                                                "valorOrcado", new BigDecimal("3000.00")),
                                        Map.of("planoContaId", contaInvest.getIdPlanoConta(),
                                                "competenciaAnoMes", proximoAno + "-02",
                                                "valorOrcado", new BigDecimal("4000.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcCapexId = json.readTree(capexRes.getResponse().getContentAsString())
                .get("orcamento").get("idOrcamento").asLong();

        // Titulo aberto classificado como INVESTIMENTO (CAPEX) NAO pode vazar para comprometido de despesas nem abater lucro projetado
        criarContaPagarAberta(t.empresaId, t.filialId, new BigDecimal("5000.00"),
                LocalDate.of(proximoAno, 2, 20), contaInvest.getIdPlanoConta(), null);

        // Envia consolidarFiliais=true em orcamento de filial unica -> motor mantem consolidadoEmpresa=false
        MvcResult compCapex = mvc.perform(get("/api/financeiro/orcamentos/" + orcCapexId + "/comparativo")
                        .param("consolidarFiliais", "true")
                        .header("Authorization", donoF1Tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consolidadoEmpresa").value(false))
                .andExpect(jsonPath("$.indicadores.lucroOrcado").value(7000.0))
                .andExpect(jsonPath("$.indicadores.investimentoOrcado").value(4000.0))
                .andExpect(jsonPath("$.indicadores.valorComprometidoEmAberto").value(0.0))
                .andExpect(jsonPath("$.indicadores.valorComprometidoTotal").value(0.0))
                .andExpect(jsonPath("$.indicadores.despesaProjetadaEncerramento").value(3000.0))
                .andExpect(jsonPath("$.indicadores.lucroProjetadoEncerramento").value(7000.0))
                .andExpect(jsonPath("$.porFilial[0].valorOrcado").value(7000.0))
                .andExpect(jsonPath("$.serieMensal[0].lucroOrcado").value(7000.0))
                .andExpect(jsonPath("$.serieMensal[0].despesaOrcada").value(3000.0))
                .andReturn();
        JsonNode ccMistoNode = json.readTree(compCapex.getResponse().getContentAsString()).get("porCentroCusto").get(0);
        assertThat(ccMistoNode.get("tipoInterpretacao").asText()).isEqualTo("RESULTADO_LIQUIDO");
        assertThat(ccMistoNode.get("valorOrcado").decimalValue()).isEqualByComparingTo("7000.00");
    }

    @Test
    void regressaoRodada2OutrasDespesasMultiFilialCentroCustoEBaseHistorica() throws Exception {
        TenantContext t = setupTenant(true, "PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Filial filial2 = criarFilial(t.empresaId, "F2-MKT-" + t.empresaId, "Filial Secundaria");
        planoContasService.inicializarPadrao(t.empresaId, filial2.getIdFilial(), null);

        Usuario donoF1 = criarUsuario(t.empresaId, t.filialId, "dono_r2_" + t.empresaId, "DONO");
        String tok = token(donoF1, "ROLE_DONO");
        Cliente cli = criarCliente(t.empresaId, t.filialId);
        TipoDespesa td = criarTipoDespesa(t.empresaId, t.filialId);

        CentroCusto ccF1 = criarCentroCusto(t.empresaId, t.filialId, "CC-F1-R2", "Operacoes F1");
        CentroCusto ccF2 = criarCentroCusto(t.empresaId, filial2.getIdFilial(), "CC-F2-R2", "Operacoes F2");

        PlanoContasGerencial c101F1 = conta(t.empresaId, t.filialId, "1.01");
        PlanoContasGerencial c701F1 = conta(t.empresaId, t.filialId, "7.01");
        PlanoContasGerencial c1002F1 = conta(t.empresaId, t.filialId, "10.02");
        PlanoContasGerencial c101F2 = conta(t.empresaId, filial2.getIdFilial(), "1.01");
        PlanoContasGerencial c701F2 = conta(t.empresaId, filial2.getIdFilial(), "7.01");

        YearMonth ymAtual = YearMonth.now();
        // F1: Venda 2000 + Despesa 7.01 (300) + Outras Despesas 10.02 (500) -> Despesa Realizada total F1 = 800 (sem dupla contagem!)
        criarVendaFinalizada(t.empresaId, t.filialId, donoF1, cli, new BigDecimal("2000.00"),
                c101F1.getIdPlanoConta(), ccF1.getIdCentroCusto(), ymAtual.atDay(1));
        criarDespesa(t.empresaId, t.filialId, td, new BigDecimal("300.00"),
                ymAtual.atDay(1), ymAtual.atDay(1), c701F1.getIdPlanoConta(), ccF1.getIdCentroCusto());
        criarDespesa(t.empresaId, t.filialId, td, new BigDecimal("500.00"),
                ymAtual.atDay(1), ymAtual.atDay(1), c1002F1.getIdPlanoConta(), ccF1.getIdCentroCusto());

        // F2: Venda 1500 + ContaPagar aberta 200 em 7.01 vinculada ao ccF2
        criarVendaFinalizada(t.empresaId, filial2.getIdFilial(), donoF1, cli, new BigDecimal("1500.00"),
                c101F2.getIdPlanoConta(), ccF2.getIdCentroCusto(), ymAtual.atDay(2));
        criarContaPagarAberta(t.empresaId, filial2.getIdFilial(), new BigDecimal("200.00"),
                ymAtual.atEndOfMonth(), c701F2.getIdPlanoConta(), ccF2.getIdCentroCusto());

        // BLOCKER-1: verifica 10.02 sem dupla contagem no escopo F1
        MvcResult orcF1Res = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-1002-" + t.empresaId,
                                "nome", "Orcamento Teste 10.02",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymAtual.getYear(),
                                "periodoReferencia", ymAtual.getMonthValue(),
                                "escopoMultifilial", false,
                                "itens", List.of(
                                        Map.of("planoContaId", c101F1.getIdPlanoConta(),
                                                "centroCustoId", ccF1.getIdCentroCusto(),
                                                "competenciaAnoMes", ymAtual.toString(),
                                                "valorOrcado", new BigDecimal("2500.00")),
                                        Map.of("planoContaId", c701F1.getIdPlanoConta(),
                                                "centroCustoId", ccF1.getIdCentroCusto(),
                                                "competenciaAnoMes", ymAtual.toString(),
                                                "valorOrcado", new BigDecimal("400.00")),
                                        Map.of("planoContaId", c1002F1.getIdPlanoConta(),
                                                "centroCustoId", ccF1.getIdCentroCusto(),
                                                "competenciaAnoMes", ymAtual.toString(),
                                                "valorOrcado", new BigDecimal("600.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcF1Id = json.readTree(orcF1Res.getResponse().getContentAsString()).get("orcamento").get("idOrcamento").asLong();

        mvc.perform(get("/api/financeiro/orcamentos/" + orcF1Id + "/comparativo")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.despesaRealizada").value(800.0))
                .andExpect(jsonPath("$.indicadores.lucroRealizado").value(1200.0))
                .andExpect(jsonPath("$.indicadores.valorComprometidoTotal").value(800.0))
                .andExpect(jsonPath("$.serieMensal[0].despesaRealizada").value(800.0))
                .andExpect(jsonPath("$.porFilial[0].valorComprometidoTotal").value(800.0));

        // BLOCKER-2 e BLOCKER-3: Orcamento Multi-Filial (F1 + F2) com Centro de Custo de F2 e filtro secundario F2
        MvcResult orcMultiRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-MULTI-R2-" + t.empresaId,
                                "nome", "Orcamento Multi Filial Completo",
                                "periodicidade", "MENSAL",
                                "anoReferencia", ymAtual.getYear(),
                                "periodoReferencia", ymAtual.getMonthValue(),
                                "escopoMultifilial", true,
                                "itens", List.of(
                                        Map.of("planoContaId", c101F1.getIdPlanoConta(),
                                                "centroCustoId", ccF1.getIdCentroCusto(),
                                                "filialAlocacaoId", t.filialId,
                                                "competenciaAnoMes", ymAtual.toString(),
                                                "valorOrcado", new BigDecimal("3000.00")),
                                        Map.of("planoContaId", c101F2.getIdPlanoConta(),
                                                "centroCustoId", ccF2.getIdCentroCusto(),
                                                "filialAlocacaoId", filial2.getIdFilial(),
                                                "competenciaAnoMes", ymAtual.toString(),
                                                "valorOrcado", new BigDecimal("2000.00")),
                                        Map.of("planoContaId", c701F2.getIdPlanoConta(),
                                                "centroCustoId", ccF2.getIdCentroCusto(),
                                                "filialAlocacaoId", filial2.getIdFilial(),
                                                "competenciaAnoMes", ymAtual.toString(),
                                                "valorOrcado", new BigDecimal("1000.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcMultiId = json.readTree(orcMultiRes.getResponse().getContentAsString()).get("orcamento").get("idOrcamento").asLong();

        // Sem filtro -> calcularResumoPorCentroCusto consulta ccF2 (da F2) via token da F1 sem 404
        mvc.perform(get("/api/financeiro/orcamentos/" + orcMultiId + "/comparativo")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porCentroCusto.length()").value(2));

        // Consolidado com filtro centroCustoFiltroId = ccF2 -> NO 404
        mvc.perform(get("/api/financeiro/orcamentos/" + orcMultiId + "/comparativo")
                        .param("consolidarFiliais", "true")
                        .param("centroCustoFiltroId", String.valueOf(ccF2.getIdCentroCusto()))
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.receitaLiquidaRealizada").value(1500.0))
                .andExpect(jsonPath("$.indicadores.despesaRealizada").value(200.0));

        // Consolidado com filtro centroCustoFiltroId = ccF1 -> calcularResumoPorFilial itera F2 sem 404
        mvc.perform(get("/api/financeiro/orcamentos/" + orcMultiId + "/comparativo")
                        .param("consolidarFiliais", "true")
                        .param("centroCustoFiltroId", String.valueOf(ccF1.getIdCentroCusto()))
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.receitaLiquidaRealizada").value(2000.0));

        // Filtro por filial secundaria F2 (consolidarFiliais=false) preenche linhasHierarquicas, comprometido e porGrupoDre
        MvcResult compF2 = mvc.perform(get("/api/financeiro/orcamentos/" + orcMultiId + "/comparativo")
                        .param("filialFiltroId", String.valueOf(filial2.getIdFilial()))
                        .param("consolidarFiliais", "false")
                        .header("Authorization", tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indicadores.receitaLiquidaOrcada").value(2000.0))
                .andExpect(jsonPath("$.porGrupoDre").isNotEmpty())
                .andReturn();
        JsonNode compF2Json = json.readTree(compF2.getResponse().getContentAsString());
        JsonNode linha101F2 = findLinhaByCodigo(compF2Json.get("linhasHierarquicas"), "1.01");
        JsonNode linha701F2 = findLinhaByCodigo(compF2Json.get("linhasHierarquicas"), "7.01");
        assertThat(linha101F2.get("valorOrcado").decimalValue()).isEqualByComparingTo("2000.00");
        assertThat(linha101F2.get("valorRealizado").decimalValue()).isEqualByComparingTo("1500.00");
        assertThat(linha701F2.get("valorOrcado").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(linha701F2.get("valorComprometidoEmAberto").decimalValue()).isEqualByComparingTo("200.00");

        // BLOCKER-3b: Deduplicacao por codigo em gerarBaseHistorica(substituir=false) quando item manual para F2 usou ID da F1
        int proximoAno = ymAtual.getYear() + 1;
        String mesAlvo = proximoAno + "-" + String.format("%02d", ymAtual.getMonthValue());
        MvcResult dedupRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-DEDUP-" + t.empresaId,
                                "nome", "Orcamento Dedup Codigo F2",
                                "periodicidade", "MENSAL",
                                "anoReferencia", proximoAno,
                                "periodoReferencia", ymAtual.getMonthValue(),
                                "escopoMultifilial", true,
                                "itens", List.of(Map.of(
                                        "planoContaId", c101F1.getIdPlanoConta(),
                                        "filialAlocacaoId", filial2.getIdFilial(),
                                        "competenciaAnoMes", mesAlvo,
                                        "valorOrcado", new BigDecimal("5000.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcDedupId = json.readTree(dedupRes.getResponse().getContentAsString()).get("orcamento").get("idOrcamento").asLong();
        long verDedupId = json.readTree(dedupRes.getResponse().getContentAsString()).get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long verDedupVer = json.readTree(dedupRes.getResponse().getContentAsString()).get("versaoSelecionada").get("version").asLong();

        MvcResult posBaseRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcDedupId + "/versoes/" + verDedupId + "/gerar-base-historica")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verDedupVer,
                                "anoHistoricoReferencia", ymAtual.getYear(),
                                "percentualAjuste", BigDecimal.ZERO,
                                "substituirItensExistentes", false))))
                .andExpect(status().isOk())
                .andReturn();
        long count101OnF2 = 0;
        for (JsonNode it : json.readTree(posBaseRes.getResponse().getContentAsString()).get("itens")) {
            if ("1.01".equals(it.get("planoContaCodigo").asText())
                    && it.hasNonNull("filialAlocacaoId")
                    && filial2.getIdFilial().equals(it.get("filialAlocacaoId").asLong())) {
                count101OnF2++;
            }
        }
        assertThat(count101OnF2).isEqualTo(1);

        // MINOR-1: gerarBaseHistorica com substituir=true preserva competencia fechada sem falhar 409
        BalancoPatrimonialGerencial balJan = new BalancoPatrimonialGerencial();
        balJan.setEmpresaId(t.empresaId);
        balJan.setFilialId(t.filialId);
        balJan.setCompetenciaAnoMes(proximoAno + "-01");
        balJan.setDataReferencia(LocalDate.of(proximoAno, 1, 31));
        balJan.setConfirmadoGestor(true);
        balancoRepository.save(balJan);

        MvcResult anualPreserva = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-PRESERVA-" + t.empresaId,
                                "nome", "Orcamento Preserva Mes Fechado",
                                "periodicidade", "ANUAL",
                                "anoReferencia", proximoAno,
                                "escopoMultifilial", false,
                                "itens", List.of(Map.of(
                                        "planoContaId", c101F1.getIdPlanoConta(),
                                        "competenciaAnoMes", proximoAno + "-02",
                                        "valorOrcado", new BigDecimal("1000.00")))))))
                .andExpect(status().isCreated())
                .andReturn();
        long orcPresId = json.readTree(anualPreserva.getResponse().getContentAsString()).get("orcamento").get("idOrcamento").asLong();
        long verPresId = json.readTree(anualPreserva.getResponse().getContentAsString()).get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long verPresVer = json.readTree(anualPreserva.getResponse().getContentAsString()).get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/financeiro/orcamentos/" + orcPresId + "/versoes/" + verPresId + "/gerar-base-historica")
                        .header("Authorization", tok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", verPresVer,
                                "anoHistoricoReferencia", ymAtual.getYear(),
                                "percentualAjuste", BigDecimal.ZERO,
                                "substituirItensExistentes", true))))
                .andExpect(status().isOk());
    }

    private JsonNode findLinhaByCodigo(JsonNode linhas, String codigo) {
        for (JsonNode n : linhas) {
            if (codigo.equals(n.get("codigo").asText())) {
                return n;
            }
            if (n.has("filhas") && n.get("filhas").isArray()) {
                JsonNode f = findLinhaByCodigo(n.get("filhas"), codigo);
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    private record TenantContext(Long empresaId, Long filialId) {
    }

    private TenantContext setupTenant(boolean seedPlanContas, String tier, String featuresCsv) {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa Orcamento " + seq);
        emp.setNomeFantasia("Apex Orc " + seq);
        emp.setCnpj(String.format("91%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = criarFilial(emp.getIdEmpresa(), "MAT-" + seq, "Matriz " + seq);

        EmpresaPlanoLicenca lic = new EmpresaPlanoLicenca();
        lic.setEmpresaId(emp.getIdEmpresa());
        lic.setTenantCode("ten-" + emp.getIdEmpresa());
        lic.setTenantName(emp.getNomeFantasia());
        lic.setSubscriptionTier(tier);
        lic.setFeaturesHabilitadas(featuresCsv);
        lic.setStatus("ATIVO");
        lic.setValidoAte(LocalDateTime.now().plusDays(30));
        lic.setUltimaValidacaoEm(LocalDateTime.now());
        lic.setGracePeriodHoras(72);
        lic.setContingenciaAte(LocalDateTime.now().plusDays(33));
        lic.setAtualizadoPor("TESTE");
        planoLicencaRepository.save(lic);

        if (seedPlanContas) {
            planoContasService.inicializarPadrao(emp.getIdEmpresa(), fil.getIdFilial(), null);
        }
        return new TenantContext(emp.getIdEmpresa(), fil.getIdFilial());
    }

    private Filial criarFilial(Long empresaId, String codigo, String nome) {
        Empresa ref = empresaRepository.findById(empresaId).orElseThrow();
        Filial f = new Filial();
        f.setEmpresa(ref);
        f.setCodigo(codigo);
        f.setNome(nome);
        f.setStatus(1);
        return filialRepository.save(f);
    }

    private CentroCusto criarCentroCusto(Long empresaId, Long filialId, String codigo, String nome) {
        return centroCustoRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)
                .orElseGet(() -> {
                    CentroCusto cc = new CentroCusto();
                    cc.setEmpresaId(empresaId);
                    cc.setFilialId(filialId);
                    cc.setCodigo(codigo);
                    cc.setNome(nome);
                    cc.setTipoOperacional(TipoCentroCusto.ADMINISTRATIVO);
                    cc.setAtivo(true);
                    return centroCustoRepository.save(cc);
                });
    }

    private PlanoContasGerencial conta(Long empresaId, Long filialId, String codigo) {
        return planoContasRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId).orElseThrow();
    }

    private Perfil garantirPerfil(String nome) {
        return perfilRepository.findByNome(nome).orElseGet(() -> {
            Perfil p = new Perfil();
            p.setNome(nome);
            p.setStatus(1);
            return perfilRepository.save(p);
        });
    }

    private Usuario criarUsuario(Long empresaId, Long filialId, String login, String perfilNome) {
        Perfil p = garantirPerfil(perfilNome);
        Usuario u = new Usuario();
        u.setNome(login);
        u.setLogin(login);
        u.setSenha("$2a$10$hashplaceholderparatestesunitarios000000000000000");
        u.setDataNascimento(LocalDate.of(1990, 1, 1));
        u.setStatus(1);
        u.setEmpresaId(empresaId);
        u.setFilialId(filialId);
        u.setPerfil(p);
        return usuarioRepository.save(u);
    }

    private Cliente criarCliente(Long empresaId, Long filialId) {
        long seq = SEQ.incrementAndGet();
        Cliente c = new Cliente();
        c.setNomeRazao("Cliente Orc " + seq);
        c.setTelefone("1130001111");
        c.setTipoDocumento(1);
        c.setCpfCnpj(String.format("%011d", seq));
        c.setStatus(1);
        c.setEmpresaId(empresaId);
        c.setFilialId(filialId);
        c.setDataCadastro(LocalDateTime.now());
        return clienteRepository.save(c);
    }

    private TipoDespesa criarTipoDespesa(Long empresaId, Long filialId) {
        TipoDespesa td = new TipoDespesa();
        td.setNome("Despesa Geral " + SEQ.incrementAndGet());
        td.setStatus(1);
        td.setEmpresaId(empresaId);
        td.setFilialId(filialId);
        return tipoDespesaRepository.save(td);
    }

    private void criarVendaFinalizada(
            Long empresaId,
            Long filialId,
            Usuario usuario,
            Cliente cliente,
            BigDecimal total,
            Long planoContaId,
            Long centroCustoId,
            LocalDate competencia) {
        Venda v = new Venda();
        v.setEmpresaId(empresaId);
        v.setFilialId(filialId);
        v.setUsuario(usuario);
        v.setCliente(cliente);
        v.setStatus(1);
        v.setStatusOperacional(VendaStatus.PAGA);
        v.setNumeroVenda("V-" + SEQ.incrementAndGet());
        v.setValorTotal(total);
        v.setDesconto(BigDecimal.ZERO);
        v.setDataVenda(competencia.atTime(10, 0));
        v.setDataCompetencia(competencia);
        v.setDataEmissao(competencia);
        v.setPlanoContaId(planoContaId);
        v.setCentroCustoId(centroCustoId);
        vendaRepository.save(v);
    }

    private void criarDespesa(
            Long empresaId,
            Long filialId,
            TipoDespesa td,
            BigDecimal valor,
            LocalDate competencia,
            LocalDate pagamento,
            Long planoContaId,
            Long centroCustoId) {
        Despesa d = new Despesa();
        d.setEmpresaId(empresaId);
        d.setFilialId(filialId);
        d.setTipoDespesa(td);
        d.setDescricao("Despesa Teste " + SEQ.incrementAndGet());
        d.setValor(valor);
        d.setStatus(1);
        d.setDataCompetencia(competencia);
        d.setDataEmissao(competencia);
        d.setDataVencimento(competencia);
        d.setDataPagamento(pagamento);
        d.setPlanoContaId(planoContaId);
        d.setCentroCustoId(centroCustoId);
        despesaRepository.save(d);
    }

    private void criarContaPagarAberta(
            Long empresaId,
            Long filialId,
            BigDecimal valor,
            LocalDate vencimento,
            Long planoContaId,
            Long centroCustoId) {
        ContaPagar cp = new ContaPagar();
        cp.setEmpresaId(empresaId);
        cp.setFilialId(filialId);
        cp.setDescricao("Compromisso Futuro " + SEQ.incrementAndGet());
        cp.setValor(valor);
        cp.setValorPago(BigDecimal.ZERO);
        cp.setSaldo(valor);
        cp.setVencimento(vencimento);
        cp.setDataCompetencia(vencimento);
        cp.setDataEmissao(LocalDate.now());
        cp.setStatus(FinanceiroStatus.ABERTO);
        cp.setCriadoEm(LocalDateTime.now());
        cp.setPlanoContaId(planoContaId);
        cp.setCentroCustoId(centroCustoId);
        contaPagarRepository.save(cp);
    }

    private String token(Usuario u, String role) {
        return "Bearer " + jwtTokenService.issueAccessToken(
                u.getIdUsuario(), u.getNome(), u.getLogin(), List.of(role),
                u.getEmpresaId(), u.getFilialId(), Duration.ofMinutes(15));
    }
}
