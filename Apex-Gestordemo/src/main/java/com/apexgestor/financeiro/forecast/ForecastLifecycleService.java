package com.apexgestor.financeiro.forecast;

import DTO.ArquivarForecastRequestDTO;
import DTO.AtualizarPremissasForecastRequestDTO;
import DTO.CriarForecastRequestDTO;
import DTO.CriarNovaVersaoForecastRequestDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastDetalheResponseDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRegraLinhaInputDTO;
import DTO.PublicarForecastRequestDTO;
import DTO.RecalcularForecastRequestDTO;
import Model.ForecastFluxoNcgMensal;
import Model.ForecastLinhaDreMensal;
import Model.ForecastPlanejamento;
import Model.ForecastPremissa;
import Model.ForecastVersao;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import Repository.ForecastFluxoNcgMensalRepository;
import Repository.ForecastLinhaDreMensalRepository;
import Repository.ForecastPlanejamentoRepository;
import Repository.ForecastPremissaRepository;
import Repository.ForecastVersaoRepository;
import Service.EstrategiaContextoFinanceiroService;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import Service.PrivacyGuardService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Orquestracao mutavel do ciclo de vida do Forecast: criacao, premissas, recalculo,
 * publicacao com snapshot SHA-256, arquivamento e derivacao de versoes.
 */
@Component
public class ForecastLifecycleService {

    private final ForecastPlanejamentoRepository planejamentoRepository;
    private final ForecastVersaoRepository versaoRepository;
    private final ForecastPremissaRepository premissaRepository;
    private final ForecastLinhaDreMensalRepository linhaDreRepository;
    private final ForecastFluxoNcgMensalRepository fluxoNcgRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final PrivacyGuardService privacyGuardService;
    private final ForecastSupport support;
    private final ForecastConsultaExportService consultaExportService;

    public ForecastLifecycleService(
            ForecastPlanejamentoRepository planejamentoRepository,
            ForecastVersaoRepository versaoRepository,
            ForecastPremissaRepository premissaRepository,
            ForecastLinhaDreMensalRepository linhaDreRepository,
            ForecastFluxoNcgMensalRepository fluxoNcgRepository,
            EstrategiaContextoFinanceiroService contextoService,
            PrivacyGuardService privacyGuardService,
            ForecastSupport support,
            ForecastConsultaExportService consultaExportService) {
        this.planejamentoRepository = planejamentoRepository;
        this.versaoRepository = versaoRepository;
        this.premissaRepository = premissaRepository;
        this.linhaDreRepository = linhaDreRepository;
        this.fluxoNcgRepository = fluxoNcgRepository;
        this.contextoService = contextoService;
        this.privacyGuardService = privacyGuardService;
        this.support = support;
        this.consultaExportService = consultaExportService;
    }

    public ForecastDetalheResponseDTO criar(
            CriarForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        String idemKey = support.resolveIdempotencyKey(body.idempotencyKey(), headerIdempotencyKey);
        String payloadHash = support.sha256PayloadCanonico(support.semIdempotencyCriar(body));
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
                return consultaExportService.detalhar(
                        prev.get().getIdForecastPlanejamento(), null, null, null, null,
                        empresaId, currentFilialId, request);
            }
        }

        String codigoNorm = body.codigo().trim().toUpperCase(Locale.ROOT);
        if (planejamentoRepository.existsByEmpresaIdAndFilialIdAndCodigo(empresaId, filialDona, codigoNorm)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Ja existe um forecast cadastrado com o codigo " + codigoNorm + ".");
        }

        support.validarPremissasCenario(body.premissasCenario());
        contextoService.validarCentroCustoDoTenant(
                empresaId, currentFilialId, filialDona, multifilial, body.centroCustoPadraoId());
        support.validarRegrasInput(body.regrasLinhas(), empresaId, currentFilialId, filialDona, multifilial);

        // P2: exige orcamentoReferenciaId quando versaoOrcamentoRefId e informada e nunca aceita fallback sem vinculo validado
        if (body.versaoOrcamentoRefId() != null && body.orcamentoReferenciaId() == null) {
            throw new IllegalArgumentException("versaoOrcamentoRefId exige orcamentoReferenciaId correspondente.");
        }

        Optional<ContextoOrcamentoAprovado> orcRef = contextoService.buscarOrcamentoAprovadoExercicio(
                empresaId,
                currentFilialId,
                filialDona,
                multifilial,
                body.centroCustoPadraoId(),
                body.orcamentoReferenciaId(),
                body.versaoOrcamentoRefId(),
                body.anoReferencia(),
                support.podeConsolidar(request));
        if ((body.orcamentoReferenciaId() != null || body.versaoOrcamentoRefId() != null) && orcRef.isEmpty()) {
            throw new IllegalArgumentException(
                    "O orcamento de referencia informado nao possui versao com status APROVADO.");
        }

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = support.actorLogin(request);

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
        plan.setOrcamentoReferenciaId(orcRef.map(ContextoOrcamentoAprovado::orcamentoId).orElse(null));
        plan.setIdempotencyKey(idemKey);
        plan.setIdempotencyPayloadHash(payloadHash);
        plan.setAtivo(true);
        plan.setCriadoPorUsuarioId(actorId);
        plan.setCriadoPor(actorLogin);
        plan.setAtualizadoPor(actorLogin);
        plan = planejamentoRepository.save(plan);

        YearMonth inicioProj = support.resolverCompetenciaInicio(body.competenciaInicio(), body.anoReferencia());
        YearMonth fimProj = inicioProj.plusMonths(body.horizonteMeses() - 1L);
        YearMonth corte = support.resolverDataBaseCorte(inicioProj);
        int janelaHist = body.janelaHistoricaMeses() == null ? ForecastSupport.DEFAULT_HISTORICO_MESES : body.janelaHistoricaMeses();

        ForecastVersao versao = new ForecastVersao();
        versao.setForecastPlanejamentoId(plan.getIdForecastPlanejamento());
        versao.setEmpresaId(empresaId);
        versao.setFilialId(filialDona);
        versao.setNumeroVersao(1);
        versao.setOrcamentoVersaoRefId(orcRef.map(ContextoOrcamentoAprovado::versaoId).orElse(null));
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
        versao.setPremissasCenarioJson(support.serializeStrict(body.premissasCenario()));
        versao.setObservacoes(body.observacoes() == null ? null : body.observacoes().trim());
        versao.setUsuarioGeradorId(actorId);
        versao.setUsuarioGeradorLogin(actorLogin);
        versao.setGeradoEm(LocalDateTime.now());
        versao = versaoRepository.save(versao);

        List<ForecastPremissa> premissasSalvas = support.salvarPremissasVersao(
                plan, versao, body.premissasCenario(), body.regrasLinhas(),
                "Criacao inicial do forecast " + plan.getCodigo(), actorId, actorLogin);

        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, versao, premissasSalvas, empresaId, currentFilialId);

        support.auditPair("FORECAST_CRIADO", "ForecastPlanejamento", plan.getIdForecastPlanejamento(),
                actorLogin, null, "v1/" + versao.getCenario().name() + "/" + versao.getMetodoPrincipal().name(),
                support.orderedMap("codigo", plan.getCodigo(), "horizonte", versao.getHorizonteMeses(),
                        "confiabilidade", versao.getConfiabilidadeGeral().name()),
                empresaId, currentFilialId, request, "Criacao de planejamento de forecast");

        return support.montarDetalheDto(plan, versao, List.of(versao), premissasSalvas, proj, request);
    }

    public ForecastDetalheResponseDTO atualizarPremissas(
            Long forecastId,
            Long versaoId,
            AtualizarPremissasForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        support.validarMutabilidadeVersao(versao, body.version());

        support.validarPremissasCenario(body.premissasCenario());
        support.validarRegrasInput(body.regrasLinhas(), empresaId, currentFilialId, plan.getFilialId(), plan.isEscopoMultifilial());

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = support.actorLogin(request);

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
            versao.setPremissasCenarioJson(support.serializeStrict(body.premissasCenario()));
        }
        versao.setUsuarioGeradorId(actorId);
        versao.setUsuarioGeradorLogin(actorLogin);
        versao.setGeradoEm(LocalDateTime.now());
        versao = versaoRepository.save(versao);

        ForecastPremissasCenarioInputDTO premCenario = body.premissasCenario() != null
                ? body.premissasCenario()
                : support.desserializarPremissasCenario(versao.getPremissasCenarioJson());

        List<ForecastPremissa> existentes = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        List<ForecastRegraLinhaInputDTO> regrasEfetivas = body.regrasLinhas() != null
                ? body.regrasLinhas()
                : support.extrairRegrasDePremissas(existentes);
        if (!existentes.isEmpty()) {
            premissaRepository.deleteAll(existentes);
            premissaRepository.flush();
        }

        List<ForecastPremissa> premissasSalvas = support.salvarPremissasVersao(
                plan, versao, premCenario, regrasEfetivas,
                body.justificativa().trim(), actorId, actorLogin);

        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, versao, premissasSalvas, empresaId, currentFilialId);

        plan.setAtualizadoPor(actorLogin);
        planejamentoRepository.save(plan);

        support.auditPair("FORECAST_PREMISSAS_ATUALIZADAS", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, null, versao.getMetodoPrincipal().name(),
                support.orderedMap("forecastId", plan.getIdForecastPlanejamento(), "versao", versao.getNumeroVersao(),
                        "qtdPremissas", premissasSalvas.size()),
                empresaId, currentFilialId, request, body.justificativa().trim());

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return support.montarDetalheDto(plan, versao, versoes, premissasSalvas, proj, request);
    }

    public ForecastDetalheResponseDTO recalcular(
            Long forecastId,
            Long versaoId,
            RecalcularForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        support.validarMutabilidadeVersao(versao, body == null ? null : body.version());

        String actorLogin = support.actorLogin(request);
        versao.setUsuarioGeradorId(privacyGuardService.currentUserId(request));
        versao.setUsuarioGeradorLogin(actorLogin);
        versao.setGeradoEm(LocalDateTime.now());
        versao = versaoRepository.save(versao);

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(plan, versao, premissas, empresaId, currentFilialId);

        support.auditPair("FORECAST_RECALCULADO", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, null, versao.getConfiabilidadeGeral().name(),
                support.orderedMap("forecastId", plan.getIdForecastPlanejamento(), "versao", versao.getNumeroVersao()),
                empresaId, currentFilialId, request,
                body != null && body.justificativa() != null ? body.justificativa() : "Recalculo de forecast");

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return support.montarDetalheDto(plan, versao, versoes, premissas, proj, request);
    }

    public ForecastDetalheResponseDTO publicar(
            Long forecastId,
            Long versaoId,
            PublicarForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        String idemKey = support.resolveIdempotencyKey(body.idempotencyKey(), headerIdempotencyKey);
        String payloadHash = support.sha256PayloadCanonico(support.orderedMap(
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
                return consultaExportService.detalhar(
                        plan.getIdForecastPlanejamento(), prevOpt.get().getIdForecastVersao(),
                        null, null, null, empresaId, currentFilialId, request);
            }
        }

        ForecastVersao versao = support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        support.validarMutabilidadeVersao(versao, body.version());

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = support.actorLogin(request);

        List<ForecastPremissa> premissas = premissaRepository
                .findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
                        versao.getIdForecastVersao(), empresaId);
        ForecastProjecaoCalculadaDTO proj = calcularEPersistirVersao(
                plan, versao, premissas, empresaId, currentFilialId);

        String snapshotJson = support.serializeStrict(proj);
        String snapHash = support.sha256(snapshotJson);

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

        support.auditPair("FORECAST_PUBLICADO", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, StatusVersaoForecast.RASCUNHO.name(), StatusVersaoForecast.PUBLICADO.name(),
                support.orderedMap("forecastId", plan.getIdForecastPlanejamento(), "snapshotHash", snapHash,
                        "dataBaseCorte", versao.getDataBaseCorte()),
                empresaId, currentFilialId, request, body.justificativa().trim());

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return support.montarDetalheDto(plan, versao, versoes, premissas, proj, request);
    }

    public ForecastDetalheResponseDTO arquivar(
            Long forecastId,
            Long versaoId,
            ArquivarForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        ForecastVersao versao = support.carregarVersaoEscopo(versaoId, plan.getIdForecastPlanejamento(), empresaId);
        if (body == null || body.version() == null || !Objects.equals(body.version(), versao.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Versao desatualizada (conflito de concorrencia).");
        }
        if (versao.getStatus() == StatusVersaoForecast.ARQUIVADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Versao ja se encontra arquivada.");
        }
        String anterior = versao.getStatus().name();
        String actorLogin = support.actorLogin(request);
        versao.setStatus(StatusVersaoForecast.ARQUIVADO);
        versao = versaoRepository.save(versao);

        if (Objects.equals(plan.getVersaoPublicadaId(), versao.getIdForecastVersao())) {
            plan.setVersaoPublicadaId(null);
            plan.setAtualizadoPor(actorLogin);
            planejamentoRepository.save(plan);
        }

        support.auditPair("FORECAST_ARQUIVADO", "ForecastVersao", versao.getIdForecastVersao(),
                actorLogin, anterior, StatusVersaoForecast.ARQUIVADO.name(),
                support.orderedMap("forecastId", plan.getIdForecastPlanejamento()),
                empresaId, currentFilialId, request, body.justificativa().trim());

        return consultaExportService.detalhar(
                plan.getIdForecastPlanejamento(), versao.getIdForecastVersao(),
                null, null, null, empresaId, currentFilialId, request);
    }

    public ForecastDetalheResponseDTO criarNovaVersao(
            Long forecastId,
            CriarNovaVersaoForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        ForecastPlanejamento plan = support.carregarPlanejamentoEscopo(forecastId, empresaId, currentFilialId);
        support.validarEscopoMultifilialPlano(plan, request);
        String idemKey = support.resolveIdempotencyKey(body == null ? null : body.idempotencyKey(), headerIdempotencyKey);
        String payloadHash = support.sha256PayloadCanonico(body == null
                ? support.orderedMap("forecastId", forecastId)
                : support.orderedMap(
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
                return consultaExportService.detalhar(
                        plan.getIdForecastPlanejamento(), prevOpt.get().getIdForecastVersao(),
                        null, null, null, empresaId, currentFilialId, request);
            }
        }

        ForecastVersao origem = (body != null && body.versaoOrigemId() != null)
                ? support.carregarVersaoEscopo(body.versaoOrigemId(), plan.getIdForecastPlanejamento(), empresaId)
                : support.resolverVersaoVigente(plan, empresaId)
                        .orElseThrow(() -> new EntityNotFoundException("Versao de origem nao encontrada."));

        int proxNumero = versaoRepository
                .findTopByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
                        plan.getIdForecastPlanejamento(), empresaId)
                .map(v -> v.getNumeroVersao() + 1)
                .orElse(1);

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = support.actorLogin(request);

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
        nova.setDataBaseCorte(YearMonth.now().minusMonths(1).isBefore(support.parseYm(origem.getCompetenciaInicio()))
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

        support.auditPair("FORECAST_NOVA_VERSAO", "ForecastVersao", nova.getIdForecastVersao(),
                actorLogin, "v" + origem.getNumeroVersao(), "v" + nova.getNumeroVersao(),
                support.orderedMap("forecastId", plan.getIdForecastPlanejamento(), "cenario", nova.getCenario().name()),
                empresaId, currentFilialId, request,
                body != null && body.justificativa() != null ? body.justificativa() : "Nova versao derivada");

        List<ForecastVersao> versoes = versaoRepository
                .findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(plan.getIdForecastPlanejamento(), empresaId);
        return support.montarDetalheDto(plan, nova, versoes, premissasSalvas, proj, request);
    }

    private ForecastProjecaoCalculadaDTO calcularEPersistirVersao(
            ForecastPlanejamento plan,
            ForecastVersao versao,
            List<ForecastPremissa> premissas,
            Long empresaId,
            Long currentFilialId) {
        ForecastProjecaoCalculadaDTO proj = support.calcularProjecaoParaVersao(
                plan, versao, premissas, null, null, null, empresaId, currentFilialId,
                plan.isEscopoMultifilial());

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
                ent.setExplicacaoCalculo(support.limitarTexto(c.explicacao(), 600));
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
            ent.setObservacaoCalculo(support.limitarTexto(fc.observacaoCalculo(), 500));
            novasFluxo.add(ent);
        }
        fluxoNcgRepository.saveAll(novasFluxo);

        versao.setConfiabilidadeGeral(proj.confiabilidadeGeral());
        versao.setLimitacoesJson(support.serializeStrict(proj.limitacoes()));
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
        versao.setSnapshotJson(support.serializeStrict(proj));
        versaoRepository.save(versao);

        return proj;
    }
}
