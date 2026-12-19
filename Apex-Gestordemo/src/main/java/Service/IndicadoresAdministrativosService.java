package Service;

import static com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.*;

import DTO.AplicarPrecoProdutoRequestDTO;
import DTO.BalancoPatrimonialGerencialRequestDTO;
import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.DiagnosticoAdministrativoItemDTO;
import DTO.DreGerencialResponseDTO;
import DTO.FluxoCaixaPainelResponseDTO;
import DTO.IndicadorDetalhadoDTO;
import DTO.InvestimentosRetornoPainelDTO;
import DTO.LiquidezEndividamentoPainelDTO;
import DTO.PainelInteligenciaAdministrativaResponseDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import DTO.PontoEquilibrioPainelDTO;
import DTO.PrazosCiclosPainelDTO;
import DTO.ProdutoResponseDTO;
import DTO.RentabilidadePainelDTO;
import DTO.SimulacaoInvestimentoRequestDTO;
import DTO.SimulacaoPrecificacaoRequestDTO;
import DTO.SimulacaoPrecificacaoResponseDTO;
import Model.ParametroInteligenciaAdministrativa;
import com.apexgestor.financeiro.indicadores.BalancoParametroService;
import com.apexgestor.financeiro.indicadores.CapitalGiroLiquidezCalculator;
import com.apexgestor.financeiro.indicadores.IndicadoresMathSupport;
import com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.DadosOperacionaisEscopo;
import com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.ResultadoRentabilidadeCalculada;
import com.apexgestor.financeiro.indicadores.IndicadoresMathSupport.SaldosOperacionaisInstantaneos;
import com.apexgestor.financeiro.indicadores.InvestimentoDiagnosticoEngine;
import com.apexgestor.financeiro.indicadores.PrecificacaoSimulacaoService;
import com.apexgestor.financeiro.indicadores.RentabilidadePontoEquilibrioCalculator;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import com.apexgestor.shared.cache.CacheConfig;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Facade transacional da Inteligencia Administrativa (Lotes 4.1 a 4.8).
 */
@Service
public class IndicadoresAdministrativosService {

    private final DreGerencialService dreGerencialService;
    private final FluxoCaixaService fluxoCaixaService;
    private final IndicadoresMathSupport mathSupport;
    private final BalancoParametroService balancoParametroService;
    private final RentabilidadePontoEquilibrioCalculator rentabilidadePontoEquilibrioCalculator;
    private final PrecificacaoSimulacaoService precificacaoSimulacaoService;
    private final CapitalGiroLiquidezCalculator capitalGiroLiquidezCalculator;
    private final InvestimentoDiagnosticoEngine investimentoDiagnosticoEngine;

    public IndicadoresAdministrativosService(
            DreGerencialService dreGerencialService,
            FluxoCaixaService fluxoCaixaService,
            IndicadoresMathSupport mathSupport,
            BalancoParametroService balancoParametroService,
            RentabilidadePontoEquilibrioCalculator rentabilidadePontoEquilibrioCalculator,
            PrecificacaoSimulacaoService precificacaoSimulacaoService,
            CapitalGiroLiquidezCalculator capitalGiroLiquidezCalculator,
            InvestimentoDiagnosticoEngine investimentoDiagnosticoEngine) {
        this.dreGerencialService = dreGerencialService;
        this.fluxoCaixaService = fluxoCaixaService;
        this.mathSupport = mathSupport;
        this.balancoParametroService = balancoParametroService;
        this.rentabilidadePontoEquilibrioCalculator = rentabilidadePontoEquilibrioCalculator;
        this.precificacaoSimulacaoService = precificacaoSimulacaoService;
        this.capitalGiroLiquidezCalculator = capitalGiroLiquidezCalculator;
        this.investimentoDiagnosticoEngine = investimentoDiagnosticoEngine;
    }

    @Transactional(readOnly = true)
    public ParametroInteligenciaAdministrativaDTO consultarParametros(Long empresaId, Long filialId) {
        return balancoParametroService.consultarParametros(empresaId, filialId);
    }

    @Transactional
    public ParametroInteligenciaAdministrativaDTO salvarParametros(
            ParametroInteligenciaAdministrativaDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return balancoParametroService.salvarParametros(body, empresaId, filialId, request);
    }

    @Transactional(readOnly = true)
    public BalancoPatrimonialGerencialResponseDTO consultarBalancoPatrimonial(
            String competencia,
            Long empresaId,
            Long filialId) {
        return balancoParametroService.consultarBalancoPatrimonial(competencia, empresaId, filialId);
    }

    @Transactional
    public BalancoPatrimonialGerencialResponseDTO salvarBalancoPatrimonial(
            BalancoPatrimonialGerencialRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return balancoParametroService.salvarBalancoPatrimonial(body, empresaId, filialId, request);
    }

    @Cacheable(
            cacheNames = CacheConfig.CACHE_INDICADORES_PAINEL,
            key = "T(com.apexgestor.shared.cache.CacheConfig).tenantKey(#empresaId, #currentFilialId, 'painel', #competencia, #dataInicio, #dataFim, #filialFiltroId, #consolidarFiliais)",
            sync = true)
    @Transactional(readOnly = true)
    public PainelInteligenciaAdministrativaResponseDTO consultarPainelConsolidado(
            String competencia,
            LocalDate dataInicio,
            LocalDate dataFim,
            Long filialFiltroId,
            Boolean consolidarFiliais,
            Long empresaId,
            Long currentFilialId) {
        requireTenant(empresaId, currentFilialId);

        YearMonth ym = balancoParametroService.resolverCompetencia(competencia);
        LocalDate inicio = dataInicio != null ? dataInicio : ym.atDay(1);
        LocalDate fim = dataFim != null ? dataFim : ym.atEndOfMonth();
        if (fim.isBefore(inicio)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A data final nao pode ser anterior a data inicial.");
        }
        long dias = ChronoUnit.DAYS.between(inicio, fim) + 1;
        if (dias > 731) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O intervalo maximo de analise e de 731 dias.");
        }

        boolean consolidar = Boolean.TRUE.equals(consolidarFiliais);
        Long filialAlvo = consolidar ? null : (filialFiltroId != null ? filialFiltroId : currentFilialId);
        List<Long> filiaisEscopo = balancoParametroService.resolverFiliaisEscopo(empresaId, currentFilialId, filialAlvo, consolidar);
        String filialNome = consolidar
                ? "Consolidado da Empresa (" + filiaisEscopo.size() + " filial(is))"
                : balancoParametroService.obterNomeFilial(empresaId, filialAlvo != null ? filialAlvo : currentFilialId);

        ParametroInteligenciaAdministrativa paramEntity = balancoParametroService.obterOuCriarParametrosEmMemoria(
                empresaId, filialAlvo != null ? filialAlvo : currentFilialId);
        ParametroInteligenciaAdministrativaDTO parametros = balancoParametroService.toParametroDto(paramEntity);

        DadosOperacionaisEscopo dadosEscopo = mathSupport.carregarDadosOperacionaisEscopo(empresaId, filiaisEscopo);

        DreGerencialService.FiltroDreRequest filtroDre = new DreGerencialService.FiltroDreRequest(
                dataInicio != null || dataFim != null ? "PERSONALIZADO" : "MENSAL",
                ym.toString(), ym.getYear(), null, null, inicio, fim, true,
                null, null, null, null, filialAlvo, consolidar);
        DreGerencialResponseDTO dre = dreGerencialService.apurarDre(filtroDre, empresaId, currentFilialId);

        com.apexgestor.financeiro.fluxocaixa.FluxoCaixaPainelProjecaoEngine.ResumoIndicadoresFluxo resumoFluxo =
                fluxoCaixaService.calcularResumoIndicadoresPeriodo(
                        inicio, fim, null, null, filialAlvo, consolidar, empresaId, currentFilialId,
                        dadosEscopo.contasFinanceirasPorFilial(),
                        dadosEscopo.contasReceberPorFilial(),
                        dadosEscopo.contasPagarPorFilial(),
                        dadosEscopo.despesasPorFilial());

        SaldosOperacionaisInstantaneos saldosOp = mathSupport.apurarSaldosOperacionaisInstantaneos(dadosEscopo, filiaisEscopo);
        BalancoPatrimonialGerencialResponseDTO balanco = balancoParametroService.obterBalancoConsolidadoEscopo(
                ym, empresaId, filiaisEscopo, filialAlvo != null ? filialAlvo : currentFilialId, saldosOp, dadosEscopo);

        ResultadoRentabilidadeCalculada rentCalc = rentabilidadePontoEquilibrioCalculator.calcularRentabilidade(
                empresaId, currentFilialId, filiaisEscopo, inicio, fim, dre, paramEntity, dadosEscopo);
        RentabilidadePainelDTO rentabilidade = rentCalc.painel();

        PontoEquilibrioPainelDTO pontoEquilibrio = rentabilidadePontoEquilibrioCalculator.calcularPontoEquilibrio(
                inicio, fim, rentCalc, dre, balanco, paramEntity);

        SimulacaoPrecificacaoResponseDTO precificacaoPadrao = precificacaoSimulacaoService.calcularPrecificacaoPadrao(
                filiaisEscopo, paramEntity, dadosEscopo);

        CapitalGiroPainelDTO capitalGiro = capitalGiroLiquidezCalculator.calcularCapitalGiro(
                ym, empresaId, filiaisEscopo, saldosOp, balanco);

        PrazosCiclosPainelDTO prazosCiclos = capitalGiroLiquidezCalculator.calcularPrazosCiclos(
                ym, inicio, fim, empresaId, currentFilialId, filiaisEscopo, filialAlvo, consolidar, dre, saldosOp, dadosEscopo);

        LiquidezEndividamentoPainelDTO liquidezEndividamento = capitalGiroLiquidezCalculator.calcularLiquidezEndividamento(
                saldosOp, balanco);

        InvestimentosRetornoPainelDTO investimentosRetorno = investimentoDiagnosticoEngine.calcularInvestimentosRetorno(
                dre,
                resumoFluxo.geracaoLiquidaCaixaRealizado(),
                resumoFluxo.disponibilidadeParaInvestimento(),
                resumoFluxo.margemSegurancaInvestimento(),
                balanco,
                paramEntity,
                null);

        String rotuloPeriodo = dre.rotuloPeriodo();
        LocalDateTime agora = LocalDateTime.now();
        List<IndicadorDetalhadoDTO> catalogo = investimentoDiagnosticoEngine.construirCatalogoIndicadores(
                rotuloPeriodo, agora, rentabilidade, pontoEquilibrio, precificacaoPadrao,
                capitalGiro, prazosCiclos, liquidezEndividamento, investimentosRetorno, paramEntity, balanco);

        List<DiagnosticoAdministrativoItemDTO> diagnosticos = investimentoDiagnosticoEngine.construirDiagnosticosAdministrativos(
                rotuloPeriodo, dre, rentabilidade, pontoEquilibrio, capitalGiro, prazosCiclos,
                liquidezEndividamento, paramEntity, balanco);

        return new PainelInteligenciaAdministrativaResponseDTO(
                ym.toString(), inicio, fim, empresaId,
                consolidar ? null : (filialAlvo != null ? filialAlvo : currentFilialId),
                filialNome, consolidar, agora, parametros, balanco, rentabilidade,
                pontoEquilibrio, precificacaoPadrao, capitalGiro, prazosCiclos,
                liquidezEndividamento, investimentosRetorno, catalogo, diagnosticos);
    }

    @Transactional(readOnly = true)
    public SimulacaoPrecificacaoResponseDTO simularPrecificacao(
            SimulacaoPrecificacaoRequestDTO body,
            Long empresaId,
            Long filialId) {
        return precificacaoSimulacaoService.simularPrecificacao(body, empresaId, filialId);
    }

    @Transactional
    public ProdutoResponseDTO aplicarPrecoProdutoAutorizado(
            AplicarPrecoProdutoRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        return precificacaoSimulacaoService.aplicarPrecoProdutoAutorizado(body, empresaId, filialId, request);
    }

    @Transactional(readOnly = true)
    public InvestimentosRetornoPainelDTO simularInvestimento(
            SimulacaoInvestimentoRequestDTO body,
            String competencia,
            Long empresaId,
            Long filialId) {
        return investimentoDiagnosticoEngine.simularInvestimento(body, competencia, empresaId, filialId);
    }
}
