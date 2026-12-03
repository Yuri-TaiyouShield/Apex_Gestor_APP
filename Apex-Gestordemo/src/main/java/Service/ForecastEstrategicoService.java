package Service;

import DTO.ArquivarForecastRequestDTO;
import DTO.AtualizarPremissasForecastRequestDTO;
import DTO.CalcularForecastPreviaRequestDTO;
import DTO.CentroCustoResponseDTO;
import DTO.CriarForecastRequestDTO;
import DTO.CriarNovaVersaoForecastRequestDTO;
import DTO.ForecastAcuraciaLinhaDTO;
import DTO.ForecastAcuraciaResponseDTO;
import DTO.ForecastAcuraciaVersaoDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastDetalheResponseDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastOpcoesResponseDTO;
import DTO.ForecastPremissaDetalheDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRegraLinhaInputDTO;
import DTO.ForecastResumoDTO;
import DTO.ForecastVersaoResumoDTO;
import DTO.MetodoForecastOpcaoDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.OrcamentoResumoDTO;
import DTO.PlanoContasResponseDTO;
import DTO.PublicarForecastRequestDTO;
import DTO.RecalcularForecastRequestDTO;
import DTO.TipoCenarioForecastOpcaoDTO;
import Model.CategoriaPremissaForecast;
import Model.CentroCusto;
import Model.EscopoPremissaForecast;
import Model.ForecastFluxoNcgMensal;
import Model.ForecastLinhaDreMensal;
import Model.ForecastPlanejamento;
import Model.ForecastPremissa;
import Model.ForecastVersao;
import Model.GrupoDreGerencial;
import Model.MetodoForecast;
import Model.ModoCrescimentoForecast;
import Model.PlanoContasGerencial;
import Model.StatusConfiabilidadeIndicador;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import Repository.ForecastFluxoNcgMensalRepository;
import Repository.ForecastLinhaDreMensalRepository;
import Repository.ForecastPlanejamentoRepository;
import Repository.ForecastPremissaRepository;
import Repository.ForecastVersaoRepository;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Orquestracao transacional, versionamento imutavel, premissas auditaveis,
 * comparativos e trilha de auditoria do Planejamento Financeiro e Motor de Forecast (Sublote 5.2).
 */
@Service
public class ForecastEstrategicoService {

    private static final int MAX_IDEMPOTENCY_LEN = 128;
    private static final int DEFAULT_HISTORICO_MESES = 12;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ForecastPlanejamentoRepository planejamentoRepository;
    private final ForecastVersaoRepository versaoRepository;
    private final ForecastPremissaRepository premissaRepository;
    private final ForecastLinhaDreMensalRepository linhaDreRepository;
    private final ForecastFluxoNcgMensalRepository fluxoNcgRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final ForecastCalculoEngine calculoEngine;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private FilialAccessGuardService filialAccessGuardService;

    public ForecastEstrategicoService(
            ForecastPlanejamentoRepository planejamentoRepository,
            ForecastVersaoRepository versaoRepository,
            ForecastPremissaRepository premissaRepository,
            ForecastLinhaDreMensalRepository linhaDreRepository,
            ForecastFluxoNcgMensalRepository fluxoNcgRepository,
            EstrategiaContextoFinanceiroService contextoService,
            ForecastCalculoEngine calculoEngine,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            ObjectMapper objectMapper) {
        this.planejamentoRepository = planejamentoRepository;
        this.versaoRepository = versaoRepository;
        this.premissaRepository = premissaRepository;
        this.linhaDreRepository = linhaDreRepository;
        this.fluxoNcgRepository = fluxoNcgRepository;
        this.contextoService = contextoService;
        this.calculoEngine = calculoEngine;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public ForecastOpcoesResponseDTO obterOpcoes(
            Integer anoExercicio,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        int ano = anoExercicio == null ? YearMonth.now().getYear() : anoExercicio;
        List<OrcamentoFilialOpcaoDTO> filiais = contextoService.listarFiliaisAtivas(empresaId, currentFilialId);
        List<PlanoContasResponseDTO> plano = contextoService.listarArvorePlanoContas(empresaId, currentFilialId);
        List<CentroCustoResponseDTO> centros = contextoService.listarCentrosCustoEmpresa(empresaId, currentFilialId);
        List<OrcamentoResumoDTO> orcamentosAprovados = contextoService.listarOrcamentosAprovados(
                empresaId, currentFilialId, podeConsolidar(request));

        YearMonth fimHist = YearMonth.now().minusMonths(1);
        YearMonth iniHist = fimHist.minusMonths(11);
        List<ContextoDreMes> hist = contextoService.apurarSerieHistoricaDreMensal(
                empresaId, currentFilialId, null, false, null, iniHist, fimHist);
        int mesesComMov = (int) hist.stream().filter(ContextoDreMes::possuiHistoricoOperacional).count();

        Set<ApexPermission> perms = authorizationService.currentPermissions(request);
        boolean podeGerenciar = perms.contains(ApexPermission.FORECAST_MANAGE);
        boolean podeExportar = perms.contains(ApexPermission.REPORT_EXPORT);

        return new ForecastOpcoesResponseDTO(
                ano,
                YearMonth.now().toString(),
                filiais,
                plano,
                centros,
                orcamentosAprovados,
                catalogoMetodos(),
                catalogoCenarios(),
                contextoService.consultarParametros(empresaId, currentFilialId),
                mesesComMov,
                podeGerenciar,
                podeExportar);
    }

    @Transactional(readOnly = true)
    public List<ForecastResumoDTO> listar(
            Integer anoExercicio,
            TipoCenarioForecast tipoCenario,
            StatusVersaoForecast status,
            Long filialFiltroId,
            Boolean somenteAtivos,
            Long empresaId,
            Long currentFilialId) {
        return listar(anoExercicio, tipoCenario, status, filialFiltroId, somenteAtivos, empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public List<ForecastResumoDTO> listar(
            Integer anoExercicio,
            TipoCenarioForecast tipoCenario,
            StatusVersaoForecast status,
            Long filialFiltroId,
            Boolean somenteAtivos,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        if (filialFiltroId != null) {
            contextoService.validarFilialDoTenant(empresaId, filialFiltroId);
        }
        List<ForecastPlanejamento> lista = anoExercicio != null
                ? planejamentoRepository.findByEmpresaIdAndAnoReferenciaOrderByCriadoEmDesc(empresaId, anoExercicio)
                : planejamentoRepository.findByEmpresaIdOrderByAnoReferenciaDescCriadoEmDesc(empresaId);

        boolean podeConsolidar = request == null
                || filialAccessGuardService == null
                || filialAccessGuardService.podeConsolidarMultiCnpj(request);

        List<ForecastResumoDTO> saida = new ArrayList<>();
        for (ForecastPlanejamento p : lista) {
            if (p.isEscopoMultifilial() && !podeConsolidar) {
                continue;
            }
            if (!p.isEscopoMultifilial() && !Objects.equals(p.getFilialId(), currentFilialId)) {
                continue;
            }
            if (Boolean.TRUE.equals(somenteAtivos) && !p.isAtivo()) {
                continue;
            }
            if (filialFiltroId != null && !p.isEscopoMultifilial() && !Objects.equals(p.getFilialId(), filialFiltroId)) {
                continue;
            }
            Optional<ForecastVersao> vVigOpt = resolverVersaoVigente(p, empresaId);
            if (vVigOpt.isPresent()) {
                ForecastVersao v = vVigOpt.get();
                if (tipoCenario != null && v.getCenario() != tipoCenario) {
                    continue;
                }
                if (status != null && v.getStatus() != status) {
                    continue;
                }
            } else if (tipoCenario != null || status != null) {
                continue;
            }
            saida.add(toResumoDto(p, vVigOpt.orElse(null)));
        }
        return saida;
    }

    @Transactional(readOnly = true)
    public ForecastDetalheResponseDTO detalhar(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        ForecastVersao selecionada = versaoId != null
                ? carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));

        boolean filtroAdHoc = filialFiltroId != null || consolidarFiliais != null || centroCustoFiltroId != null;
        if (filtroAdHoc) {
            validarEscopoConsulta(plan, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId);
        }

        List<ForecastPremissa> premissasEnt = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        selecionada.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO projecao = (!filtroAdHoc
                && selecionada.getStatus() == StatusVersaoForecast.PUBLICADO
                && selecionada.getSnapshotJson() != null
                && !selecionada.getSnapshotJson().isBlank())
                ? desserializarSnapshot(selecionada.getSnapshotJson())
                : calcularProjecaoParaVersao(plan, selecionada, premissasEnt,
                        filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId,
                        podeConsolidar(request));

        return montarDetalheDto(plan, selecionada, versoes, premissasEnt, projecao, request);
    }

    @Transactional(readOnly = true)
    public ForecastProjecaoCalculadaDTO simularPrevia(
            CalcularForecastPreviaRequestDTO body,
            Long empresaId,
            Long currentFilialId) {
        return simularPrevia(body, empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public ForecastProjecaoCalculadaDTO simularPrevia(
            CalcularForecastPreviaRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        boolean consol = Boolean.TRUE.equals(body.consolidarFiliais());
        boolean permitirReb = Boolean.TRUE.equals(body.permitirRebaixamentoMetodo());
        if (!consol && body.filialFiltroId() != null) {
            contextoService.validarFilialDoTenant(empresaId, body.filialFiltroId());
        }
        Long filialAlvo = consol
                ? currentFilialId
                : (body.filialFiltroId() != null ? body.filialFiltroId() : currentFilialId);
        contextoService.validarCentroCustoDoTenant(
                empresaId, currentFilialId, filialAlvo, consol, body.centroCustoFiltroId());
        validarPremissasCenario(body.premissasCenario());
        validarRegrasInput(body.regrasLinhas(), empresaId, currentFilialId, filialAlvo, consol);

        YearMonth inicioProj = resolverCompetenciaInicio(body.competenciaInicio(), body.anoReferencia());
        YearMonth dataBaseCorte = resolverDataBaseCorte(inicioProj);
        int janelaHist = body.janelaHistoricaMeses() == null ? DEFAULT_HISTORICO_MESES : body.janelaHistoricaMeses();
        int lookback = Math.max(janelaHist, 12);

        List<ContextoDreMes> historico = contextoService.apurarSerieHistoricaDreMensal(
                empresaId,
                currentFilialId,
                body.filialFiltroId(),
                consol,
                body.centroCustoFiltroId(),
                dataBaseCorte.minusMonths(lookback - 1L),
                YearMonth.now().isAfter(dataBaseCorte) ? YearMonth.now() : dataBaseCorte);

        Optional<ContextoOrcamentoAprovado> orcAprov = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId,
                currentFilialId,
                body.filialFiltroId(),
                consol,
                body.centroCustoFiltroId(),
                body.orcamentoReferenciaId(),
                body.versaoOrcamentoRefId(),
                body.anoReferencia(),
                podeConsolidar(request));

        ContextoCapitalGiroECiclos cg = contextoService.consultarCapitalGiroECiclos(
                empresaId, currentFilialId, body.filialFiltroId(), consol, dataBaseCorte.toString());

        LocalDate dataFimEst = inicioProj.plusMonths(body.horizonteMeses() - 1L).atEndOfMonth();
        ContextoFluxoCaixaEstendido fluxo = contextoService.consultarFluxoCaixaEstendido(
                empresaId,
                currentFilialId,
                body.filialFiltroId(),
                consol,
                body.centroCustoFiltroId(),
                LocalDate.now(),
                dataFimEst);

        Collection<PlanoContasGerencial> contasEscopo = carregarContasEscopo(
                empresaId, currentFilialId, body.filialFiltroId(), consol);

        return calculoEngine.calcularProjecaoCompleta(
                contextoService.getEstruturaDre17Linhas(),
                body.anoReferencia(),
                inicioProj,
                dataBaseCorte,
                body.horizonteMeses(),
                janelaHist,
                body.tipoCenario() == null ? TipoCenarioForecast.REALISTA : body.tipoCenario(),
                body.metodoPrincipal() == null ? MetodoForecast.MEDIA_MOVEL : body.metodoPrincipal(),
                permitirReb,
                body.premissasCenario(),
                body.regrasLinhas(),
                historico,
                orcAprov,
                cg,
                fluxo,
                contasEscopo);
    }

    @Transactional
    public ForecastDetalheResponseDTO criar(
            CriarForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        String idemKey = resolveIdempotencyKey(body.idempotencyKey(), headerIdempotencyKey);
        String payloadHash = sha256PayloadCanonico(semIdempotencyCriar(body));
        boolean multifilial = Boolean.TRUE.equals(body.escopoMultifilial());
        boolean permitirReb = Boolean.TRUE.equals(body.permitirRebaixamentoMetodo());

        if (!multifilial && body.filialAlocacaoId() != null && !Objects.equals(body.filialAlocacaoId(), currentFilialId)) {
            throw new AccessDeniedException(
                    "Forecast de filial unica deve pertencer a filial ativa da sessao.");
        }
        if (body.filialAlocacaoId() != null) {
            contextoService.validarFilialDoTenant(empresaId, body.filialAlocacaoId());
        }
        Long filialDona = currentFilialId;

        if (idemKey != null) {
            Optional<ForecastPlanejamento> prev = planejamentoRepository
                    .findByEmpresaIdAndFilialIdAndIdempotencyKey(empresaId, currentFilialId, idemKey);
            if (prev.isPresent()) {
                if (!Objects.equals(prev.get().getIdempotencyPayloadHash(), payloadHash)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT, "Idempotency-Key ja utilizada com payload distinto.");
                }
                return detalhar(prev.get().getIdForecastPlanejamento(), null, null, null, null,
                        empresaId, currentFilialId, request);
            }
        }

        String codigoNorm = body.codigo().trim().toUpperCase(Locale.ROOT);
        if (planejamentoRepository.existsByEmpresaIdAndFilialIdAndCodigo(empresaId, filialDona, codigoNorm)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Ja existe um forecast cadastrado com o codigo " + codigoNorm + ".");
        }

        validarPremissasCenario(body.premissasCenario());
        contextoService.validarCentroCustoDoTenant(
                empresaId, currentFilialId, filialDona, multifilial, body.centroCustoPadraoId());
        validarRegrasInput(body.regrasLinhas(), empresaId, currentFilialId, filialDona, multifilial);

        Optional<ContextoOrcamentoAprovado> orcRef = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId,
                currentFilialId,
                filialDona,
                multifilial,
                body.centroCustoPadraoId(),
                body.orcamentoReferenciaId(),
                body.versaoOrcamentoRefId(),
                null,
                podeConsolidar(request));
        if (body.orcamentoReferenciaId() != null && orcRef.isEmpty()) {
            throw new IllegalArgumentException(
                    "O orcamento de referencia informado nao possui versao com status APROVADO.");
        }

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = actorLogin(request);

        ForecastPlanejamento plan = new ForecastPlanejamento();
        plan.setEmpresaId(empresaId);
        plan.setFilialId(filialDona);
        plan.setEscopoMultifilial(multifilial);
        plan.setCodigo(codigoNorm);
        plan.setNome(body.nome().trim());
        plan.setDescricao(body.descricao() == null ? null : body.descricao().trim());
        plan.setAnoReferencia(body.anoReferencia());
        plan.setHorizonteMesesPadrao(body.horizonteMeses());
        plan.setCentroCustoPadraoId(body.centroCustoPadraoId());
        plan.setOrcamentoReferenciaId(orcRef.map(ContextoOrcamentoAprovado::orcamentoId).orElse(body.orcamentoReferenciaId()));
        plan.setIdempotencyKey(idemKey);
        plan.setIdempotencyPayloadHash(payloadHash);
        plan.setAtivo(true);
        plan.setCriadoPorUsuarioId(actorId);
        plan.setCriadoPor(actorLogin);
        plan.setAtualizadoPor(actorLogin);
        plan = planejamentoRepository.save(plan);

        YearMonth inicioProj = resolverCompetenciaInicio(body.competenciaInicio(), body.anoReferencia());
        YearMonth fimProj = inicioProj.plusMonths(body.horizonteMeses() - 1L);
        YearMonth corte = resolverDataBaseCorte(inicioProj);
        int janelaHist = body.janelaHistoricaMeses() == null ? DEFAULT_HISTORICO_MESES : body.janelaHistoricaMeses();

        ForecastVersao versao = new ForecastVersao();
        versao.setForecastPlanejamentoId(plan.getIdForecastPlanejamento());
        versao.setEmpresaId(empresaId);
        versao.setFilialId(filialDona);
        versao.setNumeroVersao(1);
        versao.setOrcamentoVersaoRefId(orcRef.map(ContextoOrcamentoAprovado::versaoId).orElse(body.versaoOrcamentoRefId()));
        versao.setRotuloVersao("v1 - " + body.tipoCenario().name());
        versao.setCenario(body.tipoCenario());
        versao.setStatus(StatusVersaoForecast.RASCUNHO);
        versao.setMetodoPrincipal(body.metodoPrincipal());
        versao.setMesesHistoricoAnalisados(janelaHist);
        versao.setHorizonteMeses(body.horizonteMeses());
        versao.setCompetenciaInicio(inicioProj.toString());
        versao.setCompetenciaFim(fimProj.toString());
        versao.setDataBaseCorte(corte.toString());
        versao.setPermitirRebaixamentoMetodo(permitirReb);
        versao.setPremissasCenarioJson(serializeStrict(body.premissasCenario()));
        versao.setObservacoes(body.observacoes() == null ? null : body.observacoes().trim());
        versao.setUsuarioGeradorId(actorId);
        versao.setUsuarioGeradorLogin(actorLogin);
        versao.setGeradoEm(LocalDateTime.now());
        versao = versaoRepository.save(versao);

        List<ForecastPremissa> premissasSalvas = salvarPremissasVersao(
                plan, versao, body.premissasCenario(), body.regrasLinhas(),
                "Criacao inicial do forecast " + plan.getCodigo(), actorId, actorLogin);

        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, versao, premissasSalvas, empresaId, currentFilialId);

        auditPair("FORECAST_CRIADO", "ForecastPlanejamento", plan.getIdForecastPlanejamento(),
                actorLogin, null, "v1/" + versao.getCenario().name() + "/" + versao.getMetodoPrincipal().name(),
                orderedMap("codigo", plan.getCodigo(), "horizonte", versao.getHorizonteMeses(),
                        "confiabilidade", versao.getConfiabilidadeGeral().name()),
                empresaId, currentFilialId, request, "Criacao de planejamento de forecast");

        return montarDetalheDto(plan, versao, List.of(versao), premissasSalvas, proj, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO atualizarPremissas(
            Long forecastId,
            Long versaoId,
            AtualizarPremissasForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        validarMutabilidadeVersao(versao, body.version());

        validarPremissasCenario(body.premissasCenario());
        validarRegrasInput(body.regrasLinhas(), empresaId, currentFilialId, plan.getFilialId(), plan.isEscopoMultifilial());

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = actorLogin(request);

        if (body.metodoPrincipal() != null) {
            versao.setMetodoPrincipal(body.metodoPrincipal());
        }
        if (body.janelaHistoricaMeses() != null) {
            versao.setMesesHistoricoAnalisados(body.janelaHistoricaMeses());
        }
        if (body.permitirRebaixamentoMetodo() != null) {
            versao.setPermitirRebaixamentoMetodo(body.permitirRebaixamentoMetodo());
        }
        if (body.premissasCenario() != null) {
            versao.setPremissasCenarioJson(serializeStrict(body.premissasCenario()));
        }
        versao.setUsuarioGeradorId(actorId);
        versao.setUsuarioGeradorLogin(actorLogin);
        versao.setGeradoEm(LocalDateTime.now());
        versao = versaoRepository.save(versao);

        ForecastPremissasCenarioInputDTO premCenario = body.premissasCenario() != null
                ? body.premissasCenario()
                : desserializarPremissasCenario(versao.getPremissasCenarioJson());

        List<ForecastPremissa> existentes = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        List<ForecastRegraLinhaInputDTO> regrasEfetivas = body.regrasLinhas() != null
                ? body.regrasLinhas()
                : extrairRegrasDePremissas(existentes);
        if (!existentes.isEmpty()) {
            premissaRepository.deleteAll(existentes);
            premissaRepository.flush();
        }

        List<ForecastPremissa> premissasSalvas = salvarPremissasVersao(
                plan, versao, premCenario, regrasEfetivas,
                body.justificativa().trim(), actorId, actorLogin);

        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, versao, premissasSalvas, empresaId, currentFilialId);

        plan.setAtualizadoPor(actorLogin);
        planejamentoRepository.save(plan);

        auditPair("FORECAST_PREMISSAS_ATUALIZADAS", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, null, versao.getMetodoPrincipal().name(),
                orderedMap("forecastId", plan.getIdForecastPlanejamento(), "versao", versao.getNumeroVersao(),
                        "qtdPremissas", premissasSalvas.size()),
                empresaId, currentFilialId, request, body.justificativa().trim());

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return montarDetalheDto(plan, versao, versoes, premissasSalvas, proj, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO recalcular(
            Long forecastId,
            Long versaoId,
            RecalcularForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        validarMutabilidadeVersao(versao, body == null ? null : body.version());

        String actorLogin = actorLogin(request);
        versao.setUsuarioGeradorId(privacyGuardService.currentUserId(request));
        versao.setUsuarioGeradorLogin(actorLogin);
        versao.setGeradoEm(LocalDateTime.now());
        versao = versaoRepository.save(versao);

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(plan, versao, premissas, empresaId, currentFilialId);

        auditPair("FORECAST_RECALCULADO", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, null, versao.getConfiabilidadeGeral().name(),
                orderedMap("forecastId", plan.getIdForecastPlanejamento(), "versao", versao.getNumeroVersao()),
                empresaId, currentFilialId, request,
                body != null && body.justificativa() != null ? body.justificativa() : "Recalculo de forecast");

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return montarDetalheDto(plan, versao, versoes, premissas, proj, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO publicar(
            Long forecastId,
            Long versaoId,
            PublicarForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        String idemKey = resolveIdempotencyKey(body.idempotencyKey(), headerIdempotencyKey);
        String payloadHash = sha256PayloadCanonico(orderedMap(
                "forecastId", forecastId,
                "versaoId", versaoId,
                "justificativa", body.justificativa().trim()));

        if (idemKey != null) {
            Optional<ForecastVersao> prevOpt = versaoRepository
                    .findByEmpresaIdAndForecastPlanejamentoIdAndPublicacaoIdempotencyKey(
                            empresaId, plan.getIdForecastPlanejamento(), idemKey);
            if (prevOpt.isPresent()) {
                if (!Objects.equals(prevOpt.get().getPublicacaoIdempotencyHash(), payloadHash)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT, "Idempotency-Key de publicacao ja utilizada com payload distinto.");
                }
                return detalhar(plan.getIdForecastPlanejamento(), prevOpt.get().getIdForecastVersao(),
                        null, null, null, empresaId, currentFilialId, request);
            }
        }

        ForecastVersao versao = carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        validarMutabilidadeVersao(versao, body.version());

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = actorLogin(request);

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, versao, premissas, empresaId, currentFilialId);

        String snapshotJson = serializeStrict(proj);
        String snapHash = sha256(snapshotJson);

        versao.setStatus(StatusVersaoForecast.PUBLICADO);
        versao.setPublicacaoIdempotencyKey(idemKey);
        versao.setPublicacaoIdempotencyHash(payloadHash);
        versao.setPublicadoPorUsuarioId(actorId);
        versao.setPublicadoPorLogin(actorLogin);
        versao.setPublicadoEm(LocalDateTime.now());
        versao.setSnapshotHashSha256(snapHash);
        versao.setSnapshotJson(snapshotJson);
        versao = versaoRepository.save(versao);

        plan.setVersaoPublicadaId(versao.getIdForecastVersao());
        plan.setAtualizadoPor(actorLogin);
        planejamentoRepository.save(plan);

        auditPair("FORECAST_PUBLICADO", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, StatusVersaoForecast.RASCUNHO.name(), StatusVersaoForecast.PUBLICADO.name(),
                orderedMap("forecastId", plan.getIdForecastPlanejamento(), "snapshotHash", snapHash,
                        "dataBaseCorte", versao.getDataBaseCorte()),
                empresaId, currentFilialId, request, body.justificativa().trim());

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return montarDetalheDto(plan, versao, versoes, premissas, proj, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO arquivar(
            Long forecastId,
            Long versaoId,
            ArquivarForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        if (body == null || body.version() == null || !Objects.equals(body.version(), versao.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Versao desatualizada (conflito de concorrencia).");
        }
        if (versao.getStatus() == StatusVersaoForecast.ARQUIVADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Versao ja se encontra arquivada.");
        }
        String anterior = versao.getStatus().name();
        String actorLogin = actorLogin(request);
        versao.setStatus(StatusVersaoForecast.ARQUIVADO);
        versao = versaoRepository.save(versao);

        if (Objects.equals(plan.getVersaoPublicadaId(), versao.getIdForecastVersao())) {
            plan.setVersaoPublicadaId(null);
            plan.setAtualizadoPor(actorLogin);
            planejamentoRepository.save(plan);
        }

        auditPair("FORECAST_ARQUIVADO", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, anterior, StatusVersaoForecast.ARQUIVADO.name(),
                orderedMap("forecastId", plan.getIdForecastPlanejamento()),
                empresaId, currentFilialId, request, body.justificativa().trim());

        return detalhar(plan.getIdForecastPlanejamento(), versao.getIdForecastVersao(),
                null, null, null, empresaId, currentFilialId, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO criarNovaVersao(
            Long forecastId,
            CriarNovaVersaoForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        String idemKey = resolveIdempotencyKey(body == null ? null : body.idempotencyKey(), headerIdempotencyKey);
        String payloadHash = sha256PayloadCanonico(body == null
                ? orderedMap("forecastId", forecastId)
                : orderedMap(
                        "forecastId", forecastId,
                        "versaoOrigemId", body.versaoOrigemId() == null ? 0L : body.versaoOrigemId(),
                        "rotuloVersao", body.rotuloVersao() == null ? "" : body.rotuloVersao(),
                        "tipoCenario", body.tipoCenario() == null ? "" : body.tipoCenario().name()));

        if (idemKey != null) {
            Optional<ForecastVersao> prevOpt = versaoRepository
                    .findByEmpresaIdAndForecastPlanejamentoIdAndIdempotencyKey(
                            empresaId, plan.getIdForecastPlanejamento(), idemKey);
            if (prevOpt.isPresent()) {
                if (!Objects.equals(prevOpt.get().getIdempotencyPayloadHash(), payloadHash)) {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT, "Idempotency-Key ja utilizada com payload distinto.");
                }
                return detalhar(plan.getIdForecastPlanejamento(), prevOpt.get().getIdForecastVersao(),
                        null, null, null, empresaId, currentFilialId, request);
            }
        }

        ForecastVersao origem = (body != null && body.versaoOrigemId() != null)
                ? carregarVersaoEscopo(body.versaoOrigemId(), plan.getIdForecastPlanejamento(), empresaId)
                : resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de origem nao encontrada."));

        int proxNumero = versaoRepository
                .findTopByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
                        plan.getIdForecastPlanejamento(), empresaId)
                .map(v -> v.getNumeroVersao() + 1)
                .orElse(1);

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = actorLogin(request);

        TipoCenarioForecast cenarioNovo = (body != null && body.tipoCenario() != null)
                ? body.tipoCenario()
                : origem.getCenario();
        String rotulo = (body != null && body.rotuloVersao() != null && !body.rotuloVersao().isBlank())
                ? body.rotuloVersao().trim()
                : "v" + proxNumero + " - " + cenarioNovo.name();

        ForecastVersao nova = new ForecastVersao();
        nova.setForecastPlanejamentoId(plan.getIdForecastPlanejamento());
        nova.setEmpresaId(empresaId);
        nova.setFilialId(origem.getFilialId());
        nova.setNumeroVersao(proxNumero);
        nova.setVersaoOrigemId(origem.getIdForecastVersao());
        nova.setOrcamentoVersaoRefId(origem.getOrcamentoVersaoRefId());
        nova.setRotuloVersao(rotulo);
        nova.setCenario(cenarioNovo);
        nova.setStatus(StatusVersaoForecast.RASCUNHO);
        nova.setMetodoPrincipal(origem.getMetodoPrincipal());
        nova.setMesesHistoricoAnalisados(origem.getMesesHistoricoAnalisados());
        nova.setHorizonteMeses(origem.getHorizonteMeses());
        nova.setCompetenciaInicio(origem.getCompetenciaInicio());
        nova.setCompetenciaFim(origem.getCompetenciaFim());
        nova.setDataBaseCorte(YearMonth.now().minusMonths(1).isBefore(parseYm(origem.getCompetenciaInicio()))
                ? YearMonth.now().minusMonths(1).toString()
                : origem.getDataBaseCorte());
        nova.setPermitirRebaixamentoMetodo(origem.isPermitirRebaixamentoMetodo());
        nova.setPremissasCenarioJson(origem.getPremissasCenarioJson());
        nova.setObservacoes(body != null ? body.justificativa() : origem.getObservacoes());
        nova.setIdempotencyKey(idemKey);
        nova.setIdempotencyPayloadHash(payloadHash);
        nova.setUsuarioGeradorId(actorId);
        nova.setUsuarioGeradorLogin(actorLogin);
        nova.setGeradoEm(LocalDateTime.now());
        nova = versaoRepository.save(nova);

        List<ForecastPremissa> premissasOrigem = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        origem.getIdForecastVersao(), empresaId);
        List<ForecastPremissa> copias = new ArrayList<>();
        for (ForecastPremissa pOrig : premissasOrigem) {
            ForecastPremissa cp = new ForecastPremissa();
            cp.setForecastVersaoId(nova.getIdForecastVersao());
            cp.setEmpresaId(empresaId);
            cp.setFilialId(pOrig.getFilialId());
            cp.setCategoriaDriver(pOrig.getCategoriaDriver());
            cp.setEscopo(pOrig.getEscopo());
            cp.setTargetCodigo(pOrig.getTargetCodigo());
            cp.setFilialAlocacaoId(pOrig.getFilialAlocacaoId());
            cp.setPlanoContaId(pOrig.getPlanoContaId());
            cp.setCentroCustoId(pOrig.getCentroCustoId());
            cp.setCompetenciaAnoMes(pOrig.getCompetenciaAnoMes());
            cp.setMetodoAssociado(pOrig.getMetodoAssociado());
            cp.setJanelaMovel(pOrig.getJanelaMovel());
            cp.setModoCrescimento(pOrig.getModoCrescimento());
            cp.setEstabilizarTendencia(pOrig.getEstabilizarTendencia());
            cp.setValorPercentual(pOrig.getValorPercentual());
            cp.setValorAbsoluto(pOrig.getValorAbsoluto());
            cp.setFatorMultiplicador(pOrig.getFatorMultiplicador());
            cp.setOrigem(pOrig.getOrigem());
            cp.setJustificativa(pOrig.getJustificativa());
            cp.setOrdemAplicacao(pOrig.getOrdemAplicacao());
            cp.setAtivo(pOrig.isAtivo());
            cp.setCriadoPorUsuarioId(actorId);
            cp.setCriadoPorLogin(actorLogin);
            cp.setAtualizadoPorLogin(actorLogin);
            copias.add(cp);
        }
        List<ForecastPremissa> premissasSalvas = copias.isEmpty() ? List.of() : premissaRepository.saveAll(copias);

        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, nova, premissasSalvas, empresaId, currentFilialId);

        auditPair("FORECAST_NOVA_VERSAO", "ForecastVersao", nova.getIdForecastVersao(),
                actorLogin, "v" + origem.getNumeroVersao(), "v" + nova.getNumeroVersao(),
                orderedMap("forecastId", plan.getIdForecastPlanejamento(), "cenario", nova.getCenario().name()),
                empresaId, currentFilialId, request,
                body != null && body.justificativa() != null ? body.justificativa() : "Nova versao derivada");

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return montarDetalheDto(plan, nova, versoes, premissasSalvas, proj, request);
    }

    @Transactional(readOnly = true)
    public ForecastComparativoCenariosResponseDTO compararCenarios(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId) {
        return compararCenarios(forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public ForecastComparativoCenariosResponseDTO compararCenarios(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = versaoId != null
                ? carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));
        validarEscopoConsulta(plan, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId);

        boolean consol = consolidarFiliais != null ? consolidarFiliais : plan.isEscopoMultifilial();
        Long filialSlice = consol ? null : (filialFiltroId != null ? filialFiltroId : plan.getFilialId());
        Long ccSlice = centroCustoFiltroId != null ? centroCustoFiltroId : plan.getCentroCustoPadraoId();

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);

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
                podeConsolidar(request));
        ContextoCapitalGiroECiclos cg = contextoService.consultarCapitalGiroECiclos(
                empresaId, currentFilialId, filialSlice, consol, corte.toString());
        ContextoFluxoCaixaEstendido fluxo = contextoService.consultarFluxoCaixaEstendido(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                LocalDate.now(), parseYm(versao.getCompetenciaFim()).atEndOfMonth());

        return calculoEngine.construirComparativoCenarios(
                plan.getIdForecastPlanejamento(),
                versao.getIdForecastVersao(),
                contextoService.getEstruturaDre17Linhas(),
                plan.getAnoReferencia(),
                inicioProj,
                corte,
                versao.getHorizonteMeses(),
                versao.getMesesHistoricoAnalisados(),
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

    @Transactional(readOnly = true)
    public ForecastComparativoExercicioResponseDTO compararExercicio(
            Long forecastId,
            Long versaoId,
            Long orcamentoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId) {
        return compararExercicio(forecastId, versaoId, orcamentoId, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public ForecastComparativoExercicioResponseDTO compararExercicio(
            Long forecastId,
            Long versaoId,
            Long orcamentoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = versaoId != null
                ? carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));
        validarEscopoConsulta(plan, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId);

        boolean consol = consolidarFiliais != null ? consolidarFiliais : plan.isEscopoMultifilial();
        Long filialSlice = consol ? null : (filialFiltroId != null ? filialFiltroId : plan.getFilialId());
        Long ccSlice = centroCustoFiltroId != null ? centroCustoFiltroId : plan.getCentroCustoPadraoId();

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO proj = calcularProjecaoParaVersao(
                plan, versao, premissas, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, podeConsolidar(request));

        Map<YearMonth, Map<Integer, BigDecimal>> fcPorMesLinha = new LinkedHashMap<>();
        for (ForecastDreLinhaDTO linha : proj.dreProjetada17Linhas()) {
            for (ForecastCelulaMensalDTO c : linha.meses()) {
                YearMonth ym = YearMonth.parse(c.competenciaAnoMes());
                BigDecimal val = switch (versao.getCenario()) {
                    case OTIMISTA -> c.valorOtimista();
                    case PESSIMISTA -> c.valorPessimista();
                    case PERSONALIZADO -> c.valorPersonalizado();
                    default -> c.valorRealista();
                };
                fcPorMesLinha.computeIfAbsent(ym, ignored -> new LinkedHashMap<>()).put(linha.numeroLinha(), val);
            }
        }

        int ano = plan.getAnoReferencia();
        List<ContextoDreMes> dreAno = contextoService.apurarSerieHistoricaDreMensal(
                empresaId, currentFilialId, filialSlice, consol, ccSlice,
                YearMonth.of(ano, 1), YearMonth.of(ano, 12));

        Long orcTarget = orcamentoId != null ? orcamentoId : plan.getOrcamentoReferenciaId();
        Long orcVerTarget = orcamentoId != null ? null : versao.getOrcamentoVersaoRefId();
        Optional<ContextoOrcamentoAprovado> orcAprov = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId, currentFilialId, filialSlice, consol, ccSlice, orcTarget, orcVerTarget, ano,
                podeConsolidar(request));

        return calculoEngine.construirComparativoExercicio(
                plan.getIdForecastPlanejamento(),
                versao.getIdForecastVersao(),
                ano,
                contextoService.getEstruturaDre17Linhas(),
                versao.getCenario(),
                fcPorMesLinha,
                proj.fluxoCaixaMensal(),
                proj.ncgMensal(),
                dreAno,
                orcAprov,
                contextoService.consultarParametros(empresaId, currentFilialId));
    }

    @Transactional(readOnly = true)
    public ForecastAcuraciaResponseDTO consultarAcuracia(
            Long forecastId,
            Long versaoId,
            Integer linhaDre,
            Long empresaId,
            Long currentFilialId) {
        return consultarAcuracia(forecastId, versaoId, linhaDre, empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public ForecastAcuraciaResponseDTO consultarAcuracia(
            Long forecastId,
            Long versaoId,
            Integer linhaDre,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        if (linhaDre != null && (linhaDre < 1 || linhaDre > 17)) {
            throw new IllegalArgumentException("linhaDre deve estar entre 1 e 17.");
        }
        ForecastPlanejamento plan = carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        validarEscopoMultifilialPlano(plan, request);
        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        if (versoes.isEmpty()) {
            throw new EntityNotFoundException("Nenhuma versao encontrada para o forecast.");
        }
        ForecastVersao alvo = versaoId != null
                ? carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId)
                : resolverVersaoVigente(plan, empresaId).orElse(versoes.get(0));

        YearMonth minComp = YearMonth.parse(alvo.getCompetenciaInicio());
        YearMonth maxComp = YearMonth.parse(alvo.getCompetenciaFim());
        for (ForecastVersao v : versoes) {
            YearMonth vi = YearMonth.parse(v.getCompetenciaInicio());
            YearMonth vf = YearMonth.parse(v.getCompetenciaFim());
            if (vi.isBefore(minComp)) {
                minComp = vi;
            }
            if (vf.isAfter(maxComp)) {
                maxComp = vf;
            }
        }
        YearMonth maxFechado = YearMonth.now().minusMonths(1);
        YearMonth fimReal = maxComp.isAfter(maxFechado) ? maxFechado : maxComp;
        Map<YearMonth, ContextoDreMes> realizadoPorMes = new LinkedHashMap<>();
        if (!fimReal.isBefore(minComp)) {
            List<ContextoDreMes> realList = contextoService.apurarSerieHistoricaDreMensal(
                    empresaId, currentFilialId, plan.isEscopoMultifilial() ? null : plan.getFilialId(),
                    plan.isEscopoMultifilial(), plan.getCentroCustoPadraoId(), minComp, fimReal);
            for (ContextoDreMes dm : realList) {
                realizadoPorMes.put(dm.competencia(), dm);
            }
        }

        List<DefinicaoLinhaDre> estrutura = contextoService.getEstruturaDre17Linhas();
        List<ForecastAcuraciaLinhaDTO> linhasAcuracia = avaliarAcuraciaVersao(alvo, estrutura, linhaDre, realizadoPorMes, empresaId);

        List<ForecastAcuraciaVersaoDTO> comparativoVersoes = new ArrayList<>();
        for (ForecastVersao v : versoes) {
            List<ForecastAcuraciaLinhaDTO> accV = (Objects.equals(v.getIdForecastVersao(), alvo.getIdForecastVersao()) && linhaDre == null)
                    ? linhasAcuracia
                    : avaliarAcuraciaVersao(v, estrutura, null, realizadoPorMes, empresaId);
            ForecastAcuraciaLinhaDTO l5 = accV.stream().filter(a -> a.numeroLinha() == 5).findFirst().orElse(null);
            ForecastAcuraciaLinhaDTO l17 = accV.stream().filter(a -> a.numeroLinha() == 17).findFirst().orElse(null);
            StatusConfiabilidadeIndicador stV = (l5 != null && l5.qtdCompetenciasAvaliadas() > 0)
                    ? l5.statusConfiabilidadeMape()
                    : StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
            comparativoVersoes.add(new ForecastAcuraciaVersaoDTO(
                    v.getIdForecastVersao(),
                    v.getNumeroVersao(),
                    v.getRotuloVersao(),
                    v.getStatus(),
                    v.getDataBaseCorte(),
                    l5 != null ? l5.qtdCompetenciasAvaliadas() : 0,
                    l5 != null ? l5.mae() : null,
                    l5 != null ? l5.mapePercentual() : null,
                    l17 != null ? l17.mae() : null,
                    l17 != null ? l17.viesMedio() : null,
                    stV));
        }

        List<String> compsAvaliadas = linhasAcuracia.stream()
                .flatMap(l -> l.serieMensal().stream())
                .map(c -> c.competencia())
                .distinct()
                .sorted()
                .toList();
        StatusConfiabilidadeIndicador stGeral = compsAvaliadas.isEmpty()
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.CALCULADO;
        List<String> lims = compsAvaliadas.isEmpty()
                ? List.of("Ainda nao existem competencias encerradas posteriores a data base de corte ("
                        + alvo.getDataBaseCorte() + ") para medir acuracia.")
                : List.of();

        return new ForecastAcuraciaResponseDTO(
                plan.getIdForecastPlanejamento(),
                alvo.getIdForecastVersao(),
                alvo.getDataBaseCorte(),
                compsAvaliadas,
                linhasAcuracia,
                comparativoVersoes,
                stGeral,
                lims);
    }

    @Transactional
    public ForecastDetalheResponseDTO exportarJsonAuditado(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastDetalheResponseDTO detalhe = detalhar(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
        auditPair("EXPORTACAO_FORECAST_JSON", "ForecastVersao", detalhe.versaoSelecionada().idForecastVersao(),
                actorLogin(request), null, "JSON",
                orderedMap("forecastId", forecastId), empresaId, currentFilialId, request, "Exportacao JSON do forecast");
        return detalhe;
    }

    @Transactional
    public String exportarCsv(
            Long forecastId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastDetalheResponseDTO detalhe = detalhar(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
        auditPair("EXPORTACAO_FORECAST_CSV", "ForecastVersao", detalhe.versaoSelecionada().idForecastVersao(),
                actorLogin(request), null, "CSV",
                orderedMap("forecastId", forecastId), empresaId, currentFilialId, request, "Exportacao CSV do forecast");

        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Planejamento;Versao;Cenario;MetodoPrincipal;LinhaDRE;Titulo;Competencia;Realista;Otimista;Pessimista;Personalizado;OrcadoAprovado;RealizadoRef;Confiabilidade\n");
        for (ForecastDreLinhaDTO linha : detalhe.projecao().dreProjetada17Linhas()) {
            for (ForecastCelulaMensalDTO m : linha.meses()) {
                sb.append(csvSafe(detalhe.planejamento().codigo())).append(';')
                        .append(csvSafe("v" + detalhe.versaoSelecionada().numeroVersao())).append(';')
                        .append(csvSafe(detalhe.versaoSelecionada().cenario().name())).append(';')
                        .append(csvSafe(linha.metodoAplicado().name())).append(';')
                        .append(linha.numeroLinha()).append(';')
                        .append(csvSafe(linha.titulo())).append(';')
                        .append(csvSafe(m.competenciaAnoMes())).append(';')
                        .append(fmtNumCsv(m.valorRealista())).append(';')
                        .append(fmtNumCsv(m.valorOtimista())).append(';')
                        .append(fmtNumCsv(m.valorPessimista())).append(';')
                        .append(fmtNumCsv(m.valorPersonalizado())).append(';')
                        .append(fmtNumCsv(m.valorOrcadoRef())).append(';')
                        .append(fmtNumCsv(m.valorRealizadoRef())).append(';')
                        .append(csvSafe(m.confiabilidade().name())).append('\n');
            }
        }
        return sb.toString();
    }

    // ---- Metodos internos ----

    private ForecastProjecaoCalculadaDTO calcularEPersistirVersao(
            ForecastPlanejamento plan,
            ForecastVersao versao,
            List<ForecastPremissa> premissas,
            Long empresaId,
            Long currentFilialId) {
        ForecastProjecaoCalculadaDTO proj = calcularProjecaoParaVersao(
                plan, versao, premissas, null, null, null, empresaId, currentFilialId);

        List<ForecastLinhaDreMensal> antigasDre = linhaDreRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscNumeroLinhaAsc(
                        versao.getIdForecastVersao(), empresaId);
        if (!antigasDre.isEmpty()) {
            linhaDreRepository.deleteAll(antigasDre);
            linhaDreRepository.flush();
        }
        List<ForecastFluxoNcgMensal> antigasFluxo = fluxoNcgRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAsc(
                        versao.getIdForecastVersao(), empresaId);
        if (!antigasFluxo.isEmpty()) {
            fluxoNcgRepository.deleteAll(antigasFluxo);
            fluxoNcgRepository.flush();
        }

        List<ForecastLinhaDreMensal> novasDre = new ArrayList<>();
        for (ForecastDreLinhaDTO linha : proj.dreProjetada17Linhas()) {
            for (ForecastCelulaMensalDTO c : linha.meses()) {
                ForecastLinhaDreMensal ent = new ForecastLinhaDreMensal();
                ent.setForecastVersaoId(versao.getIdForecastVersao());
                ent.setEmpresaId(empresaId);
                ent.setFilialId(versao.getFilialId());
                ent.setFilialAlocacaoId(plan.isEscopoMultifilial() ? null : plan.getFilialId());
                ent.setCentroCustoId(plan.getCentroCustoPadraoId());
                ent.setCompetenciaAnoMes(c.competenciaAnoMes());
                ent.setNumeroLinha(linha.numeroLinha());
                ent.setCodigoLinha(linha.codigoLinha());
                ent.setTituloLinha(linha.titulo());
                ent.setTipoLinha(linha.tipoLinha());
                ent.setValorRealista(c.valorRealista());
                ent.setValorOtimista(c.valorOtimista());
                ent.setValorPessimista(c.valorPessimista());
                ent.setValorPersonalizado(c.valorPersonalizado());
                ent.setValorOrcadoRef(c.valorOrcadoRef());
                ent.setValorRealizadoRef(c.valorRealizadoRef());
                ent.setMetodoSolicitado(linha.metodoSolicitado());
                ent.setMetodoAplicado(c.metodoAplicado() != null ? c.metodoAplicado() : linha.metodoAplicado());
                ent.setConfiabilidade(c.confiabilidade());
                ent.setBaseHistoricaMeses(linha.baseHistoricaMeses());
                ent.setExplicacaoCalculo(limitarTexto(c.explicacao(), 600));
                novasDre.add(ent);
            }
        }
        linhaDreRepository.saveAll(novasDre);

        List<ForecastFluxoNcgMensal> novasFluxo = new ArrayList<>();
        Map<String, ForecastNcgMensalDTO> ncgPorComp = new LinkedHashMap<>();
        for (ForecastNcgMensalDTO nc : proj.ncgMensal()) {
            ncgPorComp.put(nc.competenciaAnoMes(), nc);
        }
        for (ForecastFluxoCaixaMensalDTO fc : proj.fluxoCaixaMensal()) {
            ForecastNcgMensalDTO nc = ncgPorComp.get(fc.competenciaAnoMes());
            ForecastFluxoNcgMensal ent = new ForecastFluxoNcgMensal();
            ent.setForecastVersaoId(versao.getIdForecastVersao());
            ent.setEmpresaId(empresaId);
            ent.setFilialId(versao.getFilialId());
            ent.setFilialAlocacaoId(plan.isEscopoMultifilial() ? null : plan.getFilialId());
            ent.setCompetenciaAnoMes(fc.competenciaAnoMes());
            ent.setReceitaCompetenciaRef(fc.receitaCompetenciaRef());
            ent.setRecebimentosPrevistosTitulos(fc.recebimentosPrevistosTitulos());
            ent.setRecebimentosProjetadosNovasVendas(fc.recebimentosProjetadosNovasVendas());
            ent.setRecebimentosProjetadosTotal(fc.recebimentosProjetadosTotal());
            ent.setPagamentosPrevistosTitulos(fc.pagamentosPrevistosTitulos());
            ent.setPagamentosProjetadosNovosCustos(fc.pagamentosProjetadosNovosCustos());
            ent.setPagamentosProjetadosTotal(fc.pagamentosProjetadosTotal());
            ent.setGeracaoLiquidaCaixaProjetada(fc.geracaoLiquidaCaixaProjetada());
            ent.setSaldoCaixaProjetadoInicial(fc.saldoCaixaProjetadoInicial());
            ent.setSaldoCaixaProjetadoFinal(fc.saldoCaixaProjetadoFinal());
            if (nc != null) {
                ent.setPmrProjetado(nc.pmrProjetado());
                ent.setPmeProjetado(nc.pmeProjetado());
                ent.setPmpProjetado(nc.pmpProjetado());
                ent.setCicloFinanceiroProjetado(nc.cicloFinanceiroProjetado());
                ent.setContasReceberProjetado(nc.contasReceberProjetado());
                ent.setEstoquesProjetado(nc.estoquesProjetado());
                ent.setFornecedoresProjetado(nc.fornecedoresProjetado());
                ent.setNcgProjetada(nc.ncgProjetada());
                ent.setVariacaoNcg(nc.variacaoNcg());
                ent.setCglProjetado(nc.cglProjetado());
                ent.setSaldoTesourariaProjetado(nc.saldoTesourariaProjetado());
                ent.setRiscoCapitalGiro(nc.riscoCapitalGiro());
            }
            ent.setConfiabilidade(fc.confiabilidade());
            ent.setObservacaoCalculo(limitarTexto(fc.observacaoCalculo(), 500));
            novasFluxo.add(ent);
        }
        fluxoNcgRepository.saveAll(novasFluxo);

        versao.setConfiabilidadeGeral(proj.confiabilidadeGeral());
        versao.setLimitacoesJson(serializeStrict(proj.limitacoes()));
        versao.setReceitaBrutaProjetada(proj.receitaBrutaProjetada());
        versao.setDeducoesProjetadas(proj.deducoesProjetadas());
        versao.setReceitaLiquidaProjetada(proj.receitaLiquidaProjetada());
        versao.setCmvProjetado(proj.cmvProjetado());
        versao.setDespesasProjetadas(proj.despesasProjetadas());
        versao.setResultadoOperacionalProjetado(proj.resultadoOperacionalProjetado());
        versao.setLucroLiquidoProjetado(proj.lucroLiquidoProjetado());
        versao.setMargemLiquidaProjetadaPct(proj.margemLiquidaProjetadaPct());
        versao.setGeracaoCaixaAcumulada(proj.geracaoCaixaAcumulada());
        versao.setSaldoCaixaFinalProjetado(proj.saldoCaixaFinalProjetado());
        versao.setNcgFinalProjetada(proj.ncgFinalProjetada());
        versao.setSnapshotJson(serializeStrict(proj));
        versaoRepository.save(versao);

        return proj;
    }

    private ForecastProjecaoCalculadaDTO calcularProjecaoParaVersao(
            ForecastPlanejamento plan,
            ForecastVersao versao,
            List<ForecastPremissa> premissas,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId) {
        return calcularProjecaoParaVersao(plan, versao, premissas, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, plan.isEscopoMultifilial());
    }

    private ForecastProjecaoCalculadaDTO calcularProjecaoParaVersao(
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

    private List<ForecastPremissa> salvarPremissasVersao(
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

    private List<ForecastRegraLinhaInputDTO> extrairRegrasDePremissas(List<ForecastPremissa> premissas) {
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

    private List<ForecastAcuraciaLinhaDTO> avaliarAcuraciaVersao(
            ForecastVersao versao,
            List<DefinicaoLinhaDre> estrutura,
            Integer linhaFiltro,
            Map<YearMonth, ContextoDreMes> realizadoPorMes,
            Long empresaId) {
        List<ForecastLinhaDreMensal> linhasSalvas = linhaDreRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscNumeroLinhaAsc(
                        versao.getIdForecastVersao(), empresaId);
        Map<Integer, Map<YearMonth, BigDecimal>> mapa = new LinkedHashMap<>();
        for (ForecastLinhaDreMensal item : linhasSalvas) {
            BigDecimal val = switch (versao.getCenario()) {
                case OTIMISTA -> item.getValorOtimista();
                case PESSIMISTA -> item.getValorPessimista();
                case PERSONALIZADO -> item.getValorPersonalizado();
                default -> item.getValorRealista();
            };
            mapa.computeIfAbsent(item.getNumeroLinha(), ignored -> new LinkedHashMap<>())
                    .put(YearMonth.parse(item.getCompetenciaAnoMes()), val);
        }
        YearMonth corte = parseYm(versao.getDataBaseCorte());
        List<ForecastAcuraciaLinhaDTO> lista = new ArrayList<>();
        for (DefinicaoLinhaDre def : estrutura) {
            if (linhaFiltro != null && def.numero() != linhaFiltro) {
                continue;
            }
            Map<YearMonth, BigDecimal> mapLinha = mapa.getOrDefault(def.numero(), Map.of());
            lista.add(calculoEngine.calcularAcuraciaLinha(def, corte, mapLinha, realizadoPorMes));
        }
        return lista;
    }

    private ForecastPlanejamento carregarPlanejamentoEscopo(Long forecastId, Long empresaId, Long currentFilialId) {
        ForecastPlanejamento plan = planejamentoRepository
                .findByIdForecastPlanejamentoAndEmpresaId(forecastId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Forecast nao encontrado."));
        if (!plan.isEscopoMultifilial() && !Objects.equals(plan.getFilialId(), currentFilialId)) {
            throw new AccessDeniedException("Forecast pertence a outra filial fora do escopo.");
        }
        return plan;
    }

    private void validarEscopoMultifilialPlano(ForecastPlanejamento plan, HttpServletRequest request) {
        if (plan.isEscopoMultifilial() && !podeConsolidar(request)) {
            throw new AccessDeniedException(
                    "Forecast consolidado multi-filial exige perfil proprietario (DONO/SYSADMIN).");
        }
    }

    private boolean podeConsolidar(HttpServletRequest request) {
        return request == null
                || filialAccessGuardService == null
                || filialAccessGuardService.podeConsolidarMultiCnpj(request);
    }

    private ForecastVersao carregarVersaoEscopo(Long versaoId, Long forecastId, Long empresaId) {
        return versaoRepository
                .findByIdForecastVersaoAndForecastPlanejamentoIdAndEmpresaId(versaoId, forecastId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Versao de forecast nao encontrada."));
    }

    private Optional<ForecastVersao> resolverVersaoVigente(ForecastPlanejamento plan, Long empresaId) {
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

    private void validarMutabilidadeVersao(ForecastVersao versao, Long expectedVersion) {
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

    private void validarEscopoConsulta(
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

    private void validarRegrasInput(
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
            if (r.planoContaId() != null) {
                PlanoContasGerencial conta = contextoService.validarContaAnaliticaDoTenant(
                        empresaId, currentFilialId, filialAlvo, escopoMultifilial, r.planoContaId());
                if (conta.getGrupoDre() == GrupoDreGerencial.NAO_APLICAVEL_DRE) {
                    throw new IllegalArgumentException(
                            "Conta " + conta.getCodigo() + " nao pertence a DRE (use apenas contas operacionais/financeiras).");
                }
            }
            if (r.ajustesManuaisPorMes() != null) {
                for (Map.Entry<String, BigDecimal> entry : r.ajustesManuaisPorMes().entrySet()) {
                    parseYm(entry.getKey());
                    boolean sinalizada = r.numeroLinhaDre() != null && (r.numeroLinhaDre() == 12 || r.numeroLinhaDre() == 14);
                    if (!sinalizada && entry.getValue() != null && entry.getValue().compareTo(BigDecimal.ZERO) < 0) {
                        throw new IllegalArgumentException("Valor manual nao pode ser negativo em linha nao sinalizada.");
                    }
                }
            }
        }
    }

    private Collection<PlanoContasGerencial> carregarContasEscopo(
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

    private YearMonth resolverCompetenciaInicio(String competenciaInicio, int anoReferencia) {
        if (competenciaInicio != null && !competenciaInicio.isBlank()) {
            return parseYm(competenciaInicio);
        }
        YearMonth atual = YearMonth.now();
        return atual.getYear() == anoReferencia ? atual : YearMonth.of(anoReferencia, 1);
    }

    private YearMonth resolverDataBaseCorte(YearMonth inicioProjecao) {
        YearMonth ultimoFechado = YearMonth.now().minusMonths(1);
        YearMonth candidato = inicioProjecao.minusMonths(1);
        return candidato.isBefore(ultimoFechado) ? candidato : ultimoFechado;
    }

    private YearMonth parseYm(String raw) {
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

    private ForecastDetalheResponseDTO montarDetalheDto(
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

    private ForecastResumoDTO toResumoDto(ForecastPlanejamento p, ForecastVersao vigente) {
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

    private ForecastVersaoResumoDTO toVersaoResumoDto(ForecastVersao v) {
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

    private List<MetodoForecastOpcaoDTO> catalogoMetodos() {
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

    private List<TipoCenarioForecastOpcaoDTO> catalogoCenarios() {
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

    private void validarPremissasCenario(ForecastPremissasCenarioInputDTO premissasCenario) {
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

    private Map<String, Object> semIdempotencyCriar(CriarForecastRequestDTO body) {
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

    private Map<String, Object> orderedMap(Object... keyValues) {
        Map<String, Object> map = new TreeMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }

    private String sha256PayloadCanonico(Object canonical) {
        return sha256(serializeStrict(canonical));
    }

    private String serializeStrict(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Falha ao serializar estrutura canonica do forecast.", ex);
        }
    }

    private ForecastProjecaoCalculadaDTO desserializarSnapshot(String jsonStr) {
        try {
            return objectMapper.readValue(jsonStr, ForecastProjecaoCalculadaDTO.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Snapshot publicado de forecast corrompido ou ilegivel.", ex);
        }
    }

    private ForecastPremissasCenarioInputDTO desserializarPremissasCenario(String jsonStr) {
        if (jsonStr == null || jsonStr.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(jsonStr, ForecastPremissasCenarioInputDTO.class);
        } catch (JacksonException ex) {
            return null;
        }
    }

    private List<String> desserializarListaStrings(String jsonStr) {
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

    private String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest((raw == null ? "" : raw).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponivel.", e);
        }
    }

    private String resolveIdempotencyKey(String bodyKey, String headerKey) {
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

    private void auditPair(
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

    private String actorLogin(HttpServletRequest request) {
        String login = privacyGuardService.currentUserLogin(request);
        return (login == null || login.isBlank()) ? "sistema" : login;
    }

    private String csvSafe(String raw) {
        if (raw == null) {
            return "";
        }
        String normalized = raw.replace('\r', ' ').replace('\n', ' ');
        String trimmed = normalized.trim();
        boolean needsPrefix = !normalized.isEmpty() && isFormulaPrefix(normalized.charAt(0))
                || (!trimmed.isEmpty() && isFormulaPrefix(trimmed.charAt(0)));
        String guarded = needsPrefix ? "'" + normalized : normalized;
        return "\"" + guarded.replace("\"", "\"\"") + "\"";
    }

    private boolean isFormulaPrefix(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
    }

    private String fmtNumCsv(BigDecimal val) {
        return val == null ? "DADOS_INSUFICIENTES" : val.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String limitarTexto(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
