package com.apexgestor.financeiro.orcamento;

import DTO.AtualizarItensOrcamentoRequestDTO;
import DTO.CriarNovaVersaoOrcamentoRequestDTO;
import DTO.CriarOrcamentoRequestDTO;
import DTO.GerarBaseOrcamentoRequestDTO;
import DTO.OrcamentoDetalheResponseDTO;
import DTO.OrcamentoItemInputDTO;
import DTO.TransicaoOrcamentoRequestDTO;
import DTO.ValidacaoSegregacaoResponseDTO;
import Model.AcaoOrcamentoAprovacao;
import Model.CentroCusto;
import Model.Filial;
import Model.OrcamentoAprovacao;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.OrcamentoVersao;
import Model.PlanoContasGerencial;
import Model.StatusVersaoOrcamento;
import Repository.CentroCustoRepository;
import Repository.FilialRepository;
import Repository.OrcamentoAprovacaoRepository;
import Repository.OrcamentoEmpresarialRepository;
import Repository.OrcamentoItemRepository;
import Repository.OrcamentoVersaoRepository;
import Service.AuthorizationService;
import Service.EstrategiaContextoFinanceiroService;
import Service.OrcamentoCalculoService;
import Service.OrcamentoCalculoService.TotaisVersao;
import Service.PrivacyGuardService;
import Service.SegregacaoFuncoesService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.financeiro.orcamento.OrcamentoBaseHistoricaGenerator.PeriodoOrcamento;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Orquestrador transacional do ciclo de vida, workflow de aprovacao e persistencia de versoes/itens do Orcamento.
 */
@Component
public class OrcamentoLifecycleWorkflowService {

    private static final int MIN_PARECER_LENGTH = 10;
    private static final int MAX_IDEMPOTENCY_LEN = 128;

    private final OrcamentoEmpresarialRepository orcamentoRepository;
    private final OrcamentoVersaoRepository versaoRepository;
    private final OrcamentoItemRepository itemRepository;
    private final OrcamentoAprovacaoRepository aprovacaoRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final FilialRepository filialRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final OrcamentoCalculoService calculoService;
    private final SegregacaoFuncoesService segregacaoFuncoesService;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final ObjectMapper objectMapper;
    private final OrcamentoSupport support;
    private final OrcamentoBaseHistoricaGenerator baseHistoricaGenerator;
    private final OrcamentoConsultaExportService consultaExportService;

    public OrcamentoLifecycleWorkflowService(
            OrcamentoEmpresarialRepository orcamentoRepository,
            OrcamentoVersaoRepository versaoRepository,
            OrcamentoItemRepository itemRepository,
            OrcamentoAprovacaoRepository aprovacaoRepository,
            CentroCustoRepository centroCustoRepository,
            FilialRepository filialRepository,
            EstrategiaContextoFinanceiroService contextoService,
            OrcamentoCalculoService calculoService,
            SegregacaoFuncoesService segregacaoFuncoesService,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            ObjectMapper objectMapper,
            OrcamentoSupport support,
            OrcamentoBaseHistoricaGenerator baseHistoricaGenerator,
            OrcamentoConsultaExportService consultaExportService) {
        this.orcamentoRepository = orcamentoRepository;
        this.versaoRepository = versaoRepository;
        this.itemRepository = itemRepository;
        this.aprovacaoRepository = aprovacaoRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.filialRepository = filialRepository;
        this.contextoService = contextoService;
        this.calculoService = calculoService;
        this.segregacaoFuncoesService = segregacaoFuncoesService;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.objectMapper = objectMapper;
        this.support = support;
        this.baseHistoricaGenerator = baseHistoricaGenerator;
        this.consultaExportService = consultaExportService;
    }

    public OrcamentoDetalheResponseDTO criarOrcamento(
            CriarOrcamentoRequestDTO body,
            String headerIdemKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        String idempotencyKey = resolveIdempotencyKey(body.idempotencyKey(), headerIdemKey);
        String payloadHash = sha256(serializeSafe(body));

        if (idempotencyKey != null) {
            Optional<OrcamentoEmpresarial> existente = orcamentoRepository
                    .findByIdempotencyKeyAndEmpresaIdAndFilialId(idempotencyKey, empresaId, currentFilialId);
            if (existente.isPresent()) {
                if (!Objects.equals(payloadHash, existente.get().getIdempotencyPayloadHash())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outro payload na criacao de orcamento.");
                }
                return consultaExportService.buscarDetalheInterno(
                        existente.get().getIdOrcamento(), null, empresaId, currentFilialId, request, false);
            }
        }

        String codigo = body.codigo().trim().toUpperCase(Locale.ROOT);
        if (orcamentoRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, currentFilialId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ja existe um orcamento cadastrado com o codigo " + codigo + ".");
        }

        PeriodoOrcamento periodo = baseHistoricaGenerator.resolverPeriodo(
                body.periodicidade(), body.anoReferencia(), body.periodoReferencia());
        if (support.isPeriodoIntegralmenteEncerrado(
                empresaId, currentFilialId, periodo.ano(), periodo.mesInicio(), periodo.mesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Periodo historico ja encerrado nao permite criacao retroativa de orcamento.");
        }

        boolean escopoMultifilial = Boolean.TRUE.equals(body.escopoMultifilial());
        validarCentroCustoTenant(body.centroCustoPadraoId(), empresaId, currentFilialId, escopoMultifilial);

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = support.actorLogin(request);

        OrcamentoEmpresarial orc = new OrcamentoEmpresarial();
        orc.setEmpresaId(empresaId);
        orc.setFilialId(currentFilialId);
        orc.setCodigo(codigo);
        orc.setNome(body.nome().trim());
        orc.setDescricao(support.trimOrNull(body.descricao()));
        orc.setPeriodicidade(body.periodicidade());
        orc.setAnoReferencia(periodo.ano());
        orc.setMesInicio(periodo.mesInicio());
        orc.setMesFim(periodo.mesFim());
        orc.setDataInicio(periodo.dataInicio());
        orc.setDataFim(periodo.dataFim());
        orc.setEscopoMultifilial(escopoMultifilial);
        orc.setCentroCustoPadraoId(body.centroCustoPadraoId());
        orc.setIdempotencyKey(idempotencyKey);
        orc.setIdempotencyPayloadHash(idempotencyKey == null ? null : payloadHash);
        orc.setAtivo(true);
        orc.setCriadoPorUsuarioId(actorId);
        orc.setCriadoPor(actorLogin);

        OrcamentoEmpresarial salvoOrc = orcamentoRepository.save(orc);

        OrcamentoVersao v1 = new OrcamentoVersao();
        v1.setOrcamentoId(salvoOrc.getIdOrcamento());
        v1.setEmpresaId(empresaId);
        v1.setFilialId(currentFilialId);
        v1.setNumeroVersao(1);
        v1.setRotuloVersao("v1 - Baseline Inicial");
        v1.setStatus(StatusVersaoOrcamento.RASCUNHO);
        v1.setCriadoPorUsuarioId(actorId);
        v1.setCriadoPor(actorLogin);
        OrcamentoVersao salvaVersao = versaoRepository.save(v1);

        List<OrcamentoItemInputDTO> itensIniciais = body.itens();
        if (Boolean.TRUE.equals(body.preencherBaseHistorica()) && (itensIniciais == null || itensIniciais.isEmpty())) {
            itensIniciais = baseHistoricaGenerator.gerarItensBaseHistorica(
                    salvoOrc,
                    salvoOrc.getAnoReferencia() - 1,
                    body.percentualAjusteBaseHistorica(),
                    empresaId,
                    currentFilialId);
        }

        if (itensIniciais != null && !itensIniciais.isEmpty()) {
            persistirItensValidando(salvoOrc, salvaVersao, itensIniciais, List.of(), empresaId, currentFilialId);
        }

        support.auditPair(
                "ORCAMENTO_CRIADO",
                "OrcamentoEmpresarial",
                salvoOrc.getIdOrcamento(),
                actorLogin,
                null,
                "codigo=" + salvoOrc.getCodigo() + ";periodicidade=" + salvoOrc.getPeriodicidade()
                        + ";ano=" + salvoOrc.getAnoReferencia(),
                Map.of(
                        "codigo", salvoOrc.getCodigo(),
                        "periodicidade", salvoOrc.getPeriodicidade().name(),
                        "dataInicio", salvoOrc.getDataInicio().toString(),
                        "dataFim", salvoOrc.getDataFim().toString()),
                empresaId,
                currentFilialId,
                request,
                "Criacao do orcamento empresarial " + salvoOrc.getCodigo() + ".");

        return consultaExportService.buscarDetalheInterno(
                salvoOrc.getIdOrcamento(), salvaVersao.getIdOrcamentoVersao(), empresaId, currentFilialId, request, false);
    }

    public OrcamentoDetalheResponseDTO atualizarItens(
            Long orcamentoId,
            Long versaoId,
            AtualizarItensOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = support.localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        support.validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        OrcamentoVersao versao = support.localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId);

        validarVersaoMutavel(versao, body.version());
        if (support.isPeriodoIntegralmenteEncerrado(
                empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Periodo historico ja encerrado nao pode ser alterado.");
        }

        List<OrcamentoItem> anteriores = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        versao.getIdOrcamentoVersao(), empresaId);

        if (body.justificativaRevisao() != null && !body.justificativaRevisao().isBlank()) {
            versao.setJustificativaRevisao(body.justificativaRevisao().trim());
        }

        persistirItensValidando(orc, versao, body.itens(), anteriores, empresaId, currentFilialId);

        support.auditPair(
                "ORCAMENTO_ITENS_ATUALIZADOS",
                "OrcamentoVersao",
                versao.getIdOrcamentoVersao(),
                support.actorLogin(request),
                "itens=" + anteriores.size(),
                "itens=" + body.itens().size() + ";resultado=" + versao.getResultadoLiquidoOrcado(),
                Map.of(
                        "orcamentoId", orc.getIdOrcamento(),
                        "versao", versao.getNumeroVersao(),
                        "totalDespesas", versao.getTotalDespesasOrcadas(),
                        "resultadoLiquido", versao.getResultadoLiquidoOrcado()),
                empresaId,
                currentFilialId,
                request,
                "Atualizacao de itens da versao v" + versao.getNumeroVersao() + " do orcamento " + orc.getCodigo() + ".");

        return consultaExportService.buscarDetalheInterno(
                orc.getIdOrcamento(), versao.getIdOrcamentoVersao(), empresaId, currentFilialId, request, false);
    }

    public OrcamentoDetalheResponseDTO gerarBaseHistorica(
            Long orcamentoId,
            Long versaoId,
            GerarBaseOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = support.localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        support.validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        OrcamentoVersao versao = support.localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId);

        validarVersaoMutavel(versao, body.version());
        if (support.isPeriodoIntegralmenteEncerrado(
                empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Periodo historico ja encerrado nao permite alteracao de base.");
        }

        int anoHist = body.anoHistoricoReferencia() != null
                ? body.anoHistoricoReferencia()
                : orc.getAnoReferencia() - 1;
        List<OrcamentoItemInputDTO> gerados = baseHistoricaGenerator.gerarItensBaseHistorica(
                orc, anoHist, body.percentualAjuste(), empresaId, currentFilialId);

        List<OrcamentoItem> anteriores = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        versao.getIdOrcamentoVersao(), empresaId);

        List<OrcamentoItemInputDTO> consolidados = baseHistoricaGenerator.mesclarItensBaseHistorica(
                orc,
                anteriores,
                gerados,
                Boolean.TRUE.equals(body.substituirItensExistentes()),
                empresaId,
                currentFilialId);

        persistirItensValidando(orc, versao, consolidados, anteriores, empresaId, currentFilialId);

        support.auditPair(
                "ORCAMENTO_BASE_HISTORICA_GERADA",
                "OrcamentoVersao",
                versao.getIdOrcamentoVersao(),
                support.actorLogin(request),
                null,
                "anoHist=" + anoHist + ";itensGerados=" + gerados.size(),
                Map.of("anoHistorico", anoHist, "ajustePct", body.percentualAjuste() == null ? BigDecimal.ZERO : body.percentualAjuste()),
                empresaId,
                currentFilialId,
                request,
                "Geracao de base orcamentaria historica pela DRE do ano " + anoHist + ".");

        return consultaExportService.buscarDetalheInterno(
                orc.getIdOrcamento(), versao.getIdOrcamentoVersao(), empresaId, currentFilialId, request, false);
    }

    public OrcamentoDetalheResponseDTO executarTransicao(
            Long orcamentoId,
            Long versaoId,
            TransicaoOrcamentoRequestDTO body,
            String headerIdemKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        AcaoOrcamentoAprovacao acao = body.acao();
        exigirPermissaoTransicao(acao, request);

        OrcamentoEmpresarial orc = support.localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        support.validarEscopoMultifilialOrcamento(orc, currentFilialId, request, true);
        OrcamentoVersao versao = support.localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId);

        Long actorId = privacyGuardService.currentUserId(request);
        String idempotencyKey = resolveIdempotencyKey(body.idempotencyKey(), headerIdemKey);
        if (idempotencyKey != null) {
            Optional<OrcamentoAprovacao> prevOpt = aprovacaoRepository
                    .findFirstByOrcamentoVersaoIdAndEmpresaIdAndIdempotencyKeyOrderByIdOrcamentoAprovacaoDesc(
                            versao.getIdOrcamentoVersao(), empresaId, idempotencyKey);
            if (prevOpt.isPresent()) {
                OrcamentoAprovacao prev = prevOpt.get();
                if (prev.getAcao() != acao || !Objects.equals(prev.getUsuarioId(), actorId)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada com outra acao ou usuario de workflow.");
                }
                if (versao.getStatus() != prev.getStatusNovo()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Idempotency-Key ja utilizada em ciclo anterior desta versao; utilize uma nova chave.");
                }
                return consultaExportService.buscarDetalheInterno(
                        orc.getIdOrcamento(), versao.getIdOrcamentoVersao(), empresaId, currentFilialId, request, true);
            }
        }

        validarOptimisticVersion(versao, body.version());

        String actorLogin = support.actorLogin(request);
        String actorRole = privacyGuardService.currentRoles(request).stream().findFirst().orElse("ROLE_USER");
        StatusVersaoOrcamento statusAnterior = versao.getStatus();
        boolean autoaprovacaoUnipessoal = false;

        List<OrcamentoItem> itens = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        versao.getIdOrcamentoVersao(), empresaId);

        switch (acao) {
            case SUBMETIDO -> {
                if (statusAnterior != StatusVersaoOrcamento.RASCUNHO && statusAnterior != StatusVersaoOrcamento.REJEITADO) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Somente versoes em RASCUNHO ou REJEITADO podem ser submetidas para aprovacao.");
                }
                if (support.isPeriodoIntegralmenteEncerrado(
                        empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Nao e possivel submeter orcamento de periodo ja encerrado.");
                }
                if (itens.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Adicione ao menos um item de plano de contas antes de submeter o orcamento.");
                }
                if (actorId == null || actorId <= 0) {
                    throw new AccessDeniedException("Token autenticado sem identificador de usuario (uid) para rastreabilidade.");
                }
                versao.setStatus(StatusVersaoOrcamento.SUBMETIDO);
                versao.setSubmetidoPorUsuarioId(actorId);
                versao.setSubmetidoPor(actorLogin);
                versao.setSubmetidoEm(LocalDateTime.now());
            }
            case REABERTO -> {
                if (statusAnterior != StatusVersaoOrcamento.REJEITADO) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Somente versoes REJEITADO podem retornar para RASCUNHO; versoes aprovadas exigem nova versao formal.");
                }
                if (support.isPeriodoIntegralmenteEncerrado(
                        empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Nao e possivel reabrir orcamento de periodo historico encerrado.");
                }
                versao.setStatus(StatusVersaoOrcamento.RASCUNHO);
            }
            case APROVADO -> {
                if (statusAnterior != StatusVersaoOrcamento.SUBMETIDO) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Somente versoes SUBMETIDO podem ser aprovadas.");
                }
                ValidacaoSegregacaoResponseDTO sod = segregacaoFuncoesService.validarAprovacaoInterna(
                        SegregacaoFuncoesService.DOMINIO_ORCAMENTO,
                        versao.getSubmetidoPorUsuarioId(),
                        versao.getTotalDespesasOrcadas(),
                        body.parecer(),
                        orc.getFilialId(),
                        request);
                autoaprovacaoUnipessoal = sod.autoaprovacaoUnipessoal();

                arquivarVersaoAprovadaAnteriorSeHouver(orc, versao, actorId, actorLogin, actorRole, request);

                String snapshotJson = gerarSnapshotJson(orc, versao, itens);
                String snapshotHash = sha256(snapshotJson);

                versao.setStatus(StatusVersaoOrcamento.APROVADO);
                versao.setAprovadoPorUsuarioId(actorId);
                versao.setAprovadoPor(actorLogin);
                versao.setAprovadoEm(LocalDateTime.now());
                versao.setSnapshotJson(snapshotJson);
                versao.setSnapshotHash(snapshotHash);

                orc.setVersaoVigenteId(versao.getIdOrcamentoVersao());
                orcamentoRepository.save(orc);
            }
            case REJEITADO -> {
                if (statusAnterior != StatusVersaoOrcamento.SUBMETIDO) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Somente versoes SUBMETIDO podem ser rejeitadas.");
                }
                if (body.parecer() == null || body.parecer().trim().length() < MIN_PARECER_LENGTH) {
                    throw new IllegalArgumentException(
                            "Rejeicao orçamentaria exige parecer formal com no minimo 10 caracteres.");
                }
                versao.setStatus(StatusVersaoOrcamento.REJEITADO);
            }
            case ARQUIVADO -> {
                if (statusAnterior == StatusVersaoOrcamento.ARQUIVADO) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Versao ja se encontra arquivada.");
                }
                versao.setStatus(StatusVersaoOrcamento.ARQUIVADO);
                if (Objects.equals(orc.getVersaoVigenteId(), versao.getIdOrcamentoVersao())) {
                    orc.setVersaoVigenteId(null);
                    orcamentoRepository.save(orc);
                }
            }
        }

        OrcamentoVersao versaoSalva = versaoRepository.save(versao);

        OrcamentoAprovacao logAprovacao = new OrcamentoAprovacao();
        logAprovacao.setOrcamentoId(orc.getIdOrcamento());
        logAprovacao.setOrcamentoVersaoId(versaoSalva.getIdOrcamentoVersao());
        logAprovacao.setEmpresaId(empresaId);
        logAprovacao.setFilialId(orc.getFilialId());
        logAprovacao.setAcao(acao);
        logAprovacao.setStatusAnterior(statusAnterior);
        logAprovacao.setStatusNovo(versaoSalva.getStatus());
        logAprovacao.setUsuarioId(actorId);
        logAprovacao.setUsuarioLogin(actorLogin);
        logAprovacao.setPapelUsuario(actorRole);
        logAprovacao.setParecer(support.trimOrNull(body.parecer()));
        logAprovacao.setAutoaprovacaoUnipessoal(autoaprovacaoUnipessoal);
        logAprovacao.setSnapshotHash(versaoSalva.getSnapshotHash());
        logAprovacao.setTraceId(support.resolveTraceId(request));
        logAprovacao.setIdempotencyKey(idempotencyKey);
        aprovacaoRepository.save(logAprovacao);

        support.auditPair(
                "ORCAMENTO_" + acao.name(),
                "OrcamentoVersao",
                versaoSalva.getIdOrcamentoVersao(),
                actorLogin,
                "status=" + statusAnterior,
                "status=" + versaoSalva.getStatus() + ";hash=" + versaoSalva.getSnapshotHash(),
                Map.of(
                        "orcamentoId", orc.getIdOrcamento(),
                        "versao", versaoSalva.getNumeroVersao(),
                        "autoaprovacaoUnipessoal", autoaprovacaoUnipessoal,
                        "snapshotHash", versaoSalva.getSnapshotHash() == null ? "" : versaoSalva.getSnapshotHash()),
                empresaId,
                currentFilialId,
                request,
                support.trimOrNull(body.parecer()) != null ? body.parecer().trim() : "Transicao " + acao.name());

        return consultaExportService.buscarDetalheInterno(
                orc.getIdOrcamento(), versaoSalva.getIdOrcamentoVersao(), empresaId, currentFilialId, request, true);
    }

    public OrcamentoDetalheResponseDTO criarNovaVersao(
            Long orcamentoId,
            CriarNovaVersaoOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = support.localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        support.validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        if (support.isPeriodoIntegralmenteEncerrado(
                empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel criar revisao de orcamento para periodo integralmente encerrado.");
        }

        List<OrcamentoVersao> existentes = versaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(orc.getIdOrcamento(), empresaId);
        if (existentes.isEmpty()) {
            throw new EntityNotFoundException("Nenhuma versao base encontrada para clonar.");
        }

        OrcamentoVersao base = body.versaoOrigemId() != null
                ? support.localizarVersaoTenant(body.versaoOrigemId(), orc.getIdOrcamento(), empresaId)
                : support.resolverVersaoReferencia(orc, existentes);

        int proximoNumero = existentes.stream().mapToInt(OrcamentoVersao::getNumeroVersao).max().orElse(0) + 1;
        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = support.actorLogin(request);

        OrcamentoVersao nova = new OrcamentoVersao();
        nova.setOrcamentoId(orc.getIdOrcamento());
        nova.setEmpresaId(empresaId);
        nova.setFilialId(orc.getFilialId());
        nova.setNumeroVersao(proximoNumero);
        nova.setVersaoOrigemId(base.getIdOrcamentoVersao());
        nova.setRotuloVersao(body.rotuloVersao() != null && !body.rotuloVersao().isBlank()
                ? body.rotuloVersao().trim()
                : "v" + proximoNumero + " - Revisao Formal");
        nova.setJustificativaRevisao(support.trimOrNull(body.justificativaRevisao()));
        nova.setStatus(StatusVersaoOrcamento.RASCUNHO);
        nova.setCriadoPorUsuarioId(actorId);
        nova.setCriadoPor(actorLogin);
        OrcamentoVersao novaSalva = versaoRepository.save(nova);

        List<OrcamentoItem> itensBase = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        base.getIdOrcamentoVersao(), empresaId);

        List<OrcamentoItem> clones = new ArrayList<>(itensBase.size());
        for (OrcamentoItem orig : itensBase) {
            OrcamentoItem clone = new OrcamentoItem();
            clone.setOrcamentoVersaoId(novaSalva.getIdOrcamentoVersao());
            clone.setEmpresaId(empresaId);
            clone.setFilialId(orc.getFilialId());
            clone.setFilialAlocacaoId(orig.getFilialAlocacaoId());
            clone.setFilialAlocacaoChave(orig.getFilialAlocacaoChave());
            clone.setPlanoContaId(orig.getPlanoContaId());
            clone.setCentroCustoId(orig.getCentroCustoId());
            clone.setCentroCustoChave(orig.getCentroCustoChave());
            clone.setCompetenciaAnoMes(orig.getCompetenciaAnoMes());
            clone.setValorOrcado(orig.getValorOrcado());
            clone.setObservacao(orig.getObservacao());
            clones.add(clone);
        }
        if (!clones.isEmpty()) {
            itemRepository.saveAll(clones);
        }
        recalcularETotaisVersao(orc, novaSalva, clones, empresaId);

        support.auditPair(
                "ORCAMENTO_NOVA_VERSAO",
                "OrcamentoVersao",
                novaSalva.getIdOrcamentoVersao(),
                actorLogin,
                "versaoOrigem=v" + base.getNumeroVersao(),
                "novaVersao=v" + novaSalva.getNumeroVersao() + ";status=RASCUNHO",
                Map.of(
                        "orcamentoId", orc.getIdOrcamento(),
                        "versaoOrigemId", base.getIdOrcamentoVersao(),
                        "numeroVersao", novaSalva.getNumeroVersao()),
                empresaId,
                currentFilialId,
                request,
                support.trimOrNull(body.justificativaRevisao()) != null
                        ? body.justificativaRevisao().trim()
                        : "Criacao de revisao formal v" + novaSalva.getNumeroVersao());

        return consultaExportService.buscarDetalheInterno(
                orc.getIdOrcamento(), novaSalva.getIdOrcamentoVersao(), empresaId, currentFilialId, request, false);
    }

    public void validarCentroCustoTenant(
            Long centroCustoId,
            Long empresaId,
            Long currentFilialId,
            boolean escopoMultifilial) {
        if (centroCustoId == null) {
            return;
        }
        CentroCusto cc = centroCustoRepository.findById(centroCustoId)
                .orElseThrow(() -> new EntityNotFoundException("Centro de custo nao encontrado."));
        if (!Objects.equals(cc.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Centro de custo nao pertence a empresa ativa.");
        }
        if (!escopoMultifilial && cc.getFilialId() != null && !Objects.equals(cc.getFilialId(), currentFilialId)) {
            throw new AccessDeniedException("Centro de custo exclusivo de outra filial fora do escopo do orcamento.");
        }
    }

    private void persistirItensValidando(
            OrcamentoEmpresarial orc,
            OrcamentoVersao versao,
            List<OrcamentoItemInputDTO> inputs,
            List<OrcamentoItem> anteriores,
            Long empresaId,
            Long currentFilialId) {
        Map<Long, String> nomesFiliais = contextoService.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, PlanoContasGerencial> contasPorId = contextoService.carregarContasPorId(empresaId, nomesFiliais.keySet());
        Map<Long, Set<Long>> filhasPorConta = mapearFilhasPorConta(contasPorId);
        Map<Long, CentroCusto> centrosPorId = contextoService.carregarCentrosCustoPorId(empresaId, nomesFiliais.keySet());

        Map<String, BigDecimal> mapaAnteriores = mapearValoresPorChave(anteriores);
        Map<String, BigDecimal> novosEncerrados = new LinkedHashMap<>();

        Set<String> chavesVistas = new LinkedHashSet<>();
        List<OrcamentoItem> entidades = new ArrayList<>(inputs.size());

        for (OrcamentoItemInputDTO in : inputs) {
            PlanoContasGerencial conta = contasPorId.get(in.planoContaId());
            if (conta == null || !Objects.equals(conta.getEmpresaId(), empresaId)) {
                throw new IllegalArgumentException("Conta gerencial invalida ou fora da empresa ativa: " + in.planoContaId());
            }
            if (!conta.isAceitaLancamento() || !filhasPorConta.getOrDefault(conta.getIdPlanoConta(), Set.of()).isEmpty()) {
                throw new IllegalArgumentException("Conta sintetica (" + conta.getCodigo()
                        + " - " + conta.getNome()
                        + ") nao aceita lancamento direto para evitar duplicidade; utilize as contas analiticas filhas.");
            }

            Long filialAlocId = in.filialAlocacaoId();
            if (filialAlocId != null) {
                if (!orc.isEscopoMultifilial() && !Objects.equals(filialAlocId, orc.getFilialId())) {
                    throw new IllegalArgumentException(
                            "Orcamento de filial unica nao aceita alocacao para outra filial (" + filialAlocId + ").");
                }
                if (!nomesFiliais.containsKey(filialAlocId)) {
                    Optional<Filial> f = filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialAlocId, empresaId);
                    if (f.isEmpty()) {
                        throw new AccessDeniedException("Filial de alocacao nao pertence a empresa ativa.");
                    }
                }
            } else {
                filialAlocId = orc.isEscopoMultifilial() ? null : orc.getFilialId();
            }

            Long ccId = in.centroCustoId() != null ? in.centroCustoId() : orc.getCentroCustoPadraoId();
            if (ccId != null) {
                CentroCusto cc = centrosPorId.get(ccId);
                if (cc == null || !Objects.equals(cc.getEmpresaId(), empresaId)) {
                    throw new AccessDeniedException("Centro de custo invalido ou fora da empresa ativa: " + ccId);
                }
                if (!orc.isEscopoMultifilial() && cc.getFilialId() != null
                        && !Objects.equals(cc.getFilialId(), orc.getFilialId())) {
                    throw new AccessDeniedException("Centro de custo exclusivo de outra filial fora do escopo do orcamento.");
                }
            }

            YearMonth ym = contextoService.parseCompetencia(in.competenciaAnoMes());
            if (ym.getYear() != orc.getAnoReferencia()
                    || ym.getMonthValue() < orc.getMesInicio()
                    || ym.getMonthValue() > orc.getMesFim()) {
                throw new IllegalArgumentException("Competencia " + in.competenciaAnoMes()
                        + " esta fora do horizonte do orcamento ("
                        + orc.getDataInicio() + " a " + orc.getDataFim() + ").");
            }

            long filialChave = filialAlocId == null ? 0L : filialAlocId;
            long ccChave = ccId == null ? 0L : ccId;
            String chave = chaveDimensao(filialChave, conta.getIdPlanoConta(), ccChave, ym.toString());
            if (!chavesVistas.add(chave)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Item duplicado para a mesma conta, centro de custo, filial e competencia (" + ym + ").");
            }

            BigDecimal val = calculoService.scale2(in.valorOrcado());
            if (contextoService.isCompetenciaEncerrada(empresaId, filialAlocId != null ? filialAlocId : orc.getFilialId(), ym)) {
                novosEncerrados.put(chave, val);
            }

            OrcamentoItem item = new OrcamentoItem();
            item.setOrcamentoVersaoId(versao.getIdOrcamentoVersao());
            item.setEmpresaId(empresaId);
            item.setFilialId(orc.getFilialId());
            item.setFilialAlocacaoId(filialAlocId);
            item.setFilialAlocacaoChave(filialChave);
            item.setPlanoContaId(conta.getIdPlanoConta());
            item.setCentroCustoId(ccId);
            item.setCentroCustoChave(ccChave);
            item.setCompetenciaAnoMes(ym.toString());
            item.setValorOrcado(val);
            item.setObservacao(support.trimOrNull(in.observacao()));
            entidades.add(item);
        }

        validarNaoAlteracaoCompetenciasEncerradas(orc, anteriores, mapaAnteriores, novosEncerrados, empresaId);

        if (!anteriores.isEmpty()) {
            itemRepository.deleteByOrcamentoVersaoIdAndEmpresaId(versao.getIdOrcamentoVersao(), empresaId);
            itemRepository.flush();
        }
        List<OrcamentoItem> salvos = entidades.isEmpty() ? List.of() : itemRepository.saveAll(entidades);
        recalcularETotaisVersao(orc, versao, salvos, empresaId);
    }

    private void validarNaoAlteracaoCompetenciasEncerradas(
            OrcamentoEmpresarial orc,
            List<OrcamentoItem> anteriores,
            Map<String, BigDecimal> mapaAnteriores,
            Map<String, BigDecimal> novosEncerrados,
            Long empresaId) {
        for (OrcamentoItem ant : anteriores) {
            YearMonth ym = contextoService.parseCompetencia(ant.getCompetenciaAnoMes());
            Long fId = ant.getFilialAlocacaoId() != null ? ant.getFilialAlocacaoId() : orc.getFilialId();
            if (!contextoService.isCompetenciaEncerrada(empresaId, fId, ym)) {
                continue;
            }
            String chave = chaveDimensao(
                    ant.getFilialAlocacaoChave(), ant.getPlanoContaId(), ant.getCentroCustoChave(), ant.getCompetenciaAnoMes());
            BigDecimal novoVal = novosEncerrados.get(chave);
            if (novoVal == null || novoVal.compareTo(ant.getValorOrcado()) != 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Nao e permitido alterar ou remover lancamento orcamentario da competencia ja encerrada ("
                                + ant.getCompetenciaAnoMes() + ").");
            }
        }
        for (Map.Entry<String, BigDecimal> entry : novosEncerrados.entrySet()) {
            if (!mapaAnteriores.containsKey(entry.getKey())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Nao e permitido adicionar novo valor orcamentario em competencia ja encerrada.");
            }
        }
    }

    private Map<String, BigDecimal> mapearValoresPorChave(List<OrcamentoItem> itens) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        for (OrcamentoItem it : itens) {
            map.put(chaveDimensao(
                    it.getFilialAlocacaoChave(), it.getPlanoContaId(), it.getCentroCustoChave(), it.getCompetenciaAnoMes()),
                    it.getValorOrcado());
        }
        return map;
    }

    private String chaveDimensao(long filialChave, Long planoContaId, long ccChave, String comp) {
        return filialChave + "|" + planoContaId + "|" + ccChave + "|" + comp;
    }

    private Map<Long, Set<Long>> mapearFilhasPorConta(Map<Long, PlanoContasGerencial> contasPorId) {
        Map<Long, Set<Long>> filhas = new LinkedHashMap<>();
        for (PlanoContasGerencial c : contasPorId.values()) {
            if (c.getContaPaiId() != null) {
                filhas.computeIfAbsent(c.getContaPaiId(), ignored -> new LinkedHashSet<>()).add(c.getIdPlanoConta());
            }
        }
        return filhas;
    }

    private void recalcularETotaisVersao(
            OrcamentoEmpresarial orc,
            OrcamentoVersao versao,
            List<OrcamentoItem> itens,
            Long empresaId) {
        Map<Long, String> nomesFiliais = contextoService.mapaNomesFiliais(empresaId, orc.getFilialId());
        Map<Long, PlanoContasGerencial> contasPorId = contextoService.carregarContasPorId(empresaId, nomesFiliais.keySet());
        TotaisVersao totais = calculoService.calcularTotaisVersao(itens, contasPorId);
        versao.setTotalReceitasOrcadas(totais.totalReceitasOrcadas());
        versao.setTotalDeducoesOrcadas(totais.totalDeducoesOrcadas());
        versao.setTotalCmvOrcado(totais.totalCmvOrcado());
        versao.setTotalDespesasOrcadas(totais.totalDespesasOrcadas());
        versao.setTotalInvestimentosOrcados(totais.totalInvestimentosOrcados());
        versao.setResultadoLiquidoOrcado(totais.resultadoLiquidoOrcado());
        versao.setMargemLiquidaOrcadaPct(totais.margemLiquidaOrcadaPct());
        versaoRepository.save(versao);
    }

    private void arquivarVersaoAprovadaAnteriorSeHouver(
            OrcamentoEmpresarial orc,
            OrcamentoVersao novaAprovada,
            Long actorId,
            String actorLogin,
            String actorRole,
            HttpServletRequest request) {
        List<OrcamentoVersao> aprovadasAnteriores = versaoRepository.findByOrcamentoIdAndEmpresaIdAndStatus(
                orc.getIdOrcamento(), orc.getEmpresaId(), StatusVersaoOrcamento.APROVADO);
        for (OrcamentoVersao anterior : aprovadasAnteriores) {
            if (anterior.getIdOrcamentoVersao().equals(novaAprovada.getIdOrcamentoVersao())) {
                continue;
            }
            anterior.setStatus(StatusVersaoOrcamento.ARQUIVADO);
            versaoRepository.save(anterior);

            OrcamentoAprovacao log = new OrcamentoAprovacao();
            log.setOrcamentoId(orc.getIdOrcamento());
            log.setOrcamentoVersaoId(anterior.getIdOrcamentoVersao());
            log.setEmpresaId(orc.getEmpresaId());
            log.setFilialId(orc.getFilialId());
            log.setAcao(AcaoOrcamentoAprovacao.ARQUIVADO);
            log.setStatusAnterior(StatusVersaoOrcamento.APROVADO);
            log.setStatusNovo(StatusVersaoOrcamento.ARQUIVADO);
            log.setUsuarioId(actorId);
            log.setUsuarioLogin(actorLogin);
            log.setPapelUsuario(actorRole);
            log.setParecer("Arquivamento automatico substituido pela aprovacao da versao v" + novaAprovada.getNumeroVersao());
            log.setAutoaprovacaoUnipessoal(false);
            log.setSnapshotHash(anterior.getSnapshotHash());
            log.setTraceId(support.resolveTraceId(request));
            log.setIdempotencyKey(null);
            aprovacaoRepository.save(log);
        }
    }

    private void validarVersaoMutavel(OrcamentoVersao versao, Long expectedVersion) {
        if (versao.getStatus() == StatusVersaoOrcamento.APROVADO
                || versao.getStatus() == StatusVersaoOrcamento.ARQUIVADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Versao em status " + versao.getStatus()
                            + " e imutavel. Utilize o fluxo de nova versao para revisao formal.");
        }
        if (versao.getStatus() != StatusVersaoOrcamento.RASCUNHO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Somente versoes em RASCUNHO permitem alteracao direta de itens (status atual: "
                            + versao.getStatus() + ").");
        }
        validarOptimisticVersion(versao, expectedVersion);
    }

    private void validarOptimisticVersion(OrcamentoVersao versao, Long expectedVersion) {
        if (expectedVersion != null && !Objects.equals(expectedVersion, versao.getVersion())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Conflito de concorrencia otimista: a versao do orcamento foi alterada por outro usuario.");
        }
    }

    private void exigirPermissaoTransicao(AcaoOrcamentoAprovacao acao, HttpServletRequest request) {
        switch (acao) {
            case SUBMETIDO -> authorizationService.require(
                    request, ApexPermission.BUDGET_MANAGE, "Orcamento", "submeter orcamento para aprovacao");
            case REABERTO -> authorizationService.require(
                    request, ApexPermission.BUDGET_MANAGE, "Orcamento", "reabrir orcamento rejeitado para revisao");
            case APROVADO -> authorizationService.require(
                    request, ApexPermission.BUDGET_APPROVE, "Orcamento", "aprovar orcamento empresarial");
            case REJEITADO -> authorizationService.require(
                    request, ApexPermission.BUDGET_APPROVE, "Orcamento", "rejeitar orcamento submetido");
            case ARQUIVADO -> authorizationService.require(
                    request, ApexPermission.BUDGET_APPROVE, "Orcamento", "arquivar versao de orcamento");
        }
    }

    private String gerarSnapshotJson(
            OrcamentoEmpresarial orc,
            OrcamentoVersao versao,
            List<OrcamentoItem> itens) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("orcamentoId", orc.getIdOrcamento());
        snapshot.put("empresaId", orc.getEmpresaId());
        snapshot.put("filialId", orc.getFilialId());
        snapshot.put("codigo", orc.getCodigo());
        snapshot.put("periodicidade", orc.getPeriodicidade().name());
        snapshot.put("dataInicio", orc.getDataInicio().toString());
        snapshot.put("dataFim", orc.getDataFim().toString());
        snapshot.put("versaoId", versao.getIdOrcamentoVersao());
        snapshot.put("numeroVersao", versao.getNumeroVersao());
        snapshot.put("totalReceitasOrcadas", versao.getTotalReceitasOrcadas());
        snapshot.put("totalDeducoesOrcadas", versao.getTotalDeducoesOrcadas());
        snapshot.put("totalCmvOrcado", versao.getTotalCmvOrcado());
        snapshot.put("totalDespesasOrcadas", versao.getTotalDespesasOrcadas());
        snapshot.put("totalInvestimentosOrcados", versao.getTotalInvestimentosOrcados());
        snapshot.put("resultadoLiquidoOrcado", versao.getResultadoLiquidoOrcado());

        List<Map<String, Object>> itensOrdenados = itens.stream()
                .sorted(Comparator.comparing(OrcamentoItem::getCompetenciaAnoMes)
                        .thenComparing(OrcamentoItem::getPlanoContaId)
                        .thenComparing(OrcamentoItem::getFilialAlocacaoChave)
                        .thenComparing(OrcamentoItem::getCentroCustoChave))
                .map(i -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("competencia", i.getCompetenciaAnoMes());
                    m.put("planoContaId", i.getPlanoContaId());
                    m.put("filialAlocacaoChave", i.getFilialAlocacaoChave());
                    m.put("centroCustoChave", i.getCentroCustoChave());
                    m.put("valorOrcado", i.getValorOrcado().setScale(2, RoundingMode.HALF_UP));
                    return m;
                })
                .toList();
        snapshot.put("itens", itensOrdenados);
        return serializeSafe(snapshot);
    }

    private String serializeSafe(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JacksonException e) {
            return String.valueOf(obj);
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
            throw new IllegalArgumentException("Idempotency-Key excede o limite de " + MAX_IDEMPOTENCY_LEN + " caracteres.");
        }
        return clean;
    }
}
