package Service;

import DTO.BaixaTituloFinanceiroRequestDTO;
import DTO.ConciliacaoItemResponseDTO;
import DTO.ConciliacaoManualRequestDTO;
import DTO.ConciliacaoResumoResponseDTO;
import DTO.ContaFinanceiraRequestDTO;
import DTO.ContaFinanceiraResponseDTO;
import DTO.EstornoMovimentacaoRequestDTO;
import DTO.FluxoCaixaCenarioProjecaoDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.FluxoCaixaPrevistoItemDTO;
import DTO.FluxoCaixaSimulacaoRequestDTO;
import DTO.GerarParcelasRequestDTO;
import DTO.ImportacaoExtratoRequestDTO;
import DTO.MovimentacaoFinanceiraResponseDTO;
import DTO.TransferenciaInternaRequestDTO;
import Model.ContaFinanceira;
import Model.ContaPagar;
import Model.ContaReceber;
import Model.Despesa;
import Model.StatusConciliacaoFinanceira;
import com.apexgestor.financeiro.analitico.FluxoMovimentacaoTipoResumoDTO;
import com.apexgestor.financeiro.fluxocaixa.ConciliacaoBancariaService;
import com.apexgestor.financeiro.fluxocaixa.ContaFinanceiraManager;
import com.apexgestor.financeiro.fluxocaixa.FluxoCaixaPainelProjecaoEngine;
import com.apexgestor.financeiro.fluxocaixa.MovimentacaoLiquidacaoService;
import com.apexgestor.shared.cache.CacheConfig;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Facade transacional do modulo de Fluxo de Caixa, Conciliacao Bancaria e Projecao de Liquidez.
 */
@Service
public class FluxoCaixaService {

    private final ContaFinanceiraManager contaFinanceiraManager;
    private final MovimentacaoLiquidacaoService movimentacaoLiquidacaoService;
    private final FluxoCaixaPainelProjecaoEngine painelProjecaoEngine;
    private final ConciliacaoBancariaService conciliacaoBancariaService;

    public FluxoCaixaService(
            ContaFinanceiraManager contaFinanceiraManager,
            MovimentacaoLiquidacaoService movimentacaoLiquidacaoService,
            FluxoCaixaPainelProjecaoEngine painelProjecaoEngine,
            ConciliacaoBancariaService conciliacaoBancariaService) {
        this.contaFinanceiraManager = contaFinanceiraManager;
        this.movimentacaoLiquidacaoService = movimentacaoLiquidacaoService;
        this.painelProjecaoEngine = painelProjecaoEngine;
        this.conciliacaoBancariaService = conciliacaoBancariaService;
    }

    @Transactional
    public List<ContaFinanceiraResponseDTO> inicializarContasPadrao(
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return contaFinanceiraManager.inicializarContasPadrao(empresaId, filialId, request);
    }

    @Transactional(readOnly = true)
    public List<ContaFinanceiraResponseDTO> listarContas(
            Boolean somenteAtivas,
            Boolean consolidarFiliais,
            Long empresaId,
            Long filialId) {
        return contaFinanceiraManager.listarContas(somenteAtivas, consolidarFiliais, empresaId, filialId);
    }

    @Transactional
    public ContaFinanceiraResponseDTO criarConta(
            ContaFinanceiraRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return contaFinanceiraManager.criarConta(body, empresaId, filialId, request);
    }

    @Transactional
    public ContaFinanceiraResponseDTO atualizarConta(
            Long id,
            ContaFinanceiraRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return contaFinanceiraManager.atualizarConta(id, body, empresaId, filialId, request);
    }

    @CacheEvict(cacheNames = {CacheConfig.CACHE_DRE_APURACAO, CacheConfig.CACHE_INDICADORES_PAINEL}, allEntries = true)
    @Transactional
    public List<FluxoCaixaPrevistoItemDTO> gerarParcelas(
            GerarParcelasRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return movimentacaoLiquidacaoService.gerarParcelas(body, empresaId, filialId, request);
    }

    @CacheEvict(cacheNames = {CacheConfig.CACHE_DRE_APURACAO, CacheConfig.CACHE_INDICADORES_PAINEL}, allEntries = true)
    @Transactional
    public MovimentacaoFinanceiraResponseDTO baixarContaReceber(
            Long idContaReceber,
            BaixaTituloFinanceiroRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return movimentacaoLiquidacaoService.baixarContaReceber(idContaReceber, body, empresaId, filialId, request);
    }

    @CacheEvict(cacheNames = {CacheConfig.CACHE_DRE_APURACAO, CacheConfig.CACHE_INDICADORES_PAINEL}, allEntries = true)
    @Transactional
    public MovimentacaoFinanceiraResponseDTO baixarContaPagar(
            Long idContaPagar,
            BaixaTituloFinanceiroRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return movimentacaoLiquidacaoService.baixarContaPagar(idContaPagar, body, empresaId, filialId, request);
    }

    @CacheEvict(cacheNames = {CacheConfig.CACHE_DRE_APURACAO, CacheConfig.CACHE_INDICADORES_PAINEL}, allEntries = true)
    @Transactional
    public List<MovimentacaoFinanceiraResponseDTO> transferirEntreContas(
            TransferenciaInternaRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return movimentacaoLiquidacaoService.transferirEntreContas(body, empresaId, filialId, request);
    }

    @CacheEvict(cacheNames = {CacheConfig.CACHE_DRE_APURACAO, CacheConfig.CACHE_INDICADORES_PAINEL}, allEntries = true)
    @Transactional
    public MovimentacaoFinanceiraResponseDTO estornarMovimentacao(
            Long idMovimentacao,
            EstornoMovimentacaoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return movimentacaoLiquidacaoService.estornarMovimentacao(idMovimentacao, body, empresaId, filialId, request);
    }

    @Transactional(readOnly = true)
    public FluxoCaixaPainelResponseDTO consultarPainelFluxoCaixa(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        return painelProjecaoEngine.consultarPainelFluxoCaixa(
                dataInicioParam, dataFimParam, contaFinanceiraFiltroId, centroCustoFiltroId,
                filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
    }

    @Transactional(readOnly = true)
    public List<FluxoCaixaCenarioProjecaoDTO> simularProjecao(
            FluxoCaixaSimulacaoRequestDTO simulacao,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        return painelProjecaoEngine.simularProjecao(
                simulacao, contaFinanceiraFiltroId, centroCustoFiltroId,
                filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
    }

    @Transactional(readOnly = true)
    public FluxoCaixaPainelProjecaoEngine.ResumoIndicadoresFluxo calcularResumoIndicadoresPeriodo(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        return painelProjecaoEngine.calcularResumoIndicadoresPeriodo(
                dataInicioParam, dataFimParam, contaFinanceiraFiltroId, centroCustoFiltroId,
                filialFiltroId, consolidarFiliais, empresaId, currentFilialId);
    }

    @Transactional(readOnly = true)
    public FluxoCaixaPainelProjecaoEngine.ResumoIndicadoresFluxo calcularResumoIndicadoresPeriodo(
            LocalDate dataInicioParam,
            LocalDate dataFimParam,
            Long contaFinanceiraFiltroId,
            Long centroCustoFiltroId,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId,
            Map<Long, List<ContaFinanceira>> contasFinanceirasPrecarregadas,
            Map<Long, List<ContaReceber>> contasReceberPrecarregadas,
            Map<Long, List<ContaPagar>> contasPagarPrecarregadas,
            Map<Long, List<Despesa>> despesasPrecarregadas) {
        return painelProjecaoEngine.calcularResumoIndicadoresPeriodo(
                dataInicioParam, dataFimParam, contaFinanceiraFiltroId, centroCustoFiltroId,
                filialFiltroId, consolidarFiliais, empresaId, currentFilialId,
                contasFinanceirasPrecarregadas, contasReceberPrecarregadas,
                contasPagarPrecarregadas, despesasPrecarregadas);
    }

    @Transactional(readOnly = true)
    public List<FluxoMovimentacaoTipoResumoDTO> resumirMovimentacoesSql(
            Long empresaId,
            List<Long> filiaisIds,
            LocalDate inicio,
            LocalDate fim,
            Long contaFinanceiraId,
            Long centroCustoId) {
        return painelProjecaoEngine.resumirMovimentacoesSql(
                empresaId, filiaisIds, inicio, fim, contaFinanceiraId, centroCustoId);
    }

    @Transactional
    public ConciliacaoResumoResponseDTO importarExtratoConciliacao(
            ImportacaoExtratoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return conciliacaoBancariaService.importarExtratoConciliacao(body, empresaId, filialId, request);
    }

    @Transactional
    public ConciliacaoItemResponseDTO conciliarManualmente(
            ConciliacaoManualRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return conciliacaoBancariaService.conciliarManualmente(body, empresaId, filialId, request);
    }

    @Transactional(readOnly = true)
    public ConciliacaoResumoResponseDTO consultarConciliacao(
            Long contaFinanceiraId,
            StatusConciliacaoFinanceira statusFiltro,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long empresaId,
            Long filialId) {
        return conciliacaoBancariaService.consultarConciliacao(
                contaFinanceiraId, statusFiltro, dataInicio, dataFim, empresaId, filialId);
    }
}
