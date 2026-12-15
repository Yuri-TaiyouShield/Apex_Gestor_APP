package com.apexgestor.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import Model.Cliente;
import Model.Empresa;
import Model.EmpresaPlanoLicenca;
import Model.Filial;
import Model.ForecastPlanejamento;
import Model.ForecastVersao;
import Model.MetodoForecast;
import Model.Perfil;
import Model.PlanoContasGerencial;
import Model.PoliticaSegregacaoAprovacao;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.ForecastPlanejamentoRepository;
import Repository.ForecastVersaoRepository;
import Repository.PerfilRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.PoliticaSegregacaoAprovacaoRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import Service.JwtTokenService;
import Service.PlanoContasService;
import Service.SegregacaoFuncoesService;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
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

@SpringBootTest(
        classes = ApexGestordemoApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:apex_f4_forecast_bugs;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=false",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "apex.license.enforcement.enabled=false",
                "apex.security.rate-limit.enabled=false",
                "spring.flyway.enabled=true",
                "spring.jpa.hibernate.ddl-auto=validate"
        })
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ForecastFase4BugsRegressionTests {

    private static final AtomicLong SEQ = new AtomicLong(60_000L);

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
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private VendaRepository vendaRepository;
    @Autowired private ForecastPlanejamentoRepository planejamentoRepository;
    @Autowired private ForecastVersaoRepository versaoRepository;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void bug6_compararExercicioUsaSnapshotPublicadoImutavelQuandoSemFiltroAdHoc() throws Exception {
        TenantCtx t = setupTenant();
        Usuario uFin = criarUsuario(t.empresaId, t.filialId, "fin_b6_" + t.empresaId, "FINANCEIRO");
        String finTok = token(uFin, "ROLE_FINANCEIRO");
        PlanoContasGerencial cRec101 = conta(t.empresaId, t.filialId, "1.01");
        Cliente cli = criarCliente(t.empresaId, t.filialId);

        YearMonth mesAtual = YearMonth.now();
        for (int offset = 3; offset >= 1; offset--) {
            YearMonth ym = mesAtual.minusMonths(offset);
            criarVendaFinalizada(t.empresaId, t.filialId, uFin, cli, new BigDecimal("2000.00"),
                    cRec101.getIdPlanoConta(), ym.atDay(10));
        }

        String createBody = json.writeValueAsString(Map.of(
                "codigo", "FC-BUG6-" + t.empresaId,
                "nome", "Forecast Snapshot Imutavel",
                "anoReferencia", mesAtual.getYear(),
                "competenciaInicio", mesAtual.toString(),
                "horizonteMeses", 4,
                "tipoCenario", "REALISTA",
                "metodoPrincipal", "MEDIA_HISTORICA",
                "janelaHistoricaMeses", 3));
        MvcResult createRes = mvc.perform(post("/api/v1/financeiro/forecast")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode created = json.readTree(createRes.getResponse().getContentAsString());
        long forecastId = created.get("planejamento").get("idForecastPlanejamento").asLong();
        long versaoId = created.get("versaoSelecionada").get("idForecastVersao").asLong();
        long version = created.get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/v1/financeiro/forecast/" + forecastId + "/versoes/" + versaoId + "/publicar")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "version", version,
                                "justificativa", "Publicacao oficial imutavel"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versaoSelecionada.status").value("PUBLICADO"));

        String compAntesBody = mvc.perform(get("/api/v1/financeiro/forecast/" + forecastId + "/comparativo-exercicio")
                        .param("versaoId", String.valueOf(versaoId))
                        .header("Authorization", finTok))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode compAntes = json.readTree(compAntesBody);
        BigDecimal receitaPrevistaAntes = compAntes.get("linhasDre").get(0).get("forecastRestante").decimalValue();

        // Insere novas vendas no historico encerrado (alterando a media historica viva!)
        criarVendaFinalizada(t.empresaId, t.filialId, uFin, cli, new BigDecimal("99000.00"),
                cRec101.getIdPlanoConta(), mesAtual.minusMonths(1).atDay(15));

        String compDepoisBody = mvc.perform(get("/api/v1/financeiro/forecast/" + forecastId + "/comparativo-exercicio")
                        .param("versaoId", String.valueOf(versaoId))
                        .header("Authorization", finTok))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode compDepois = json.readTree(compDepoisBody);
        BigDecimal receitaPrevistaDepois = compDepois.get("linhasDre").get(0).get("forecastRestante").decimalValue();

        assertThat(receitaPrevistaDepois).isEqualByComparingTo(receitaPrevistaAntes);
    }

    @Test
    void bug7_criarVinculaOrcamentoPorAnoReferenciaEValidaNegativosPorGrupoDreGerencial() throws Exception {
        TenantCtx t = setupTenant();
        Usuario uFin = criarUsuario(t.empresaId, t.filialId, "fin_b7_" + t.empresaId, "FINANCEIRO");
        Usuario uDono = criarUsuario(t.empresaId, t.filialId, "dono_b7_" + t.empresaId, "DONO");
        String finTok = token(uFin, "ROLE_FINANCEIRO");
        String donoTok = token(uDono, "ROLE_DONO");

        PoliticaSegregacaoAprovacao pol = new PoliticaSegregacaoAprovacao();
        pol.setEmpresaId(t.empresaId);
        pol.setFilialId(t.filialId);
        pol.setDominioOperacao(SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        pol.setExigirAprovadorDistinto(true);
        pol.setPermitirExcecaoUnipessoal(false);
        pol.setExigirJustificativa(true);
        politicaSodRepository.save(pol);

        PlanoContasGerencial cRec101 = conta(t.empresaId, t.filialId, "1.01");
        PlanoContasGerencial cDespFin901 = conta(t.empresaId, t.filialId, "9.01");
        PlanoContasGerencial cOutrasDesp1002 = conta(t.empresaId, t.filialId, "10.02");

        YearMonth mesAtual = YearMonth.now();
        List<Map<String, Object>> itensOrc = new ArrayList<>();
        for (int m = mesAtual.getMonthValue(); m <= 12; m++) {
            itensOrc.add(Map.of(
                    "planoContaId", cRec101.getIdPlanoConta(),
                    "competenciaAnoMes", YearMonth.of(mesAtual.getYear(), m).toString(),
                    "valorOrcado", new BigDecimal("5000.00")));
        }

        MvcResult orcRes = mvc.perform(post("/api/v1/financeiro/orcamentos")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "codigo", "ORC-B7-" + t.empresaId,
                                "nome", "Orcamento Auto Link",
                                "periodicidade", "ANUAL",
                                "anoReferencia", mesAtual.getYear(),
                                "itens", itensOrc))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode orcJson = json.readTree(orcRes.getResponse().getContentAsString());
        long orcId = orcJson.get("orcamento").get("idOrcamento").asLong();
        long orcVersaoId = orcJson.get("versaoSelecionada").get("idOrcamentoVersao").asLong();
        long orcVer = orcJson.get("versaoSelecionada").get("version").asLong();

        MvcResult subRes = mvc.perform(post("/api/v1/financeiro/orcamentos/" + orcId + "/versoes/" + orcVersaoId + "/transicao")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "SUBMETIDO", "version", orcVer, "parecer", "Submissao orcamento anual"))))
                .andExpect(status().isOk())
                .andReturn();
        long subVer = json.readTree(subRes.getResponse().getContentAsString())
                .get("versaoSelecionada").get("version").asLong();

        mvc.perform(post("/api/v1/financeiro/orcamentos/" + orcId + "/versoes/" + orcVersaoId + "/transicao")
                        .header("Authorization", donoTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "acao", "APROVADO", "version", subVer, "parecer", "Orcamento oficial aprovado para teste"))))
                .andExpect(status().isOk());

        // Criar forecast SEM informar orcamentoReferenciaId -> deve vincular automaticamente via body.anoReferencia()
        // E permitir ajuste negativo por planoContaId de DESPESA_FINANCEIRA (9.01) e OUTRAS_DESPESAS (10.02)
        String comp = mesAtual.toString();
        String criarComNegativos = json.writeValueAsString(Map.ofEntries(
                Map.entry("codigo", "FC-B7-" + t.empresaId),
                Map.entry("nome", "Forecast Auto Link e Negativos"),
                Map.entry("anoReferencia", mesAtual.getYear()),
                Map.entry("competenciaInicio", comp),
                Map.entry("horizonteMeses", 3),
                Map.entry("tipoCenario", "REALISTA"),
                Map.entry("metodoPrincipal", "ORCAMENTO_APROVADO"),
                Map.entry("regrasLinhas", List.of(
                        Map.of(
                                "planoContaId", cDespFin901.getIdPlanoConta(),
                                "metodo", "AJUSTE_MANUAL",
                                "ajustesManuaisPorMes", Map.of(comp, new BigDecimal("-150.00")),
                                "justificativa", "Estorno financeiro permitido por GrupoDre DESPESA_FINANCEIRA"),
                        Map.of(
                                "planoContaId", cOutrasDesp1002.getIdPlanoConta(),
                                "metodo", "AJUSTE_MANUAL",
                                "ajustesManuaisPorMes", Map.of(comp, new BigDecimal("-75.00")),
                                "justificativa", "Ajuste negativo permitido por GrupoDre OUTRAS_DESPESAS")))));

        mvc.perform(post("/api/v1/financeiro/forecast")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(criarComNegativos))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planejamento.orcamentoReferenciaId").value(orcId))
                .andExpect(jsonPath("$.versaoSelecionada.orcamentoVersaoRefId").value(orcVersaoId));

        // Negativo em conta nao sinalizada (RECEITA_BRUTA 1.01) deve continuar bloqueado com 400
        String criarNegativoInvalido = json.writeValueAsString(Map.of(
                "codigo", "FC-B7-INV-" + t.empresaId,
                "nome", "Forecast Negativo Invalido",
                "anoReferencia", mesAtual.getYear(),
                "competenciaInicio", comp,
                "horizonteMeses", 3,
                "tipoCenario", "REALISTA",
                "metodoPrincipal", "AJUSTE_MANUAL",
                "regrasLinhas", List.of(Map.of(
                        "planoContaId", cRec101.getIdPlanoConta(),
                        "metodo", "AJUSTE_MANUAL",
                        "ajustesManuaisPorMes", Map.of(comp, new BigDecimal("-100.00")),
                        "justificativa", "Nao permitido em receita bruta"))));

        mvc.perform(post("/api/v1/financeiro/forecast")
                        .header("Authorization", finTok)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(criarNegativoInvalido))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bug8_forecastVersaoSuportaTotalizadoresDecimal19_2SemOverflow() {
        TenantCtx t = setupTenant();

        ForecastPlanejamento plan = new ForecastPlanejamento();
        plan.setEmpresaId(t.empresaId);
        plan.setFilialId(t.filialId);
        plan.setCodigo("FC-B8-" + t.empresaId);
        plan.setNome("Forecast Decimal 19,2");
        plan.setAnoReferencia(YearMonth.now().getYear());
        plan.setHorizonteMesesPadrao(24);
        plan.setAtivo(true);
        plan = planejamentoRepository.save(plan);

        // Valor > 10^13 (ultrapassa DECIMAL(15,2), cabe em DECIMAL(19,2))
        BigDecimal grande = new BigDecimal("1234567890123456.78");
        ForecastVersao versao = new ForecastVersao();
        versao.setForecastPlanejamentoId(plan.getIdForecastPlanejamento());
        versao.setEmpresaId(t.empresaId);
        versao.setFilialId(t.filialId);
        versao.setNumeroVersao(1);
        versao.setRotuloVersao("v1 - REALISTA");
        versao.setCenario(TipoCenarioForecast.REALISTA);
        versao.setStatus(StatusVersaoForecast.RASCUNHO);
        versao.setMetodoPrincipal(MetodoForecast.MEDIA_MOVEL);
        versao.setCompetenciaInicio("2026-01");
        versao.setCompetenciaFim("2027-12");
        versao.setDataBaseCorte("2025-12");
        versao.setReceitaBrutaProjetada(grande);
        versao.setDeducoesProjetadas(grande);
        versao.setReceitaLiquidaProjetada(grande);
        versao.setCmvProjetado(grande);
        versao.setDespesasProjetadas(grande);
        versao.setResultadoOperacionalProjetado(grande);
        versao.setLucroLiquidoProjetado(grande);
        versao.setGeracaoCaixaAcumulada(grande);
        versao.setSaldoCaixaFinalProjetado(grande);
        versao.setNcgFinalProjetada(grande);
        versao = versaoRepository.saveAndFlush(versao);

        ForecastVersao reloaded = versaoRepository.findById(versao.getIdForecastVersao()).orElseThrow();
        assertThat(reloaded.getReceitaBrutaProjetada()).isEqualByComparingTo(grande);
        assertThat(reloaded.getSaldoCaixaFinalProjetado()).isEqualByComparingTo(grande);
        assertThat(reloaded.getNcgFinalProjetada()).isEqualByComparingTo(grande);
    }

    // --- Helpers ---

    private record TenantCtx(Long empresaId, Long filialId) {
    }

    private TenantCtx setupTenant() {
        long seq = SEQ.incrementAndGet();
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Empresa F4 Fc " + seq);
        emp.setNomeFantasia("Apex F4 Fc " + seq);
        emp.setCnpj(String.format("95%012d", seq));
        emp.setStatus(1);
        emp.setCriadoEm(LocalDateTime.now());
        emp = empresaRepository.save(emp);

        Filial fil = new Filial();
        fil.setEmpresa(emp);
        fil.setCodigo("F4F-" + seq);
        fil.setNome("Matriz " + seq);
        fil.setStatus(1);
        fil = filialRepository.save(fil);

        EmpresaPlanoLicenca lic = new EmpresaPlanoLicenca();
        lic.setEmpresaId(emp.getIdEmpresa());
        lic.setTenantCode("f4fc-" + emp.getIdEmpresa());
        lic.setTenantName(emp.getNomeFantasia());
        lic.setSubscriptionTier("PREMIUM");
        lic.setFeaturesHabilitadas("BASIC_PRICING,FINANCIAL_CORE,ADVANCED_FINANCE");
        lic.setStatus("ATIVO");
        lic.setValidoAte(LocalDateTime.now().plusDays(30));
        lic.setUltimaValidacaoEm(LocalDateTime.now());
        lic.setGracePeriodHoras(72);
        lic.setContingenciaAte(LocalDateTime.now().plusDays(33));
        lic.setAtualizadoPor("TESTE");
        planoLicencaRepository.save(lic);

        planoContasService.inicializarPadrao(emp.getIdEmpresa(), fil.getIdFilial(), null);
        return new TenantCtx(emp.getIdEmpresa(), fil.getIdFilial());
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
        c.setNomeRazao("Cliente F4 Fc " + seq);
        c.setTelefone("1130002222");
        c.setTipoDocumento(1);
        c.setCpfCnpj(String.format("%011d", seq));
        c.setStatus(1);
        c.setEmpresaId(empresaId);
        c.setFilialId(filialId);
        c.setDataCadastro(LocalDateTime.now());
        return clienteRepository.save(c);
    }

    private void criarVendaFinalizada(
            Long empresaId, Long filialId, Usuario usuario, Cliente cliente, BigDecimal total,
            Long planoContaId, LocalDate competencia) {
        Venda v = new Venda();
        v.setEmpresaId(empresaId);
        v.setFilialId(filialId);
        v.setUsuario(usuario);
        v.setCliente(cliente);
        v.setStatus(1);
        v.setStatusOperacional(VendaStatus.PAGA);
        v.setNumeroVenda("VF4-" + SEQ.incrementAndGet());
        v.setValorTotal(total);
        v.setDesconto(BigDecimal.ZERO);
        v.setDataVenda(competencia.atTime(10, 0));
        v.setDataCompetencia(competencia);
        v.setDataEmissao(competencia);
        v.setPlanoContaId(planoContaId);
        vendaRepository.save(v);
    }

    private String token(Usuario u, String role) {
        return "Bearer " + jwtTokenService.issueAccessToken(
                u.getIdUsuario(), u.getNome(), u.getLogin(), List.of(role),
                u.getEmpresaId(), u.getFilialId(), Duration.ofMinutes(15));
    }
}
