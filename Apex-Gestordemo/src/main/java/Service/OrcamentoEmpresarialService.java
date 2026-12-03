package Service;

import DTO.AtualizarItensOrcamentoRequestDTO;
import DTO.CriarNovaVersaoOrcamentoRequestDTO;
import DTO.CriarOrcamentoRequestDTO;
import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import DTO.GerarBaseOrcamentoRequestDTO;
import DTO.OrcamentoAprovacaoHistoricoDTO;
import DTO.OrcamentoComparativoResponseDTO;
import DTO.OrcamentoDashboardResponseDTO;
import DTO.OrcamentoDetalheResponseDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.OrcamentoItemDetalheDTO;
import DTO.OrcamentoItemInputDTO;
import DTO.OrcamentoOpcoesResponseDTO;
import DTO.OrcamentoResumoDTO;
import DTO.OrcamentoVersaoResumoDTO;
import DTO.PoliticaSegregacaoResponseDTO;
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
import Model.PoliticaSegregacaoAprovacao;
import Model.StatusVersaoOrcamento;
import Model.TipoPeriodicidadeOrcamento;
import Repository.CentroCustoRepository;
import Repository.FilialRepository;
import Repository.OrcamentoAprovacaoRepository;
import Repository.OrcamentoEmpresarialRepository;
import Repository.OrcamentoItemRepository;
import Repository.OrcamentoVersaoRepository;
import Repository.PlanoContasGerencialRepository;
import Repository.PoliticaSegregacaoAprovacaoRepository;
import Service.OrcamentoCalculoService.TotaisVersao;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.Apex.Apex_Gestordemo.web.RequestTraceFilter;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Orquestracao transacional, versionamento imutavel, snapshot SHA-256,
 * segregacao de funcoes e trilha de auditoria do Orçamento Empresarial (Sublote 5.1).
 */
@Service
public class OrcamentoEmpresarialService {

    private static final int MIN_PARECER_LENGTH = 10;
    private static final int MAX_IDEMPOTENCY_LEN = 128;

    private final OrcamentoEmpresarialRepository orcamentoRepository;
    private final OrcamentoVersaoRepository versaoRepository;
    private final OrcamentoItemRepository itemRepository;
    private final OrcamentoAprovacaoRepository aprovacaoRepository;
    private final PlanoContasGerencialRepository planoContasRepository;
    private final CentroCustoRepository centroCustoRepository;
    private final FilialRepository filialRepository;
    private final PoliticaSegregacaoAprovacaoRepository politicaSodRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final OrcamentoCalculoService calculoService;
    private final SegregacaoFuncoesService segregacaoFuncoesService;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private FilialAccessGuardService filialAccessGuardService;

    public OrcamentoEmpresarialService(
            OrcamentoEmpresarialRepository orcamentoRepository,
            OrcamentoVersaoRepository versaoRepository,
            OrcamentoItemRepository itemRepository,
            OrcamentoAprovacaoRepository aprovacaoRepository,
            PlanoContasGerencialRepository planoContasRepository,
            CentroCustoRepository centroCustoRepository,
            FilialRepository filialRepository,
            PoliticaSegregacaoAprovacaoRepository politicaSodRepository,
            EstrategiaContextoFinanceiroService contextoService,
            OrcamentoCalculoService calculoService,
            SegregacaoFuncoesService segregacaoFuncoesService,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            ObjectMapper objectMapper) {
        this.orcamentoRepository = orcamentoRepository;
        this.versaoRepository = versaoRepository;
        this.itemRepository = itemRepository;
        this.aprovacaoRepository = aprovacaoRepository;
        this.planoContasRepository = planoContasRepository;
        this.centroCustoRepository = centroCustoRepository;
        this.filialRepository = filialRepository;
        this.politicaSodRepository = politicaSodRepository;
        this.contextoService = contextoService;
        this.calculoService = calculoService;
        this.segregacaoFuncoesService = segregacaoFuncoesService;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public OrcamentoOpcoesResponseDTO carregarOpcoes(
            Long empresaId,
            Long currentFilialId,
            Integer anoReferencia,
            HttpServletRequest request) {
        int ano = anoReferencia != null ? anoReferencia : LocalDate.now().getYear();
        List<OrcamentoFilialOpcaoDTO> filiais = contextoService.listarFiliaisAtivas(empresaId, currentFilialId);
        var planoContas = contextoService.listarArvorePlanoContas(empresaId, currentFilialId);
        var centrosCusto = contextoService.listarCentrosCustoEmpresa(empresaId, currentFilialId);
        var parametros = contextoService.consultarParametros(empresaId, currentFilialId);

        PoliticaSegregacaoAprovacao politica = politicaSodRepository
                .findByEmpresaIdAndFilialIdAndDominioOperacao(
                        empresaId, currentFilialId, SegregacaoFuncoesService.DOMINIO_ORCAMENTO)
                .orElse(null);

        boolean exigirDistinto = politica == null || politica.isExigirAprovadorDistinto();
        boolean permitirUnipessoal = politica != null && politica.isPermitirExcecaoUnipessoal();
        BigDecimal alcadaGerente = politica != null ? politica.getAlcadaGerenteMaximo() : null;
        long elegiveis = segregacaoFuncoesService.contarAprovadoresElegiveisAtivos(
                empresaId, SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        boolean autoaprovacaoPermitida = permitirUnipessoal && elegiveis <= 1
                && authorizationService.isOwnerOrSysadmin(request);

        return new OrcamentoOpcoesResponseDTO(
                filiais,
                planoContas,
                centrosCusto,
                parametros,
                alcadaGerente,
                exigirDistinto,
                permitirUnipessoal,
                autoaprovacaoPermitida,
                contextoService.listarCompetenciasEncerradas(empresaId, currentFilialId, ano));
    }

    @Transactional(readOnly = true)
    public List<OrcamentoResumoDTO> listar(
            Long empresaId,
            Long currentFilialId,
            Integer anoReferencia,
            TipoPeriodicidadeOrcamento periodicidade,
            StatusVersaoOrcamento statusFiltro,
            Long filialFiltroId,
            Boolean somenteAtivos) {
        return listar(empresaId, currentFilialId, anoReferencia, periodicidade, statusFiltro, filialFiltroId,
                somenteAtivos, null);
    }

    @Transactional(readOnly = true)
    public List<OrcamentoResumoDTO> listar(
            Long empresaId,
            Long currentFilialId,
            Integer anoReferencia,
            TipoPeriodicidadeOrcamento periodicidade,
            StatusVersaoOrcamento statusFiltro,
            Long filialFiltroId,
            Boolean somenteAtivos,
            HttpServletRequest request) {
        List<OrcamentoEmpresarial> candidatos = orcamentoRepository
                .findByEmpresaIdOrderByAnoReferenciaDescMesInicioDescIdOrcamentoDesc(empresaId);
        Map<Long, String> nomesFiliais = contextoService.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, CentroCusto> centrosPorId = contextoService.carregarCentrosCustoPorId(
                empresaId, nomesFiliais.keySet());
        Map<Long, Set<String>> confirmadasPorFilial = contextoService.carregarCompetenciasConfirmadasPorFilial(
                empresaId, nomesFiliais.keySet());
        Map<Long, List<OrcamentoVersao>> versoesPorOrcamento = new LinkedHashMap<>();
        for (OrcamentoVersao v : versaoRepository.findByEmpresaIdOrderByOrcamentoIdAscNumeroVersaoDesc(empresaId)) {
            versoesPorOrcamento.computeIfAbsent(v.getOrcamentoId(), ignored -> new ArrayList<>()).add(v);
        }

        boolean podeConsolidar = request == null
                || filialAccessGuardService == null
                || filialAccessGuardService.podeConsolidarMultiCnpj(request);

        List<OrcamentoResumoDTO> resultado = new ArrayList<>();
        for (OrcamentoEmpresarial orc : candidatos) {
            if (Boolean.TRUE.equals(somenteAtivos) && !orc.isAtivo()) {
                continue;
            }
            if (anoReferencia != null && !Objects.equals(orc.getAnoReferencia(), anoReferencia)) {
                continue;
            }
            if (periodicidade != null && orc.getPeriodicidade() != periodicidade) {
                continue;
            }
            if (orc.isEscopoMultifilial() && !podeConsolidar) {
                continue;
            }
            if (!orc.isEscopoMultifilial() && !Objects.equals(orc.getFilialId(), currentFilialId)) {
                continue;
            }
            if (filialFiltroId != null && !orc.isEscopoMultifilial()
                    && !Objects.equals(orc.getFilialId(), filialFiltroId)) {
                continue;
            }

            List<OrcamentoVersao> versoes = versoesPorOrcamento.getOrDefault(orc.getIdOrcamento(), List.of());
            OrcamentoVersao referencia = resolverVersaoReferencia(orc, versoes);
            if (statusFiltro != null && (referencia == null || referencia.getStatus() != statusFiltro)) {
                continue;
            }
            resultado.add(toResumoDto(orc, versoes, referencia, nomesFiliais, centrosPorId, confirmadasPorFilial));
        }
        return resultado;
    }

    @Transactional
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
                return buscarDetalhe(existente.get().getIdOrcamento(), null, empresaId, currentFilialId, request);
            }
        }

        String codigo = body.codigo().trim().toUpperCase(Locale.ROOT);
        if (orcamentoRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, currentFilialId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ja existe um orcamento cadastrado com o codigo " + codigo + ".");
        }

        PeriodoOrcamento periodo = resolverPeriodo(body.periodicidade(), body.anoReferencia(), body.periodoReferencia());
        if (isPeriodoIntegralmenteEncerrado(empresaId, currentFilialId, periodo.ano(), periodo.mesInicio(), periodo.mesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Periodo historico ja encerrado nao permite criacao retroativa de orcamento.");
        }

        validarCentroCustoTenant(body.centroCustoPadraoId(), empresaId);

        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = actorLogin(request);

        OrcamentoEmpresarial orc = new OrcamentoEmpresarial();
        orc.setEmpresaId(empresaId);
        orc.setFilialId(currentFilialId);
        orc.setCodigo(codigo);
        orc.setNome(body.nome().trim());
        orc.setDescricao(trimOrNull(body.descricao()));
        orc.setPeriodicidade(body.periodicidade());
        orc.setAnoReferencia(periodo.ano());
        orc.setMesInicio(periodo.mesInicio());
        orc.setMesFim(periodo.mesFim());
        orc.setDataInicio(periodo.dataInicio());
        orc.setDataFim(periodo.dataFim());
        orc.setEscopoMultifilial(Boolean.TRUE.equals(body.escopoMultifilial()));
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
            itensIniciais = gerarItensBaseHistorica(
                    salvoOrc,
                    salvoOrc.getAnoReferencia() - 1,
                    body.percentualAjusteBaseHistorica(),
                    empresaId,
                    currentFilialId);
        }

        if (itensIniciais != null && !itensIniciais.isEmpty()) {
            persistirItensValidando(salvoOrc, salvaVersao, itensIniciais, List.of(), empresaId, currentFilialId);
        }

        auditPair(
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

        return buscarDetalhe(salvoOrc.getIdOrcamento(), salvaVersao.getIdOrcamentoVersao(), empresaId, currentFilialId, request);
    }

    @Transactional(readOnly = true)
    public OrcamentoDetalheResponseDTO buscarDetalhe(
            Long orcamentoId,
            Long versaoId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return buscarDetalheInterno(orcamentoId, versaoId, empresaId, currentFilialId, request, false);
    }

    private OrcamentoDetalheResponseDTO buscarDetalheInterno(
            Long orcamentoId,
            Long versaoId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request,
            boolean permitirDelegacaoFilial) {
        OrcamentoEmpresarial orc = localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        validarEscopoMultifilialOrcamento(orc, currentFilialId, request, permitirDelegacaoFilial);
        List<OrcamentoVersao> versoes = versaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(orc.getIdOrcamento(), empresaId);
        if (versoes.isEmpty()) {
            throw new EntityNotFoundException("Versoes do orcamento nao encontradas.");
        }
        OrcamentoVersao selecionada = versaoId != null
                ? versoes.stream()
                        .filter(v -> v.getIdOrcamentoVersao().equals(versaoId))
                        .findFirst()
                        .orElseThrow(() -> new EntityNotFoundException("Versao orçamentaria nao encontrada."))
                : resolverVersaoReferencia(orc, versoes);

        Map<Long, String> nomesFiliais = contextoService.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, PlanoContasGerencial> contasPorId = contextoService.carregarContasPorId(empresaId, nomesFiliais.keySet());
        Map<Long, CentroCusto> centrosPorId = contextoService.carregarCentrosCustoPorId(empresaId, nomesFiliais.keySet());
        Map<Long, Set<String>> confirmadasPorFilial = contextoService.carregarCompetenciasConfirmadasPorFilial(
                empresaId, nomesFiliais.keySet());

        List<OrcamentoItem> itens = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        selecionada.getIdOrcamentoVersao(), empresaId);
        List<OrcamentoAprovacao> aprovacoes = aprovacaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByCriadoEmDescIdOrcamentoAprovacaoDesc(orc.getIdOrcamento(), empresaId);

        boolean canManage = authorizationService.can(request, ApexPermission.BUDGET_MANAGE);
        boolean canApprove = authorizationService.can(request, ApexPermission.BUDGET_APPROVE);
        boolean periodoTotalEncerrado = isPeriodoIntegralmenteEncerradoComCache(
                orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim(), confirmadasPorFilial);

        Long currentUserId = privacyGuardService.currentUserId(request);
        boolean mesmaIdentidade = selecionada.getSubmetidoPorUsuarioId() != null
                && Objects.equals(currentUserId, selecionada.getSubmetidoPorUsuarioId());

        PoliticaSegregacaoAprovacao politica = politicaSodRepository
                .findByEmpresaIdAndFilialIdAndDominioOperacao(
                        empresaId, orc.getFilialId(), SegregacaoFuncoesService.DOMINIO_ORCAMENTO)
                .orElse(null);
        boolean exigirDistinto = politica == null || politica.isExigirAprovadorDistinto();
        boolean permitirUnipessoal = politica != null && politica.isPermitirExcecaoUnipessoal();
        long elegiveis = segregacaoFuncoesService.contarAprovadoresElegiveisAtivos(
                empresaId, SegregacaoFuncoesService.DOMINIO_ORCAMENTO);
        boolean excecaoUnipessoalAplicavel = permitirUnipessoal && elegiveis <= 1
                && authorizationService.isOwnerOrSysadmin(request);
        boolean bloqueioSodMesmoUsuario = selecionada.getStatus() == StatusVersaoOrcamento.SUBMETIDO
                && mesmaIdentidade && exigirDistinto && !excecaoUnipessoalAplicavel;

        boolean podeEditarItens = canManage
                && selecionada.getStatus() == StatusVersaoOrcamento.RASCUNHO
                && !periodoTotalEncerrado;
        boolean podeSubmeter = canManage
                && !periodoTotalEncerrado
                && !itens.isEmpty()
                && (selecionada.getStatus() == StatusVersaoOrcamento.RASCUNHO
                        || selecionada.getStatus() == StatusVersaoOrcamento.REJEITADO);
        boolean podeAprovar = canApprove
                && selecionada.getStatus() == StatusVersaoOrcamento.SUBMETIDO
                && !bloqueioSodMesmoUsuario;
        boolean podeReabrir = canManage
                && !periodoTotalEncerrado
                && selecionada.getStatus() == StatusVersaoOrcamento.REJEITADO;
        boolean podeCriarNovaVersao = canManage && !periodoTotalEncerrado;

        String motivoBloqueio = resolverMotivoBloqueio(
                selecionada, periodoTotalEncerrado, bloqueioSodMesmoUsuario, itens.isEmpty());

        return new OrcamentoDetalheResponseDTO(
                toResumoDto(orc, versoes, selecionada, nomesFiliais, centrosPorId, confirmadasPorFilial),
                toVersaoDto(orc, selecionada),
                versoes.stream().map(v -> toVersaoDto(orc, v)).toList(),
                itens.stream().map(i -> toItemDto(orc, i, contasPorId, centrosPorId, nomesFiliais, confirmadasPorFilial)).toList(),
                aprovacoes.stream().map(this::toAprovacaoDto).toList(),
                podeEditarItens,
                podeSubmeter,
                podeAprovar,
                podeReabrir,
                podeCriarNovaVersao,
                bloqueioSodMesmoUsuario,
                motivoBloqueio);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO atualizarItens(
            Long orcamentoId,
            Long versaoId,
            AtualizarItensOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        OrcamentoVersao versao = localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId);

        validarVersaoMutavel(versao, body.version());
        if (isPeriodoIntegralmenteEncerrado(empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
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

        auditPair(
                "ORCAMENTO_ITENS_ATUALIZADOS",
                "OrcamentoVersao",
                versao.getIdOrcamentoVersao(),
                actorLogin(request),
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

        return buscarDetalhe(orc.getIdOrcamento(), versao.getIdOrcamentoVersao(), empresaId, currentFilialId, request);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO gerarBaseHistorica(
            Long orcamentoId,
            Long versaoId,
            GerarBaseOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        OrcamentoVersao versao = localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId);

        validarVersaoMutavel(versao, body.version());
        if (isPeriodoIntegralmenteEncerrado(empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Periodo historico ja encerrado nao permite alteracao de base.");
        }

        int anoHist = body.anoHistoricoReferencia() != null
                ? body.anoHistoricoReferencia()
                : orc.getAnoReferencia() - 1;
        List<OrcamentoItemInputDTO> gerados = gerarItensBaseHistorica(
                orc, anoHist, body.percentualAjuste(), empresaId, currentFilialId);

        List<OrcamentoItem> anteriores = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        versao.getIdOrcamentoVersao(), empresaId);

        List<OrcamentoItemInputDTO> consolidados = mesclarItensBaseHistorica(
                orc,
                anteriores,
                gerados,
                Boolean.TRUE.equals(body.substituirItensExistentes()),
                empresaId,
                currentFilialId);

        persistirItensValidando(orc, versao, consolidados, anteriores, empresaId, currentFilialId);

        auditPair(
                "ORCAMENTO_BASE_HISTORICA_GERADA",
                "OrcamentoVersao",
                versao.getIdOrcamentoVersao(),
                actorLogin(request),
                null,
                "anoHist=" + anoHist + ";itensGerados=" + gerados.size(),
                Map.of("anoHistorico", anoHist, "ajustePct", body.percentualAjuste() == null ? BigDecimal.ZERO : body.percentualAjuste()),
                empresaId,
                currentFilialId,
                request,
                "Geracao de base orcamentaria historica pela DRE do ano " + anoHist + ".");

        return buscarDetalhe(orc.getIdOrcamento(), versao.getIdOrcamentoVersao(), empresaId, currentFilialId, request);
    }

    @Transactional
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

        OrcamentoEmpresarial orc = localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        validarEscopoMultifilialOrcamento(orc, currentFilialId, request, true);
        OrcamentoVersao versao = localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId);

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
                return buscarDetalheInterno(
                        orc.getIdOrcamento(), versao.getIdOrcamentoVersao(), empresaId, currentFilialId, request, true);
            }
        }

        validarOptimisticVersion(versao, body.version());

        String actorLogin = actorLogin(request);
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
                if (isPeriodoIntegralmenteEncerrado(empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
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
                if (isPeriodoIntegralmenteEncerrado(empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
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

                arquivarVersaoAprovadaAnteriorSeHouver(orc, versao, actorId, actorLogin, actorRole, idempotencyKey, request);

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
        logAprovacao.setParecer(trimOrNull(body.parecer()));
        logAprovacao.setAutoaprovacaoUnipessoal(autoaprovacaoUnipessoal);
        logAprovacao.setSnapshotHash(versaoSalva.getSnapshotHash());
        logAprovacao.setTraceId(resolveTraceId(request));
        logAprovacao.setIdempotencyKey(idempotencyKey);
        aprovacaoRepository.save(logAprovacao);

        auditPair(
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
                trimOrNull(body.parecer()) != null ? body.parecer().trim() : "Transicao " + acao.name());

        return buscarDetalheInterno(
                orc.getIdOrcamento(), versaoSalva.getIdOrcamentoVersao(), empresaId, currentFilialId, request, true);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO criarNovaVersao(
            Long orcamentoId,
            CriarNovaVersaoOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        if (isPeriodoIntegralmenteEncerrado(empresaId, orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nao e possivel criar revisao de orcamento para periodo integralmente encerrado.");
        }

        List<OrcamentoVersao> existentes = versaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(orc.getIdOrcamento(), empresaId);
        if (existentes.isEmpty()) {
            throw new EntityNotFoundException("Nenhuma versao base encontrada para clonar.");
        }

        OrcamentoVersao base = body.versaoOrigemId() != null
                ? localizarVersaoTenant(body.versaoOrigemId(), orc.getIdOrcamento(), empresaId)
                : resolverVersaoReferencia(orc, existentes);

        int proximoNumero = existentes.stream().mapToInt(OrcamentoVersao::getNumeroVersao).max().orElse(0) + 1;
        Long actorId = privacyGuardService.currentUserId(request);
        String actorLogin = actorLogin(request);

        OrcamentoVersao nova = new OrcamentoVersao();
        nova.setOrcamentoId(orc.getIdOrcamento());
        nova.setEmpresaId(empresaId);
        nova.setFilialId(orc.getFilialId());
        nova.setNumeroVersao(proximoNumero);
        nova.setVersaoOrigemId(base.getIdOrcamentoVersao());
        nova.setRotuloVersao(body.rotuloVersao() != null && !body.rotuloVersao().isBlank()
                ? body.rotuloVersao().trim()
                : "v" + proximoNumero + " - Revisao Formal");
        nova.setJustificativaRevisao(trimOrNull(body.justificativaRevisao()));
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

        auditPair(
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
                trimOrNull(body.justificativaRevisao()) != null
                        ? body.justificativaRevisao().trim()
                        : "Criacao de revisao formal v" + novaSalva.getNumeroVersao());

        return buscarDetalhe(orc.getIdOrcamento(), novaSalva.getIdOrcamentoVersao(), empresaId, currentFilialId, request);
    }

    @Transactional(readOnly = true)
    public OrcamentoComparativoResponseDTO consultarComparativo(
            Long orcamentoId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId) {
        return consultarComparativo(orcamentoId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public OrcamentoComparativoResponseDTO consultarComparativo(
            Long orcamentoId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        List<OrcamentoVersao> versoes = versaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(orc.getIdOrcamento(), empresaId);
        OrcamentoVersao versao = versaoId != null
                ? localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId)
                : resolverVersaoReferencia(orc, versoes);
        List<OrcamentoItem> itens = itemRepository
                .findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
                        versao.getIdOrcamentoVersao(), empresaId);

        return calculoService.calcularComparativo(
                orc,
                versao,
                itens,
                currentFilialId,
                filialFiltroId,
                Boolean.TRUE.equals(consolidarFiliais),
                centroCustoFiltroId,
                contextoService);
    }

    @Transactional(readOnly = true)
    public OrcamentoDashboardResponseDTO consultarDashboard(
            Long orcamentoId,
            Integer anoReferencia,
            TipoPeriodicidadeOrcamento periodicidade,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId) {
        return consultarDashboard(orcamentoId, anoReferencia, periodicidade, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, null);
    }

    @Transactional(readOnly = true)
    public OrcamentoDashboardResponseDTO consultarDashboard(
            Long orcamentoId,
            Integer anoReferencia,
            TipoPeriodicidadeOrcamento periodicidade,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        List<OrcamentoResumoDTO> disponiveis = listar(
                empresaId, currentFilialId, anoReferencia, periodicidade, null, filialFiltroId, true, request);

        if (disponiveis.isEmpty() && orcamentoId == null) {
            return new OrcamentoDashboardResponseDTO(
                    null,
                    null,
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    true,
                    "Nenhum orcamento cadastrado para o filtro selecionado. Crie o primeiro planejamento orçamentario para acompanhar orçado x realizado.",
                    List.of());
        }

        Long alvoId = orcamentoId != null
                ? orcamentoId
                : disponiveis.stream()
                        .filter(o -> o.statusVigente() == StatusVersaoOrcamento.APROVADO)
                        .findFirst()
                        .map(OrcamentoResumoDTO::idOrcamento)
                        .orElse(disponiveis.get(0).idOrcamento());

        OrcamentoComparativoResponseDTO comp = consultarComparativo(
                alvoId, null, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId, request);

        OrcamentoResumoDTO destaque = disponiveis.stream()
                .filter(o -> Objects.equals(o.idOrcamento(), alvoId))
                .findFirst()
                .orElseGet(() -> listar(empresaId, currentFilialId, null, null, null, null, null, request).stream()
                        .filter(o -> Objects.equals(o.idOrcamento(), alvoId))
                        .findFirst()
                        .orElse(null));

        List<DTO.OrcamentoComparativoLinhaDTO> folhas = calculoService.coletarFolhasAnaliticas(comp.linhasHierarquicas());
        List<DTO.OrcamentoComparativoLinhaDTO> topFav = folhas.stream()
                .filter(f -> "FAVORAVEL".equals(f.classificacaoDesvio()))
                .sorted(Comparator.comparing((DTO.OrcamentoComparativoLinhaDTO l) -> l.saldoOrcamentario().abs()).reversed())
                .limit(5)
                .toList();
        List<DTO.OrcamentoComparativoLinhaDTO> topDesf = folhas.stream()
                .filter(f -> "DESFAVORAVEL".equals(f.classificacaoDesvio()))
                .sorted(Comparator.comparing((DTO.OrcamentoComparativoLinhaDTO l) -> l.desvioAbsoluto().abs()).reversed())
                .limit(5)
                .toList();

        return new OrcamentoDashboardResponseDTO(
                destaque,
                comp.indicadores(),
                comp.serieMensal(),
                comp.porGrupoDre(),
                comp.porCentroCusto(),
                comp.porFilial(),
                topFav,
                topDesf,
                disponiveis,
                false,
                "Dashboard orçamentario apurado em regime de competencia integrado a DRE e Fluxo de Caixa.",
                comp.alertasClassificacao());
    }

    @Transactional
    public String exportarCsv(
            Long orcamentoId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoComparativoResponseDTO comp = consultarComparativo(
                orcamentoId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId, request);

        StringBuilder sb = new StringBuilder();
        sb.append("Codigo;Conta;Tipo;Natureza;Sintetica;Orcado;Realizado;ComprometidoAberto;ComprometidoTotal;Projetado;DesvioAbsoluto;DesvioPercentual;SaldoOrcamentario;ExecucaoPercentual;Classificacao\n");
        appendLinhasCsv(comp.linhasHierarquicas(), sb);

        registrarAuditoriaExportacao(comp, "CSV", empresaId, currentFilialId, request);
        return sb.toString();
    }

    @Transactional
    public OrcamentoComparativoResponseDTO exportarJsonAuditado(
            Long orcamentoId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoComparativoResponseDTO comp = consultarComparativo(
                orcamentoId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId, request);
        registrarAuditoriaExportacao(comp, "JSON", empresaId, currentFilialId, request);
        return comp;
    }

    private void appendLinhasCsv(List<DTO.OrcamentoComparativoLinhaDTO> linhas, StringBuilder sb) {
        for (DTO.OrcamentoComparativoLinhaDTO l : linhas) {
            sb.append(csvSafe(l.codigo())).append(';')
                    .append(csvSafe(l.nome())).append(';')
                    .append(csvSafe(l.tipoConta() == null ? "" : l.tipoConta().name())).append(';')
                    .append(csvSafe(l.natureza() == null ? "" : l.natureza().name())).append(';')
                    .append(l.sintetica() ? "SIM" : "NAO").append(';')
                    .append(l.valorOrcado()).append(';')
                    .append(l.valorRealizado()).append(';')
                    .append(l.valorComprometidoEmAberto()).append(';')
                    .append(l.valorComprometidoTotal()).append(';')
                    .append(l.valorProjetado()).append(';')
                    .append(l.desvioAbsoluto()).append(';')
                    .append(l.desvioPercentual()).append(';')
                    .append(l.saldoOrcamentario()).append(';')
                    .append(l.percentualExecucao()).append(';')
                    .append(csvSafe(l.classificacaoDesvio()))
                    .append('\n');
            if (l.filhas() != null && !l.filhas().isEmpty()) {
                appendLinhasCsv(l.filhas(), sb);
            }
        }
    }

    private String csvSafe(String raw) {
        if (raw == null) {
            return "";
        }
        String clean = raw.replace(';', ',').replace('\n', ' ').replace('\r', ' ').trim();
        if (!clean.isEmpty()) {
            char first = clean.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t') {
                clean = "'" + clean;
            }
        }
        return clean;
    }

    private void registrarAuditoriaExportacao(
            OrcamentoComparativoResponseDTO comp,
            String formato,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        auditPair(
                "EXPORTACAO_ORCAMENTO_" + formato,
                "OrcamentoVersao",
                comp.versaoId(),
                actorLogin(request),
                null,
                "codigo=" + comp.codigoOrcamento() + ";versao=v" + comp.numeroVersao() + ";formato=" + formato,
                Map.of(
                        "orcamentoId", comp.orcamentoId(),
                        "versaoId", comp.versaoId(),
                        "formato", formato),
                empresaId,
                currentFilialId,
                request,
                "Exportacao " + formato + " do comparativo orcamentario " + comp.codigoOrcamento() + ".");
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

        // Mapa de valores vigentes por chave dimensional em versoes anteriores/atuais para travar competencias encerradas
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
            item.setObservacao(trimOrNull(in.observacao()));
            entidades.add(item);
        }

        // Nao permitir criar/alterar/remover lancamentos em competencias encerradas, mesmo quando versao inicia vazia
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

    private List<OrcamentoItemInputDTO> gerarItensBaseHistorica(
            OrcamentoEmpresarial orc,
            int anoHistorico,
            BigDecimal percentualAjuste,
            Long empresaId,
            Long currentFilialId) {
        BigDecimal fator = BigDecimal.ONE;
        if (percentualAjuste != null) {
            fator = BigDecimal.ONE.add(percentualAjuste.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));
        }

        List<Long> filiaisAlvo = orc.isEscopoMultifilial()
                ? contextoService.listarFiliaisAtivas(empresaId, orc.getFilialId()).stream()
                        .map(OrcamentoFilialOpcaoDTO::idFilial)
                        .toList()
                : List.of(orc.getFilialId());
        CentroCusto ccPadrao = orc.getCentroCustoPadraoId() != null
                ? centroCustoRepository.findById(orc.getCentroCustoPadraoId()).orElse(null)
                : null;

        List<OrcamentoItemInputDTO> gerados = new ArrayList<>();
        for (int mes = orc.getMesInicio(); mes <= orc.getMesFim(); mes++) {
            YearMonth ymHist = YearMonth.of(anoHistorico, mes);
            YearMonth ymAlvo = YearMonth.of(orc.getAnoReferencia(), mes);
            for (Long fId : filiaisAlvo) {
                if (contextoService.isCompetenciaEncerrada(empresaId, fId, ymAlvo)) {
                    continue;
                }
                Long ccDreFiltro = ccPadrao != null && Objects.equals(ccPadrao.getFilialId(), fId)
                        ? ccPadrao.getIdCentroCusto()
                        : null;
                DreGerencialResponseDTO dreMes = contextoService.apurarDrePeriodo(
                        empresaId,
                        currentFilialId,
                        fId,
                        false,
                        ccDreFiltro,
                        ymHist.atDay(1),
                        ymHist.atEndOfMonth());
                if (dreMes.linhas() == null) {
                    continue;
                }
                for (DreLinhaDTO linha : dreMes.linhas()) {
                    boolean sinalizada = "+/-".equals(linha.sinalDemonstracao());
                    if (linha.contas() != null) {
                        adicionarFolhasBaseHistorica(
                                linha.contas(), sinalizada, ymAlvo.toString(),
                                fId,
                                ccDreFiltro, fator, gerados);
                    }
                }
            }
        }
        return gerados;
    }

    private void adicionarFolhasBaseHistorica(
            List<DreContaDetalheDTO> contas,
            boolean sinalizada,
            String compAlvo,
            Long filialAlocId,
            Long centroCustoId,
            BigDecimal fator,
            List<OrcamentoItemInputDTO> out) {
        for (DreContaDetalheDTO c : contas) {
            boolean hasFilhas = c.filhas() != null && !c.filhas().isEmpty();
            if (hasFilhas || c.sintetica()) {
                if (hasFilhas) {
                    adicionarFolhasBaseHistorica(
                            c.filhas(), sinalizada, compAlvo, filialAlocId, centroCustoId, fator, out);
                }
                continue;
            }
            if (c.idPlanoConta() == null || c.idPlanoConta() <= 0) {
                continue;
            }
            BigDecimal val = c.valor() == null ? BigDecimal.ZERO : c.valor();
            if (sinalizada && val.compareTo(BigDecimal.ZERO) < 0) {
                val = val.negate();
            }
            BigDecimal ajustado = val.max(BigDecimal.ZERO).multiply(fator).setScale(2, RoundingMode.HALF_UP);
            if (ajustado.compareTo(BigDecimal.ZERO) > 0) {
                out.add(new OrcamentoItemInputDTO(
                        c.idPlanoConta(),
                        centroCustoId,
                        filialAlocId,
                        compAlvo,
                        ajustado,
                        "Base gerada pela DRE historica"));
            }
        }
    }

    private List<OrcamentoItemInputDTO> mesclarItensBaseHistorica(
            OrcamentoEmpresarial orc,
            List<OrcamentoItem> anteriores,
            List<OrcamentoItemInputDTO> gerados,
            boolean substituirAbertas,
            Long empresaId,
            Long currentFilialId) {
        Map<Long, String> nomesFiliais = contextoService.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, PlanoContasGerencial> contasPorId = contextoService.carregarContasPorId(empresaId, nomesFiliais.keySet());
        Map<Long, Set<String>> confirmadasPorFilial = contextoService.carregarCompetenciasConfirmadasPorFilial(
                empresaId, nomesFiliais.keySet());

        Map<String, OrcamentoItemInputDTO> mapa = new LinkedHashMap<>();
        for (OrcamentoItem it : anteriores) {
            Long fAloc = it.getFilialAlocacaoId() != null ? it.getFilialAlocacaoId() : orc.getFilialId();
            boolean compFechada = contextoService.isCompetenciaEncerradaComCache(
                    fAloc, contextoService.parseCompetencia(it.getCompetenciaAnoMes()), confirmadasPorFilial);
            if (substituirAbertas && !compFechada) {
                continue;
            }
            PlanoContasGerencial c = contasPorId.get(it.getPlanoContaId());
            String contaChave = c != null && c.getCodigo() != null ? c.getCodigo() : String.valueOf(it.getPlanoContaId());
            String chave = it.getFilialAlocacaoChave() + "|" + contaChave + "|"
                    + it.getCentroCustoChave() + "|" + it.getCompetenciaAnoMes();
            mapa.put(chave, new OrcamentoItemInputDTO(
                    it.getPlanoContaId(),
                    it.getCentroCustoId(),
                    it.getFilialAlocacaoId(),
                    it.getCompetenciaAnoMes(),
                    it.getValorOrcado(),
                    it.getObservacao()));
        }
        for (OrcamentoItemInputDTO g : gerados) {
            long fChave = g.filialAlocacaoId() == null ? 0L : g.filialAlocacaoId();
            long ccChave = g.centroCustoId() == null ? 0L : g.centroCustoId();
            PlanoContasGerencial c = contasPorId.get(g.planoContaId());
            String contaChave = c != null && c.getCodigo() != null ? c.getCodigo() : String.valueOf(g.planoContaId());
            String chave = fChave + "|" + contaChave + "|" + ccChave + "|" + g.competenciaAnoMes();
            mapa.putIfAbsent(chave, g);
        }
        return new ArrayList<>(mapa.values());
    }

    private void arquivarVersaoAprovadaAnteriorSeHouver(
            OrcamentoEmpresarial orc,
            OrcamentoVersao novaAprovada,
            Long actorId,
            String actorLogin,
            String actorRole,
            String idempotencyKey,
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
            log.setTraceId(resolveTraceId(request));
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

    private PeriodoOrcamento resolverPeriodo(
            TipoPeriodicidadeOrcamento periodicidade,
            Integer ano,
            Integer periodoRef) {
        if (periodicidade == TipoPeriodicidadeOrcamento.MENSAL) {
            int mes = periodoRef != null ? periodoRef : LocalDate.now().getMonthValue();
            if (mes < 1 || mes > 12) {
                throw new IllegalArgumentException("Para periodicidade MENSAL, informe o mes de 1 a 12.");
            }
            YearMonth ym = YearMonth.of(ano, mes);
            return new PeriodoOrcamento(ano, mes, mes, ym.atDay(1), ym.atEndOfMonth());
        }
        if (periodicidade == TipoPeriodicidadeOrcamento.TRIMESTRAL) {
            int trim = periodoRef != null ? periodoRef : ((LocalDate.now().getMonthValue() - 1) / 3) + 1;
            if (trim < 1 || trim > 4) {
                throw new IllegalArgumentException("Para periodicidade TRIMESTRAL, informe o trimestre de 1 a 4.");
            }
            int mesIni = ((trim - 1) * 3) + 1;
            int mesFim = mesIni + 2;
            return new PeriodoOrcamento(
                    ano,
                    mesIni,
                    mesFim,
                    YearMonth.of(ano, mesIni).atDay(1),
                    YearMonth.of(ano, mesFim).atEndOfMonth());
        }
        return new PeriodoOrcamento(
                ano,
                1,
                12,
                LocalDate.of(ano, 1, 1),
                LocalDate.of(ano, 12, 31));
    }

    private record PeriodoOrcamento(
            int ano,
            int mesInicio,
            int mesFim,
            LocalDate dataInicio,
            LocalDate dataFim) {
    }

    private boolean isPeriodoIntegralmenteEncerrado(
            Long empresaId,
            Long filialId,
            int ano,
            int mesInicio,
            int mesFim) {
        Map<Long, Set<String>> cache = filialId == null
                ? Map.of()
                : contextoService.carregarCompetenciasConfirmadasPorFilial(empresaId, List.of(filialId));
        return isPeriodoIntegralmenteEncerradoComCache(filialId, ano, mesInicio, mesFim, cache);
    }

    private boolean isPeriodoIntegralmenteEncerradoComCache(
            Long filialId,
            int ano,
            int mesInicio,
            int mesFim,
            Map<Long, Set<String>> confirmadasPorFilial) {
        for (int m = mesInicio; m <= mesFim; m++) {
            if (!contextoService.isCompetenciaEncerradaComCache(filialId, YearMonth.of(ano, m), confirmadasPorFilial)) {
                return false;
            }
        }
        return true;
    }

    private void validarCentroCustoTenant(Long centroCustoId, Long empresaId) {
        if (centroCustoId == null) {
            return;
        }
        CentroCusto cc = centroCustoRepository.findById(centroCustoId)
                .orElseThrow(() -> new EntityNotFoundException("Centro de custo nao encontrado."));
        if (!Objects.equals(cc.getEmpresaId(), empresaId)) {
            throw new AccessDeniedException("Centro de custo nao pertence a empresa ativa.");
        }
    }

    private OrcamentoEmpresarial localizarOrcamentoTenant(
            Long orcamentoId,
            Long empresaId,
            Long currentFilialId) {
        OrcamentoEmpresarial orc = orcamentoRepository.findByIdOrcamentoAndEmpresaId(orcamentoId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Orcamento nao encontrado para a empresa ativa."));
        if (!orc.isEscopoMultifilial() && !Objects.equals(orc.getFilialId(), currentFilialId)) {
            throw new AccessDeniedException("Orcamento exclusivo de outra filial fora do escopo da filial ativa.");
        }
        return orc;
    }

    private void validarEscopoMultifilialOrcamento(
            OrcamentoEmpresarial orc,
            Long currentFilialId,
            HttpServletRequest request,
            boolean permitirDelegacaoFilial) {
        if (!orc.isEscopoMultifilial() || request == null || filialAccessGuardService == null) {
            return;
        }
        if (filialAccessGuardService.podeConsolidarMultiCnpj(request)) {
            return;
        }
        if (permitirDelegacaoFilial) {
            filialAccessGuardService.validarAcessoFilial(request, orc.getEmpresaId(), currentFilialId, orc.getFilialId());
            return;
        }
        throw new AccessDeniedException(
                "Orcamento consolidado multi-filial exige perfil proprietario (DONO/SYSADMIN).");
    }

    private OrcamentoVersao localizarVersaoTenant(
            Long versaoId,
            Long orcamentoId,
            Long empresaId) {
        return versaoRepository.findByIdOrcamentoVersaoAndOrcamentoIdAndEmpresaId(versaoId, orcamentoId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Versao orçamentaria nao encontrada para este orcamento."));
    }

    private OrcamentoVersao resolverVersaoReferencia(
            OrcamentoEmpresarial orc,
            List<OrcamentoVersao> versoes) {
        if (orc.getVersaoVigenteId() != null) {
            Optional<OrcamentoVersao> vigente = versoes.stream()
                    .filter(v -> Objects.equals(v.getIdOrcamentoVersao(), orc.getVersaoVigenteId()))
                    .findFirst();
            if (vigente.isPresent()) {
                return vigente.get();
            }
        }
        return versoes.isEmpty() ? null : versoes.get(0);
    }

    private String resolverMotivoBloqueio(
            OrcamentoVersao selecionada,
            boolean periodoTotalEncerrado,
            boolean bloqueioSodMesmoUsuario,
            boolean semItens) {
        if (periodoTotalEncerrado) {
            return "Periodo historico integralmente encerrado: alteracoes bloqueadas.";
        }
        if (selecionada.getStatus() == StatusVersaoOrcamento.APROVADO) {
            return "Versao aprovada e imutavel (snapshot SHA-256 selado). Utilize 'Nova Versao' para revisar.";
        }
        if (selecionada.getStatus() == StatusVersaoOrcamento.ARQUIVADO) {
            return "Versao arquivada apenas para consulta historica.";
        }
        if (bloqueioSodMesmoUsuario) {
            return "Segregacao de funcoes (SoD): o usuario que submeteu o orcamento nao pode aprova-lo.";
        }
        if (semItens && selecionada.getStatus() == StatusVersaoOrcamento.RASCUNHO) {
            return "Cadastre ao menos um item no plano de contas para liberar a submissao.";
        }
        return null;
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
                acao, targetType, targetId, "Orcamento", oldVal, newVal, request, justificativa);
    }

    private OrcamentoResumoDTO toResumoDto(
            OrcamentoEmpresarial orc,
            List<OrcamentoVersao> versoes,
            OrcamentoVersao ref,
            Map<Long, String> nomesFiliais,
            Map<Long, CentroCusto> centrosPorId,
            Map<Long, Set<String>> confirmadasPorFilial) {
        String filialNome = orc.isEscopoMultifilial()
                ? "Consolidado Empresa"
                : nomesFiliais.getOrDefault(orc.getFilialId(), "Filial #" + orc.getFilialId());
        CentroCusto cc = orc.getCentroCustoPadraoId() == null ? null : centrosPorId.get(orc.getCentroCustoPadraoId());
        boolean periodoEncerrado = isPeriodoIntegralmenteEncerradoComCache(
                orc.getFilialId(), orc.getAnoReferencia(), orc.getMesInicio(), orc.getMesFim(), confirmadasPorFilial);
        return new OrcamentoResumoDTO(
                orc.getIdOrcamento(),
                orc.getEmpresaId(),
                orc.getFilialId(),
                filialNome,
                orc.getCodigo(),
                orc.getNome(),
                orc.getDescricao(),
                orc.getPeriodicidade(),
                orc.getAnoReferencia(),
                orc.getMesInicio(),
                orc.getMesFim(),
                orc.getDataInicio(),
                orc.getDataFim(),
                orc.isEscopoMultifilial(),
                orc.getCentroCustoPadraoId(),
                cc != null ? cc.getNome() : null,
                orc.getVersaoVigenteId(),
                ref != null ? ref.getNumeroVersao() : null,
                ref != null ? ref.getStatus() : null,
                versoes.size(),
                ref != null ? ref.getTotalReceitasOrcadas() : BigDecimal.ZERO,
                ref != null ? ref.getTotalDespesasOrcadas() : BigDecimal.ZERO,
                ref != null ? ref.getResultadoLiquidoOrcado() : BigDecimal.ZERO,
                periodoEncerrado,
                orc.isAtivo(),
                orc.getCriadoPor(),
                orc.getCriadoEm(),
                orc.getVersion());
    }

    private OrcamentoVersaoResumoDTO toVersaoDto(OrcamentoEmpresarial orc, OrcamentoVersao v) {
        return new OrcamentoVersaoResumoDTO(
                v.getIdOrcamentoVersao(),
                v.getNumeroVersao(),
                v.getVersaoOrigemId(),
                v.getRotuloVersao(),
                v.getStatus(),
                Objects.equals(orc.getVersaoVigenteId(), v.getIdOrcamentoVersao()),
                v.getJustificativaRevisao(),
                v.getTotalReceitasOrcadas(),
                v.getTotalDeducoesOrcadas(),
                v.getTotalCmvOrcado(),
                v.getTotalDespesasOrcadas(),
                v.getTotalInvestimentosOrcados(),
                v.getResultadoLiquidoOrcado(),
                v.getMargemLiquidaOrcadaPct(),
                v.getSnapshotHash(),
                v.getSubmetidoPorUsuarioId(),
                v.getSubmetidoPor(),
                v.getSubmetidoEm(),
                v.getAprovadoPorUsuarioId(),
                v.getAprovadoPor(),
                v.getAprovadoEm(),
                v.getCriadoPor(),
                v.getCriadoEm(),
                v.getVersion());
    }

    private OrcamentoItemDetalheDTO toItemDto(
            OrcamentoEmpresarial orc,
            OrcamentoItem i,
            Map<Long, PlanoContasGerencial> contasPorId,
            Map<Long, CentroCusto> centrosPorId,
            Map<Long, String> nomesFiliais,
            Map<Long, Set<String>> confirmadasPorFilial) {
        PlanoContasGerencial c = contasPorId.get(i.getPlanoContaId());
        CentroCusto cc = i.getCentroCustoId() == null ? null : centrosPorId.get(i.getCentroCustoId());
        Long fAloc = i.getFilialAlocacaoId() != null ? i.getFilialAlocacaoId() : orc.getFilialId();
        boolean compEncerrada = contextoService.isCompetenciaEncerradaComCache(
                fAloc, contextoService.parseCompetencia(i.getCompetenciaAnoMes()), confirmadasPorFilial);
        return new OrcamentoItemDetalheDTO(
                i.getIdOrcamentoItem(),
                i.getPlanoContaId(),
                c != null ? c.getContaPaiId() : null,
                c != null ? c.getCodigo() : "",
                c != null ? c.getNome() : "Conta #" + i.getPlanoContaId(),
                c != null ? c.getTipoConta() : null,
                c != null ? c.getNatureza() : null,
                c != null ? c.getClassificacaoCusto() : null,
                c != null ? c.getGrupoDre() : null,
                i.getCentroCustoId(),
                cc != null ? cc.getCodigo() : null,
                cc != null ? cc.getNome() : null,
                i.getFilialAlocacaoId(),
                i.getFilialAlocacaoId() == null ? null : nomesFiliais.getOrDefault(i.getFilialAlocacaoId(), "Filial #" + i.getFilialAlocacaoId()),
                i.getCompetenciaAnoMes(),
                compEncerrada,
                i.getValorOrcado(),
                i.getObservacao(),
                i.getVersion());
    }

    private OrcamentoAprovacaoHistoricoDTO toAprovacaoDto(OrcamentoAprovacao a) {
        return new OrcamentoAprovacaoHistoricoDTO(
                a.getIdOrcamentoAprovacao(),
                a.getOrcamentoVersaoId(),
                a.getAcao(),
                a.getStatusAnterior(),
                a.getStatusNovo(),
                a.getUsuarioId(),
                a.getUsuarioLogin(),
                a.getPapelUsuario(),
                a.getParecer(),
                a.isAutoaprovacaoUnipessoal(),
                a.getSnapshotHash(),
                a.getCriadoEm());
    }

    private String actorLogin(HttpServletRequest request) {
        String login = privacyGuardService.currentUserLogin(request);
        return (login == null || login.isBlank()) ? "sistema" : login;
    }

    private String resolveTraceId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object traceId = request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE);
        return traceId == null ? null : String.valueOf(traceId);
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
