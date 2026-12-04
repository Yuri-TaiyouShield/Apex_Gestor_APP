package com.apexgestor.financeiro.orcamento;

import DTO.OrcamentoAprovacaoHistoricoDTO;
import DTO.OrcamentoItemDetalheDTO;
import DTO.OrcamentoResumoDTO;
import DTO.OrcamentoVersaoResumoDTO;
import Model.CentroCusto;
import Model.OrcamentoAprovacao;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.OrcamentoVersao;
import Model.PlanoContasGerencial;
import Model.StatusVersaoOrcamento;
import Repository.OrcamentoEmpresarialRepository;
import Repository.OrcamentoVersaoRepository;
import Service.AuditTrailService;
import Service.EstrategiaContextoFinanceiroService;
import Service.FilialAccessGuardService;
import Service.FinancialAuditTrailService;
import Service.PrivacyGuardService;
import com.Apex.Apex_Gestordemo.web.RequestTraceFilter;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Apoio compartilhado de escopo multi-tenant, auditoria e mapeamento DTO para Orcamento Empresarial.
 */
@Component
public class OrcamentoSupport {

    private final OrcamentoEmpresarialRepository orcamentoRepository;
    private final OrcamentoVersaoRepository versaoRepository;
    private final EstrategiaContextoFinanceiroService contextoService;
    private final PrivacyGuardService privacyGuardService;
    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final FilialAccessGuardService filialAccessGuardService;

    public OrcamentoSupport(
            OrcamentoEmpresarialRepository orcamentoRepository,
            OrcamentoVersaoRepository versaoRepository,
            EstrategiaContextoFinanceiroService contextoService,
            PrivacyGuardService privacyGuardService,
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            ObjectProvider<FilialAccessGuardService> filialAccessGuardServiceProvider) {
        this.orcamentoRepository = orcamentoRepository;
        this.versaoRepository = versaoRepository;
        this.contextoService = contextoService;
        this.privacyGuardService = privacyGuardService;
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.filialAccessGuardService = filialAccessGuardServiceProvider.getIfAvailable();
    }

    public OrcamentoEmpresarial localizarOrcamentoTenant(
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

    public void validarEscopoMultifilialOrcamento(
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

    public boolean podeConsolidarRequest(HttpServletRequest request) {
        return request == null
                || filialAccessGuardService == null
                || filialAccessGuardService.podeConsolidarMultiCnpj(request);
    }

    public OrcamentoVersao localizarVersaoTenant(
            Long versaoId,
            Long orcamentoId,
            Long empresaId) {
        return versaoRepository.findByIdOrcamentoVersaoAndOrcamentoIdAndEmpresaId(versaoId, orcamentoId, empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Versao orçamentaria nao encontrada para este orcamento."));
    }

    public OrcamentoVersao resolverVersaoReferencia(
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

    public boolean isPeriodoIntegralmenteEncerrado(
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

    public boolean isPeriodoIntegralmenteEncerradoComCache(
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

    public String resolverMotivoBloqueio(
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
                acao, targetType, targetId, "Orcamento", oldVal, newVal, request, justificativa);
    }

    public OrcamentoResumoDTO toResumoDto(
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

    public OrcamentoVersaoResumoDTO toVersaoDto(OrcamentoEmpresarial orc, OrcamentoVersao v) {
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

    public OrcamentoItemDetalheDTO toItemDto(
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

    public OrcamentoAprovacaoHistoricoDTO toAprovacaoDto(OrcamentoAprovacao a) {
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

    public String actorLogin(HttpServletRequest request) {
        String login = privacyGuardService.currentUserLogin(request);
        return (login == null || login.isBlank()) ? "sistema" : login;
    }

    public String resolveTraceId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object traceId = request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE);
        return traceId == null ? null : String.valueOf(traceId);
    }

    public String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
