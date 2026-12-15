package com.apexgestor.financeiro.orcamento;

import DTO.OrcamentoComparativoLinhaDTO;
import DTO.OrcamentoComparativoResponseDTO;
import DTO.OrcamentoDashboardResponseDTO;
import DTO.OrcamentoDetalheResponseDTO;
import DTO.OrcamentoFilialOpcaoDTO;
import DTO.OrcamentoOpcoesResponseDTO;
import DTO.OrcamentoResumoDTO;
import Model.CentroCusto;
import Model.OrcamentoAprovacao;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.OrcamentoVersao;
import Model.PlanoContasGerencial;
import Model.PoliticaSegregacaoAprovacao;
import Model.StatusVersaoOrcamento;
import Model.TipoPeriodicidadeOrcamento;
import Repository.OrcamentoAprovacaoRepository;
import Repository.OrcamentoEmpresarialRepository;
import Repository.OrcamentoItemRepository;
import Repository.OrcamentoVersaoRepository;
import Repository.PoliticaSegregacaoAprovacaoRepository;
import Service.AuthorizationService;
import Service.EstrategiaContextoFinanceiroService;
import Service.OrcamentoCalculoService;
import Service.PrivacyGuardService;
import Service.SegregacaoFuncoesService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.shared.security.CsvSanitizer;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Servico de consulta, comparativos, dashboard e exportacoes auditadas (CSV/JSON) do Orcamento Empresarial.
 */
@Component
public class OrcamentoConsultaExportService {

    private final OrcamentoEmpresarialRepository orcamentoRepository;
    private final OrcamentoVersaoRepository versaoRepository;
    private final OrcamentoItemRepository itemRepository;
    private final OrcamentoAprovacaoRepository aprovacaoRepository;
    private final PoliticaSegregacaoAprovacaoRepository politicaSodRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final OrcamentoCalculoService calculoService;
    private final SegregacaoFuncoesService segregacaoFuncoesService;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final OrcamentoSupport support;

    public OrcamentoConsultaExportService(
            OrcamentoEmpresarialRepository orcamentoRepository,
            OrcamentoVersaoRepository versaoRepository,
            OrcamentoItemRepository itemRepository,
            OrcamentoAprovacaoRepository aprovacaoRepository,
            PoliticaSegregacaoAprovacaoRepository politicaSodRepository,
            EstrategiaContextoFinanceiroService contextoService,
            OrcamentoCalculoService calculoService,
            SegregacaoFuncoesService segregacaoFuncoesService,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            OrcamentoSupport support) {
        this.orcamentoRepository = orcamentoRepository;
        this.versaoRepository = versaoRepository;
        this.itemRepository = itemRepository;
        this.aprovacaoRepository = aprovacaoRepository;
        this.politicaSodRepository = politicaSodRepository;
        this.contextoService = contextoService;
        this.calculoService = calculoService;
        this.segregacaoFuncoesService = segregacaoFuncoesService;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.support = support;
    }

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

        boolean podeConsolidar = support.podeConsolidarRequest(request);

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
            OrcamentoVersao referencia = support.resolverVersaoReferencia(orc, versoes);
            if (statusFiltro != null && (referencia == null || referencia.getStatus() != statusFiltro)) {
                continue;
            }
            resultado.add(support.toResumoDto(orc, versoes, referencia, nomesFiliais, centrosPorId, confirmadasPorFilial));
        }
        return resultado;
    }

    public OrcamentoDetalheResponseDTO buscarDetalheInterno(
            Long orcamentoId,
            Long versaoId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request,
            boolean permitirDelegacaoFilial) {
        OrcamentoEmpresarial orc = support.localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        support.validarEscopoMultifilialOrcamento(orc, currentFilialId, request, permitirDelegacaoFilial);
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
                : support.resolverVersaoReferencia(orc, versoes);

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
        boolean periodoTotalEncerrado = support.isPeriodoIntegralmenteEncerradoComCache(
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

        String motivoBloqueio = support.resolverMotivoBloqueio(
                selecionada, periodoTotalEncerrado, bloqueioSodMesmoUsuario, itens.isEmpty());

        return new OrcamentoDetalheResponseDTO(
                support.toResumoDto(orc, versoes, selecionada, nomesFiliais, centrosPorId, confirmadasPorFilial),
                support.toVersaoDto(orc, selecionada),
                versoes.stream().map(v -> support.toVersaoDto(orc, v)).toList(),
                itens.stream().map(i -> support.toItemDto(orc, i, contasPorId, centrosPorId, nomesFiliais, confirmadasPorFilial)).toList(),
                aprovacoes.stream().map(support::toAprovacaoDto).toList(),
                podeEditarItens,
                podeSubmeter,
                podeAprovar,
                podeReabrir,
                podeCriarNovaVersao,
                bloqueioSodMesmoUsuario,
                motivoBloqueio);
    }

    public OrcamentoComparativoResponseDTO consultarComparativo(
            Long orcamentoId,
            Long versaoId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long centroCustoFiltroId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        OrcamentoEmpresarial orc = support.localizarOrcamentoTenant(orcamentoId, empresaId, currentFilialId);
        support.validarEscopoMultifilialOrcamento(orc, currentFilialId, request, false);
        List<OrcamentoVersao> versoes = versaoRepository
                .findByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(orc.getIdOrcamento(), empresaId);
        OrcamentoVersao versao = versaoId != null
                ? support.localizarVersaoTenant(versaoId, orc.getIdOrcamento(), empresaId)
                : support.resolverVersaoReferencia(orc, versoes);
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

        List<OrcamentoComparativoLinhaDTO> folhas = calculoService.coletarFolhasAnaliticas(comp.linhasHierarquicas());
        List<OrcamentoComparativoLinhaDTO> topFav = folhas.stream()
                .filter(f -> "FAVORAVEL".equals(f.classificacaoDesvio()))
                .sorted(Comparator.comparing((OrcamentoComparativoLinhaDTO l) -> l.saldoOrcamentario().abs()).reversed())
                .limit(5)
                .toList();
        List<OrcamentoComparativoLinhaDTO> topDesf = folhas.stream()
                .filter(f -> "DESFAVORAVEL".equals(f.classificacaoDesvio()))
                .sorted(Comparator.comparing((OrcamentoComparativoLinhaDTO l) -> l.desvioAbsoluto().abs()).reversed())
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

    private void appendLinhasCsv(List<OrcamentoComparativoLinhaDTO> linhas, StringBuilder sb) {
        for (OrcamentoComparativoLinhaDTO l : linhas) {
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
        return CsvSanitizer.sanitizeCell(clean);
    }

    private void registrarAuditoriaExportacao(
            OrcamentoComparativoResponseDTO comp,
            String formato,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        support.auditPair(
                "EXPORTACAO_ORCAMENTO_" + formato,
                "OrcamentoVersao",
                comp.versaoId(),
                support.actorLogin(request),
                null,
                "codigo=" + comp.codigoOrcamento() + ";versao=v" + comp.numeroVersao() + ";formato=" + formato,
                Map.of(
                        "orcamentoId", comp.orcamentoId(),
                        "versaoId", comp.versaoId(),
                        "formato", formato),
                empresaId,
                currentFilialId,
                request,
                "Exportacao " + formato + " do orcamento " + comp.codigoOrcamento() + " v" + comp.numeroVersao() + ".");
    }
}
