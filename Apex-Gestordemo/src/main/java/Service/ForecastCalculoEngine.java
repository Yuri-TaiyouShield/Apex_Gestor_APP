package Service;

import static com.apexgestor.financeiro.forecast.engine.ForecastEngineMath.*;

import DTO.ForecastAlertaRiscoDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastContaProjetadaDTO;
import DTO.ForecastDimensaoProjetadaDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRegraLinhaInputDTO;
import DTO.ForecastAcuraciaLinhaDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import Model.MetodoForecast;
import Model.PlanoContasGerencial;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import com.apexgestor.financeiro.forecast.engine.ForecastComparativoAcuraciaEngine;
import com.apexgestor.financeiro.forecast.engine.ForecastDreMatrixAssembler;
import com.apexgestor.financeiro.forecast.engine.ForecastFluxoNcgProjector;
import com.apexgestor.financeiro.forecast.engine.ForecastSeriesProjector;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Motor estatistico, contabil e financeiro deterministico do Sublote 5.2 (Forecast).
 * Opera exclusivamente em BigDecimal com arredondamento HALF_UP e preserva separacao entre competencia e caixa.
 */
@Service
public class ForecastCalculoEngine {

    private final ForecastSeriesProjector seriesProjector;
    private final ForecastDreMatrixAssembler dreAssembler;
    private final ForecastFluxoNcgProjector fluxoNcgProjector;
    private final ForecastComparativoAcuraciaEngine comparativoAcuraciaEngine;

    public ForecastCalculoEngine() {
        this.seriesProjector = new ForecastSeriesProjector();
        this.dreAssembler = new ForecastDreMatrixAssembler();
        this.fluxoNcgProjector = new ForecastFluxoNcgProjector();
        this.comparativoAcuraciaEngine = new ForecastComparativoAcuraciaEngine(this.dreAssembler);
    }

    @Autowired
    public ForecastCalculoEngine(
            ForecastSeriesProjector seriesProjector,
            ForecastDreMatrixAssembler dreAssembler,
            ForecastFluxoNcgProjector fluxoNcgProjector,
            ForecastComparativoAcuraciaEngine comparativoAcuraciaEngine) {
        this.seriesProjector = seriesProjector;
        this.dreAssembler = dreAssembler;
        this.fluxoNcgProjector = fluxoNcgProjector;
        this.comparativoAcuraciaEngine = comparativoAcuraciaEngine;
    }

    public record ObservacaoMes(YearMonth competencia, BigDecimal valor) {
    }

    public record PontoSerieProjetada(
            YearMonth competencia,
            BigDecimal valor,
            MetodoForecast metodoSolicitado,
            MetodoForecast metodoAplicado,
            StatusConfiabilidadeIndicador confiabilidade,
            String explicacao) {
    }

    public record ResultadoSerieProjetada(
            List<PontoSerieProjetada> pontos,
            int baseHistoricaMeses,
            MetodoForecast metodoSolicitado,
            MetodoForecast metodoAplicado,
            StatusConfiabilidadeIndicador confiabilidade,
            List<String> limitacoes) {
    }

    public ForecastProjecaoCalculadaDTO calcularProjecaoCompleta(
            List<DefinicaoLinhaDre> estrutura17Linhas,
            Integer anoReferencia,
            YearMonth inicioProjecao,
            YearMonth dataBaseCorteEfetiva,
            int horizonteMeses,
            int janelaHistoricaMeses,
            TipoCenarioForecast tipoCenario,
            MetodoForecast metodoPrincipal,
            boolean permitirRebaixamentoMetodo,
            ForecastPremissasCenarioInputDTO premissasCenario,
            List<ForecastRegraLinhaInputDTO> regrasLinhas,
            List<ContextoDreMes> historicoDre,
            Optional<ContextoOrcamentoAprovado> orcamentoAprovado,
            ContextoCapitalGiroECiclos capitalGiroECiclos,
            ContextoFluxoCaixaEstendido fluxoEstendido,
            Collection<PlanoContasGerencial> contasEscopo) {

        List<YearMonth> mesesHorizonte = listarMesesHorizonte(inicioProjecao, horizonteMeses);
        YearMonth dataBaseCorte = dataBaseCorteEfetiva != null
                ? dataBaseCorteEfetiva
                : resolverDataBaseCorteFallback(inicioProjecao);

        List<ContextoDreMes> historicoTreinamento = historicoDre == null
                ? List.of()
                : historicoDre.stream()
                        .filter(dm -> dm != null && dm.competencia() != null && !dm.competencia().isAfter(dataBaseCorte))
                        .sorted((a, b) -> a.competencia().compareTo(b.competencia()))
                        .toList();

        int mesesHistoricoEfetivos = (int) historicoTreinamento.stream()
                .filter(ContextoDreMes::competenciaEncerrada)
                .filter(ContextoDreMes::possuiHistoricoOperacional)
                .count();

        Map<Integer, ForecastRegraLinhaInputDTO> regrasPorLinha = new LinkedHashMap<>();
        Map<Long, ForecastRegraLinhaInputDTO> regrasPorConta = new LinkedHashMap<>();
        if (regrasLinhas != null) {
            for (ForecastRegraLinhaInputDTO regra : regrasLinhas) {
                if (regra == null) {
                    continue;
                }
                if (regra.planoContaId() != null) {
                    regrasPorConta.putIfAbsent(regra.planoContaId(), regra);
                } else if (regra.numeroLinhaDre() != null) {
                    regrasPorLinha.putIfAbsent(regra.numeroLinhaDre(), regra);
                }
            }
        }

        Set<String> limitacoesGerais = new LinkedHashSet<>();
        dreAssembler.coletarLimitacoesHistorico(historicoTreinamento, orcamentoAprovado, mesesHistoricoEfetivos, limitacoesGerais);

        Map<Integer, List<PlanoContasGerencial>> contasPorLinha = dreAssembler.agruparContasPorLinha(estrutura17Linhas, contasEscopo);
        Map<Integer, Map<YearMonth, BigDecimal>> baseRealistaPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> otimistaPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> pessimistaPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> personalizadoPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> orcadoPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> realizadoRefPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, ResultadoSerieProjetada> resultadosBase = new LinkedHashMap<>();
        Map<Integer, List<ForecastContaProjetadaDTO>> contasDtoPorLinha = new LinkedHashMap<>();

        ForecastPremissasCenarioInputDTO premNorm = dreAssembler.normalizarPremissas(premissasCenario);
        Map<YearMonth, ContextoDreMes> dreMesPorYm = new LinkedHashMap<>();
        if (historicoDre != null) {
            for (ContextoDreMes dm : historicoDre) {
                if (dm != null && dm.competencia() != null) {
                    dreMesPorYm.put(dm.competencia(), dm);
                }
            }
        }

        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            if (LINHAS_DERIVADAS.contains(def.numero())) {
                continue;
            }
            boolean sinalizada = LINHAS_SINALIZADAS.contains(def.numero());
            ForecastRegraLinhaInputDTO regraLinha = regrasPorLinha.get(def.numero());
            MetodoForecast metodoLinha = regraLinha != null && regraLinha.metodo() != null
                    ? regraLinha.metodo()
                    : metodoPrincipal;

            List<PlanoContasGerencial> contasLinha = contasPorLinha.getOrDefault(def.numero(), List.of());
            boolean possuiOverrideEmConta = contasLinha.stream()
                    .anyMatch(c -> regrasPorConta.containsKey(c.getIdPlanoConta()));

            List<ObservacaoMes> serieHistLinha = dreAssembler.extrairSerieHistoricaLinha(historicoTreinamento, def.numero());
            Map<YearMonth, BigDecimal> orcLineMap = dreAssembler.extrairMapaOrcamentoLinha(orcamentoAprovado, mesesHorizonte, def.numero());
            orcadoPorLinhaMes.put(def.numero(), orcLineMap);

            Map<YearMonth, BigDecimal> realRefMap = new LinkedHashMap<>();
            for (YearMonth ym : mesesHorizonte) {
                ContextoDreMes dm = dreMesPorYm.get(ym);
                realRefMap.put(ym, (dm != null && dm.valoresPorLinha() != null)
                        ? dm.valoresPorLinha().get(def.numero())
                        : null);
            }
            realizadoRefPorLinhaMes.put(def.numero(), realRefMap);

            ResultadoSerieProjetada resLinhaMacro;
            List<ForecastContaProjetadaDTO> contasProjetadas = new ArrayList<>();

            if (!contasLinha.isEmpty()) {
                Map<YearMonth, BigDecimal> somaContasRealista = new LinkedHashMap<>();
                Map<YearMonth, StatusConfiabilidadeIndicador> piorConfConta = new LinkedHashMap<>();
                for (YearMonth ym : mesesHorizonte) {
                    somaContasRealista.put(ym, ZERO);
                    piorConfConta.put(ym, StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
                }

                Set<YearMonth> mesesComContaInsuficiente = new LinkedHashSet<>();
                Set<String> limsContas = new LinkedHashSet<>();
                for (PlanoContasGerencial conta : contasLinha) {
                    ForecastRegraLinhaInputDTO regraConta = regrasPorConta.get(conta.getIdPlanoConta());
                    MetodoForecast metConta = regraConta != null && regraConta.metodo() != null
                            ? regraConta.metodo()
                            : metodoLinha;
                    List<ObservacaoMes> histConta = dreAssembler.extrairSerieHistoricaConta(historicoTreinamento, conta);
                    Map<YearMonth, BigDecimal> orcConta = dreAssembler.extrairMapaOrcamentoConta(orcamentoAprovado, mesesHorizonte, conta);

                    ForecastRegraLinhaInputDTO regraEfetivaConta = regraConta != null
                            ? regraConta
                            : dreAssembler.construirRegraDerivada(metConta, regraLinha);
                    ResultadoSerieProjetada resConta = projetarSerie(
                            histConta, mesesHorizonte, regraEfetivaConta, orcConta,
                            premNorm.fatoresSazonalidadePorMes(), sinalizada,
                            permitirRebaixamentoMetodo, janelaHistoricaMeses);
                    limsContas.addAll(resConta.limitacoes());

                    Map<YearMonth, BigDecimal> contaOtim = new LinkedHashMap<>();
                    Map<YearMonth, BigDecimal> contaPess = new LinkedHashMap<>();
                    Map<YearMonth, BigDecimal> contaPers = new LinkedHashMap<>();
                    List<ForecastCelulaMensalDTO> celulasConta = new ArrayList<>();

                    for (PontoSerieProjetada p : resConta.pontos()) {
                        BigDecimal vBase = p.valor();
                        BigDecimal vOtim = dreAssembler.aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.OTIMISTA, premNorm);
                        BigDecimal vPess = dreAssembler.aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PESSIMISTA, premNorm);
                        BigDecimal vPers = dreAssembler.aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PERSONALIZADO, premNorm);
                        contaOtim.put(p.competencia(), vOtim);
                        contaPess.put(p.competencia(), vPess);
                        contaPers.put(p.competencia(), vPers);
                        if (vBase == null) {
                            mesesComContaInsuficiente.add(p.competencia());
                            piorConfConta.put(p.competencia(), piorConfiabilidade(piorConfConta.get(p.competencia()), p.confiabilidade()));
                        } else if (somaContasRealista.get(p.competencia()) != null) {
                            somaContasRealista.put(p.competencia(), scale2(somaContasRealista.get(p.competencia()).add(vBase)));
                        }
                        BigDecimal vOrcC = orcConta.get(p.competencia());
                        ContextoDreMes dm = dreMesPorYm.get(p.competencia());
                        BigDecimal vRealC = dm != null ? dreAssembler.valorContaNoMes(dm, conta) : null;
                        celulasConta.add(new ForecastCelulaMensalDTO(
                                p.competencia().toString(),
                                p.competencia().format(MES_ROTULO),
                                vBase, vOtim, vPess, vPers, vOrcC, vRealC,
                                p.confiabilidade(), p.metodoAplicado(), p.explicacao()));
                    }

                    boolean temMovimentoOuRegra = regraConta != null
                            || !histConta.stream().filter(o -> o.valor() != null && o.valor().compareTo(BigDecimal.ZERO) != 0).toList().isEmpty()
                            || orcConta.values().stream().anyMatch(v -> v != null && v.compareTo(BigDecimal.ZERO) != 0);
                    if (temMovimentoOuRegra) {
                        contasProjetadas.add(new ForecastContaProjetadaDTO(
                                conta.getIdPlanoConta(),
                                conta.getCodigo(),
                                conta.getNome(),
                                def.numero(),
                                def.codigo(),
                                resConta.metodoSolicitado(),
                                resConta.metodoAplicado(),
                                resConta.confiabilidade(),
                                somarNullable(resConta.pontos().stream().map(PontoSerieProjetada::valor).toList()),
                                somarNullable(contaOtim.values()),
                                somarNullable(contaPess.values()),
                                somarNullable(contaPers.values()),
                                somarNullable(orcConta.values()),
                                celulasConta,
                                resConta.limitacoes()));
                    }
                }

                if (possuiOverrideEmConta) {
                    List<PontoSerieProjetada> pontosConsolidados = new ArrayList<>();
                    Set<String> lims = new LinkedHashSet<>(limsContas);
                    for (YearMonth ym : mesesHorizonte) {
                        boolean mesInsuf = mesesComContaInsuficiente.contains(ym);
                        BigDecimal valCons = mesInsuf ? null : somaContasRealista.get(ym);
                        StatusConfiabilidadeIndicador st = valCons == null
                                ? piorConfConta.get(ym)
                                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
                        if (valCons == null) {
                            somaContasRealista.put(ym, null);
                            lims.add("Conta analitica vinculada a linha " + def.numero() + " com dados insuficientes em " + ym + ".");
                        }
                        pontosConsolidados.add(new PontoSerieProjetada(
                                ym, valCons, metodoLinha, metodoLinha, st,
                                "Consolidacao das contas analiticas projetadas na linha " + def.titulo() + "."));
                    }
                    StatusConfiabilidadeIndicador confLinha = !mesesComContaInsuficiente.isEmpty()
                            ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                            : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
                    resLinhaMacro = new ResultadoSerieProjetada(
                            pontosConsolidados, serieHistLinha.size(), metodoLinha, metodoLinha, confLinha, List.copyOf(lims));
                } else {
                    resLinhaMacro = projetarSerie(
                            serieHistLinha, mesesHorizonte,
                            regraLinha != null ? regraLinha : dreAssembler.construirRegraDerivada(metodoLinha, null),
                            orcLineMap, premNorm.fatoresSazonalidadePorMes(), sinalizada,
                            permitirRebaixamentoMetodo, janelaHistoricaMeses);
                }
            } else {
                resLinhaMacro = projetarSerie(
                        serieHistLinha, mesesHorizonte,
                        regraLinha != null ? regraLinha : dreAssembler.construirRegraDerivada(metodoLinha, null),
                        orcLineMap, premNorm.fatoresSazonalidadePorMes(), sinalizada,
                        permitirRebaixamentoMetodo, janelaHistoricaMeses);
            }

            resultadosBase.put(def.numero(), resLinhaMacro);
            contasDtoPorLinha.put(def.numero(), contasProjetadas);
            limitacoesGerais.addAll(resLinhaMacro.limitacoes());

            Map<YearMonth, BigDecimal> mapReal = new LinkedHashMap<>();
            Map<YearMonth, BigDecimal> mapOtim = new LinkedHashMap<>();
            Map<YearMonth, BigDecimal> mapPess = new LinkedHashMap<>();
            Map<YearMonth, BigDecimal> mapPers = new LinkedHashMap<>();
            for (PontoSerieProjetada p : resLinhaMacro.pontos()) {
                BigDecimal vBase = p.valor();
                mapReal.put(p.competencia(), vBase);
                mapOtim.put(p.competencia(), dreAssembler.aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.OTIMISTA, premNorm));
                mapPess.put(p.competencia(), dreAssembler.aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PESSIMISTA, premNorm));
                mapPers.put(p.competencia(), dreAssembler.aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PERSONALIZADO, premNorm));
            }
            baseRealistaPorLinhaMes.put(def.numero(), mapReal);
            otimistaPorLinhaMes.put(def.numero(), mapOtim);
            pessimistaPorLinhaMes.put(def.numero(), mapPess);
            personalizadoPorLinhaMes.put(def.numero(), mapPers);
        }

        dreAssembler.preencherSubtotaisDre(mesesHorizonte, baseRealistaPorLinhaMes);
        dreAssembler.preencherSubtotaisDre(mesesHorizonte, otimistaPorLinhaMes);
        dreAssembler.preencherSubtotaisDre(mesesHorizonte, pessimistaPorLinhaMes);
        dreAssembler.preencherSubtotaisDre(mesesHorizonte, personalizadoPorLinhaMes);
        dreAssembler.preencherOrcadoRealizadoSubtotais(mesesHorizonte, orcamentoAprovado, orcadoPorLinhaMes, historicoDre, realizadoRefPorLinhaMes);

        List<ForecastDreLinhaDTO> dreLinhasDto = dreAssembler.montarDreLinhasDto(
                estrutura17Linhas, mesesHorizonte, tipoCenario, metodoPrincipal, mesesHistoricoEfetivos,
                resultadosBase, baseRealistaPorLinhaMes, otimistaPorLinhaMes, pessimistaPorLinhaMes,
                personalizadoPorLinhaMes, orcadoPorLinhaMes, realizadoRefPorLinhaMes, contasDtoPorLinha, limitacoesGerais);

        dreAssembler.verificarCoerenciaMargem(historicoTreinamento, dreLinhasDto, limitacoesGerais);

        Map<Integer, Map<YearMonth, BigDecimal>> matrizAtiva = dreAssembler.selecionarMatrizCenario(
                tipoCenario, baseRealistaPorLinhaMes, otimistaPorLinhaMes, pessimistaPorLinhaMes, personalizadoPorLinhaMes);

        List<ForecastFluxoCaixaMensalDTO> fluxoMensal = new ArrayList<>();
        List<ForecastNcgMensalDTO> ncgMensal = new ArrayList<>();
        List<ForecastAlertaRiscoDTO> alertas = new ArrayList<>();

        StatusConfiabilidadeIndicador[] statusCaixaNcg = fluxoNcgProjector.calcularFluxoENcgMensal(
                mesesHorizonte, tipoCenario, premNorm, matrizAtiva, capitalGiroECiclos,
                fluxoEstendido, fluxoMensal, ncgMensal, alertas, limitacoesGerais);

        Map<Integer, BigDecimal> totaisCenario = new LinkedHashMap<>();
        for (int num = 1; num <= 17; num++) {
            totaisCenario.put(num, somarNullable(matrizAtiva.get(num).values()));
        }
        BigDecimal recBrutaTotal = totaisCenario.get(1);
        BigDecimal deducoesTotal = somarParcelas(totaisCenario.get(2), totaisCenario.get(3), totaisCenario.get(4));
        BigDecimal recLiqTotal = totaisCenario.get(5);
        BigDecimal cmvTotal = totaisCenario.get(6);
        BigDecimal despesasTotal = somarParcelas(
                totaisCenario.get(8), totaisCenario.get(9), totaisCenario.get(10),
                totaisCenario.get(11), totaisCenario.get(16));
        BigDecimal resOpTotal = totaisCenario.get(13);
        BigDecimal lucroLiqTotal = totaisCenario.get(17);
        BigDecimal margemLiqPct = (lucroLiqTotal != null && recLiqTotal != null && recLiqTotal.compareTo(BigDecimal.ZERO) > 0)
                ? scale4(lucroLiqTotal.multiply(CEM, MC).divide(recLiqTotal, MC))
                : null;

        BigDecimal geracaoCaixaAcum = scale2(fluxoMensal.stream()
                .map(ForecastFluxoCaixaMensalDTO::geracaoLiquidaCaixaProjetada)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal saldoCaixaFinal = fluxoMensal.isEmpty()
                ? fluxoEstendido.saldoInicialCaixa()
                : fluxoMensal.get(fluxoMensal.size() - 1).saldoCaixaProjetadoFinal();

        BigDecimal ncgInicialBase = capitalGiroECiclos.capitalGiro() != null
                ? scale2(capitalGiroECiclos.capitalGiro().necessidadeCapitalGiroNcg())
                : null;
        BigDecimal ncgFinal = ncgMensal.isEmpty() ? ncgInicialBase : ncgMensal.get(ncgMensal.size() - 1).ncgProjetada();
        BigDecimal variacaoNcgTotal = (ncgFinal != null && ncgInicialBase != null)
                ? scale2(ncgFinal.subtract(ncgInicialBase))
                : null;

        StatusConfiabilidadeIndicador confiabilidadeGeral = dreAssembler.resolverConfiabilidadeGeral(
                dreLinhasDto, statusCaixaNcg[0], statusCaixaNcg[1]);

        dreAssembler.gerarAlertasDreERentabilidade(
                dreLinhasDto, margemLiqPct, capitalGiroECiclos.parametros(), orcamentoAprovado,
                tipoCenario, matrizAtiva, orcadoPorLinhaMes, alertas);

        List<ForecastDimensaoProjetadaDTO> porCategoria = dreAssembler.construirResumoCategorias(dreLinhasDto, tipoCenario);

        return new ForecastProjecaoCalculadaDTO(
                anoReferencia,
                mesesHorizonte.get(0).toString(),
                mesesHorizonte.get(mesesHorizonte.size() - 1).toString(),
                dataBaseCorte.toString(),
                horizonteMeses,
                janelaHistoricaMeses,
                mesesHistoricoEfetivos,
                tipoCenario,
                metodoPrincipal,
                confiabilidadeGeral,
                statusCaixaNcg[0],
                statusCaixaNcg[1],
                List.copyOf(limitacoesGerais),
                List.copyOf(alertas),
                recBrutaTotal,
                deducoesTotal,
                recLiqTotal,
                cmvTotal,
                despesasTotal,
                resOpTotal,
                lucroLiqTotal,
                margemLiqPct,
                geracaoCaixaAcum,
                fluxoEstendido.saldoInicialCaixa(),
                saldoCaixaFinal,
                ncgInicialBase,
                ncgFinal,
                variacaoNcgTotal,
                dreLinhasDto,
                porCategoria,
                List.of(),
                List.of(),
                fluxoEstendido.cenariosCurtoPrazo(),
                fluxoMensal,
                ncgMensal);
    }

    public ResultadoSerieProjetada projetarSerie(
            List<ObservacaoMes> observacoesHistoricas,
            List<YearMonth> mesesHorizonte,
            ForecastRegraLinhaInputDTO regra,
            Map<YearMonth, BigDecimal> orcamentoAprovadoPorMes,
            Map<Integer, BigDecimal> fatoresSazonalidadeCustom,
            boolean linhaSinalizada,
            boolean permitirRebaixamento) {
        return projetarSerie(
                observacoesHistoricas, mesesHorizonte, regra, orcamentoAprovadoPorMes,
                fatoresSazonalidadeCustom, linhaSinalizada, permitirRebaixamento, null);
    }

    public ResultadoSerieProjetada projetarSerie(
            List<ObservacaoMes> observacoesHistoricas,
            List<YearMonth> mesesHorizonte,
            ForecastRegraLinhaInputDTO regra,
            Map<YearMonth, BigDecimal> orcamentoAprovadoPorMes,
            Map<Integer, BigDecimal> fatoresSazonalidadeCustom,
            boolean linhaSinalizada,
            boolean permitirRebaixamento,
            Integer janelaHistoricaMeses) {
        return seriesProjector.projetarSerie(
                observacoesHistoricas, mesesHorizonte, regra, orcamentoAprovadoPorMes,
                fatoresSazonalidadeCustom, linhaSinalizada, permitirRebaixamento, janelaHistoricaMeses);
    }

    public ForecastComparativoCenariosResponseDTO construirComparativoCenarios(
            Long forecastId,
            Long versaoId,
            List<DefinicaoLinhaDre> estrutura17Linhas,
            Integer anoReferencia,
            YearMonth inicioProjecao,
            YearMonth dataBaseCorteEfetiva,
            int horizonteMeses,
            int janelaHistoricaMeses,
            MetodoForecast metodoPrincipal,
            boolean permitirRebaixamento,
            ForecastPremissasCenarioInputDTO premissasPersonalizadas,
            List<ForecastRegraLinhaInputDTO> regrasLinhas,
            List<ContextoDreMes> historicoDre,
            Optional<ContextoOrcamentoAprovado> orcamentoAprovado,
            ContextoCapitalGiroECiclos capitalGiroECiclos,
            ContextoFluxoCaixaEstendido fluxoEstendido,
            Collection<PlanoContasGerencial> contasEscopo) {
        return comparativoAcuraciaEngine.construirComparativoCenarios(
                forecastId,
                versaoId,
                cenario -> calcularProjecaoCompleta(
                        estrutura17Linhas, anoReferencia, inicioProjecao, dataBaseCorteEfetiva,
                        horizonteMeses, janelaHistoricaMeses, cenario, metodoPrincipal,
                        permitirRebaixamento, premissasPersonalizadas, regrasLinhas,
                        historicoDre, orcamentoAprovado, capitalGiroECiclos, fluxoEstendido, contasEscopo));
    }

    public ForecastComparativoExercicioResponseDTO construirComparativoExercicio(
            Long forecastId,
            Long versaoId,
            int anoExercicio,
            List<DefinicaoLinhaDre> estrutura17Linhas,
            TipoCenarioForecast cenario,
            Map<YearMonth, Map<Integer, BigDecimal>> forecastPorMesLinha,
            List<ForecastFluxoCaixaMensalDTO> fluxoMensal,
            List<ForecastNcgMensalDTO> ncgMensal,
            List<ContextoDreMes> dreAnoExercicio,
            Optional<ContextoOrcamentoAprovado> orcamentoAprovado,
            ParametroInteligenciaAdministrativaDTO parametros) {
        return comparativoAcuraciaEngine.construirComparativoExercicio(
                forecastId, versaoId, anoExercicio, estrutura17Linhas, cenario,
                forecastPorMesLinha, fluxoMensal, ncgMensal, dreAnoExercicio, orcamentoAprovado, parametros);
    }

    public ForecastAcuraciaLinhaDTO calcularAcuraciaLinha(
            DefinicaoLinhaDre def,
            YearMonth dataBaseCorte,
            Map<YearMonth, BigDecimal> valoresForecastPorMes,
            Map<YearMonth, ContextoDreMes> realizadoPorMes) {
        return comparativoAcuraciaEngine.calcularAcuraciaLinha(def, dataBaseCorte, valoresForecastPorMes, realizadoPorMes);
    }
}
