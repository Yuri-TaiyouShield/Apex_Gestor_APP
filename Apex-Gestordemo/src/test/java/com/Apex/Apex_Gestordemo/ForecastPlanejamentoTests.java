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
import Model.Cliente;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Filial;
import Model.FinanceiroStatus;
import Model.FinancialAuditEvent;
import Model.ForecastPremissa;
import Model.ForecastVersao;
import Model.ModalidadeRecebivel;
import Model.OrcamentoVersao;
import Model.Perfil;
import Model.PlanoContasGerencial;
import Model.PoliticaSegregacaoAprovacao;
import Model.TipoCentroCusto;
import Model.TipoContaFinanceira;
import Model.TipoDespesa;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.AuditLogRepository;
import Repository.BalancoPatrimonialGerencialRepository;
import Repository.CentroCustoRepository;
import Repository.ClienteRepository;
import Repository.ContaFinanceiraRepository;
import Repository.ContaPagarRepository;
import Repository.ContaReceberRepository;
import Repository.DespesaRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.FinancialAuditEventRepository;
import Repository.ForecastPremissaRepository;
import Repository.ForecastVersaoRepository;
import Repository.OrcamentoVersaoRepository;
import Repository.PerfilRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.PoliticaSegregacaoAprovacaoRepository;
import Repository.TipoDespesaRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.ForecastEstrategicoService;
import Service.JwtTokenService;
import Service.PlanoContasService;
import Service.SegregacaoFuncoesService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:apex_sublote52_forecast_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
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
class ForecastPlanejamentoTests {

    private static final AtomicLong SEQ = new AtomicLong(5000L);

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
    @Autowired private ContaReceberRepository contaReceberRepository;
    @Autowired private ContaFinanceiraRepository contaFinanceiraRepository;
    @Autowired private BalancoPatrimonialGerencialRepository balancoRepository;
    @Autowired private OrcamentoVersaoRepository orcamentoVersaoRepository;
    @Autowired private FinancialAuditEventRepository financialAuditEventRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ForecastVersaoRepository forecastVersaoRepository;
    @Autowired private ForecastPremissaRepository forecastPremissaRepository;
    @Autowired private ForecastEstrategicoService forecastEstrategicoService;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void cicloCompletoForecastMetodosPremissasCenariosOrcamentoAprovadoCaixaNcgEVersionamento() throws Exception {
        TenantContext t = setupTenant("PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Usuario uFin = criarUsuario(t.empresaId, t.filialId, "fin_fc_" + t.empresaId, "FINANCEIRO");
        Usuario uDono = criarUsuario(t.empresaId, t.filialId, "dono_fc_" + t.empresaId, "DONO");
        String finTok = token(uFin, "ROLE_FINANCEIRO");
        String donoTok = token(uDono, "ROLE_DONO");

        PlanoContasGerencial cRec101 = conta(t.empresaId, t.filialId, "1.01");
        PlanoContasGerencial cPess701 = conta(t.empresaId, t.filialId, "7.01");
        Cliente cli = criarCliente(t.empresaId, t.filialId);
        TipoDespesa td = criarTipoDespesa(t.empresaId, t.filialId);

        // 1. Seed de 6 meses historicos encerrados (crescente: 1000..6000) para media, media movel e OLS linear
        YearMonth mesAtual = YearMonth.now();
        for (int offset = 6; offset >= 1; offset--) {
            YearMonth ym = mesAtual.minusMonths(offset);
            BigDecimal rec = BigDecimal.valueOf((7L - offset) * 1000L).setScale(2);
            BigDecimal desp = new BigDecimal("400.00");
            criarVendaFinalizada(t.empresaId, t.filialId, uFin, cli, rec, cRec101.getIdPlanoConta(), null, ym.atDay(15));
            criarDespesa(t.empresaId, t.filialId, td, desp, ym.atDay(10), ym.atDay(12), cPess701.getIdPlanoConta(), null);
        }

        // Seed de conta financeira real (R$ 15.000) + titulo a receber + a pagar aberto + balanco gerencial
        criarContaFinanceira(t.empresaId, t.filialId, new BigDecimal("15000.00"));
        criarContaReceberAberta(t.empresaId, t.filialId, new BigDecimal("3000.00"), mesAtual.atDay(20));
        criarContaPagarAberta(t.empresaId, t.filialId, new BigDecimal("1200.00"), mesAtual.plusMonths(1).atDay(10));
        criarBalancoConfirmado(t.empresaId, t.filialId, mesAtual.minusMonths(1));

        // 2. Criar e aprovar Orcamento V18 para validar integracao read-only e comparativo do exercicio
        PoliticaSegregacaoAprovacao pol = new PoliticaSegregacaoAprovacao();
        pol.setEmpresaId(t.empresaId);
        pol.setFilialId(t.filialId);
        pol.setDominioOperacao(SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        pol.setExigirAprovadorDistinto(true);
        pol.setPermitirExcecaoUnipessoal(false);
        pol.setExigirJustificativa(true);
        politicaSodRepository.save(pol);

        List<Map<String, Object>> itensOrc = new java.util.ArrayList<>();
        for (int m = mesAtual.getMonthValue(); m <= 12; m++) {
            String comp = YearMonth.of(mesAtual.getYear(), m).toString();
            itensOrc.add(Map.of("planoContaId", cRec101.getIdPlanoConta(), "competenciaAnoMes", comp, "valorOrcado", new BigDecimal("8000.00")));
            itensOrc.add(Map.of("planoContaId", cPess701.getIdPlanoConta(), "competenciaAnoMes", comp, "valorOrcado", new BigDecimal("500.00")));
        }
        String orcPayload = json.writeValueAsString(Map.of(
                "codigo", "ORC-FC-" + t.empresaId,
                "nome", "Orcamento Base Anual",
                "periodicidade", "ANUAL",
                "anoReferencia", mesAtual.getYear(),
                "itens", itensOrc));
        MvcResult orcRes = mvc.perform(post("/api/financeiro/orcamentos")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orcPayload))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode orcJson = json.readTree(orcRes.getResponse().getContentAsString());
        long orcId = orcJson.get("orcamento").get("idOrcamento").asLong();
        long orcV1Id = orcJson.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long orcV1Ver = orcJson.get("versaoSelecionada").get("version").asLong();

        MvcResult subRes = mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + orcV1Id + "/transicao")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "SUBMETIDO", "version", orcV1Ver, "parecer", "Submissao anual"))))
                .andExpect(status().isOk())
                .andReturn();
        long orcV1SubVer = json.readTree(subRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/financeiro/orcamentos/" + orcId + "/versoes/" + orcV1Id + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO", "version", orcV1SubVer, "parecer", "Orcamento oficial aprovado"))))
                .andExpect(status().isOk());

        OrcamentoVersao orcV1Antes = orcamentoVersaoRepository.findById(orcV1Id).orElseThrow();
        String orcHashAntes = orcV1Antes.getSnapshotHash();

        // 3. Validacao previa de SAZONALIDADE com apenas 6 meses historicos -> bloqueio obrigatorio (DADOS_INSUFICIENTES)
        String previaSaz = json.writeValueAsString(Map.of(
                "anoReferencia", mesAtual.getYear(),
                "horizonteMeses", 3,
                "tipoCenario", "REALISTA",
                "metodoPrincipal", "SAZONALIDADE",
                "janelaHistoricaMeses", 6));
        MvcResult sazRes = mvc.perform(post("/api/financeiro/forecast/simular-previa")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previaSaz))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confiabilidadeGeral").value("DADOS_INSUFICIENTES"))
                .andReturn();
        JsonNode sazJson = json.readTree(sazRes.getResponse().getContentAsString());
        assertThat(sazJson.get("dreProjetada17Linhas").get(0).get("totalRealista").isNull()).isTrue();

        // 4. Criar Forecast oficial usando TENDENCIA_LINEAR com regras de CRESCIMENTO_PARAMETRIZADO + AJUSTE_MANUAL + Idempotency-Key
        String idemCreate = "fc-create-" + t.empresaId;
        String criarPayload = json.writeValueAsString(Map.ofEntries(
                Map.entry("codigo", "FC-ESTRAT-" + t.empresaId),
                Map.entry("nome", "Forecast Estrategico Anual"),
                Map.entry("descricao", "Projecao integrada Lote 5.2"),
                Map.entry("anoReferencia", mesAtual.getYear()),
                Map.entry("competenciaInicio", mesAtual.toString()),
                Map.entry("horizonteMeses", 6),
                Map.entry("tipoCenario", "REALISTA"),
                Map.entry("metodoPrincipal", "TENDENCIA_LINEAR"),
                Map.entry("janelaHistoricaMeses", 6),
                Map.entry("orcamentoReferenciaId", orcId),
                Map.entry("versaoOrcamentoRefId", orcV1Id),
                Map.entry("premissasCenario", Map.of(
                        "variacaoReceitaPct", new BigDecimal("5.00"),
                        "pmrFallbackDias", new BigDecimal("30.00"),
                        "pmeFallbackDias", new BigDecimal("25.00"),
                        "pmpFallbackDias", new BigDecimal("20.00"))),
                Map.entry("regrasLinhas", List.of(
                        Map.of(
                                "numeroLinhaDre", 1,
                                "metodo", "TENDENCIA_LINEAR",
                                "estabilizarTendencia", true,
                                "justificativa", "Tendencia comercial sobre 6 meses encerrados"),
                        Map.of(
                                "numeroLinhaDre", 11,
                                "metodo", "AJUSTE_MANUAL",
                                "valorBaseManual", new BigDecimal("450.00"),
                                "justificativa", "Ajuste programado de folha gerencial")))));

        MvcResult createRes = mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", idemCreate)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(criarPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.projecao.dreProjetada17Linhas.length()").value(17))
                .andExpect(jsonPath("$.projecao.saldoCaixaInicialBase").value(15000.0))
                .andReturn();
        JsonNode created = json.readTree(createRes.getResponse().getContentAsString());
        long forecastId = created.get("planejamento").get("idForecastPlanejamento").asLong();
        long v1Id = created.get("versaoSelecionada").get("idForecastVersao").asLong();
        long v1Version = created.get("versaoSelecionada").get("version").asLong();

        // Coerencia das 17 linhas e separacao de caixa vs competencia
        assertThat(created.get("projecao").get("fluxoCaixaCurtoPrazo").size()).isGreaterThanOrEqualTo(3);
        assertThat(created.get("projecao").get("ncgMensal").size()).isEqualTo(6);
        assertThat(created.get("premissas").size()).isGreaterThanOrEqualTo(3);
        // Orcamento aprovado permanece intacto (read-only)
        assertThat(orcamentoVersaoRepository.findById(orcV1Id).orElseThrow().getSnapshotHash()).isEqualTo(orcHashAntes);

        // Idempotencia: reenvio identico devolve mesmo ID; payload distinto devolve 409 Conflict
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", idemCreate)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(criarPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planejamento.idForecastPlanejamento").value(forecastId));

        String outroPayload = criarPayload.replace("FC-ESTRAT-" + t.empresaId, "FC-OUTRO-" + t.empresaId);
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", idemCreate)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(outroPayload))
                .andExpect(status().isConflict());

        // Concorrencia otimista: version incorreta retorna 409 Conflict
        String premStale = json.writeValueAsString(Map.of(
                "version", 999L,
                "justificativa", "Tentativa com versao desatualizada",
                "metodoPrincipal", "MEDIA_MOVEL"));
        mvc.perform(put("/api/financeiro/forecast/" + forecastId + "/versoes/" + v1Id + "/premissas")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(premStale))
                .andExpect(status().isConflict());

        // Atualizacao valida com version corrente usando ORCAMENTO_APROVADO e MEDIA_MOVEL
        String premValida = json.writeValueAsString(Map.of(
                "version", v1Version,
                "justificativa", "Alinhamento com media movel k=3 e orcamento aprovado",
                "metodoPrincipal", "MEDIA_MOVEL",
                "regrasLinhas", List.of(
                        Map.of("numeroLinhaDre", 1, "metodo", "ORCAMENTO_APROVADO",
                                "justificativa", "Receita vinculada ao orcamento aprovado V18"),
                        Map.of("numeroLinhaDre", 11, "metodo", "CRESCIMENTO_PARAMETRIZADO",
                                "taxaCrescimentoPct", new BigDecimal("5.00"),
                                "modoCrescimento", "MENSAL",
                                "justificativa", "Reajuste gradual"))));
        MvcResult updRes = mvc.perform(put("/api/financeiro/forecast/" + forecastId + "/versoes/" + v1Id + "/premissas")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(premValida))
                .andExpect(status().isOk())
                .andReturn();
        long v1UpdatedVersion = json.readTree(updRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // 5. Comparativo de cenarios (OTIMISTA x REALISTA x PESSIMISTA x PERSONALIZADO)
        mvc.perform(get("/api/financeiro/forecast/" + forecastId + "/comparativo-cenarios")
                        .header("Authorization", finTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumoPorCenario.length()").value(4))
                .andExpect(jsonPath("$.serieMensal.length()").value(6));

        // 6. Comparativo Exercicio (Orcado x Realizado x Forecast x Projecao Encerramento)
        mvc.perform(get("/api/financeiro/forecast/" + forecastId + "/comparativo-exercicio")
                        .header("Authorization", finTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orcamentoStatus").value("APROVADO"))
                .andExpect(jsonPath("$.linhasDre.length()").value(17))
                .andExpect(jsonPath("$.serieMensal.length()").value(12));

        // 7. Publicacao imutavel (PUBLICADO + SHA-256) e bloqueio de edicao apos publicado
        String pubBody = json.writeValueAsString(Map.of(
                "version", v1UpdatedVersion,
                "justificativa", "Publicacao executiva oficial v1"));
        MvcResult pubRes = mvc.perform(post("/api/financeiro/forecast/" + forecastId + "/versoes/" + v1Id + "/publicar")
                        .header("Authorization", donoTok)
                        .header("Idempotency-Key", "pub-v1-" + t.empresaId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pubBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("PUBLICADO"))
                .andExpect(jsonPath("$.versaoSelecionada.snapshotHashSha256").isNotEmpty())
                .andReturn();
        long v1PubVersion = json.readTree(pubRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        // Integridade criptografica: SHA-256(snapshot_json) deve coincidir exatamente com snapshot_hash_sha256
        ForecastVersao v1PubEnt = forecastVersaoRepository.findById(v1Id).orElseThrow();
        byte[] snapDigest = MessageDigest.getInstance("SHA-256")
                .digest(v1PubEnt.getSnapshotJson().getBytes(StandardCharsets.UTF_8));
        assertThat(v1PubEnt.getSnapshotHashSha256()).isEqualTo(HexFormat.of().formatHex(snapDigest));
        // Idempotencia na publicacao nao gera falso 409
        mvc.perform(post("/api/financeiro/forecast/" + forecastId + "/versoes/" + v1Id + "/publicar")
                        .header("Authorization", donoTok)
                        .header("Idempotency-Key", "pub-v1-" + t.empresaId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pubBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.snapshotHashSha256").value(v1PubEnt.getSnapshotHashSha256()));

        String editarPublicada = json.writeValueAsString(Map.of(
                "version", v1PubVersion,
                "justificativa", "Tentativa indevida em versao congelada"));
        mvc.perform(put("/api/financeiro/forecast/" + forecastId + "/versoes/" + v1Id + "/premissas")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editarPublicada))
                .andExpect(status().isConflict());

        // 8. Criacao de v2 preserva v1 publicada e permite evolucao independente
        mvc.perform(post("/api/financeiro/forecast/" + forecastId + "/nova-versao")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rotuloVersao\":\"v2 - Revisao\",\"tipoCenario\":\"OTIMISTA\",\"justificativa\":\"Nova revisao otimista\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versaoSelecionada.numeroVersao").value(2))
                .andExpect(jsonPath("$.versaoSelecionada.status").value("RASCUNHO"))
                .andExpect(jsonPath("$.versoes.length()").value(2));

        // 9. Backtest Forecast x Realizado comparando versao retroativa contra competencias encerradas supervenientes
        String backtestPayload = json.writeValueAsString(Map.of(
                "codigo", "FC-BACKTEST-" + t.empresaId,
                "nome", "Forecast Backtest Retroativo",
                "anoReferencia", mesAtual.minusMonths(2).getYear(),
                "competenciaInicio", mesAtual.minusMonths(2).toString(),
                "horizonteMeses", 4,
                "tipoCenario", "REALISTA",
                "metodoPrincipal", "MEDIA_HISTORICA",
                "janelaHistoricaMeses", 4));
        MvcResult btRes = mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(backtestPayload))
                .andExpect(status().isCreated())
                .andReturn();
        long btId = json.readTree(btRes.getResponse().getContentAsString())
                .get("planejamento").get("idForecastPlanejamento").asLong();

        mvc.perform(get("/api/financeiro/forecast/" + btId + "/acuracia")
                        .header("Authorization", finTok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competenciasAvaliadas.length()").value(2))
                .andExpect(jsonPath("$.statusConfiabilidade").value("CALCULADO"))
                .andExpect(jsonPath("$.indicadoresPorLinha[0].mae").isNumber());
    }

    @Test
    void rbacPerfisSomenteLeituraLicencaAntiIdorCsvInjectionEParametrosInvalidos() throws Exception {
        TenantContext tA = setupTenant("PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        TenantContext tEss = setupTenant("ESSENTIAL", "BASIC_PRICING,FINANCIAL_CORE");
        TenantContext tB = setupTenant("PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");

        Usuario finA = criarUsuario(tA.empresaId, tA.filialId, "fin_sec_" + tA.empresaId, "FINANCEIRO");
        Usuario audA = criarUsuario(tA.empresaId, tA.filialId, "aud_sec_" + tA.empresaId, "AUDITOR");
        Usuario contA = criarUsuario(tA.empresaId, tA.filialId, "cont_sec_" + tA.empresaId, "CONTADOR");
        Usuario admMastA = criarUsuario(tA.empresaId, tA.filialId, "admm_sec_" + tA.empresaId, "ADMIN_MASTER");
        Usuario advA = criarUsuario(tA.empresaId, tA.filialId, "adv_sec_" + tA.empresaId, "ADVOGADO");
        Usuario vendA = criarUsuario(tA.empresaId, tA.filialId, "vend_sec_" + tA.empresaId, "VENDEDOR");
        Usuario donoEss = criarUsuario(tEss.empresaId, tEss.filialId, "dono_ess_" + tEss.empresaId, "DONO");
        Usuario finB = criarUsuario(tB.empresaId, tB.filialId, "fin_b_" + tB.empresaId, "FINANCEIRO");

        String tokFinA = token(finA, "ROLE_FINANCEIRO");
        String tokAudA = token(audA, "ROLE_AUDITOR");
        String tokContA = token(contA, "ROLE_CONTADOR");
        String tokAdmMastA = token(admMastA, "ROLE_ADMIN_MASTER");
        String tokAdvA = token(advA, "ROLE_ADVOGADO");
        String tokVendA = token(vendA, "ROLE_VENDEDOR");
        String tokDonoEss = token(donoEss, "ROLE_DONO");
        String tokFinB = token(finB, "ROLE_FINANCEIRO");

        // Licenca ESSENTIAL sem ADVANCED_FINANCE -> 403 FEATURE_NOT_LICENSED
        mvc.perform(get("/api/financeiro/forecast")
                        .header("Authorization", tokDonoEss))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FEATURE_NOT_LICENSED"));

        // Criar forecast no Tenant A com codigo iniciando com '=' (teste de sanitizacao anti CSV Formula Injection)
        YearMonth ym = YearMonth.now();
        String createA = json.writeValueAsString(Map.of(
                "codigo", "=SUM(A1:A2)",
                "nome", "Forecast Auditavel",
                "anoReferencia", ym.getYear(),
                "competenciaInicio", ym.toString(),
                "horizonteMeses", 3,
                "tipoCenario", "REALISTA",
                "metodoPrincipal", "MEDIA_HISTORICA",
                "janelaHistoricaMeses", 6));
        MvcResult resA = mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", tokFinA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createA))
                .andExpect(status().isCreated())
                .andReturn();
        long idA = json.readTree(resA.getResponse().getContentAsString())
                .get("planejamento").get("idForecastPlanejamento").asLong();

        // Perfis operacionais/externos totalmente bloqueados (403)
        mvc.perform(get("/api/financeiro/forecast/" + idA).header("Authorization", tokAdvA))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + idA).header("Authorization", tokVendA))
                .andExpect(status().isForbidden());

        // Perfis somente leitura (AUDITOR, CONTADOR, ADMIN_MASTER): GET 200 e escrita 403
        for (String roTok : List.of(tokAudA, tokContA, tokAdmMastA)) {
            mvc.perform(get("/api/financeiro/forecast/" + idA).header("Authorization", roTok))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.podeEditar").value(false));
            mvc.perform(post("/api/financeiro/forecast")
                            .header("Authorization", roTok)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(createA.replace("=SUM(A1:A2)", "FC-RO")))
                    .andExpect(status().isForbidden());
        }

        // Exportacao CSV/JSON: CONTADOR pode exportar (200), AUDITOR e ADMIN_MASTER bloqueados (403)
        mvc.perform(get("/api/financeiro/forecast/" + idA + "/exportar?formato=CSV").header("Authorization", tokAudA))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/financeiro/forecast/" + idA + "/exportar?formato=CSV").header("Authorization", tokAdmMastA))
                .andExpect(status().isForbidden());

        MvcResult csvRes = mvc.perform(get("/api/financeiro/forecast/" + idA + "/exportar?formato=CSV")
                        .header("Authorization", tokContA))
                .andExpect(status().isOk())
                .andReturn();
        String csvBody = csvRes.getResponse().getContentAsString();
        assertThat(csvBody).contains("\"'=SUM(A1:A2)\"");

        // Exportacao JSON também grava trilha de auditoria em transacao gravavel (BLOCKER-01)
        mvc.perform(get("/api/financeiro/forecast/" + idA + "/exportar?formato=JSON")
                        .header("Authorization", tokContA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planejamento.idForecastPlanejamento").value(idA));

        for (String exportMethod : List.of("exportarCsv", "exportarJsonAuditado")) {
            Method m = ForecastEstrategicoService.class.getMethod(
                    exportMethod, Long.class, Long.class, Long.class, Boolean.class, Long.class,
                    Long.class, Long.class, HttpServletRequest.class);
            Transactional tx = AnnotationUtils.findAnnotation(m, Transactional.class);
            assertThat(tx).isNotNull();
            assertThat(tx.readOnly()).isFalse();
        }

        // Formato invalido e parametros malformados -> 400 Bad Request (nunca 500)
        mvc.perform(get("/api/financeiro/forecast/" + idA + "/exportar?formato=XML")
                        .header("Authorization", tokFinA))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/financeiro/forecast?tipoCenario=INVALIDO")
                        .header("Authorization", tokFinA))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/financeiro/forecast/" + idA + "/acuracia?linhaDre=99")
                        .header("Authorization", tokFinA))
                .andExpect(status().isBadRequest());

        // Anti-IDOR cross-tenant: Tenant B nao acessa forecast nem referencia filial de Tenant A
        mvc.perform(get("/api/financeiro/forecast/" + idA).header("Authorization", tokFinB))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/financeiro/forecast?filialFiltroId=" + tA.filialId)
                        .header("Authorization", tokFinB))
                .andExpect(status().isNotFound());

        // Trilha de auditoria financeira + privacidade gravada
        List<FinancialAuditEvent> eventos = financialAuditEventRepository
                .findByEmpresaIdAndFilialId(tA.empresaId, tA.filialId, Pageable.unpaged())
                .getContent();
        assertThat(eventos).anyMatch(e -> "FORECAST_CRIADO".equals(e.getTipoEvento()));
        assertThat(eventos).anyMatch(e -> "EXPORTACAO_FORECAST_CSV".equals(e.getTipoEvento()));
        assertThat(eventos).anyMatch(e -> "EXPORTACAO_FORECAST_JSON".equals(e.getTipoEvento()));
        List<AuditLog> logs = auditLogRepository.findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(
                tA.empresaId, tA.filialId);
        assertThat(logs).isNotEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void regressaoPreservaRegrasLinhasEnversFilialAlocacaoEEscopoMultifilial() throws Exception {
        TenantContext t = setupTenant("PREMIUM", "BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        Empresa emp = empresaRepository.findById(t.empresaId).orElseThrow();

        Filial fil2 = new Filial();
        fil2.setEmpresa(emp);
        fil2.setCodigo("FIL2-" + t.empresaId);
        fil2.setNome("Filial Secundaria");
        fil2.setStatus(1);
        fil2 = filialRepository.save(fil2);
        planoContasService.inicializarPadrao(t.empresaId, fil2.getIdFilial(), null);
        PlanoContasGerencial contaFil2 = conta(t.empresaId, fil2.getIdFilial(), "1.01");

        CentroCusto ccFil2 = new CentroCusto();
        ccFil2.setEmpresaId(t.empresaId);
        ccFil2.setFilialId(fil2.getIdFilial());
        ccFil2.setCodigo("CC-FIL2");
        ccFil2.setNome("Operacao Filial 2");
        ccFil2.setTipoOperacional(TipoCentroCusto.COMERCIAL);
        ccFil2.setAtivo(true);
        ccFil2 = centroCustoRepository.save(ccFil2);

        Usuario fin = criarUsuario(t.empresaId, t.filialId, "fin_reg_" + t.empresaId, "FINANCEIRO");
        String finTok = token(fin, "ROLE_FINANCEIRO");
        Usuario dono = criarUsuario(t.empresaId, t.filialId, "dono_reg_" + t.empresaId, "DONO");
        String donoTok = token(dono, "ROLE_DONO");
        YearMonth ymIni = YearMonth.now();

        // 1. Filial unica com filialAlocacaoId != currentFilialId e bloqueada (403) para evitar perda de posse/replay quebrado
        String payloadAlocIndevida = json.writeValueAsString(Map.of(
                "codigo", "FC-ALOC-ERR-" + t.empresaId,
                "nome", "Alocacao Inválida",
                "anoReferencia", ymIni.getYear(),
                "competenciaInicio", ymIni.toString(),
                "horizonteMeses", 2,
                "tipoCenario", "REALISTA",
                "metodoPrincipal", "AJUSTE_MANUAL",
                "escopoMultifilial", false,
                "filialAlocacaoId", fil2.getIdFilial()));
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", finTok)
                        .header("Idempotency-Key", "aloc-err-" + t.empresaId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadAlocIndevida))
                .andExpect(status().isForbidden());

        // 2. Mes sazonal invalido (>12) devolve 400 Bad Request
        String payloadSazInvalido = json.writeValueAsString(Map.of(
                "codigo", "FC-SAZ-ERR-" + t.empresaId,
                "nome", "Sazonalidade Invalida",
                "anoReferencia", ymIni.getYear(),
                "competenciaInicio", ymIni.toString(),
                "horizonteMeses", 2,
                "tipoCenario", "PERSONALIZADO",
                "metodoPrincipal", "MEDIA_HISTORICA",
                "premissasCenario", Map.of("fatoresSazonalidadePorMes", Map.of(13, new BigDecimal("1.50")))));
        mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadSazInvalido))
                .andExpect(status().isBadRequest());

        // 3. Forecast multifilial com conta e centro de custo de fil2 resolve metadados no detalhe
        String payloadMulti = json.writeValueAsString(Map.ofEntries(
                Map.entry("codigo", "FC-MULTI-" + t.empresaId),
                Map.entry("nome", "Forecast Multifilial Completo"),
                Map.entry("anoReferencia", ymIni.getYear()),
                Map.entry("competenciaInicio", ymIni.toString()),
                Map.entry("horizonteMeses", 2),
                Map.entry("tipoCenario", "PERSONALIZADO"),
                Map.entry("metodoPrincipal", "MEDIA_HISTORICA"),
                Map.entry("escopoMultifilial", true),
                Map.entry("premissasCenario", Map.of(
                        "variacaoReceitaPct", new BigDecimal("4.00"),
                        "pmeFallbackDias", new BigDecimal("20.00"),
                        "pmpFallbackDias", new BigDecimal("35.00"))),
                Map.entry("regrasLinhas", List.of(Map.of(
                        "planoContaId", contaFil2.getIdPlanoConta(),
                        "centroCustoId", ccFil2.getIdCentroCusto(),
                        "metodo", "AJUSTE_MANUAL",
                        "ajustesManuaisPorMes", Map.of(ymIni.toString(), new BigDecimal("7500.00")),
                        "justificativa", "Receita projetada filial secundaria")))));
        MvcResult multiRes = mvc.perform(post("/api/financeiro/forecast")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadMulti))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode multiJson = json.readTree(multiRes.getResponse().getContentAsString());
        long forecastMultiId = multiJson.get("planejamento").get("idForecastPlanejamento").asLong();
        long verMultiId = multiJson.get("versaoSelecionada").get("idForecastVersao").asLong();
        long verNum = multiJson.get("versaoSelecionada").get("version").asLong();

        assertThat(multiJson.get("premissas").toString()).contains("Operacao Filial 2");
        assertThat(multiJson.get("premissas").toString()).contains(contaFil2.getCodigo());

        List<Long> idsPremissasAntes = forecastPremissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(verMultiId, t.empresaId)
                .stream()
                .map(ForecastPremissa::getIdForecastPremissa)
                .toList();
        assertThat(idsPremissasAntes).isNotEmpty();

        // 4. PUT /premissas omitindo regrasLinhas preserva integralmente as regras existentes e gera trilha DEL no Envers
        String updateGlobalApenas = json.writeValueAsString(Map.of(
                "version", verNum,
                "justificativa", "Ajuste exclusivo de premissa global sem apagar regras",
                "premissasCenario", Map.of("variacaoReceitaPct", new BigDecimal("9.50"))));
        MvcResult afterUpd = mvc.perform(put("/api/financeiro/forecast/" + forecastMultiId + "/versoes/" + verMultiId + "/premissas")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateGlobalApenas))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode afterUpdJson = json.readTree(afterUpd.getResponse().getContentAsString());
        assertThat(afterUpdJson.get("premissas").toString()).contains("REGRA_METODO_LINHA");
        assertThat(afterUpdJson.get("premissas").toString()).contains("AJUSTE_OPERACIONAL_MANUAL");
        assertThat(forecastPremissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(verMultiId, t.empresaId))
                .anyMatch(p -> "AJUSTE_OPERACIONAL_MANUAL".equals(p.getCategoriaDriver().name()));

        try (var em = entityManagerFactory.createEntityManager()) {
            AuditReader reader = AuditReaderFactory.get(em);
            List<Object[]> revs = reader.createQuery()
                    .forRevisionsOfEntity(ForecastPremissa.class, false, true)
                    .add(AuditEntity.id().in(idsPremissasAntes))
                    .add(AuditEntity.revisionType().eq(RevisionType.DEL))
                    .getResultList();
            assertThat(revs).isNotEmpty();
        }
    }

    // ---- Helpers locais de massa controlada H2 ----

    private record TenantContext(Long empresaId, Long filialId) {
    }

    private TenantContext setupTenant(String tier, String featuresCsv) {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa Forecast " + seq);
        emp.setNomeFantasia("Apex Fc " + seq);
        emp.setCnpj(String.format("92%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setCodigo("MAT-" + seq);
        fil.setNome("Matriz " + seq);
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        EmpresaPlanoLicenca lic = new EmpresaPlanoLicenca();
        lic.setEmpresaId(emp.getIdEmpresa());
        lic.setTenantCode("fc-" + emp.getIdEmpresa());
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

        planoContasService.inicializarPadrao(emp.getIdEmpresa(), fil.getIdFilial(), null);
        return new TenantContext(emp.getIdEmpresa(), fil.getIdFilial());
    }

    private PlanoContasGerencial conta(Long empresaId, Long filialId, String codigo) {
        return planoContasRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId).orElseThrow();
    }

    private Usuario criarUsuario(Long empresaId, Long filialId, String login, String perfilNome) {
        Perfil p = perfilRepository.findByNome(perfilNome).orElseGet(() -> {
            Perfil np = new Perfil();
            np.setNome(perfilNome);
            np.setStatus(1);
            return perfilRepository.save(np);
        });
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
        c.setNomeRazao("Cliente Fc " + seq);
        c.setTelefone("1130002222");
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
        td.setNome("Despesa Fc " + SEQ.incrementAndGet());
        td.setStatus(1);
        td.setEmpresaId(empresaId);
        td.setFilialId(filialId);
        return tipoDespesaRepository.save(td);
    }

    private void criarVendaFinalizada(
            Long empresaId, Long filialId, Usuario usuario, Cliente cliente, BigDecimal total,
            Long planoContaId, Long centroCustoId, LocalDate competencia) {
        Venda v = new Venda();
        v.setEmpresaId(empresaId);
        v.setFilialId(filialId);
        v.setUsuario(usuario);
        v.setCliente(cliente);
        v.setStatus(1);
        v.setStatusOperacional(VendaStatus.PAGA);
        v.setNumeroVenda("VF-" + SEQ.incrementAndGet());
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
            Long empresaId, Long filialId, TipoDespesa td, BigDecimal valor,
            LocalDate competencia, LocalDate pagamento, Long planoContaId, Long centroCustoId) {
        Despesa d = new Despesa();
        d.setEmpresaId(empresaId);
        d.setFilialId(filialId);
        d.setTipoDespesa(td);
        d.setDescricao("Desp Fc " + SEQ.incrementAndGet());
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

    private void criarContaFinanceira(Long empresaId, Long filialId, BigDecimal saldo) {
        ContaFinanceira cf = new ContaFinanceira();
        cf.setEmpresaId(empresaId);
        cf.setFilialId(filialId);
        cf.setCodigo("CF-" + SEQ.incrementAndGet());
        cf.setNome("Conta Corrente Principal");
        cf.setTipoConta(TipoContaFinanceira.CONTA_CORRENTE);
        cf.setSaldoInicial(saldo);
        cf.setSaldoAtual(saldo);
        cf.setDataSaldoInicial(LocalDate.now().minusMonths(1));
        cf.setPadrao(true);
        cf.setAtivo(true);
        cf.setCriadoEm(LocalDateTime.now());
        contaFinanceiraRepository.save(cf);
    }

    private void criarContaReceberAberta(Long empresaId, Long filialId, BigDecimal valor, LocalDate vencimento) {
        ContaReceber cr = new ContaReceber();
        cr.setEmpresaId(empresaId);
        cr.setFilialId(filialId);
        cr.setDescricao("CR Fc " + SEQ.incrementAndGet());
        cr.setValorBruto(valor);
        cr.setDesconto(BigDecimal.ZERO);
        cr.setValorLiquido(valor);
        cr.setValorPago(BigDecimal.ZERO);
        cr.setSaldo(valor);
        cr.setVencimento(vencimento);
        cr.setStatus(FinanceiroStatus.ABERTO);
        cr.setCriadoEm(LocalDateTime.now());
        cr.setDataCompetencia(vencimento);
        cr.setDataEmissao(LocalDate.now());
        cr.setModalidadeRecebivel(ModalidadeRecebivel.DIRETO);
        contaReceberRepository.save(cr);
    }

    private void criarContaPagarAberta(Long empresaId, Long filialId, BigDecimal valor, LocalDate vencimento) {
        ContaPagar cp = new ContaPagar();
        cp.setEmpresaId(empresaId);
        cp.setFilialId(filialId);
        cp.setDescricao("CP Fc " + SEQ.incrementAndGet());
        cp.setValor(valor);
        cp.setValorPago(BigDecimal.ZERO);
        cp.setSaldo(valor);
        cp.setVencimento(vencimento);
        cp.setStatus(FinanceiroStatus.ABERTO);
        cp.setCriadoEm(LocalDateTime.now());
        cp.setDataCompetencia(vencimento);
        cp.setDataEmissao(LocalDate.now());
        contaPagarRepository.save(cp);
    }

    private void criarBalancoConfirmado(Long empresaId, Long filialId, YearMonth ym) {
        BalancoPatrimonialGerencial b = new BalancoPatrimonialGerencial();
        b.setEmpresaId(empresaId);
        b.setFilialId(filialId);
        b.setCompetenciaAnoMes(ym.toString());
        b.setDataReferencia(ym.atEndOfMonth());
        b.setDisponibilidadesCaixaBancos(new BigDecimal("15000.00"));
        b.setContasReceberOperacionais(new BigDecimal("5000.00"));
        b.setEstoquesOperacionais(new BigDecimal("3000.00"));
        b.setFornecedoresOperacionaisCp(new BigDecimal("2000.00"));
        b.setCapitalSocial(new BigDecimal("21000.00"));
        b.setConfirmadoGestor(true);
        b.setAtualizadoEm(LocalDateTime.now());
        balancoRepository.save(b);
    }

    private String token(Usuario u, String role) {
        return "Bearer " + jwtTokenService.issueAccessToken(
                u.getIdUsuario(), u.getNome(), u.getLogin(), List.of(role),
                u.getEmpresaId(), u.getFilialId(), Duration.ofMinutes(15));
    }
}
