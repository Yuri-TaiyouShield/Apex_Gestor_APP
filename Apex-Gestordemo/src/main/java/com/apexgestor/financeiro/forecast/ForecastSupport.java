package com.apexgestor.financeiro.forecast;

import DTO.CentroCustoResponseDTO;
import DTO.CriarForecastRequestDTO;
import DTO.ForecastDetalheResponseDTO;
import DTO.ForecastPremissaDetalheDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRegraLinhaInputDTO;
import DTO.ForecastResumoDTO;
import DTO.ForecastVersaoResumoDTO;
import DTO.MetodoForecastOpcaoDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.PlanoContasResponseDTO;
import DTO.TipoCenarioForecastOpcaoDTO;
import Model.CategoriaPremissaForecast;
import Model.CentroCusto;
import Model.EscopoPremissaForecast;
import Model.ForecastPlanejamento;
import Model.ForecastPremissa;
import Model.ForecastVersao;
import Model.GrupoDreGerencial;
import Model.MetodoForecast;
import Model.PlanoContasGerencial;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import Repository.ForecastPlanejamentoRepository;
import Repository.ForecastPremissaRepository;
import Repository.ForecastVersaoRepository;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.EstrategiaContextoFinanceiroService;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import Service.FilialAccessGuardService;
import Service.FinancialAuditTrailService;
import Service.ForecastCalculoEngine;
import Service.PrivacyGuardService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Validacoes de escopo/tenant, conversao de DTOs, persistencia de premissas,
 * idempotencia, serializacao canonica e auditoria do dominio de Forecast.
 */
@Component
public class ForecastSupport {

    public static final int MAX_IDEMPOTENCY_LEN = 128;
    public static final int DEFAULT_HISTORICO_MESES = 12;

    private final ForecastPlanejamentoRepository planejamentoRepository;
    private final ForecastVersaoRepository versaoRepository;
    private final ForecastPremissaRepository premissaRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final ForecastCalculoEngine calculoEngine;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<FilialAccessGuardService> filialAccessGuardProvider;

    public ForecastSupport(
            ForecastPlanejamentoRepository planejamentoRepository,
            ForecastVersaoRepository versaoRepository,
            ForecastPremissaRepository premissaRepository,
            EstrategiaContextoFinanceiroService contextoService,
            ForecastCalculoEngine calculoEngine,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            ObjectMapper objectMapper,
            ObjectProvider<FilialAccessGuardService> filialAccessGuardProvider) {
        this.planejamentoRepository = planejamentoRepository;
        this.versaoRepository = versaoRepository;
        this.premissaRepository = premissaRepository;
        this.contextoService = contextoService;
        this.calculoEngine = calculoEngine;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.objectMapper = objectMapper;
        this.filialAccessGuardProvider = filialAccessGuardProvider;
    }

    public ForecastProjecaoCalculadaDTO calcularProjecaoParaVersao(
            ForecastPlanejamento plan,
            ForecastVersao versao,
            List<ForecastPremissa> premissas,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            boolean permitirOrcamentoMultifilial) {
        boolean consol = consolidarFiliais != null ? consolidarFiliais : plan.isEscopoMultifilial();
        Long filialSlice = consol ? null : (filialFiltroId != null ? filialFiltroId : plan.getFilialId());
        Long ccSlice = centroCustoFiltroId != null ? centroCustoFiltroId : plan.getCentroCustoPadraoId();

        YearMonth inicioProj = parseYm(versao.getCompetenciaInicio());
        YearMonth corte = parseYm(versao.getDataBaseCorte());
        int lookback = Math.max(versao.getMesesHistoricoAnalisados(), 12);

        List<ContextoDreMes> historico = contextoService.apurarSerieHistoricaDreMensal(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                corte.minusMonths(lookback - 1L),
                YearMonth.now().isAfter(corte) ? YearMonth.now() : corte);
        Optional<ContextoOrcamentoAprovado> orcAprov = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                plan.getOrcamentoReferenciaId(), versao.getOrcamentoVersaoRefId(), plan.getAnoReferencia(),
                permitirOrcamentoMultifilial);
        ContextoCapitalGiroECiclos cg = contextoService.consultarCapitalGiroECiclos(
                empresaId, currentFilialId, filialSlice, consol, corte.toString());
        ContextoFluxoCaixaEstendido fluxo = contextoService.consultarFluxoCaixaEstendido(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                LocalDate.now(), parseYm(versao.getCompetenciaFim()).atEndOfMonth());

        return calculoEngine.calcularProjecaoCompleta(
                contextoService.getEstruturaDre17Linhas(),
                plan.getAnoReferencia(),
                inicioProj,
                corte,
                versao.getHorizonteMeses(),
                versao.getMesesHistoricoAnalisados(),
                versao.getCenario(),
                versao.getMetodoPrincipal(),
                versao.isPermitirRebaixamentoMetodo(),
                desserializarPremissasCenario(versao.getPremissasCenarioJson()),
                extrairRegrasDePremissas(premissas),
                historico,
                orcAprov,
                cg,
                fluxo,
                carregarContasEscopo(empresaId, currentFilialId, filialSlice, consol));
    }

    public List<ForecastPremissa> salvarPremissasVersao(
            ForecastPlanejamento plan,
            ForecastVersao versao,
            ForecastPremissasCenarioInputDTO premissasCenario,
            List<ForecastRegraLinhaInputDTO> regrasLinhas,
            String justificativaPadrao,
            Long actorId,
            String actorLogin) {
        List<ForecastPremissa> paraSalvar = new ArrayList<>();
        int ordem = 10;

        if (premissasCenario != null) {
            if (premissasCenario.variacaoReceitaPct() != null) {
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.CRESCIMENTO_RECEITA,
                        EscopoPremissaForecast.GLOBAL, "RECEITA", null, null, null, null,
                        premissasCenario.variacaoReceitaPct(), null, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.variacaoCmvPct() != null) {
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.VARIACAO_CUSTO_CMV,
                        EscopoPremissaForecast.GLOBAL, "CMV", null, null, null, null,
                        premissasCenario.variacaoCmvPct(), null, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.variacaoDespesasPct() != null) {
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.VARIACAO_DESPESA_OPERACIONAL,
                        EscopoPremissaForecast.GLOBAL, "DESPESAS_GERAIS", null, null, null, null,
                        premissasCenario.variacaoDespesasPct(), null, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.variacaoDespesaPessoalPct() != null) {
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.VARIACAO_DESPESA_PESSOAL,
                        EscopoPremissaForecast.GLOBAL, "DESPESAS_PESSOAL", null, null, null, null,
                        premissasCenario.variacaoDespesaPessoalPct(), null, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.inflacaoReajustePct() != null) {
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.INFLACAO_REAJUSTE,
                        EscopoPremissaForecast.GLOBAL, "INFLACAO", null, null, null, null,
                        premissasCenario.inflacaoReajustePct(), null, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.variacaoPrecoPct() != null) {
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.VARIACAO_PRECO,
                        EscopoPremissaForecast.GLOBAL, "PRECO", null, null, null, null,
                        premissasCenario.variacaoPrecoPct(), null, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.deltaPmrDias() != null || premissasCenario.pmrFallbackDias() != null) {
                BigDecimal valPmr = premissasCenario.deltaPmrDias() != null
                        ? premissasCenario.deltaPmrDias()
                        : premissasCenario.pmrFallbackDias();
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.CAPITAL_GIRO_PRAZOS,
                        EscopoPremissaForecast.GLOBAL, "PMR_DIAS", null, null, null, null,
                        null, valPmr, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.deltaPmeDias() != null || premissasCenario.pmeFallbackDias() != null) {
                BigDecimal valPme = premissasCenario.deltaPmeDias() != null
                        ? premissasCenario.deltaPmeDias()
                        : premissasCenario.pmeFallbackDias();
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.CAPITAL_GIRO_PRAZOS,
                        EscopoPremissaForecast.GLOBAL, "PME_DIAS", null, null, null, null,
                        null, valPme, justificativaPadrao, ordem++, actorId, actorLogin));
            }
            if (premissasCenario.deltaPmpDias() != null || premissasCenario.pmpFallbackDias() != null) {
                BigDecimal valPmp = premissasCenario.deltaPmpDias() != null
                        ? premissasCenario.deltaPmpDias()
                        : premissasCenario.pmpFallbackDias();
                paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.CAPITAL_GIRO_PRAZOS,
                        EscopoPremissaForecast.GLOBAL, "PMP_DIAS", null, null, null, null,
                        null, valPmp, justificativaPadrao, ordem++, actorId, actorLogin));
            }
        }

        if (regrasLinhas != null) {
            for (ForecastRegraLinhaInputDTO r : regrasLinhas) {
                if (r == null) {
                    continue;
                }
                String just = (r.justificativa() != null && !r.justificativa().isBlank())
                        ? r.justificativa().trim()
                        : justificativaPadrao;
                EscopoPremissaForecast escopo = r.planoContaId() != null
                        ? EscopoPremissaForecast.CONTA
                        : EscopoPremissaForecast.LINHA_DRE;
                String target = r.planoContaId() != null
                        ? "CONTA_" + r.planoContaId()
                        : "LINHA_" + (r.numeroLinhaDre() != null ? r.numeroLinhaDre() : 0);

                ForecastPremissa pRegra = novaPremissa(versao, plan, CategoriaPremissaForecast.REGRA_METODO_LINHA,
                        escopo, target, r.planoContaId(), r.centroCustoId(), null, r,
                        r.taxaCrescimentoPct(), r.valorBaseManual(), just, ordem++, actorId, actorLogin);
                paraSalvar.add(pRegra);

                if (r.ajustesManuaisPorMes() != null) {
                    for (Map.Entry<String, BigDecimal> entry : r.ajustesManuaisPorMes().entrySet()) {
                        if (entry.getKey() == null || entry.getValue() == null) {
                            continue;
                        }
                        paraSalvar.add(novaPremissa(versao, plan, CategoriaPremissaForecast.AJUSTE_OPERACIONAL_MANUAL,
                                EscopoPremissaForecast.COMPETENCIA, target, r.planoContaId(), r.centroCustoId(),
                                entry.getKey().trim(), r, null, entry.getValue(), just, ordem++, actorId, actorLogin));
                    }
                }
            }
        }
        return paraSalvar.isEmpty() ? List.of() : premissaRepository.saveAll(paraSalvar);
    }

    private ForecastPremissa novaPremissa(
            ForecastVersao versao,
            ForecastPlanejamento plan,
            CategoriaPremissaForecast cat,
            EscopoPremissaForecast escopo,
            String targetCodigo,
            Long planoContaId,
            Long centroCustoId,
            String competencia,
            ForecastRegraLinhaInputDTO regra,
            BigDecimal valorPct,
            BigDecimal valorAbs,
            String justificativa,
            int ordem,
            Long actorId,
            String actorLogin) {
        ForecastPremissa p = new ForecastPremissa();
        p.setForecastVersaoId(versao.getIdForecastVersao());
        p.setEmpresaId(plan.getEmpresaId());
        p.setFilialId(plan.getFilialId());
        p.setCategoriaDriver(cat);
        p.setEscopo(escopo);
        p.setTargetCodigo(targetCodigo);
        p.setFilialAlocacaoId(plan.isEscopoMultifilial() ? null : plan.getFilialId());
        p.setPlanoContaId(planoContaId);
        p.setCentroCustoId(centroCustoId);
        p.setCompetenciaAnoMes(competencia);
        if (regra != null) {
            p.setMetodoAssociado(regra.metodo());
            p.setJanelaMovel(regra.janelaMediaMovel());
            p.setModoCrescimento(regra.modoCrescimento());
            p.setEstabilizarTendencia(regra.estabilizarTendencia());
        }
        p.setValorPercentual(valorPct);
        p.setValorAbsoluto(valorAbs);
        p.setFatorMultiplicador(BigDecimal.ONE);
        p.setOrigem("MANUAL_GESTOR");
        p.setJustificativa(limitarTexto(justificativa, 600));
        p.setOrdemAplicacao(ordem);
        p.setAtivo(true);
        p.setCriadoPorUsuarioId(actorId);
        p.setCriadoPorLogin(actorLogin);
        p.setAtualizadoPorLogin(actorLogin);
        return p;
    }

    public List<ForecastRegraLinhaInputDTO> extrairRegrasDePremissas(List<ForecastPremissa> premissas) {
        if (premissas == null || premissas.isEmpty()) {
            return List.of();
        }
        Map<String, Map<String, BigDecimal>> ajustesPorTarget = new LinkedHashMap<>();
        for (ForecastPremissa p : premissas) {
            if (p.isAtivo() && p.getCategoriaDriver() == CategoriaPremissaForecast.AJUSTE_OPERACIONAL_MANUAL
                    && p.getCompetenciaAnoMes() != null && p.getValorAbsoluto() != null) {
                String base = p.getPlanoContaId() != null ? "CONTA_" + p.getPlanoContaId() : p.getTargetCodigo();
                String key = base + "_CC_" + (p.getCentroCustoId() == null ? 0L : p.getCentroCustoId());
                ajustesPorTarget.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                        .put(p.getCompetenciaAnoMes(), p.getValorAbsoluto());
            }
        }
        List<ForecastRegraLinhaInputDTO> regras = new ArrayList<>();
        for (ForecastPremissa p : premissas) {
            if (!p.isAtivo() || p.getCategoriaDriver() != CategoriaPremissaForecast.REGRA_METODO_LINHA) {
                continue;
            }
            Integer numLinha = parseLinhaDeTarget(p.getTargetCodigo());
            String base = p.getPlanoContaId() != null ? "CONTA_" + p.getPlanoContaId() : p.getTargetCodigo();
            String key = base + "_CC_" + (p.getCentroCustoId() == null ? 0L : p.getCentroCustoId());
            regras.add(new ForecastRegraLinhaInputDTO(
                    numLinha,
                    p.getPlanoContaId(),
                    p.getCentroCustoId(),
                    p.getMetodoAssociado(),
                    p.getJanelaMovel(),
                    p.getValorPercentual(),
                    p.getModoCrescimento(),
                    p.getEstabilizarTendencia(),
                    p.getValorAbsoluto(),
                    ajustesPorTarget.get(key),
                    p.getJustificativa()));
        }
        return regras;
    }

    public ForecastPlanejamento carregarPlanejamentoEscopo(Long forecastId, Long empresaId, Long currentFilialId) {
        ForecastPlanejamento plan = planejamentoRepository
                .findByIdForecastPlanejamentoAndEmpresaId(forecastId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Forecast nao encontrado."));
        if (!plan.isEscopoMultifilial() && !Objects.equals(plan.getFilialId(), currentFilialId)) {
            throw new AccessDeniedException("Forecast pertence a outra filial fora do escopo.");
        }
        return plan;
    }

    public void validarEscopoMultifilialPlano(ForecastPlanejamento plan, HttpServletRequest request) {
        if (plan.isEscopoMultifilial() && !podeConsolidar(request)) {
            throw new AccessDeniedException(
                    "Forecast consolidado multi-filial exige perfil proprietario (DONO/SYSADMIN).");
        }
    }

    public boolean podeConsolidar(HttpServletRequest request) {
        FilialAccessGuardService guard = filialAccessGuardProvider.getIfAvailable();
        return request == null || guard == null || guard.podeConsolidarMultiCnpj(request);
    }

    public ForecastVersao carregarVersaoEscopo(Long versaoId, Long forecastId, Long empresaId) {
        return versaoRepository
                .findByIdForecastVersaoAndForecastPlanejamentoIdAndEmpresaId(versaoId, forecastId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));
    }

    public Optional<ForecastVersao> resolverVersaoVigente(ForecastPlanejamento plan, Long empresaId) {
        if (plan.getVersaoPublicadaId() != null) {
            Optional<ForecastVersao> pub = versaoRepository
                    .findByIdForecastVersaoAndForecastPlanejamentoIdAndEmpresaId(
                            plan.getVersaoPublicadaId(), plan.getIdForecastPlanejamento(), empresaId);
            if (pub.isPresent()) {
                return pub;
            }
        }
        return versaoRepository.findTopByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
                plan.getIdForecastPlanejamento(), empresaId);
    }

    public void validarMutabilidadeVersao(ForecastVersao versao, Long expectedVersion) {
        if (expectedVersion == null || !Objects.equals(expectedVersion, versao.getVersion())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Versao desatualizada (conflito de concorrencia). Recarregue e tente novamente.");
        }
        if (versao.getStatus() != StatusVersaoForecast.RASCUNHO) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Versoes com status " + versao.getStatus() + " sao imutaveis. Crie uma nova versao para ajustar.");
        }
    }

    public void validarEscopoConsulta(
            ForecastPlanejamento plan,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId) {
        boolean consol = consolidarFiliais != null ? consolidarFiliais : plan.isEscopoMultifilial();
        if (consol && !plan.isEscopoMultifilial()) {
            throw new AccessDeniedException("Forecast de filial unica nao pode consolidar outras filiais.");
        }
        if (filialFiltroId != null) {
            contextoService.validarFilialDoTenant(empresaId, filialFiltroId);
            if (!plan.isEscopoMultifilial() && !Objects.equals(filialFiltroId, plan.getFilialId())) {
                throw new AccessDeniedException("Filial informada nao pertence ao escopo deste forecast.");
            }
        }
        if (centroCustoFiltroId != null) {
            Long filialAlvo = consol ? null : (filialFiltroId != null ? filialFiltroId : plan.getFilialId());
            contextoService.validarCentroCustoDoTenant(
                    empresaId, currentFilialId, filialAlvo, consol, centroCustoFiltroId);
        }
    }

    public void validarRegrasInput(
            List<ForecastRegraLinhaInputDTO> regras,
            Long empresaId,
            Long currentFilialId,
            Long filialAlvo,
            boolean escopoMultifilial) {
        if (regras == null) {
            return;
        }
        for (ForecastRegraLinhaInputDTO r : regras) {
            if (r == null) {
                continue;
            }
            if (r.numeroLinhaDre() == null && r.planoContaId() == null) {
                throw new IllegalArgumentException(
                        "Cada regra especifica deve informar numeroLinhaDre (1..17) ou planoContaId.");
            }
            if (r.numeroLinhaDre() != null && Set.of(5, 7, 13, 15, 17).contains(r.numeroLinhaDre())) {
                throw new IllegalArgumentException(
                        "Linhas de subtotal da DRE (" + r.numeroLinhaDre() + ") sao derivadas automaticamente.");
            }
            if (r.centroCustoId() != null) {
                contextoService.validarCentroCustoDoTenant(
                        empresaId, currentFilialId, filialAlvo, escopoMultifilial, r.centroCustoId());
            }
            PlanoContasGerencial conta = null;
            if (r.planoContaId() != null) {
                conta = contextoService.validarContaAnaliticaDoTenant(
                        empresaId, currentFilialId, filialAlvo, escopoMultifilial, r.planoContaId());
                if (conta.getGrupoDre() == GrupoDreGerencial.NAO_APLICAVEL_DRE) {
                    throw new IllegalArgumentException(
                            "Conta " + conta.getCodigo() + " nao pertence a DRE (use apenas contas operacionais/financeiras).");
                }
            }
            if (r.ajustesManuaisPorMes() != null) {
                boolean sinalizadaPorLinha = r.numeroLinhaDre() != null && (r.numeroLinhaDre() == 12 || r.numeroLinhaDre() == 14);
                boolean sinalizadaPorConta = conta != null && (conta.getGrupoDre() == GrupoDreGerencial.DESPESA_FINANCEIRA
                        || conta.getGrupoDre() == GrupoDreGerencial.OUTRAS_DESPESAS);
                boolean sinalizada = sinalizadaPorLinha || sinalizadaPorConta;
                for (Map.Entry<String, BigDecimal> entry : r.ajustesManuaisPorMes().entrySet()) {
                    parseYm(entry.getKey());
                    if (!sinalizada && entry.getValue() != null && entry.getValue().compareTo(BigDecimal.ZERO) < 0) {
                        throw new IllegalArgumentException("Valor manual nao pode ser negativo em linha nao sinalizada.");
                    }
                }
            }
        }
    }

    public Collection<PlanoContasGerencial> carregarContasEscopo(
            Long empresaId,
            Long currentFilialId,
            Long filialSlice,
            boolean consolidar) {
        if (consolidar) {
            List<Long> filiaisIds = contextoService.listarFiliaisAtivas(empresaId, currentFilialId).stream()
                    .map(OrcamentoFilialOpcaoDTO::idFilial)
                    .toList();
            return contextoService.carregarContasPorId(empresaId, filiaisIds).values();
        }
        Long alvo = filialSlice != null ? filialSlice : currentFilialId;
        return contextoService.carregarContasPorId(empresaId, List.of(alvo)).values();
    }

    public YearMonth resolverCompetenciaInicio(String competenciaInicio, int anoReferencia) {
        if (competenciaInicio != null && !competenciaInicio.isBlank()) {
            return parseYm(competenciaInicio);
        }
        YearMonth atual = YearMonth.now();
        return atual.getYear() == anoReferencia ? atual : YearMonth.of(anoReferencia, 1);
    }

    public YearMonth resolverDataBaseCorte(YearMonth inicioProjecao) {
        YearMonth ultimoFechado = YearMonth.now().minusMonths(1);
        YearMonth candidato = inicioProjecao.minusMonths(1);
        return candidato.isBefore(ultimoFechado) ? candidato : ultimoFechado;
    }

    public YearMonth parseYm(String raw) {
        try {
            return YearMonth.parse(raw.trim());
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Competencia invalida (esperado YYYY-MM): " + raw);
        }
    }

    private Integer parseLinhaDeTarget(String targetCodigo) {
        if (targetCodigo != null && targetCodigo.startsWith("LINHA_")) {
            try {
                return Integer.parseInt(targetCodigo.substring(6));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public ForecastDetalheResponseDTO montarDetalheDto(
            ForecastPlanejamento plan,
            ForecastVersao selecionada,
            List<ForecastVersao> versoes,
            List<ForecastPremissa> premissas,
            ForecastProjecaoCalculadaDTO proj,
            HttpServletRequest request) {
        Set<ApexPermission> perms = authorizationService.currentPermissions(request);
        boolean canManage = perms.contains(ApexPermission.FORECAST_MANAGE);
        boolean canExport = perms.contains(ApexPermission.REPORT_EXPORT);

        List<Long> filiais = plan.isEscopoMultifilial()
                ? contextoService.listarFiliaisAtivas(plan.getEmpresaId(), plan.getFilialId()).stream()
                        .map(OrcamentoFilialOpcaoDTO::idFilial)
                        .distinct()
                        .toList()
                : List.of(plan.getFilialId());
        if (filiais.isEmpty()) {
            filiais = List.of(plan.getFilialId());
        }
        Map<Long, PlanoContasGerencial> contasMap = contextoService.carregarContasPorId(plan.getEmpresaId(), filiais);
        Map<Long, CentroCusto> centrosMap = contextoService.carregarCentrosCustoPorId(plan.getEmpresaId(), filiais);

        List<ForecastPremissaDetalheDTO> premDtos = premissas.stream()
                .map(p -> toPremissaDto(p, contasMap, centrosMap))
                .toList();

        return new ForecastDetalheResponseDTO(
                toResumoDto(plan, selecionada),
                toVersaoResumoDto(selecionada),
                versoes.stream().map(this::toVersaoResumoDto).toList(),
                premDtos,
                proj,
                canManage && selecionada.getStatus() == StatusVersaoForecast.RASCUNHO,
                canManage && selecionada.getStatus() == StatusVersaoForecast.RASCUNHO,
                canExport);
    }

    public ForecastResumoDTO toResumoDto(ForecastPlanejamento p, ForecastVersao vigente) {
        return new ForecastResumoDTO(
                p.getIdForecastPlanejamento(),
                p.getEmpresaId(),
                p.getFilialId(),
                p.isEscopoMultifilial(),
                p.getCodigo(),
                p.getNome(),
                p.getDescricao(),
                p.getAnoReferencia(),
                p.getHorizonteMesesPadrao(),
                p.getCentroCustoPadraoId(),
                p.getOrcamentoReferenciaId(),
                p.getVersaoPublicadaId(),
                p.isAtivo(),
                vigente != null ? toVersaoResumoDto(vigente) : null);
    }

    public ForecastVersaoResumoDTO toVersaoResumoDto(ForecastVersao v) {
        return new ForecastVersaoResumoDTO(
                v.getIdForecastVersao(),
                v.getForecastPlanejamentoId(),
                v.getNumeroVersao(),
                v.getVersaoOrigemId(),
                v.getOrcamentoVersaoRefId(),
                v.getRotuloVersao(),
                v.getCenario(),
                v.getStatus(),
                v.getMetodoPrincipal(),
                v.getMesesHistoricoAnalisados(),
                v.getHorizonteMeses(),
                v.getCompetenciaInicio(),
                v.getCompetenciaFim(),
                v.getDataBaseCorte(),
                v.isPermitirRebaixamentoMetodo(),
                v.getConfiabilidadeGeral(),
                desserializarListaStrings(v.getLimitacoesJson()),
                desserializarPremissasCenario(v.getPremissasCenarioJson()),
                v.getObservacoes(),
                v.getReceitaBrutaProjetada(),
                v.getDeducoesProjetadas(),
                v.getReceitaLiquidaProjetada(),
                v.getCmvProjetado(),
                v.getDespesasProjetadas(),
                v.getResultadoOperacionalProjetado(),
                v.getLucroLiquidoProjetado(),
                v.getMargemLiquidaProjetadaPct(),
                v.getGeracaoCaixaAcumulada(),
                v.getSaldoCaixaFinalProjetado(),
                v.getNcgFinalProjetada(),
                v.getUsuarioGeradorLogin(),
                v.getGeradoEm(),
                v.getPublicadoPorLogin(),
                v.getPublicadoEm(),
                v.getSnapshotHashSha256(),
                v.getVersion());
    }

    private ForecastPremissaDetalheDTO toPremissaDto(
            ForecastPremissa p,
            Map<Long, PlanoContasGerencial> contas,
            Map<Long, CentroCusto> centros) {
        PlanoContasGerencial c = p.getPlanoContaId() == null ? null : contas.get(p.getPlanoContaId());
        CentroCusto cc = p.getCentroCustoId() == null ? null : centros.get(p.getCentroCustoId());
        return new ForecastPremissaDetalheDTO(
                p.getIdForecastPremissa(),
                p.getCategoriaDriver(),
                p.getEscopo(),
                p.getTargetCodigo(),
                p.getFilialAlocacaoId(),
                p.getPlanoContaId(),
                c != null ? c.getCodigo() : null,
                c != null ? c.getNome() : null,
                p.getCentroCustoId(),
                cc != null ? cc.getNome() : null,
                p.getCompetenciaAnoMes(),
                p.getMetodoAssociado(),
                p.getJanelaMovel(),
                p.getModoCrescimento(),
                p.getEstabilizarTendencia(),
                p.getValorPercentual(),
                p.getValorAbsoluto(),
                p.getFatorMultiplicador(),
                p.getOrigem(),
                p.getJustificativa(),
                p.getOrdemAplicacao(),
                p.isAtivo(),
                p.getCriadoPorLogin(),
                p.getCriadoEm(),
                p.getAtualizadoPorLogin(),
                p.getAtualizadoEm());
    }

    public List<MetodoForecastOpcaoDTO> catalogoMetodos() {
        return List.of(
                new MetodoForecastOpcaoDTO(MetodoForecast.MEDIA_HISTORICA, "Media Historica",
                        "Media aritmetica dos meses encerrados com movimento valido na janela.", 1, false),
                new MetodoForecastOpcaoDTO(MetodoForecast.MEDIA_MOVEL, "Media Movel (k meses)",
                        "Media dos k ultimos meses encerrados (padrao 3 meses).", 2, false),
                new MetodoForecastOpcaoDTO(MetodoForecast.TENDENCIA_LINEAR, "Tendencia Linear (OLS)",
                        "Regressao linear estabilizada com amortecimento sobre a serie historica.", 3, false),
                new MetodoForecastOpcaoDTO(MetodoForecast.SAZONALIDADE, "Sazonalidade",
                        "Indices sazonais mensais normalizados (bloqueado abaixo de 12 meses validos).", 12, false),
                new MetodoForecastOpcaoDTO(MetodoForecast.CRESCIMENTO_PARAMETRIZADO, "Crescimento Parametrizado",
                        "Taxa de crescimento mensal composta ou anual YoY sobre base conhecida.", 1, false),
                new MetodoForecastOpcaoDTO(MetodoForecast.ORCAMENTO_APROVADO, "Orcamento Aprovado",
                        "Leitura estrita da versao APROVADO do Orcamento Empresarial (somente leitura).", 0, true),
                new MetodoForecastOpcaoDTO(MetodoForecast.AJUSTE_MANUAL, "Ajuste Manual",
                        "Informacao gerencial explicita por competencia com justificativa auditavel.", 0, false));
    }

    public List<TipoCenarioForecastOpcaoDTO> catalogoCenarios() {
        return List.of(
                new TipoCenarioForecastOpcaoDTO(TipoCenarioForecast.REALISTA, "Realista (Base)",
                        "Projecao estatistica/orcamentaria pura e taxa padrao de recebiveis (92%)."),
                new TipoCenarioForecastOpcaoDTO(TipoCenarioForecast.OTIMISTA, "Otimista",
                        "Receita +10%, eficiencia CMV -2%, despesas -5%, recebimento 100% + 50% vencidos."),
                new TipoCenarioForecastOpcaoDTO(TipoCenarioForecast.PESSIMISTA, "Pessimista",
                        "Receita -15%, devolucoes +20%, CMV +5%, despesas +10%, contingencia 110% saidas."),
                new TipoCenarioForecastOpcaoDTO(TipoCenarioForecast.PERSONALIZADO, "Personalizado",
                        "Aplica os direcionadores de receita, custos, despesas e prazos configurados nas premissas."));
    }

    public void validarPremissasCenario(ForecastPremissasCenarioInputDTO premissasCenario) {
        if (premissasCenario == null || premissasCenario.fatoresSazonalidadePorMes() == null) {
            return;
        }
        for (Map.Entry<Integer, BigDecimal> e : premissasCenario.fatoresSazonalidadePorMes().entrySet()) {
            Integer mes = e.getKey();
            if (mes == null || mes < 1 || mes > 12) {
                throw new IllegalArgumentException(
                        "Fator de sazonalidade deve utilizar somente meses de 1 a 12 (recebido: " + mes + ").");
            }
            if (e.getValue() == null) {
                throw new IllegalArgumentException(
                        "Fator de sazonalidade do mes " + mes + " nao pode ser nulo.");
            }
        }
    }

    public Map<String, Object> semIdempotencyCriar(CriarForecastRequestDTO body) {
        Map<String, Object> m = new TreeMap<>();
        m.put("codigo", body.codigo());
        m.put("nome", body.nome());
        m.put("descricao", body.descricao());
        m.put("anoReferencia", body.anoReferencia());
        m.put("competenciaInicio", body.competenciaInicio());
        m.put("horizonteMeses", body.horizonteMeses());
        m.put("tipoCenario", body.tipoCenario());
        m.put("metodoPrincipal", body.metodoPrincipal());
        m.put("janelaHistoricaMeses", body.janelaHistoricaMeses());
        m.put("escopoMultifilial", Boolean.TRUE.equals(body.escopoMultifilial()));
        m.put("permitirRebaixamentoMetodo", Boolean.TRUE.equals(body.permitirRebaixamentoMetodo()));
        m.put("filialAlocacaoId", body.filialAlocacaoId());
        m.put("centroCustoPadraoId", body.centroCustoPadraoId());
        m.put("orcamentoReferenciaId", body.orcamentoReferenciaId());
        m.put("versaoOrcamentoRefId", body.versaoOrcamentoRefId());
        m.put("premissasCenario", canonicalizarPremissas(body.premissasCenario()));
        m.put("regrasLinhas", canonicalizarRegras(body.regrasLinhas()));
        m.put("observacoes", body.observacoes());
        return m;
    }

    private ForecastPremissasCenarioInputDTO canonicalizarPremissas(ForecastPremissasCenarioInputDTO p) {
        if (p == null || p.fatoresSazonalidadePorMes() == null) {
            return p;
        }
        return new ForecastPremissasCenarioInputDTO(
                p.variacaoReceitaPct(), p.variacaoCmvPct(), p.variacaoDespesasPct(),
                p.variacaoDespesaPessoalPct(), p.inflacaoReajustePct(), p.variacaoPrecoPct(),
                p.percentualRealizacaoRecebiveis(), p.percentualRecuperacaoVencidos(),
                p.percentualContingenciaSaidas(), p.deltaPmrDias(), p.deltaPmeDias(), p.deltaPmpDias(),
                p.pmrFallbackDias(), p.pmeFallbackDias(), p.pmpFallbackDias(),
                new TreeMap<>(p.fatoresSazonalidadePorMes()));
    }

    private List<ForecastRegraLinhaInputDTO> canonicalizarRegras(List<ForecastRegraLinhaInputDTO> regras) {
        if (regras == null) {
            return null;
        }
        return regras.stream().map(r -> {
            if (r == null || r.ajustesManuaisPorMes() == null) {
                return r;
            }
            return new ForecastRegraLinhaInputDTO(
                    r.numeroLinhaDre(), r.planoContaId(), r.centroCustoId(), r.metodo(),
                    r.janelaMediaMovel(), r.taxaCrescimentoPct(), r.modoCrescimento(),
                    r.estabilizarTendencia(), r.valorBaseManual(),
                    new TreeMap<>(r.ajustesManuaisPorMes()), r.justificativa());
        }).toList();
    }

    public Map<String, Object> orderedMap(Object... keyValues) {
        Map<String, Object> map = new TreeMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }

    public String sha256PayloadCanonico(Object canonical) {
        return sha256(serializeStrict(canonical));
    }

    public String serializeStrict(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Falha ao serializar estrutura canonica do forecast.", ex);
        }
    }

    public ForecastProjecaoCalculadaDTO desserializarSnapshot(String jsonStr) {
        try {
            return objectMapper.readValue(jsonStr, ForecastProjecaoCalculadaDTO.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Snapshot publicado de forecast corrompido ou ilegivel.", ex);
        }
    }

    public ForecastPremissasCenarioInputDTO desserializarPremissasCenario(String jsonStr) {
        if (jsonStr == null || jsonStr.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(jsonStr, ForecastPremissasCenarioInputDTO.class);
        } catch (JacksonException ex) {
            return null;
        }
    }

    public List<String> desserializarListaStrings(String jsonStr) {
        if (jsonStr == null || jsonStr.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(jsonStr, new TypeReference<List<String>>() {
            });
        } catch (JacksonException ex) {
            return List.of();
        }
    }

    public String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest((raw == null ? "" : raw).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponivel.", e);
        }
    }

    public String resolveIdempotencyKey(String bodyKey, String headerKey) {
        String key = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (key == null || key.isBlank()) {
            return null;
        }
        String clean = key.trim();
        if (clean.length() > MAX_IDEMPOTENCY_LEN) {
            throw new IllegalArgumentException(
                    "Idempotency-Key excede o limite de " + MAX_IDEMPOTENCY_LEN + " caracteres.");
        }
        return clean;
    }

    public void auditPair(
            String acao,
            String targetType,
            Long targetId,
            String actorLogin,
            String oldVal,
            String newVal,
            Object metadata,
            Long empresaId,
            Long filialId,
            HttpServletRequest request,
            String justificativa) {
        financialAuditTrailService.record(
                acao, targetType, targetId, actorLogin, oldVal, newVal, metadata, empresaId, filialId);
        auditTrailService.registrarPrivacidade(
                acao, targetType, targetId, "Forecast", oldVal, newVal, request, justificativa);
    }

    public String actorLogin(HttpServletRequest request) {
        String login = privacyGuardService.currentUserLogin(request);
        return (login == null || login.isBlank()) ? "sistema" : login;
    }

    public String limitarTexto(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
