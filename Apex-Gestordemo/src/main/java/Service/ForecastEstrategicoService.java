package Service;

import DTO.ArquivarForecastRequestDTO;
import DTO.AtualizarPremissasForecastRequestDTO;
import DTO.CalcularForecastPreviaRequestDTO;
import DTO.CriarForecastRequestDTO;
import DTO.CriarNovaVersaoForecastRequestDTO;
import DTO.ForecastAcuraciaResponseDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastDetalheResponseDTO;
import DTO.ForecastOpcoesResponseDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastResumoDTO;
import DTO.PublicarForecastRequestDTO;
import DTO.RecalcularForecastRequestDTO;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import com.apexgestor.financeiro.forecast.ForecastConsultaExportService;
import com.apexgestor.financeiro.forecast.ForecastLifecycleService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestracao transacional, versionamento imutavel, premissas auditaveis,
 * comparativos e trilha de auditoria do Planejamento Financeiro e Motor de Forecast (Sublote 5.2).
 */
@Service
public class ForecastEstrategicoService {

    private final ForecastLifecycleService lifecycleService;
    private final ForecastConsultaExportService consultaExportService;

    public ForecastEstrategicoService(
            ForecastLifecycleService lifecycleService,
            ForecastConsultaExportService consultaExportService) {
        this.lifecycleService = lifecycleService;
        this.consultaExportService = consultaExportService;
    }

    @Transactional(readOnly = true)
    public ForecastOpcoesResponseDTO obterOpcoes(
            Integer anoExercicio,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return consultaExportService.obterOpcoes(anoExercicio, empresaId, currentFilialId, request);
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
        return consultaExportService.listar(
                anoExercicio, tipoCenario, status, filialFiltroId, somenteAtivos, empresaId, currentFilialId, request);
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
        return consultaExportService.detalhar(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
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
        return consultaExportService.simularPrevia(body, empresaId, currentFilialId, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO criar(
            CriarForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleService.criar(body, headerIdempotencyKey, empresaId, currentFilialId, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO atualizarPremissas(
            Long forecastId,
            Long versaoId,
            AtualizarPremissasForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleService.atualizarPremissas(forecastId, versaoId, body, empresaId, currentFilialId, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO recalcular(
            Long forecastId,
            Long versaoId,
            RecalcularForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleService.recalcular(forecastId, versaoId, body, empresaId, currentFilialId, request);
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
        return lifecycleService.publicar(forecastId, versaoId, body, headerIdempotencyKey, empresaId, currentFilialId, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO arquivar(
            Long forecastId,
            Long versaoId,
            ArquivarForecastRequestDTO body,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleService.arquivar(forecastId, versaoId, body, empresaId, currentFilialId, request);
    }

    @Transactional
    public ForecastDetalheResponseDTO criarNovaVersao(
            Long forecastId,
            CriarNovaVersaoForecastRequestDTO body,
            String headerIdempotencyKey,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        return lifecycleService.criarNovaVersao(forecastId, body, headerIdempotencyKey, empresaId, currentFilialId, request);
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
        return compararCenarios(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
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
        return consultaExportService.compararCenarios(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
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
        return compararExercicio(
                forecastId, versaoId, orcamentoId, filialFiltroId, consolidarFiliais,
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
        return consultaExportService.compararExercicio(
                forecastId, versaoId, orcamentoId, filialFiltroId, consolidarFiliais,
                centroCustoFiltroId, empresaId, currentFilialId, request);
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
        return consultaExportService.consultarAcuracia(
                forecastId, versaoId, linhaDre, empresaId, currentFilialId, request);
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
        return consultaExportService.exportarJsonAuditado(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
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
        return consultaExportService.exportarCsv(
                forecastId, versaoId, filialFiltroId, consolidarFiliais, centroCustoFiltroId,
                empresaId, currentFilialId, request);
    }
}
