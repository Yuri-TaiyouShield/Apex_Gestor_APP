package Service;

import DTO.AtualizarItensOrcamentoRequestDTO;
import DTO.CriarNovaVersaoOrcamentoRequestDTO;
import DTO.CriarOrcamentoRequestDTO;
import DTO.GerarBaseOrcamentoRequestDTO;
import DTO.OrcamentoComparativoResponseDTO;
import DTO.OrcamentoDashboardResponseDTO;
import DTO.OrcamentoDetalheResponseDTO;
import DTO.OrcamentoOpcoesResponseDTO;
import DTO.OrcamentoResumoDTO;
import DTO.TransicaoOrcamentoRequestDTO;
import Model.StatusVersaoOrcamento;
import Model.TipoPeriodicidadeOrcamento;
import com.apexgestor.financeiro.orcamento.OrcamentoConsultaExportService;
import com.apexgestor.financeiro.orcamento.OrcamentoLifecycleWorkflowService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Facade transacional de orquestracao, versionamento imutavel, snapshot SHA-256,
 * segregacao de funcoes e auditoria do Orcamento Empresarial (Sublote 5.1).
 */
@Service
public class OrcamentoEmpresarialService {

    private final OrcamentoLifecycleWorkflowService lifecycleWorkflowService;
    private final OrcamentoConsultaExportService consultaExportService;

    public OrcamentoEmpresarialService(
            OrcamentoLifecycleWorkflowService lifecycleWorkflowService,
            OrcamentoConsultaExportService consultaExportService) {
        this.lifecycleWorkflowService = lifecycleWorkflowService;
        this.consultaExportService = consultaExportService;
    }

    @Transactional(readOnly = true)
    public OrcamentoOpcoesResponseDTO carregarOpcoes(
            Long empresaId,
            Long currentFilialId,
            Integer anoReferencia,
            HttpServletRequest request) {
        return consultaExportService.carregarOpcoes(empresaId, currentFilialId, anoReferencia, request);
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
        return consultaExportService.listar(
                empresaId, currentFilialId, anoReferencia, periodicidade,
                statusFiltro, filialFiltroId, somenteAtivos, request);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO criarOrcamento(
            CriarOrcamentoRequestDTO body,
            String headerIdemKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleWorkflowService.criarOrcamento(body, headerIdemKey, empresaId, currentFilialId, request);
    }

    @Transactional(readOnly = true)
    public OrcamentoDetalheResponseDTO buscarDetalhe(
            Long orcamentoId,
            Long versaoId,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return consultaExportService.buscarDetalheInterno(
                orcamentoId, versaoId, empresaId, currentFilialId, request, false);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO atualizarItens(
            Long orcamentoId,
            Long versaoId,
            AtualizarItensOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleWorkflowService.atualizarItens(
                orcamentoId, versaoId, body, empresaId, currentFilialId, request);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO gerarBaseHistorica(
            Long orcamentoId,
            Long versaoId,
            GerarBaseOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleWorkflowService.gerarBaseHistorica(
                orcamentoId, versaoId, body, empresaId, currentFilialId, request);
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
        return lifecycleWorkflowService.executarTransicao(
                orcamentoId, versaoId, body, headerIdemKey, empresaId, currentFilialId, request);
    }

    @Transactional
    public OrcamentoDetalheResponseDTO criarNovaVersao(
            Long orcamentoId,
            CriarNovaVersaoOrcamentoRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleWorkflowService.criarNovaVersao(
                orcamentoId, body, empresaId, currentFilialId, request);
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
        return consultaExportService.consultarComparativo(
                orcamentoId, versaoId, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, request);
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
        return consultaExportService.consultarDashboard(
                orcamentoId, anoReferencia, periodicidade, filialFiltroId,
                consolidarFiliais, centroCustoFiltroId, empresaId, currentFilialId, request);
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
        return consultaExportService.exportarCsv(
                orcamentoId, versaoId, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, request);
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
        return consultaExportService.exportarJsonAuditado(
                orcamentoId, versaoId, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, request);
    }
}
