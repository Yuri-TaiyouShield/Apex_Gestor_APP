package Service;

import DTO.DreGerencialResponseDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.OrcamentoComparativoLinhaDTO;
import DTO.OrcamentoComparativoResponseDTO;
import DTO.OrcamentoDimensaoResumoDTO;
import DTO.OrcamentoIndicadoresExecucaoDTO;
import DTO.OrcamentoSerieMensalDTO;
import Model.CentroCusto;
import Model.OrcamentoEmpresarial;
import Model.OrcamentoItem;
import Model.OrcamentoVersao;
import Model.PlanoContasGerencial;
import com.apexgestor.financeiro.orcamento.engine.OrcamentoArvoreComparativaCalculator;
import com.apexgestor.financeiro.orcamento.engine.OrcamentoDimensaoAggregator;
import com.apexgestor.financeiro.orcamento.engine.OrcamentoDimensaoAggregator.OrcamentoFilialMeta;
import com.apexgestor.financeiro.orcamento.engine.OrcamentoRealizadoComprometidoExtractor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Facade deterministica do motor de consolidacao hierarquica, realizacao por competencia,
 * comprometimento de caixa, projecao de encerramento e analise de desvios orçamentarios.
 */
@Service
public class OrcamentoCalculoService {

    private final OrcamentoRealizadoComprometidoExtractor extractor;
    private final OrcamentoArvoreComparativaCalculator arvoreCalculator;
    private final OrcamentoDimensaoAggregator dimensaoAggregator;

    public OrcamentoCalculoService() {
        this.extractor = new OrcamentoRealizadoComprometidoExtractor();
        this.arvoreCalculator = new OrcamentoArvoreComparativaCalculator(this.extractor);
        this.dimensaoAggregator = new OrcamentoDimensaoAggregator(this.extractor, this.arvoreCalculator);
    }

    @Autowired
    public OrcamentoCalculoService(
            OrcamentoRealizadoComprometidoExtractor extractor,
            OrcamentoArvoreComparativaCalculator arvoreCalculator,
            OrcamentoDimensaoAggregator dimensaoAggregator) {
        this.extractor = extractor;
        this.arvoreCalculator = arvoreCalculator;
        this.dimensaoAggregator = dimensaoAggregator;
    }

    public record TotaisVersao(
            BigDecimal totalReceitasOrcadas,
            BigDecimal totalDeducoesOrcadas,
            BigDecimal totalCmvOrcado,
            BigDecimal totalDespesasOrcadas,
            BigDecimal totalInvestimentosOrcados,
            BigDecimal resultadoLiquidoOrcado,
            BigDecimal margemLiquidaOrcadaPct) {
    }

    public TotaisVersao calcularTotaisVersao(
            List<OrcamentoItem> itens,
            Map<Long, PlanoContasGerencial> contasPorId) {
        return arvoreCalculator.calcularTotaisVersao(itens, contasPorId);
    }

    public OrcamentoComparativoResponseDTO calcularComparativo(
            OrcamentoEmpresarial orcamento,
            OrcamentoVersao versao,
            List<OrcamentoItem> itensVersao,
            Long currentFilialId,
            Long filialFiltroId,
            boolean consolidarFiliais,
            Long centroCustoFiltroId,
            EstrategiaContextoFinanceiroService contexto) {
        Long empresaId = orcamento.getEmpresaId();
        boolean consolidadoEfetivo = orcamento.isEscopoMultifilial()
                && (consolidarFiliais || filialFiltroId == null);
        Long filialEscopoCalculo = orcamento.isEscopoMultifilial()
                ? (consolidadoEfetivo ? null : filialFiltroId)
                : orcamento.getFilialId();

        List<OrcamentoFilialMeta> filiaisMetas = dimensaoAggregator.resolverFiliaisMetas(
                empresaId, currentFilialId, contexto);
        Set<Long> todasFiliaisIds = new LinkedHashSet<>();
        todasFiliaisIds.add(orcamento.getFilialId());
        for (OrcamentoFilialMeta fm : filiaisMetas) {
            todasFiliaisIds.add(fm.id());
        }
        Map<Long, String> nomesFiliais = contexto.mapaNomesFiliais(empresaId, currentFilialId);
        Map<Long, PlanoContasGerencial> contasPorId = contexto.carregarContasPorId(empresaId, todasFiliaisIds);
        Map<Long, CentroCusto> centrosPorId = contexto.carregarCentrosCustoPorId(empresaId, todasFiliaisIds);
        Map<Long, Set<String>> confirmadasPorFilial = contexto.carregarCompetenciasConfirmadasPorFilial(
                empresaId, todasFiliaisIds);

        List<OrcamentoItem> itensFiltrados = dimensaoAggregator.filtrarItens(
                itensVersao,
                orcamento.getFilialId(),
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId);

        LocalDate inicio = orcamento.getDataInicio();
        LocalDate fim = orcamento.getDataFim();

        DreGerencialResponseDTO drePeriodo = contexto.apurarDrePeriodo(
                empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, centroCustoFiltroId, inicio, fim);
        FluxoCaixaPainelResponseDTO fluxoPeriodo = contexto.consultarFluxoCaixaPeriodo(
                empresaId, currentFilialId, filialEscopoCalculo, consolidadoEfetivo, centroCustoFiltroId, inicio, fim);

        LocalDate hoje = LocalDate.now();
        boolean periodoFuturo = hoje.isBefore(inicio);
        boolean periodoEncerrado = hoje.isAfter(fim);
        BigDecimal fracaoDecorrida = arvoreCalculator.calcularFracaoDecorrida(inicio, fim, hoje);
        String premissaProjecao = arvoreCalculator.resolverPremissaProjecao(inicio, fim, hoje, fracaoDecorrida);

        Map<Long, BigDecimal> realizadoPorContaId = extractor.extrairRealizadoPorContaDaDre(drePeriodo);
        Map<String, BigDecimal> realizadoPorCodigoConta = extractor.extrairRealizadoPorCodigoDaDre(drePeriodo);
        Map<Long, BigDecimal> comprometidoEmAbertoPorContaId = extractor.extrairComprometidoAbertoPorConta(
                fluxoPeriodo, inicio, fim, centroCustoFiltroId);
        Map<Long, BigDecimal> comprometidoExtraCompetenciaPorContaId = extractor.extrairComprometidoExtraCompetenciaPorConta(
                fluxoPeriodo, inicio, fim, centroCustoFiltroId);
        Map<String, BigDecimal> comprometidoEmAbertoPorCodigo = extractor.indexarPorCodigoConta(
                comprometidoEmAbertoPorContaId, contasPorId);
        Map<String, BigDecimal> comprometidoExtraCompetenciaPorCodigo = extractor.indexarPorCodigoConta(
                comprometidoExtraCompetenciaPorContaId, contasPorId);

        Map<Long, BigDecimal> orcadoPorConta = new LinkedHashMap<>();
        Map<String, BigDecimal> orcadoPorCodigo = new LinkedHashMap<>();
        for (OrcamentoItem item : itensFiltrados) {
            BigDecimal val = extractor.scale2(item.getValorOrcado());
            orcadoPorConta.merge(item.getPlanoContaId(), val, BigDecimal::add);
            PlanoContasGerencial contaItem = contasPorId.get(item.getPlanoContaId());
            if (contaItem != null && contaItem.getCodigo() != null) {
                orcadoPorCodigo.merge(contaItem.getCodigo(), val, BigDecimal::add);
            }
        }

        List<PlanoContasGerencial> planoReferencia = dimensaoAggregator.resolverPlanoReferencia(
                contasPorId,
                filialEscopoCalculo != null ? filialEscopoCalculo : orcamento.getFilialId());
        Map<Long, PlanoContasGerencial> planoRefPorId = new LinkedHashMap<>();
        for (PlanoContasGerencial c : planoReferencia) {
            planoRefPorId.put(c.getIdPlanoConta(), c);
        }

        List<OrcamentoComparativoLinhaDTO> linhasHierarquicas = arvoreCalculator.construirArvoreComparativa(
                planoReferencia,
                orcadoPorConta,
                orcadoPorCodigo,
                realizadoPorContaId,
                realizadoPorCodigoConta,
                comprometidoEmAbertoPorContaId,
                comprometidoEmAbertoPorCodigo,
                comprometidoExtraCompetenciaPorContaId,
                comprometidoExtraCompetenciaPorCodigo,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida);

        List<OrcamentoComparativoLinhaDTO> folhasAnaliticas = arvoreCalculator.coletarFolhasAnaliticas(linhasHierarquicas);

        OrcamentoIndicadoresExecucaoDTO indicadores = arvoreCalculator.montarIndicadoresExecucao(
                itensFiltrados,
                planoRefPorId,
                contasPorId,
                drePeriodo,
                comprometidoEmAbertoPorContaId,
                comprometidoExtraCompetenciaPorContaId,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida,
                premissaProjecao);

        List<OrcamentoDimensaoResumoDTO> porGrupoDre = dimensaoAggregator.calcularResumoPorGrupoDre(folhasAnaliticas);
        List<OrcamentoDimensaoResumoDTO> porCentroCusto = dimensaoAggregator.calcularResumoPorCentroCusto(
                itensFiltrados,
                centrosPorId,
                contasPorId,
                empresaId,
                currentFilialId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                inicio,
                fim,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida,
                contexto);
        List<OrcamentoDimensaoResumoDTO> porFilial = dimensaoAggregator.calcularResumoPorFilial(
                orcamento,
                itensVersao,
                nomesFiliais,
                contasPorId,
                centrosPorId,
                empresaId,
                currentFilialId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                inicio,
                fim,
                periodoFuturo,
                periodoEncerrado,
                fracaoDecorrida,
                contexto);
        List<OrcamentoSerieMensalDTO> serieMensal = dimensaoAggregator.calcularSerieMensal(
                orcamento,
                itensFiltrados,
                contasPorId,
                confirmadasPorFilial,
                fluxoPeriodo,
                empresaId,
                currentFilialId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                hoje,
                contexto);
        List<String> alertas = arvoreCalculator.construirAlertas(drePeriodo, indicadores, linhasHierarquicas);

        return new OrcamentoComparativoResponseDTO(
                orcamento.getIdOrcamento(),
                versao.getIdOrcamentoVersao(),
                versao.getNumeroVersao(),
                versao.getRotuloVersao(),
                versao.getStatus(),
                orcamento.getCodigo(),
                orcamento.getNome(),
                orcamento.getPeriodicidade(),
                inicio,
                fim,
                empresaId,
                filialEscopoCalculo,
                consolidadoEfetivo,
                centroCustoFiltroId,
                indicadores,
                linhasHierarquicas,
                porGrupoDre,
                porCentroCusto,
                porFilial,
                serieMensal,
                alertas);
    }

    public List<OrcamentoComparativoLinhaDTO> coletarFolhasAnaliticas(List<OrcamentoComparativoLinhaDTO> arvore) {
        return arvoreCalculator.coletarFolhasAnaliticas(arvore);
    }

    public String classificarDesvioPorNatureza(
            boolean isReceitaOuLucro,
            BigDecimal orcado,
            BigDecimal realizado) {
        return arvoreCalculator.classificarDesvioPorNatureza(isReceitaOuLucro, orcado, realizado);
    }

    public boolean isContaNaturezaReceita(PlanoContasGerencial conta) {
        return extractor.isContaNaturezaReceita(conta);
    }

    public BigDecimal percentualVariacao(BigDecimal atual, BigDecimal base) {
        return extractor.percentualVariacao(atual, base);
    }

    public BigDecimal percentualSeguro(BigDecimal numerador, BigDecimal denominador) {
        return extractor.percentualSeguro(numerador, denominador);
    }

    public BigDecimal scale2(BigDecimal valor) {
        return extractor.scale2(valor);
    }
}
