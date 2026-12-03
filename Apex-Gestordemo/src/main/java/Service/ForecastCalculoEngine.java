package Service;

import DTO.BalancoPatrimonialGerencialResponseDTO;
import DTO.CapitalGiroPainelDTO;
import DTO.ForecastAcuraciaCompetenciaDTO;
import DTO.ForecastAcuraciaLinhaDTO;
import DTO.ForecastAlertaRiscoDTO;
import DTO.ForecastCelulaMensalDTO;
import DTO.ForecastComparativoCenariosResponseDTO;
import DTO.ForecastComparativoExercicioLinhaDTO;
import DTO.ForecastComparativoExercicioResponseDTO;
import DTO.ForecastComparativoExercicioSerieDTO;
import DTO.ForecastContaProjetadaDTO;
import DTO.ForecastDimensaoProjetadaDTO;
import DTO.ForecastDreLinhaDTO;
import DTO.ForecastFluxoCaixaMensalDTO;
import DTO.ForecastNcgMensalDTO;
import DTO.ForecastPremissasCenarioInputDTO;
import DTO.ForecastProjecaoCalculadaDTO;
import DTO.ForecastRegraLinhaInputDTO;
import DTO.ForecastRiscoExercicioDTO;
import DTO.ForecastCenarioComparativoSerieDTO;
import DTO.ForecastCenarioResumoDTO;
import DTO.ParametroInteligenciaAdministrativaDTO;
import DTO.PrazosCiclosPainelDTO;
import Model.GrupoDreGerencial;
import Model.MetodoForecast;
import Model.ModoCrescimentoForecast;
import Model.PlanoContasGerencial;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import Service.DreGerencialService.DefinicaoLinhaDre;
import Service.EstrategiaContextoFinanceiroService.ContextoCapitalGiroECiclos;
import Service.EstrategiaContextoFinanceiroService.ContextoDreMes;
import Service.EstrategiaContextoFinanceiroService.ContextoFluxoCaixaEstendido;
import Service.EstrategiaContextoFinanceiroService.ContextoOrcamentoAprovado;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Motor estatistico, contabil e financeiro deterministico do Sublote 5.2 (Forecast).
 * Opera exclusivamente em BigDecimal com arredondamento HALF_UP e preserva separacao entre competencia e caixa.
 */
@Service
public class ForecastCalculoEngine {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal LIMITE_DECIMAL_15_2 = new BigDecimal("999999999999.99");
    private static final BigDecimal DAMPING_PHI = new BigDecimal("0.85");
    private static final BigDecimal MAX_SLOPE_RATIO = new BigDecimal("0.25");
    private static final BigDecimal R2_MIN_ALERTA = new BigDecimal("0.30");
    private static final BigDecimal TRINTA = new BigDecimal("30");
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter MES_ROTULO = DateTimeFormatter.ofPattern("MMM/yy", PT_BR);

    private static final Set<Integer> LINHAS_DERIVADAS = Set.of(5, 7, 13, 15, 17);
    private static final Set<Integer> LINHAS_SINALIZADAS = Set.of(12, 14);
    private static final Set<Integer> LINHAS_RECEITA = Set.of(1);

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

        // Barreira rigorosa contra look-ahead bias: treinamento consome apenas competencias <= dataBaseCorte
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
        coletarLimitacoesHistorico(historicoTreinamento, orcamentoAprovado, mesesHistoricoEfetivos, limitacoesGerais);

        Map<Integer, List<PlanoContasGerencial>> contasPorLinha = agruparContasPorLinha(estrutura17Linhas, contasEscopo);
        Map<Integer, Map<YearMonth, BigDecimal>> baseRealistaPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> otimistaPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> pessimistaPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> personalizadoPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> orcadoPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, Map<YearMonth, BigDecimal>> realizadoRefPorLinhaMes = new LinkedHashMap<>();
        Map<Integer, ResultadoSerieProjetada> resultadosBase = new LinkedHashMap<>();
        Map<Integer, List<ForecastContaProjetadaDTO>> contasDtoPorLinha = new LinkedHashMap<>();

        ForecastPremissasCenarioInputDTO premNorm = normalizarPremissas(premissasCenario);
        Map<YearMonth, ContextoDreMes> dreMesPorYm = new LinkedHashMap<>();
        if (historicoDre != null) {
            for (ContextoDreMes dm : historicoDre) {
                if (dm != null && dm.competencia() != null) {
                    dreMesPorYm.put(dm.competencia(), dm);
                }
            }
        }

        // 1. Projetar somente as 12 linhas-base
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

            List<ObservacaoMes> serieHistLinha = extrairSerieHistoricaLinha(historicoTreinamento, def.numero());
            Map<YearMonth, BigDecimal> orcLineMap = extrairMapaOrcamentoLinha(orcamentoAprovado, mesesHorizonte, def.numero());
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
                    somaContasRealista.put(ym, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                    piorConfConta.put(ym, StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
                }

                Set<YearMonth> mesesComContaInsuficiente = new LinkedHashSet<>();
                Set<String> limsContas = new LinkedHashSet<>();
                for (PlanoContasGerencial conta : contasLinha) {
                    ForecastRegraLinhaInputDTO regraConta = regrasPorConta.get(conta.getIdPlanoConta());
                    MetodoForecast metConta = regraConta != null && regraConta.metodo() != null
                            ? regraConta.metodo()
                            : metodoLinha;
                    List<ObservacaoMes> histConta = extrairSerieHistoricaConta(historicoTreinamento, conta);
                    Map<YearMonth, BigDecimal> orcConta = extrairMapaOrcamentoConta(orcamentoAprovado, mesesHorizonte, conta);

                    ForecastRegraLinhaInputDTO regraEfetivaConta = regraConta != null
                            ? regraConta
                            : construirRegraDerivada(metConta, regraLinha);
                    ResultadoSerieProjetada resConta = projetarSerie(
                            histConta,
                            mesesHorizonte,
                            regraEfetivaConta,
                            orcConta,
                            premNorm.fatoresSazonalidadePorMes(),
                            sinalizada,
                            permitirRebaixamentoMetodo,
                            janelaHistoricaMeses);
                    limsContas.addAll(resConta.limitacoes());

                    Map<YearMonth, BigDecimal> contaOtim = new LinkedHashMap<>();
                    Map<YearMonth, BigDecimal> contaPess = new LinkedHashMap<>();
                    Map<YearMonth, BigDecimal> contaPers = new LinkedHashMap<>();
                    List<ForecastCelulaMensalDTO> celulasConta = new ArrayList<>();

                    for (PontoSerieProjetada p : resConta.pontos()) {
                        BigDecimal vBase = p.valor();
                        BigDecimal vOtim = aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.OTIMISTA, premNorm);
                        BigDecimal vPess = aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PESSIMISTA, premNorm);
                        BigDecimal vPers = aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PERSONALIZADO, premNorm);
                        contaOtim.put(p.competencia(), vOtim);
                        contaPess.put(p.competencia(), vPess);
                        contaPers.put(p.competencia(), vPers);
                        if (vBase == null) {
                            mesesComContaInsuficiente.add(p.competencia());
                            piorConfConta.put(p.competencia(), piorConfiabilidade(piorConfConta.get(p.competencia()), p.confiabilidade()));
                        } else if (somaContasRealista.get(p.competencia()) != null) {
                            somaContasRealista.put(p.competencia(),
                                    scale2(somaContasRealista.get(p.competencia()).add(vBase)));
                        }
                        BigDecimal vOrcC = orcConta.get(p.competencia());
                        ContextoDreMes dm = dreMesPorYm.get(p.competencia());
                        BigDecimal vRealC = dm != null ? valorContaNoMes(dm, conta) : null;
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
                                ym,
                                valCons,
                                metodoLinha,
                                metodoLinha,
                                st,
                                "Consolidacao das contas analiticas projetadas na linha " + def.titulo() + "."));
                    }
                    StatusConfiabilidadeIndicador confLinha = !mesesComContaInsuficiente.isEmpty()
                            ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                            : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
                    resLinhaMacro = new ResultadoSerieProjetada(
                            pontosConsolidados, serieHistLinha.size(), metodoLinha, metodoLinha, confLinha, List.copyOf(lims));
                } else {
                    resLinhaMacro = projetarSerie(
                            serieHistLinha,
                            mesesHorizonte,
                            regraLinha != null ? regraLinha : construirRegraDerivada(metodoLinha, null),
                            orcLineMap,
                            premNorm.fatoresSazonalidadePorMes(),
                            sinalizada,
                            permitirRebaixamentoMetodo,
                            janelaHistoricaMeses);
                }
            } else {
                resLinhaMacro = projetarSerie(
                        serieHistLinha,
                        mesesHorizonte,
                        regraLinha != null ? regraLinha : construirRegraDerivada(metodoLinha, null),
                        orcLineMap,
                        premNorm.fatoresSazonalidadePorMes(),
                        sinalizada,
                        permitirRebaixamentoMetodo,
                        janelaHistoricaMeses);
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
                mapOtim.put(p.competencia(), aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.OTIMISTA, premNorm));
                mapPess.put(p.competencia(), aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PESSIMISTA, premNorm));
                mapPers.put(p.competencia(), aplicarCenarioNaLinha(def.numero(), vBase, TipoCenarioForecast.PERSONALIZADO, premNorm));
            }
            baseRealistaPorLinhaMes.put(def.numero(), mapReal);
            otimistaPorLinhaMes.put(def.numero(), mapOtim);
            pessimistaPorLinhaMes.put(def.numero(), mapPess);
            personalizadoPorLinhaMes.put(def.numero(), mapPers);
        }

        // 2. Calcular obrigatoriamente as 5 linhas derivadas (5, 7, 13, 15, 17) apos arredondamento
        preencherSubtotaisDre(mesesHorizonte, baseRealistaPorLinhaMes);
        preencherSubtotaisDre(mesesHorizonte, otimistaPorLinhaMes);
        preencherSubtotaisDre(mesesHorizonte, pessimistaPorLinhaMes);
        preencherSubtotaisDre(mesesHorizonte, personalizadoPorLinhaMes);
        preencherOrcadoRealizadoSubtotais(mesesHorizonte, orcamentoAprovado, orcadoPorLinhaMes, historicoDre, realizadoRefPorLinhaMes);

        // 3. Montar DTOs das 17 linhas e verificar coerencia de margem
        List<ForecastDreLinhaDTO> dreLinhasDto = montarDreLinhasDto(
                estrutura17Linhas,
                mesesHorizonte,
                tipoCenario,
                metodoPrincipal,
                mesesHistoricoEfetivos,
                resultadosBase,
                baseRealistaPorLinhaMes,
                otimistaPorLinhaMes,
                pessimistaPorLinhaMes,
                personalizadoPorLinhaMes,
                orcadoPorLinhaMes,
                realizadoRefPorLinhaMes,
                contasDtoPorLinha,
                limitacoesGerais);

        verificarCoerenciaMargem(historicoTreinamento, dreLinhasDto, limitacoesGerais);

        // 4. Fluxo de caixa mensal + evolucao de NCG mantendo separacao entre competencia e caixa
        Map<Integer, Map<YearMonth, BigDecimal>> matrizAtiva = selecionarMatrizCenario(
                tipoCenario, baseRealistaPorLinhaMes, otimistaPorLinhaMes, pessimistaPorLinhaMes, personalizadoPorLinhaMes);

        List<ForecastFluxoCaixaMensalDTO> fluxoMensal = new ArrayList<>();
        List<ForecastNcgMensalDTO> ncgMensal = new ArrayList<>();
        List<ForecastAlertaRiscoDTO> alertas = new ArrayList<>();

        StatusConfiabilidadeIndicador[] statusCaixaNcg = calcularFluxoENcgMensal(
                mesesHorizonte,
                tipoCenario,
                premNorm,
                matrizAtiva,
                capitalGiroECiclos,
                fluxoEstendido,
                fluxoMensal,
                ncgMensal,
                alertas,
                limitacoesGerais);

        // 5. Consolidar totais do cenario selecionado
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

        BigDecimal geracaoCaixaAcum = fluxoMensal.stream()
                .map(ForecastFluxoCaixaMensalDTO::geracaoLiquidaCaixaProjetada)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        geracaoCaixaAcum = scale2(geracaoCaixaAcum);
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

        StatusConfiabilidadeIndicador confiabilidadeGeral = resolverConfiabilidadeGeral(
                dreLinhasDto, statusCaixaNcg[0], statusCaixaNcg[1]);

        gerarAlertasDreERentabilidade(
                dreLinhasDto, margemLiqPct, capitalGiroECiclos.parametros(), orcamentoAprovado,
                tipoCenario, matrizAtiva, orcadoPorLinhaMes, alertas);

        List<ForecastDimensaoProjetadaDTO> porCategoria = construirResumoCategorias(dreLinhasDto, tipoCenario);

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

    /**
     * Projeta uma serie temporal usando exatamente um dos 7 metodos do Sublote 5.2,
     * respeitando a distincao entre ausencia de historico (null) e zero real.
     */
    public ResultadoSerieProjetada projetarSerie(
            List<ObservacaoMes> observacoesHistoricas,
            List<YearMonth> mesesHorizonte,
            ForecastRegraLinhaInputDTO regra,
            Map<YearMonth, BigDecimal> orcamentoAprovadoPorMes,
            Map<Integer, BigDecimal> fatoresSazonalidadeCustom,
            boolean linhaSinalizada,
            boolean permitirRebaixamento) {
        return projetarSerie(
                observacoesHistoricas,
                mesesHorizonte,
                regra,
                orcamentoAprovadoPorMes,
                fatoresSazonalidadeCustom,
                linhaSinalizada,
                permitirRebaixamento,
                null);
    }

    /**
     * Projeta uma serie temporal respeitando explicitamente a janela historica configurada.
     */
    public ResultadoSerieProjetada projetarSerie(
            List<ObservacaoMes> observacoesHistoricas,
            List<YearMonth> mesesHorizonte,
            ForecastRegraLinhaInputDTO regra,
            Map<YearMonth, BigDecimal> orcamentoAprovadoPorMes,
            Map<Integer, BigDecimal> fatoresSazonalidadeCustom,
            boolean linhaSinalizada,
            boolean permitirRebaixamento,
            Integer janelaHistoricaMeses) {

        MetodoForecast metodoSolicitado = regra != null && regra.metodo() != null
                ? regra.metodo()
                : MetodoForecast.MEDIA_MOVEL;

        List<ObservacaoMes> validasCompletas = observacoesHistoricas == null
                ? List.of()
                : observacoesHistoricas.stream()
                        .filter(o -> o != null && o.competencia() != null && o.valor() != null)
                        .sorted((a, b) -> a.competencia().compareTo(b.competencia()))
                        .toList();

        List<ObservacaoMes> validas = aplicarJanelaHistorica(
                validasCompletas, metodoSolicitado, regra, janelaHistoricaMeses);

        List<String> limitacoes = new ArrayList<>();
        int n = validas.size();

        return switch (metodoSolicitado) {
            case MEDIA_HISTORICA -> calcularMediaHistorica(validas, mesesHorizonte, linhaSinalizada, limitacoes);
            case MEDIA_MOVEL -> calcularMediaMovel(validas, mesesHorizonte, regra, permitirRebaixamento, linhaSinalizada, limitacoes);
            case TENDENCIA_LINEAR -> calcularTendenciaLinear(validas, mesesHorizonte, regra, linhaSinalizada, limitacoes);
            case SAZONALIDADE -> calcularSazonalidade(validas, mesesHorizonte, fatoresSazonalidadeCustom, permitirRebaixamento, linhaSinalizada, limitacoes);
            case CRESCIMENTO_PARAMETRIZADO -> calcularCrescimentoParametrizado(validas, mesesHorizonte, regra, linhaSinalizada, limitacoes);
            case ORCAMENTO_APROVADO -> calcularPorOrcamentoAprovado(mesesHorizonte, orcamentoAprovadoPorMes, n, limitacoes);
            case AJUSTE_MANUAL -> calcularAjusteManual(validas, mesesHorizonte, regra, linhaSinalizada, limitacoes);
        };
    }

    private List<ObservacaoMes> aplicarJanelaHistorica(
            List<ObservacaoMes> validas,
            MetodoForecast metodo,
            ForecastRegraLinhaInputDTO regra,
            Integer janelaHistoricaMeses) {
        if (validas.isEmpty() || janelaHistoricaMeses == null || janelaHistoricaMeses <= 0) {
            return validas;
        }
        int limite = switch (metodo) {
            case SAZONALIDADE -> Math.max(janelaHistoricaMeses, 12);
            case CRESCIMENTO_PARAMETRIZADO ->
                    (regra != null && regra.modoCrescimento() == ModoCrescimentoForecast.ANUAL_YOY)
                            ? Math.max(janelaHistoricaMeses, 12)
                            : janelaHistoricaMeses;
            case MEDIA_MOVEL -> {
                int k = (regra != null && regra.janelaMediaMovel() != null)
                        ? Math.min(Math.max(regra.janelaMediaMovel(), 2), 12)
                        : 3;
                yield Math.max(janelaHistoricaMeses, k);
            }
            case TENDENCIA_LINEAR -> Math.max(janelaHistoricaMeses, 3);
            default -> janelaHistoricaMeses;
        };
        if (validas.size() <= limite) {
            return validas;
        }
        return validas.subList(validas.size() - limite, validas.size());
    }

    private ResultadoSerieProjetada calcularMediaHistorica(
            List<ObservacaoMes> validas,
            List<YearMonth> horizonte,
            boolean linhaSinalizada,
            List<String> limitacoes) {
        if (validas.isEmpty()) {
            limitacoes.add("Media historica indisponivel: nenhum mes fechado com historico operacional.");
            return resultadoInsuficiente(horizonte, 0, MetodoForecast.MEDIA_HISTORICA, MetodoForecast.MEDIA_HISTORICA,
                    "Sem historico operacional suficiente.", limitacoes);
        }
        BigDecimal soma = validas.stream().map(ObservacaoMes::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal media = scale2(soma.divide(BigDecimal.valueOf(validas.size()), MC));
        media = validarLimites(media, linhaSinalizada, limitacoes, "Media Historica");
        if (validas.size() < 3) {
            limitacoes.add("Media historica baseada em amostra reduzida (" + validas.size() + " mes/meses).");
        }
        List<PontoSerieProjetada> pontos = new ArrayList<>(horizonte.size());
        String exp = String.format(PT_BR, "Media aritmetica de %d meses historicos validos.", validas.size());
        for (YearMonth ym : horizonte) {
            pontos.add(new PontoSerieProjetada(
                    ym, media, MetodoForecast.MEDIA_HISTORICA, MetodoForecast.MEDIA_HISTORICA,
                    StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, exp));
        }
        return new ResultadoSerieProjetada(
                pontos, validas.size(), MetodoForecast.MEDIA_HISTORICA, MetodoForecast.MEDIA_HISTORICA,
                StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, limitacoes);
    }

    private ResultadoSerieProjetada calcularMediaMovel(
            List<ObservacaoMes> validas,
            List<YearMonth> horizonte,
            ForecastRegraLinhaInputDTO regra,
            boolean permitirRebaixamento,
            boolean linhaSinalizada,
            List<String> limitacoes) {
        int k = (regra != null && regra.janelaMediaMovel() != null)
                ? Math.min(Math.max(regra.janelaMediaMovel(), 2), 12)
                : 3;
        int n = validas.size();
        if (n < k) {
            if (!permitirRebaixamento || n == 0) {
                limitacoes.add("Media movel de " + k + " meses exige ao menos " + k + " meses historicos validos (encontrados: " + n + ").");
                return resultadoInsuficiente(horizonte, n, MetodoForecast.MEDIA_MOVEL, MetodoForecast.MEDIA_MOVEL,
                        "Historico insuficiente para janela de " + k + " meses.", limitacoes);
            }
            BigDecimal soma = validas.stream().map(ObservacaoMes::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal media = validarLimites(scale2(soma.divide(BigDecimal.valueOf(n), MC)),
                    linhaSinalizada, limitacoes, "Media Movel Rebaixada");
            limitacoes.add("Media movel de " + k + " meses rebaixada para MEDIA_HISTORICA com " + n + " meses disponiveis.");
            List<PontoSerieProjetada> pontos = new ArrayList<>();
            for (YearMonth ym : horizonte) {
                pontos.add(new PontoSerieProjetada(
                        ym, media, MetodoForecast.MEDIA_MOVEL, MetodoForecast.MEDIA_HISTORICA,
                        StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES,
                        "Rebaixamento explicito para media dos " + n + " meses existentes."));
            }
            return new ResultadoSerieProjetada(
                    pontos, n, MetodoForecast.MEDIA_MOVEL, MetodoForecast.MEDIA_HISTORICA,
                    StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, limitacoes);
        }

        List<ObservacaoMes> janela = validas.subList(n - k, n);
        BigDecimal soma = janela.stream().map(ObservacaoMes::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal valor = validarLimites(scale2(soma.divide(BigDecimal.valueOf(k), MC)),
                linhaSinalizada, limitacoes, "Media Movel");
        String exp = "Media movel dos ultimos " + k + " meses encerrados.";
        List<PontoSerieProjetada> pontos = new ArrayList<>();
        for (YearMonth ym : horizonte) {
            pontos.add(new PontoSerieProjetada(
                    ym, valor, MetodoForecast.MEDIA_MOVEL, MetodoForecast.MEDIA_MOVEL,
                    StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, exp));
        }
        return new ResultadoSerieProjetada(
                pontos, n, MetodoForecast.MEDIA_MOVEL, MetodoForecast.MEDIA_MOVEL,
                StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, limitacoes);
    }

    private ResultadoSerieProjetada calcularTendenciaLinear(
            List<ObservacaoMes> validas,
            List<YearMonth> horizonte,
            ForecastRegraLinhaInputDTO regra,
            boolean linhaSinalizada,
            List<String> limitacoes) {
        int n = validas.size();
        if (n < 3) {
            limitacoes.add("Tendencia linear (OLS) exige no minimo 3 meses historicos validos (encontrados: " + n + ").");
            return resultadoInsuficiente(horizonte, n, MetodoForecast.TENDENCIA_LINEAR, MetodoForecast.TENDENCIA_LINEAR,
                    "Amostra inferior ao minimo estatistico (3 meses).", limitacoes);
        }

        YearMonth t0 = validas.get(0).competencia();
        double[] xs = new double[n];
        double[] ys = new double[n];
        double sumX = 0;
        double sumY = 0;
        for (int i = 0; i < n; i++) {
            xs[i] = ChronoUnit.MONTHS.between(t0, validas.get(i).competencia()) + 1.0;
            ys[i] = validas.get(i).valor().doubleValue();
            sumX += xs[i];
            sumY += ys[i];
        }
        double meanX = sumX / n;
        double meanY = sumY / n;
        double sxx = 0;
        double sxy = 0;
        double syy = 0;
        for (int i = 0; i < n; i++) {
            double dx = xs[i] - meanX;
            double dy = ys[i] - meanY;
            sxx += dx * dx;
            sxy += dx * dy;
            syy += dy * dy;
        }
        if (sxx == 0.0) {
            limitacoes.add("Tendencia linear com variancia nula no eixo temporal.");
            return resultadoInsuficiente(horizonte, n, MetodoForecast.TENDENCIA_LINEAR, MetodoForecast.TENDENCIA_LINEAR,
                    "Divisao por zero na regressao.", limitacoes);
        }

        double slope = sxy / sxx;
        double intercept = meanY - slope * meanX;
        double r2 = syy > 0.0 ? (sxy * sxy) / (sxx * syy) : 1.0;
        if (r2 < R2_MIN_ALERTA.doubleValue()) {
            limitacoes.add(String.format(PT_BR,
                    "Aderencia linear baixa (R2 = %.2f): comportamento historico com alta dispersao.", r2));
        }

        boolean estabilizar = regra == null || regra.estabilizarTendencia() == null || regra.estabilizarTendencia();
        double lastX = xs[n - 1];
        double baseLast = intercept + slope * lastX;
        double slopeLimite = MAX_SLOPE_RATIO.doubleValue() * Math.max(Math.abs(meanY), 1.0);
        double slopeEfetivo = estabilizar
                ? Math.copySign(Math.min(Math.abs(slope), slopeLimite), slope)
                : slope;

        List<PontoSerieProjetada> pontos = new ArrayList<>();
        boolean aplicouPisoZero = false;
        for (YearMonth ym : horizonte) {
            double xTarget = ChronoUnit.MONTHS.between(t0, ym) + 1.0;
            double prevVal;
            if (!estabilizar) {
                prevVal = intercept + slope * xTarget;
            } else {
                long stepsAhead = Math.max(1L, Math.round(xTarget - lastX));
                double geometricSum = (1.0 - Math.pow(DAMPING_PHI.doubleValue(), stepsAhead))
                        / (1.0 - DAMPING_PHI.doubleValue());
                prevVal = baseLast + slopeEfetivo * geometricSum;
            }
            BigDecimal projected = BigDecimal.valueOf(prevVal).setScale(2, RoundingMode.HALF_UP);
            if (!linhaSinalizada && projected.compareTo(BigDecimal.ZERO) < 0) {
                projected = ZERO;
                aplicouPisoZero = true;
            }
            projected = validarLimites(projected, linhaSinalizada, limitacoes, "Tendencia Linear");
            pontos.add(new PontoSerieProjetada(
                    ym,
                    projected,
                    MetodoForecast.TENDENCIA_LINEAR,
                    MetodoForecast.TENDENCIA_LINEAR,
                    StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                    String.format(PT_BR, "Regressao linear %s (R2=%.2f) sobre %d meses.",
                            estabilizar ? "estabilizada" : "OLS pura", r2, n)));
        }
        if (aplicouPisoZero) {
            limitacoes.add("Tendencia linear negativa limitada ao piso de R$ 0,00 para preservar coerencia contabil.");
        }
        return new ResultadoSerieProjetada(
                pontos, n, MetodoForecast.TENDENCIA_LINEAR, MetodoForecast.TENDENCIA_LINEAR,
                StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, limitacoes);
    }

    private ResultadoSerieProjetada calcularSazonalidade(
            List<ObservacaoMes> validas,
            List<YearMonth> horizonte,
            Map<Integer, BigDecimal> fatoresCustom,
            boolean permitirRebaixamento,
            boolean linhaSinalizada,
            List<String> limitacoes) {
        int n = validas.size();
        if (n < 12) {
            if (permitirRebaixamento && n >= 1) {
                limitacoes.add("Sazonalidade bloqueada por exigir >= 12 meses fechados (encontrados: "
                        + n + "); rebaixada explicitamente para MEDIA_HISTORICA.");
                ResultadoSerieProjetada rebaixado = calcularMediaHistorica(validas, horizonte, linhaSinalizada, new ArrayList<>());
                List<PontoSerieProjetada> pts = rebaixado.pontos().stream()
                        .map(p -> new PontoSerieProjetada(
                                p.competencia(),
                                p.valor(),
                                MetodoForecast.SAZONALIDADE,
                                MetodoForecast.MEDIA_HISTORICA,
                                StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES,
                                "Sazonalidade sem ciclo minimo de 12 meses; aplicado fallback explicito para media historica."))
                        .toList();
                return new ResultadoSerieProjetada(
                        pts, n, MetodoForecast.SAZONALIDADE, MetodoForecast.MEDIA_HISTORICA,
                        StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, limitacoes);
            }
            limitacoes.add("Sazonalidade exige ciclo historico minimo de 12 meses validos (encontrados: " + n + ").");
            return resultadoInsuficiente(horizonte, n, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                    "Ciclo historico inferior a 12 meses para extracao sazonal.", limitacoes);
        }

        Map<Integer, List<BigDecimal>> porMesCalendario = new LinkedHashMap<>();
        for (int m = 1; m <= 12; m++) {
            porMesCalendario.put(m, new ArrayList<>());
        }
        for (ObservacaoMes obs : validas) {
            porMesCalendario.get(obs.competencia().getMonthValue()).add(obs.valor());
        }
        for (int m = 1; m <= 12; m++) {
            if (porMesCalendario.get(m).isEmpty()) {
                limitacoes.add("Sazonalidade indisponivel: falta observacao historica para o mes " + m + ".");
                return resultadoInsuficiente(horizonte, n, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                        "Mes calendario " + m + " sem historico.", limitacoes);
            }
        }

        Map<Integer, BigDecimal> mediaPorMes = new LinkedHashMap<>();
        BigDecimal somaMediasMensais = BigDecimal.ZERO;
        for (int m = 1; m <= 12; m++) {
            List<BigDecimal> vals = porMesCalendario.get(m);
            BigDecimal mMes = vals.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(vals.size()), MC);
            mediaPorMes.put(m, mMes);
            somaMediasMensais = somaMediasMensais.add(mMes);
        }
        BigDecimal mediaAnual = somaMediasMensais.divide(BigDecimal.valueOf(12), MC);

        List<ObservacaoMes> ult12 = validas.subList(n - 12, n);
        boolean todosZeros = ult12.stream().allMatch(o -> o.valor().compareTo(BigDecimal.ZERO) == 0);
        if (todosZeros && mediaAnual.compareTo(BigDecimal.ZERO) == 0) {
            List<PontoSerieProjetada> ptsZero = horizonte.stream()
                    .map(ym -> new PontoSerieProjetada(
                            ym, ZERO, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                            StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                            "Serie historica integralmente zerada nos ultimos 12 meses."))
                    .toList();
            return new ResultadoSerieProjetada(
                    ptsZero, n, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                    StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, limitacoes);
        }

        boolean modoAditivo = linhaSinalizada || mediaAnual.abs().compareTo(new BigDecimal("0.01")) < 0;
        List<PontoSerieProjetada> pontos = new ArrayList<>();

        if (modoAditivo) {
            for (YearMonth ym : horizonte) {
                BigDecimal offsetSazonal = mediaPorMes.get(ym.getMonthValue()).subtract(mediaAnual);
                BigDecimal fatorCustom = fatoresCustom != null && fatoresCustom.get(ym.getMonthValue()) != null
                        ? fatoresCustom.get(ym.getMonthValue())
                        : BigDecimal.ONE;
                BigDecimal val = validarLimites(
                        scale2(mediaAnual.add(offsetSazonal).multiply(fatorCustom, MC)),
                        linhaSinalizada, limitacoes, "Sazonalidade Aditiva");
                pontos.add(new PontoSerieProjetada(
                        ym, val, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                        StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                        "Sazonalidade aditiva baseada em ciclo completo (>= 12 meses)."));
            }
        } else {
            Map<Integer, BigDecimal> indices = new LinkedHashMap<>();
            BigDecimal somaBrutaIndices = BigDecimal.ZERO;
            for (int m = 1; m <= 12; m++) {
                BigDecimal idx = mediaPorMes.get(m).divide(mediaAnual, MC);
                BigDecimal custom = fatoresCustom != null ? fatoresCustom.get(m) : null;
                if (custom != null) {
                    idx = idx.multiply(custom, MC);
                }
                indices.put(m, idx);
                somaBrutaIndices = somaBrutaIndices.add(idx);
            }
            BigDecimal fatorNormalizacao = somaBrutaIndices.abs().compareTo(new BigDecimal("0.0001")) > 0
                    ? BigDecimal.valueOf(12).divide(somaBrutaIndices, MC)
                    : BigDecimal.ONE;
            for (int m = 1; m <= 12; m++) {
                indices.put(m, indices.get(m).multiply(fatorNormalizacao, MC));
            }

            BigDecimal somaDessaz = BigDecimal.ZERO;
            int countDessaz = 0;
            for (ObservacaoMes obs : ult12) {
                BigDecimal idx = indices.get(obs.competencia().getMonthValue());
                if (idx.abs().compareTo(new BigDecimal("0.0001")) > 0) {
                    somaDessaz = somaDessaz.add(obs.valor().divide(idx, MC));
                    countDessaz++;
                }
            }
            BigDecimal nivelBase = countDessaz > 0
                    ? somaDessaz.divide(BigDecimal.valueOf(countDessaz), MC)
                    : mediaAnual;

            for (YearMonth ym : horizonte) {
                BigDecimal idx = indices.get(ym.getMonthValue());
                BigDecimal val = validarLimites(scale2(nivelBase.multiply(idx, MC)),
                        linhaSinalizada, limitacoes, "Sazonalidade Multiplicativa");
                pontos.add(new PontoSerieProjetada(
                        ym, val, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                        StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                        String.format(PT_BR, "Indice sazonal normalizado %.2f aplicado sobre nivel base.", idx.doubleValue())));
            }
        }

        return new ResultadoSerieProjetada(
                pontos, n, MetodoForecast.SAZONALIDADE, MetodoForecast.SAZONALIDADE,
                StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO, limitacoes);
    }

    private ResultadoSerieProjetada calcularCrescimentoParametrizado(
            List<ObservacaoMes> validas,
            List<YearMonth> horizonte,
            ForecastRegraLinhaInputDTO regra,
            boolean linhaSinalizada,
            List<String> limitacoes) {
        BigDecimal taxaPct = regra != null && regra.taxaCrescimentoPct() != null
                ? regra.taxaCrescimentoPct()
                : BigDecimal.ZERO;
        BigDecimal fator = BigDecimal.ONE.add(taxaPct.divide(CEM, MC));
        ModoCrescimentoForecast modo = regra != null && regra.modoCrescimento() != null
                ? regra.modoCrescimento()
                : ModoCrescimentoForecast.MENSAL;

        Map<YearMonth, BigDecimal> mapHist = new LinkedHashMap<>();
        for (ObservacaoMes obs : validas) {
            mapHist.put(obs.competencia(), obs.valor());
        }

        BigDecimal baseInicial = regra != null && regra.valorBaseManual() != null
                ? regra.valorBaseManual()
                : (!validas.isEmpty() ? validas.get(validas.size() - 1).valor() : null);

        List<PontoSerieProjetada> pontos = new ArrayList<>();
        boolean faltouBase = false;
        for (int i = 0; i < horizonte.size(); i++) {
            YearMonth ym = horizonte.get(i);
            BigDecimal val;
            if (modo == ModoCrescimentoForecast.ANUAL_YOY) {
                BigDecimal baseYoy = mapHist.get(ym.minusYears(1));
                if (baseYoy == null) {
                    baseYoy = regra != null ? regra.valorBaseManual() : null;
                }
                if (baseYoy == null) {
                    faltouBase = true;
                    pontos.add(new PontoSerieProjetada(
                            ym, null, MetodoForecast.CRESCIMENTO_PARAMETRIZADO, MetodoForecast.CRESCIMENTO_PARAMETRIZADO,
                            StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES,
                            "Ausencia de base homologa no ano anterior para crescimento YoY."));
                    continue;
                }
                val = scale2(baseYoy.multiply(fator, MC));
            } else {
                if (baseInicial == null) {
                    faltouBase = true;
                    pontos.add(new PontoSerieProjetada(
                            ym, null, MetodoForecast.CRESCIMENTO_PARAMETRIZADO, MetodoForecast.CRESCIMENTO_PARAMETRIZADO,
                            StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES,
                            "Ausencia de base historica ou manual para crescimento composto."));
                    continue;
                }
                BigDecimal multiplicador = powSafe(fator, i + 1);
                val = scale2(baseInicial.multiply(multiplicador, MC));
            }
            val = validarLimites(val, linhaSinalizada, limitacoes, "Crescimento Parametrizado");
            pontos.add(new PontoSerieProjetada(
                    ym, val, MetodoForecast.CRESCIMENTO_PARAMETRIZADO, MetodoForecast.CRESCIMENTO_PARAMETRIZADO,
                    StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                    String.format(PT_BR, "Crescimento %s de %s%%.", modo.name(), taxaPct.toPlainString())));
        }

        if (faltouBase) {
            limitacoes.add("Crescimento parametrizado com meses marcados como DADOS_INSUFICIENTES por falta de base historica ou manual.");
        }
        StatusConfiabilidadeIndicador conf = faltouBase
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        return new ResultadoSerieProjetada(
                pontos, validas.size(), MetodoForecast.CRESCIMENTO_PARAMETRIZADO, MetodoForecast.CRESCIMENTO_PARAMETRIZADO,
                conf, limitacoes);
    }

    private ResultadoSerieProjetada calcularPorOrcamentoAprovado(
            List<YearMonth> horizonte,
            Map<YearMonth, BigDecimal> orcamentoAprovadoPorMes,
            int baseHistCount,
            List<String> limitacoes) {
        if (orcamentoAprovadoPorMes == null || orcamentoAprovadoPorMes.isEmpty()) {
            limitacoes.add("Metodo ORCAMENTO_APROVADO sem versao orçamentaria com status APROVADO para o periodo.");
            return resultadoInsuficiente(horizonte, baseHistCount, MetodoForecast.ORCAMENTO_APROVADO,
                    MetodoForecast.ORCAMENTO_APROVADO, "Nenhum orcamento aprovado localizado no escopo.", limitacoes);
        }
        List<PontoSerieProjetada> pontos = new ArrayList<>();
        boolean faltouMes = false;
        for (YearMonth ym : horizonte) {
            BigDecimal val = orcamentoAprovadoPorMes.get(ym);
            if (val == null) {
                faltouMes = true;
                pontos.add(new PontoSerieProjetada(
                        ym, null, MetodoForecast.ORCAMENTO_APROVADO, MetodoForecast.ORCAMENTO_APROVADO,
                        StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES,
                        "Competencia fora da vigencia do orcamento aprovado."));
            } else {
                pontos.add(new PontoSerieProjetada(
                        ym, scale2(val), MetodoForecast.ORCAMENTO_APROVADO, MetodoForecast.ORCAMENTO_APROVADO,
                        StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                        "Valor extraido diretamente da versao APROVADO do orcamento (somente leitura)."));
            }
        }
        if (faltouMes) {
            limitacoes.add("Algumas competencias do horizonte estao fora do periodo do orcamento aprovado.");
        }
        StatusConfiabilidadeIndicador conf = faltouMes
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        return new ResultadoSerieProjetada(
                pontos, baseHistCount, MetodoForecast.ORCAMENTO_APROVADO, MetodoForecast.ORCAMENTO_APROVADO,
                conf, limitacoes);
    }

    private ResultadoSerieProjetada calcularAjusteManual(
            List<ObservacaoMes> validas,
            List<YearMonth> horizonte,
            ForecastRegraLinhaInputDTO regra,
            boolean linhaSinalizada,
            List<String> limitacoes) {
        Map<String, BigDecimal> ajustes = regra != null && regra.ajustesManuaisPorMes() != null
                ? regra.ajustesManuaisPorMes()
                : Map.of();
        BigDecimal valorBase = regra != null ? regra.valorBaseManual() : null;
        BigDecimal pct = regra != null ? regra.taxaCrescimentoPct() : null;
        BigDecimal ultimaObs = !validas.isEmpty() ? validas.get(validas.size() - 1).valor() : null;

        List<PontoSerieProjetada> pontos = new ArrayList<>();
        boolean faltou = false;
        for (YearMonth ym : horizonte) {
            BigDecimal val = ajustes.get(ym.toString());
            if (val == null && valorBase != null) {
                val = valorBase;
            }
            if (val == null && pct != null && ultimaObs != null) {
                val = ultimaObs.multiply(BigDecimal.ONE.add(pct.divide(CEM, MC)), MC);
            }
            if (val == null) {
                faltou = true;
                pontos.add(new PontoSerieProjetada(
                        ym, null, MetodoForecast.AJUSTE_MANUAL, MetodoForecast.AJUSTE_MANUAL,
                        StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES,
                        "Valor manual nao informado para a competencia " + ym + "."));
                continue;
            }
            val = validarLimites(scale2(val), linhaSinalizada, limitacoes, "Ajuste Manual");
            pontos.add(new PontoSerieProjetada(
                    ym, val, MetodoForecast.AJUSTE_MANUAL, MetodoForecast.AJUSTE_MANUAL,
                    StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO,
                    "Ajuste gerencial explicito"
                            + (regra != null && regra.justificativa() != null ? ": " + regra.justificativa() : ".")));
        }
        if (faltou) {
            limitacoes.add("Ajuste manual possui competencias sem preenchimento (mantidas como DADOS_INSUFICIENTES).");
        }
        StatusConfiabilidadeIndicador conf = faltou
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        return new ResultadoSerieProjetada(
                pontos, validas.size(), MetodoForecast.AJUSTE_MANUAL, MetodoForecast.AJUSTE_MANUAL,
                conf, limitacoes);
    }

    /**
     * Compara os 4 cenarios do Sublote 5.2 (REALISTA, OTIMISTA, PESSIMISTA, PERSONALIZADO) sobre a mesma projecao.
     */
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

        ForecastProjecaoCalculadaDTO pReal = calcularProjecaoCompleta(
                estrutura17Linhas, anoReferencia, inicioProjecao, dataBaseCorteEfetiva, horizonteMeses, janelaHistoricaMeses,
                TipoCenarioForecast.REALISTA, metodoPrincipal, permitirRebaixamento,
                premissasPersonalizadas, regrasLinhas, historicoDre, orcamentoAprovado,
                capitalGiroECiclos, fluxoEstendido, contasEscopo);
        ForecastProjecaoCalculadaDTO pOtim = calcularProjecaoCompleta(
                estrutura17Linhas, anoReferencia, inicioProjecao, dataBaseCorteEfetiva, horizonteMeses, janelaHistoricaMeses,
                TipoCenarioForecast.OTIMISTA, metodoPrincipal, permitirRebaixamento,
                premissasPersonalizadas, regrasLinhas, historicoDre, orcamentoAprovado,
                capitalGiroECiclos, fluxoEstendido, contasEscopo);
        ForecastProjecaoCalculadaDTO pPess = calcularProjecaoCompleta(
                estrutura17Linhas, anoReferencia, inicioProjecao, dataBaseCorteEfetiva, horizonteMeses, janelaHistoricaMeses,
                TipoCenarioForecast.PESSIMISTA, metodoPrincipal, permitirRebaixamento,
                premissasPersonalizadas, regrasLinhas, historicoDre, orcamentoAprovado,
                capitalGiroECiclos, fluxoEstendido, contasEscopo);
        ForecastProjecaoCalculadaDTO pPers = calcularProjecaoCompleta(
                estrutura17Linhas, anoReferencia, inicioProjecao, dataBaseCorteEfetiva, horizonteMeses, janelaHistoricaMeses,
                TipoCenarioForecast.PERSONALIZADO, metodoPrincipal, permitirRebaixamento,
                premissasPersonalizadas, regrasLinhas, historicoDre, orcamentoAprovado,
                capitalGiroECiclos, fluxoEstendido, contasEscopo);

        ForecastDreLinhaDTO recLinhaReal = localizarLinha(pReal.dreProjetada17Linhas(), 5);
        ForecastDreLinhaDTO lucLinhaReal = localizarLinha(pReal.dreProjetada17Linhas(), 17);

        List<ForecastCenarioComparativoSerieDTO> serie = new ArrayList<>();
        for (int i = 0; i < pReal.fluxoCaixaMensal().size(); i++) {
            ForecastFluxoCaixaMensalDTO fcR = pReal.fluxoCaixaMensal().get(i);
            ForecastFluxoCaixaMensalDTO fcO = pOtim.fluxoCaixaMensal().get(i);
            ForecastFluxoCaixaMensalDTO fcP = pPess.fluxoCaixaMensal().get(i);
            ForecastNcgMensalDTO ncgR = pReal.ncgMensal().get(i);
            ForecastNcgMensalDTO ncgO = pOtim.ncgMensal().get(i);
            ForecastNcgMensalDTO ncgP = pPess.ncgMensal().get(i);
            ForecastCelulaMensalDTO cellRec = recLinhaReal.meses().get(i);
            ForecastCelulaMensalDTO cellLuc = lucLinhaReal.meses().get(i);

            serie.add(new ForecastCenarioComparativoSerieDTO(
                    fcR.competenciaAnoMes(),
                    fcR.rotulo(),
                    cellRec.valorRealista(),
                    cellRec.valorOtimista(),
                    cellRec.valorPessimista(),
                    cellRec.valorPersonalizado(),
                    cellLuc.valorRealista(),
                    cellLuc.valorOtimista(),
                    cellLuc.valorPessimista(),
                    cellLuc.valorPersonalizado(),
                    fcR.saldoCaixaProjetadoFinal(),
                    fcO.saldoCaixaProjetadoFinal(),
                    fcP.saldoCaixaProjetadoFinal(),
                    ncgR.ncgProjetada(),
                    ncgO.ncgProjetada(),
                    ncgP.ncgProjetada()));
        }

        BigDecimal lucroRealRef = pReal.lucroLiquidoProjetado();
        List<ForecastCenarioResumoDTO> resumos = List.of(
                toResumoCenario(TipoCenarioForecast.OTIMISTA, "Otimista", pOtim, lucroRealRef),
                toResumoCenario(TipoCenarioForecast.REALISTA, "Realista (Base)", pReal, lucroRealRef),
                toResumoCenario(TipoCenarioForecast.PESSIMISTA, "Pessimista", pPess, lucroRealRef),
                toResumoCenario(TipoCenarioForecast.PERSONALIZADO, "Personalizado", pPers, lucroRealRef));

        return new ForecastComparativoCenariosResponseDTO(
                forecastId,
                versaoId,
                pReal.competenciaInicio(),
                pReal.competenciaFim(),
                serie,
                resumos,
                pReal.confiabilidadeGeral(),
                pReal.limitacoes());
    }

    /**
     * Comparativo anual integrado: Orcamento Aprovado x Realizado YTD x Forecast Restante x Projecao de Encerramento.
     */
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

        YearMonth mesAtual = YearMonth.now();
        LocalDate hoje = LocalDate.now();
        Map<YearMonth, ContextoDreMes> dreMap = new LinkedHashMap<>();
        for (ContextoDreMes dm : dreAnoExercicio) {
            dreMap.put(dm.competencia(), dm);
        }
        Map<String, ForecastFluxoCaixaMensalDTO> fcPorComp = new LinkedHashMap<>();
        for (ForecastFluxoCaixaMensalDTO fc : fluxoMensal) {
            fcPorComp.put(fc.competenciaAnoMes(), fc);
        }
        Map<String, ForecastNcgMensalDTO> ncgPorComp = new LinkedHashMap<>();
        for (ForecastNcgMensalDTO nc : ncgMensal) {
            ncgPorComp.put(nc.competenciaAnoMes(), nc);
        }

        List<YearMonth> mesesAno = listarMesesHorizonte(YearMonth.of(anoExercicio, 1), 12);
        Map<Integer, Map<YearMonth, BigDecimal>> encerramentoPorMesLinha = new LinkedHashMap<>();
        for (int num = 1; num <= 17; num++) {
            encerramentoPorMesLinha.put(num, new LinkedHashMap<>());
        }

        Map<Integer, BigDecimal> totalOrcado = new LinkedHashMap<>();
        Map<Integer, BigDecimal> totalRealizadoYtd = new LinkedHashMap<>();
        Map<Integer, BigDecimal> totalForecastRestante = new LinkedHashMap<>();
        Set<String> limitacoes = new LinkedHashSet<>();

        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            if (LINHAS_DERIVADAS.contains(def.numero())) {
                continue;
            }
            BigDecimal somaOrc = orcamentoAprovado.isPresent() ? BigDecimal.ZERO : null;
            BigDecimal somaReal = BigDecimal.ZERO;
            BigDecimal somaFcRest = BigDecimal.ZERO;
            boolean temReal = false;
            boolean temFcRest = false;

            for (YearMonth ym : mesesAno) {
                BigDecimal orcMes = orcamentoAprovado.map(o -> o.porMesLinha().getOrDefault(ym, Map.of()).get(def.numero())).orElse(null);
                if (somaOrc != null && orcMes != null) {
                    somaOrc = scale2(somaOrc.add(orcMes));
                }
                ContextoDreMes dm = dreMap.get(ym);
                BigDecimal realMes = (dm != null && dm.valoresPorLinha() != null)
                        ? dm.valoresPorLinha().get(def.numero())
                        : null;
                BigDecimal fcMes = forecastPorMesLinha.getOrDefault(ym, Map.of()).get(def.numero());

                if (ym.isBefore(mesAtual) || (dm != null && dm.competenciaEncerrada())) {
                    if (realMes != null) {
                        somaReal = scale2(somaReal.add(realMes));
                        temReal = true;
                        encerramentoPorMesLinha.get(def.numero()).put(ym, realMes);
                    } else if (fcMes != null) {
                        somaFcRest = scale2(somaFcRest.add(fcMes));
                        temFcRest = true;
                        encerramentoPorMesLinha.get(def.numero()).put(ym, fcMes);
                    } else {
                        encerramentoPorMesLinha.get(def.numero()).put(ym, null);
                    }
                } else if (ym.equals(mesAtual)) {
                    BigDecimal fracaoDec = calcularFracaoDecorrida(ym.atDay(1), ym.atEndOfMonth(), hoje);
                    BigDecimal saldoRestanteFrac = BigDecimal.ONE.subtract(fracaoDec);
                    BigDecimal realParcial = realMes != null ? realMes : ZERO;
                    if (realMes != null) {
                        somaReal = scale2(somaReal.add(realMes));
                        temReal = true;
                    }
                    BigDecimal fcParcela = fcMes != null ? scale2(fcMes.multiply(saldoRestanteFrac, MC)) : null;
                    if (fcParcela != null) {
                        somaFcRest = scale2(somaFcRest.add(fcParcela));
                        temFcRest = true;
                        encerramentoPorMesLinha.get(def.numero()).put(ym, scale2(realParcial.add(fcParcela)));
                    } else {
                        encerramentoPorMesLinha.get(def.numero()).put(ym, realMes);
                    }
                } else {
                    if (fcMes != null) {
                        somaFcRest = scale2(somaFcRest.add(fcMes));
                        temFcRest = true;
                    }
                    encerramentoPorMesLinha.get(def.numero()).put(ym, fcMes);
                }
            }

            totalOrcado.put(def.numero(), somaOrc);
            totalRealizadoYtd.put(def.numero(), temReal ? somaReal : null);
            totalForecastRestante.put(def.numero(), temFcRest ? somaFcRest : null);
        }

        // Derivar subtotais para Orcado, Realizado YTD, Forecast Restante e Encerramento
        Map<YearMonth, Map<Integer, BigDecimal>> yeLinhaPorMes = new LinkedHashMap<>();
        for (YearMonth ym : mesesAno) {
            Map<Integer, BigDecimal> mapMes = new LinkedHashMap<>();
            for (int num = 1; num <= 17; num++) {
                mapMes.put(num, encerramentoPorMesLinha.get(num).get(ym));
            }
            derivarSubtotaisDoMes(mapMes);
            yeLinhaPorMes.put(ym, mapMes);
        }

        derivarSubtotaisMapaLinha(totalOrcado);
        derivarSubtotaisMapaLinha(totalRealizadoYtd);
        derivarSubtotaisMapaLinha(totalForecastRestante);
        Map<Integer, BigDecimal> totalEncerramento = new LinkedHashMap<>();
        for (int num = 1; num <= 17; num++) {
            int linhaNum = num;
            totalEncerramento.put(num, somarNullable(mesesAno.stream()
                    .map(ym -> yeLinhaPorMes.get(ym).get(linhaNum))
                    .toList()));
        }
        derivarSubtotaisMapaLinha(totalEncerramento);

        if (orcamentoAprovado.isEmpty()) {
            limitacoes.add("Nao ha versao APROVADO do Orcamento Empresarial para o exercicio " + anoExercicio + ".");
        }

        List<ForecastComparativoExercicioLinhaDTO> linhasDto = new ArrayList<>();
        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            BigDecimal orc = totalOrcado.get(def.numero());
            BigDecimal realYtd = totalRealizadoYtd.get(def.numero());
            BigDecimal fcRest = totalForecastRestante.get(def.numero());
            BigDecimal ye = totalEncerramento.get(def.numero());
            BigDecimal desvioVal = (ye != null && orc != null) ? scale2(ye.subtract(orc)) : null;
            BigDecimal desvioPct = (desvioVal != null && orc.abs().compareTo(new BigDecimal("0.01")) > 0)
                    ? scale2(desvioVal.multiply(CEM, MC).divide(orc.abs(), MC))
                    : null;
            String situacao = classificarSituacaoMeta(def, orc, ye);
            StatusConfiabilidadeIndicador conf = ye == null
                    ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                    : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
            linhasDto.add(new ForecastComparativoExercicioLinhaDTO(
                    def.numero(), def.codigo(), def.titulo(), def.tipoLinha(),
                    orc, realYtd, fcRest, ye, desvioVal, desvioPct, situacao, conf));
        }

        List<ForecastComparativoExercicioSerieDTO> serie = new ArrayList<>();
        for (YearMonth ym : mesesAno) {
            ContextoDreMes dm = dreMap.get(ym);
            boolean enc = ym.isBefore(mesAtual) || (dm != null && dm.competenciaEncerrada());
            Map<Integer, BigDecimal> orcMes = orcamentoAprovado.map(o -> o.porMesLinha().get(ym)).orElse(null);
            Map<Integer, BigDecimal> realMes = dm != null ? dm.valoresPorLinha() : null;
            Map<Integer, BigDecimal> fcMes = forecastPorMesLinha.get(ym);
            Map<Integer, BigDecimal> yeMes = yeLinhaPorMes.get(ym);

            ForecastFluxoCaixaMensalDTO fcCaixa = fcPorComp.get(ym.toString());
            ForecastNcgMensalDTO ncgMes = ncgPorComp.get(ym.toString());

            serie.add(new ForecastComparativoExercicioSerieDTO(
                    ym.toString(),
                    ym.format(MES_ROTULO),
                    enc,
                    orcMes != null ? orcMes.get(5) : null,
                    realMes != null ? realMes.get(5) : null,
                    fcMes != null ? fcMes.get(5) : null,
                    yeMes != null ? yeMes.get(5) : null,
                    orcMes != null ? orcMes.get(17) : null,
                    realMes != null ? realMes.get(17) : null,
                    fcMes != null ? fcMes.get(17) : null,
                    yeMes != null ? yeMes.get(17) : null,
                    fcCaixa != null ? fcCaixa.saldoCaixaProjetadoFinal() : null,
                    ncgMes != null ? ncgMes.ncgProjetada() : null));
        }

        ForecastRiscoExercicioDTO risco = calcularRiscoExercicio(
                totalOrcado, totalEncerramento, orcamentoAprovado.isPresent(), parametros, limitacoes);

        StatusConfiabilidadeIndicador confGeral = orcamentoAprovado.isEmpty() || totalEncerramento.get(17) == null
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;

        return new ForecastComparativoExercicioResponseDTO(
                forecastId,
                versaoId,
                anoExercicio,
                mesAtual.toString(),
                orcamentoAprovado.map(ContextoOrcamentoAprovado::orcamentoId).orElse(null),
                orcamentoAprovado.map(ContextoOrcamentoAprovado::versaoId).orElse(null),
                orcamentoAprovado.map(ContextoOrcamentoAprovado::codigoOrcamento).orElse(null),
                orcamentoAprovado.isPresent() ? "APROVADO" : "NAO_DISPONIVEL",
                linhasDto,
                serie,
                risco,
                confGeral,
                List.copyOf(limitacoes));
    }

    /**
     * Calcula metricas de acuracia (Forecast x Realizado) para versoes com competencias supervenientes encerradas.
     */
    public ForecastAcuraciaLinhaDTO calcularAcuraciaLinha(
            DefinicaoLinhaDre def,
            YearMonth dataBaseCorte,
            Map<YearMonth, BigDecimal> valoresForecastPorMes,
            Map<YearMonth, ContextoDreMes> realizadoPorMes) {

        List<ForecastAcuraciaCompetenciaDTO> pontos = new ArrayList<>();
        List<String> lims = new ArrayList<>();
        BigDecimal somaErroAbs = BigDecimal.ZERO;
        BigDecimal somaVies = BigDecimal.ZERO;
        BigDecimal somaRealizadoAbs = BigDecimal.ZERO;
        BigDecimal somaApe = BigDecimal.ZERO;
        int nApe = 0;
        int nZeroReal = 0;

        List<YearMonth> ordenados = valoresForecastPorMes.keySet().stream().sorted().toList();
        for (YearMonth ym : ordenados) {
            if (dataBaseCorte != null && !ym.isAfter(dataBaseCorte)) {
                continue;
            }
            ContextoDreMes dm = realizadoPorMes.get(ym);
            if (dm == null || !dm.competenciaEncerrada() || dm.valoresPorLinha() == null) {
                continue;
            }
            BigDecimal previsto = valoresForecastPorMes.get(ym);
            BigDecimal realizado = dm.valoresPorLinha().get(def.numero());
            if (previsto == null || realizado == null) {
                continue;
            }
            BigDecimal erroAbs = scale2(realizado.subtract(previsto).abs());
            BigDecimal desvioRealVsFc = scale2(realizado.subtract(previsto));
            BigDecimal vies = scale2(previsto.subtract(realizado));
            BigDecimal ape = null;
            if (realizado.abs().compareTo(BigDecimal.ZERO) > 0) {
                ape = scale2(erroAbs.multiply(CEM, MC).divide(realizado.abs(), MC));
                somaApe = somaApe.add(ape);
                nApe++;
            } else {
                nZeroReal++;
            }
            somaErroAbs = somaErroAbs.add(erroAbs);
            somaVies = somaVies.add(vies);
            somaRealizadoAbs = somaRealizadoAbs.add(realizado.abs());

            pontos.add(new ForecastAcuraciaCompetenciaDTO(
                    ym.toString(),
                    ym.format(MES_ROTULO),
                    previsto,
                    realizado,
                    desvioRealVsFc,
                    erroAbs,
                    vies,
                    ape));
        }

        int n = pontos.size();
        if (n == 0) {
            lims.add("Nenhuma competencia projetada apos a data de corte ("
                    + (dataBaseCorte != null ? dataBaseCorte : "-") + ") encontra-se encerrada ainda.");
            return new ForecastAcuraciaLinhaDTO(
                    def.numero(), def.codigo(), def.titulo(), 0,
                    null, null, null, null, null, "INDISPONIVEL",
                    StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, List.of(), lims);
        }

        BigDecimal mae = scale2(somaErroAbs.divide(BigDecimal.valueOf(n), MC));
        BigDecimal viesMedio = scale2(somaVies.divide(BigDecimal.valueOf(n), MC));
        BigDecimal mape = nApe > 0 ? scale2(somaApe.divide(BigDecimal.valueOf(nApe), MC)) : null;
        BigDecimal wmape = somaRealizadoAbs.compareTo(BigDecimal.ZERO) > 0
                ? scale2(somaErroAbs.multiply(CEM, MC).divide(somaRealizadoAbs, MC))
                : null;
        BigDecimal viesMedioPct = somaRealizadoAbs.compareTo(BigDecimal.ZERO) > 0
                ? scale2(somaVies.multiply(CEM, MC).divide(somaRealizadoAbs, MC))
                : null;

        StatusConfiabilidadeIndicador confMape;
        if (nApe == 0) {
            confMape = StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO;
            lims.add("MAPE nao calculavel porque todas as competencias avaliadas tiveram realizado zero.");
        } else {
            confMape = StatusConfiabilidadeIndicador.CALCULADO;
            if (nZeroReal > 0) {
                lims.add(nZeroReal + " competencia(s) com realizado R$ 0,00 foram excluidas do MAPE.");
            }
        }

        String classifVies = "NEUTRO";
        if (viesMedioPct != null) {
            if (viesMedioPct.compareTo(new BigDecimal("3.00")) > 0) {
                classifVies = "SUPERESTIMADO";
            } else if (viesMedioPct.compareTo(new BigDecimal("-3.00")) < 0) {
                classifVies = "SUBESTIMADO";
            }
        } else if (viesMedio.compareTo(BigDecimal.ZERO) > 0) {
            classifVies = "SUPERESTIMADO";
        } else if (viesMedio.compareTo(BigDecimal.ZERO) < 0) {
            classifVies = "SUBESTIMADO";
        }

        return new ForecastAcuraciaLinhaDTO(
                def.numero(), def.codigo(), def.titulo(), n,
                mae, mape, wmape, viesMedio, viesMedioPct, classifVies,
                confMape, pontos, lims);
    }

    // ---- Fluxo de caixa mensal & NCG (Lotes 3 + 4) ----

    private StatusConfiabilidadeIndicador[] calcularFluxoENcgMensal(
            List<YearMonth> mesesHorizonte,
            TipoCenarioForecast cenario,
            ForecastPremissasCenarioInputDTO premissas,
            Map<Integer, Map<YearMonth, BigDecimal>> dreCenario,
            ContextoCapitalGiroECiclos cgCtx,
            ContextoFluxoCaixaEstendido fluxoCtx,
            List<ForecastFluxoCaixaMensalDTO> outFluxo,
            List<ForecastNcgMensalDTO> outNcg,
            List<ForecastAlertaRiscoDTO> alertas,
            Set<String> limitacoes) {

        CapitalGiroPainelDTO cg = cgCtx.capitalGiro();
        PrazosCiclosPainelDTO prazos = cgCtx.prazosCiclos();
        BalancoPatrimonialGerencialResponseDTO balanco = cgCtx.balanco();

        BigDecimal pctRecDireto = resolverFatorRecebiveis(cenario, premissas);
        BigDecimal pctRecVencidos = resolverFatorVencidos(cenario, premissas);
        BigDecimal pctContingSaidas = resolverFatorSaidas(cenario, premissas);

        BigDecimal pmrBase = prazos != null && prazos.statusConfiabilidadePmr() == StatusConfiabilidadeIndicador.CALCULADO
                ? prazos.pmrPrazoMedioRecebimentoDias()
                : premissas.pmrFallbackDias();
        BigDecimal pmeBase = prazos != null && prazos.statusConfiabilidadePme() == StatusConfiabilidadeIndicador.CALCULADO
                ? prazos.pmePrazoMedioEstocagemDias()
                : premissas.pmeFallbackDias();
        BigDecimal pmpBase = prazos != null && prazos.statusConfiabilidadePmp() == StatusConfiabilidadeIndicador.CALCULADO
                ? prazos.pmpPrazoMedioPagamentoDias()
                : premissas.pmpFallbackDias();

        StatusConfiabilidadeIndicador confNcgGeral = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        boolean prazosCompletos = pmrBase != null && pmeBase != null && pmpBase != null;
        if (!prazosCompletos) {
            confNcgGeral = StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
            limitacoes.add("Prazos medios (PMR/PME/PMP) do Lote 4 insuficientes e sem fallback manual informado: evolucao completa da NCG limitada.");
        } else if (!cgCtx.balancoConfirmado()) {
            confNcgGeral = StatusConfiabilidadeIndicador.DADOS_DESATUALIZADOS;
            limitacoes.add("Balanco gerencial da competencia base nao foi confirmado pelo gestor; saldos iniciais da NCG dependem de itens operacionais.");
        }

        BigDecimal pmrEf = pmrBase == null
                ? null
                : pmrBase.add(nonNullZero(premissas.deltaPmrDias())).max(BigDecimal.ZERO);
        BigDecimal pmeEf = pmeBase == null
                ? null
                : pmeBase.add(nonNullZero(premissas.deltaPmeDias())).max(BigDecimal.ZERO);
        BigDecimal pmpEf = pmpBase == null
                ? null
                : pmpBase.add(nonNullZero(premissas.deltaPmpDias())).max(BigDecimal.ZERO);

        Map<YearMonth, BigDecimal> entradasIncrementaisPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> saidasIncrementaisFornecPorMes = new LinkedHashMap<>();
        Map<YearMonth, BigDecimal> despesasCaixaMes = new LinkedHashMap<>();

        BigDecimal pmrParaDefasagem = pmrEf != null ? pmrEf : BigDecimal.ZERO;
        BigDecimal pmpParaDefasagem = pmpEf != null ? pmpEf : BigDecimal.ZERO;
        if (pmrEf == null) {
            limitacoes.add("Sem PMR historico ou premissa manual: entradas projetadas de vendas novas assumem recebimento no proprio mes como referencia preliminar.");
        }

        // Pre-computar estoque alvo mensal para derivar compras projetadas = CMV + Estoque(m) - Estoque(m-1)
        BigDecimal estoqueAnterior = cg != null ? nonNullZero(cg.estoquesOperacionais()) : ZERO;
        Map<YearMonth, BigDecimal> estoquesAlvo = new LinkedHashMap<>();
        for (YearMonth ym : mesesHorizonte) {
            BigDecimal cmvMes = dreCenario.get(6).get(ym);
            if (pmeEf != null && cmvMes != null) {
                BigDecimal estMes = scale2(cmvMes.multiply(pmeEf, MC)
                        .divide(BigDecimal.valueOf(ym.lengthOfMonth()), MC));
                estoquesAlvo.put(ym, estMes);
            } else {
                estoquesAlvo.put(ym, estoqueAnterior);
            }
        }

        BigDecimal estCursor = estoqueAnterior;
        boolean lacunaEconomicaNoCaixa = false;
        for (int idx = 0; idx < mesesHorizonte.size(); idx++) {
            YearMonth ym = mesesHorizonte.get(idx);
            BigDecimal recBrutaMes = dreCenario.get(1).get(ym);
            BigDecimal l2Mes = dreCenario.get(2).get(ym);
            BigDecimal l3Mes = dreCenario.get(3).get(ym);
            if (recBrutaMes == null || l2Mes == null || l3Mes == null) {
                lacunaEconomicaNoCaixa = true;
            }
            BigDecimal dedVendaMes = nonNullZero(somarDisponiveis(l2Mes, l3Mes));
            BigDecimal recBrutaLiquidaDed = recBrutaMes != null
                    ? scale2(recBrutaMes.subtract(dedVendaMes))
                    : null;
            BigDecimal faturamentoJaEmitido = fluxoCtx.faturamentoJaEmitidoPorMes().getOrDefault(ym, ZERO);
            BigDecimal deltaFat = recBrutaLiquidaDed != null
                    ? recBrutaLiquidaDed.subtract(faturamentoJaEmitido).max(BigDecimal.ZERO)
                    : ZERO;
            distribuirComDefasagem(deltaFat.multiply(pctRecDireto, MC), pmrParaDefasagem,
                    mesesHorizonte, idx, entradasIncrementaisPorMes);

            BigDecimal cmvMes = dreCenario.get(6).get(ym);
            if (cmvMes == null) {
                lacunaEconomicaNoCaixa = true;
            }
            BigDecimal estMes = estoquesAlvo.get(ym);
            BigDecimal comprasProjetadas = cmvMes != null
                    ? cmvMes.add(estMes.subtract(estCursor)).max(BigDecimal.ZERO)
                    : ZERO;
            estCursor = estMes;
            BigDecimal comprasJaEmitidas = fluxoCtx.comprasFornecedorJaEmitidasPorMes().getOrDefault(ym, ZERO);
            BigDecimal deltaCompras = comprasProjetadas.subtract(comprasJaEmitidas).max(BigDecimal.ZERO);
            distribuirComDefasagem(deltaCompras, pmpParaDefasagem,
                    mesesHorizonte, idx, saidasIncrementaisFornecPorMes);

            BigDecimal l8Mes = dreCenario.get(8).get(ym);
            BigDecimal l9Mes = dreCenario.get(9).get(ym);
            BigDecimal l10Mes = dreCenario.get(10).get(ym);
            BigDecimal l11Mes = dreCenario.get(11).get(ym);
            if (l8Mes == null || l9Mes == null || l10Mes == null || l11Mes == null) {
                lacunaEconomicaNoCaixa = true;
            }
            BigDecimal outrasDespDre = somarDisponiveis(
                    dreCenario.get(4).get(ym),
                    l8Mes,
                    l9Mes,
                    l10Mes,
                    l11Mes,
                    dreCenario.get(16).get(ym),
                    parteNegativaComoPositiva(dreCenario.get(12).get(ym)),
                    parteNegativaComoPositiva(dreCenario.get(14).get(ym)));
            BigDecimal despJaLancadas = fluxoCtx.despesasJaLancadasPorMes().getOrDefault(ym, ZERO);
            BigDecimal deltaOutrasDesp = outrasDespDre != null
                    ? outrasDespDre.subtract(despJaLancadas).max(BigDecimal.ZERO)
                    : ZERO;
            despesasCaixaMes.put(ym, scale2(deltaOutrasDesp));
        }

        BigDecimal saldoCaixa = fluxoCtx.saldoInicialCaixa();
        BigDecimal recVencidosRecuperaveis = scale2(fluxoCtx.recebiveisVencidosLiquidos().multiply(pctRecVencidos, MC));
        BigDecimal divVencidas = scale2(fluxoCtx.pagarVencidos().add(fluxoCtx.despesasVencidas()));

        BigDecimal crSaldo = cg != null ? nonNullZero(cg.contasReceberOperacionais()) : ZERO;
        BigDecimal fornSaldo = cg != null ? nonNullZero(cg.fornecedoresContasPagarOperacionais()) : ZERO;
        BigDecimal adiantBase = cg != null ? nonNullZero(cg.adiantamentosDespesasAntecipadas()) : ZERO;
        BigDecimal obrigBase = cg != null ? nonNullZero(cg.obrigacoesTributariasTrabalhistasOperacionais()) : ZERO;
        BigDecimal pcfBase = cg != null ? nonNullZero(cg.emprestimosFinanciamentosCurtoPrazo()) : ZERO;
        BigDecimal ncgAnterior = cg != null ? nonNullZero(cg.necessidadeCapitalGiroNcg()) : ZERO;
        estCursor = estoqueAnterior;

        StatusConfiabilidadeIndicador statusCaixa = (lacunaEconomicaNoCaixa
                || dreCenario.get(5).values().stream().allMatch(Objects::isNull))
                ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        if (lacunaEconomicaNoCaixa) {
            limitacoes.add("Projecao de fluxo de caixa operando com lacuna em linhas economicas de receita, CMV ou despesas (DADOS_INSUFICIENTES).");
        }

        for (int idx = 0; idx < mesesHorizonte.size(); idx++) {
            YearMonth ym = mesesHorizonte.get(idx);
            String rotulo = ym.format(MES_ROTULO);

            BigDecimal recCompRef = dreCenario.get(5).get(ym);
            BigDecimal recDiretoMes = fluxoCtx.recebiveisAbertosDiretosPorMes().getOrDefault(ym, ZERO)
                    .multiply(pctRecDireto, MC);
            BigDecimal recCartaoMes = fluxoCtx.recebiveisAbertosCartaoPorMes().getOrDefault(ym, ZERO);
            BigDecimal recTitulos = scale2(recDiretoMes.add(recCartaoMes)
                    .add(idx == 0 ? recVencidosRecuperaveis : ZERO));
            BigDecimal recNovas = scale2(entradasIncrementaisPorMes.getOrDefault(ym, ZERO));
            BigDecimal recTotal = scale2(recTitulos.add(recNovas));

            BigDecimal pagTitulos = scale2(
                    fluxoCtx.pagarAbertosPorMes().getOrDefault(ym, ZERO)
                            .add(fluxoCtx.despesasAbertasPorMes().getOrDefault(ym, ZERO))
                            .add(fluxoCtx.pagamentosRecorrentesPorMes().getOrDefault(ym, ZERO))
                            .add(idx == 0 ? divVencidas : ZERO)
                            .multiply(pctContingSaidas, MC));
            BigDecimal pagNovos = scale2(
                    saidasIncrementaisFornecPorMes.getOrDefault(ym, ZERO)
                            .add(despesasCaixaMes.getOrDefault(ym, ZERO))
                            .multiply(pctContingSaidas, MC));
            BigDecimal pagTotal = scale2(pagTitulos.add(pagNovos));

            BigDecimal geracao = scale2(recTotal.subtract(pagTotal));
            BigDecimal saldoFinal = scale2(saldoCaixa.add(geracao));

            if (saldoFinal.compareTo(BigDecimal.ZERO) < 0) {
                alertas.add(new ForecastAlertaRiscoDTO(
                        "CAIXA_NEGATIVO_PROJETADO",
                        "ALTA",
                        "CAIXA",
                        "Saldo de caixa projetado negativo em " + rotulo,
                        "Entradas operacionais projetadas (" + recTotal + ") nao cobrem compromissos (" + pagTotal
                                + "), levando caixa a " + saldoFinal + ".",
                        ym.toString(),
                        "Antecipar recebiveis, renegociar prazos com fornecedores ou revisar gastos discricionarios antes de " + rotulo + "."));
            }

            outFluxo.add(new ForecastFluxoCaixaMensalDTO(
                    ym.toString(),
                    rotulo,
                    recCompRef,
                    recTitulos,
                    recNovas,
                    recTotal,
                    pagTitulos,
                    pagNovos,
                    pagTotal,
                    geracao,
                    saldoCaixa,
                    saldoFinal,
                    statusCaixa,
                    "Caixa separado da receita de competencia (" + (recCompRef != null ? recCompRef : "N/D")
                            + "); recebiveis contratados + vendas defasadas por PMR."));

            // Evolucao NCG (se houver PMR/PME/PMP validos ou fallback)
            BigDecimal faturamentoMes = subtrairSeguro(dreCenario.get(1).get(ym),
                    somarParcelas(dreCenario.get(2).get(ym), dreCenario.get(3).get(ym)));
            BigDecimal cmvMes = dreCenario.get(6).get(ym);
            BigDecimal crMes = null;
            BigDecimal estMes = null;
            BigDecimal fornMes = null;
            BigDecimal ncgMes = null;
            BigDecimal varNcg = null;
            BigDecimal cglMes = null;
            BigDecimal stMes = null;
            BigDecimal cicloFin = null;
            String riscoGiro = "DADOS_INSUFICIENTES";
            String obsNcg;

            if (prazosCompletos && faturamentoMes != null && cmvMes != null) {
                estMes = estoquesAlvo.get(ym);
                crMes = scale2(crSaldo.add(faturamentoMes).subtract(recTotal).max(BigDecimal.ZERO));
                BigDecimal comprasMes = cmvMes.add(estMes.subtract(estCursor)).max(BigDecimal.ZERO);
                BigDecimal pagFornecContratadosMes = fluxoCtx.pagarAbertosPorMes().getOrDefault(ym, ZERO)
                        .add(idx == 0 ? fluxoCtx.pagarVencidos() : ZERO);
                BigDecimal pagFornecMes = scale2(pagFornecContratadosMes
                        .add(saidasIncrementaisFornecPorMes.getOrDefault(ym, ZERO)));
                fornMes = scale2(fornSaldo.add(comprasMes).subtract(pagFornecMes).max(BigDecimal.ZERO));
                BigDecimal aco = estMes.add(crMes).add(adiantBase);
                BigDecimal pco = fornMes.add(obrigBase);
                ncgMes = scale2(aco.subtract(pco));
                varNcg = scale2(ncgMes.subtract(ncgAnterior));
                cglMes = scale2(saldoFinal.add(aco).subtract(pco).subtract(pcfBase));
                stMes = scale2(cglMes.subtract(ncgMes));
                cicloFin = scale2(pmrEf.add(pmeEf).subtract(pmpEf));

                boolean efeitoTesoura = stMes.compareTo(BigDecimal.ZERO) < 0
                        && ncgMes.compareTo(BigDecimal.ZERO) > 0
                        && varNcg.compareTo(BigDecimal.ZERO) > 0;
                if (efeitoTesoura) {
                    riscoGiro = "EFEITO_TESOURA";
                    alertas.add(new ForecastAlertaRiscoDTO(
                            "EFEITO_TESOURA_NCG",
                            "CRITICA",
                            "CAPITAL_GIRO",
                            "Risco de Efeito Tesoura em " + rotulo,
                            "NCG crescendo +" + varNcg + " com Saldo de Tesouraria negativo (" + stMes + ").",
                            ym.toString(),
                            "Reduzir PMR/PME ou alongar PMP com fornecedores antes da expansao de vendas."));
                } else if (stMes.compareTo(BigDecimal.ZERO) < 0) {
                    riscoGiro = "PRESSAO_TESOURARIA";
                } else if (varNcg.compareTo(BigDecimal.ZERO) > 0 && stMes.compareTo(varNcg) < 0) {
                    riscoGiro = "ATENCAO_FINANCIAMENTO_GIRO";
                } else {
                    riscoGiro = "EQUILIBRADO";
                }

                crSaldo = crMes;
                fornSaldo = fornMes;
                estCursor = estMes;
                ncgAnterior = ncgMes;
                obsNcg = "NCG = ACO - PCO com PMR=" + scale2(pmrEf) + "d, PME=" + scale2(pmeEf) + "d, PMP=" + scale2(pmpEf) + "d.";
            } else {
                obsNcg = "Prazos medios (PMR/PME/PMP) ou linhas economicas insuficientes para projetar NCG com rigor.";
            }

            outNcg.add(new ForecastNcgMensalDTO(
                    ym.toString(),
                    rotulo,
                    pmrEf != null ? scale4(pmrEf) : null,
                    pmeEf != null ? scale4(pmeEf) : null,
                    pmpEf != null ? scale4(pmpEf) : null,
                    cicloFin,
                    crMes,
                    estMes,
                    fornMes,
                    ncgMes,
                    varNcg,
                    cglMes,
                    stMes,
                    riscoGiro,
                    confNcgGeral,
                    obsNcg));

            saldoCaixa = saldoFinal;
        }

        return new StatusConfiabilidadeIndicador[]{statusCaixa, confNcgGeral};
    }

    // ---- Helpers internos matematicos e de DRE ----

    private void distribuirComDefasagem(
            BigDecimal montante,
            BigDecimal prazoDias,
            List<YearMonth> horizonte,
            int idxOrigem,
            Map<YearMonth, BigDecimal> destino) {
        if (montante == null || montante.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal meses = prazoDias.divide(TRINTA, MC);
        int k = meses.intValue();
        BigDecimal frac = meses.subtract(BigDecimal.valueOf(k));
        BigDecimal parcela1 = scale2(montante.multiply(BigDecimal.ONE.subtract(frac), MC));
        BigDecimal parcela2 = scale2(montante.subtract(parcela1));
        int idx1 = idxOrigem + k;
        int idx2 = idx1 + 1;
        if (idx1 >= 0 && idx1 < horizonte.size()) {
            destino.merge(horizonte.get(idx1), parcela1, BigDecimal::add);
        }
        if (idx2 >= 0 && idx2 < horizonte.size()) {
            destino.merge(horizonte.get(idx2), parcela2, BigDecimal::add);
        }
    }

    private BigDecimal aplicarCenarioNaLinha(
            int numeroLinha,
            BigDecimal valorBase,
            TipoCenarioForecast cenario,
            ForecastPremissasCenarioInputDTO premissas) {
        if (valorBase == null) {
            return null;
        }
        if (cenario == TipoCenarioForecast.REALISTA) {
            return scale2(valorBase);
        }
        BigDecimal fator = BigDecimal.ONE;
        if (cenario == TipoCenarioForecast.OTIMISTA) {
            if (LINHAS_RECEITA.contains(numeroLinha)) {
                fator = new BigDecimal("1.10");
            } else if (numeroLinha == 6) {
                fator = new BigDecimal("0.98");
            } else if (numeroLinha >= 8 && numeroLinha <= 11) {
                fator = new BigDecimal("0.95");
            }
        } else if (cenario == TipoCenarioForecast.PESSIMISTA) {
            if (LINHAS_RECEITA.contains(numeroLinha)) {
                fator = new BigDecimal("0.85");
            } else if (numeroLinha == 2) {
                fator = new BigDecimal("1.20");
            } else if (numeroLinha == 6) {
                fator = new BigDecimal("1.05");
            } else if (numeroLinha >= 8 && numeroLinha <= 11) {
                fator = new BigDecimal("1.10");
            }
        } else if (cenario == TipoCenarioForecast.PERSONALIZADO) {
            if (LINHAS_RECEITA.contains(numeroLinha)) {
                BigDecimal recPct = nonNullZero(premissas.variacaoReceitaPct())
                        .add(nonNullZero(premissas.variacaoPrecoPct()));
                fator = BigDecimal.ONE.add(recPct.divide(CEM, MC));
            } else if (numeroLinha == 6) {
                BigDecimal cmvPct = nonNullZero(premissas.variacaoCmvPct())
                        .add(nonNullZero(premissas.inflacaoReajustePct()));
                fator = BigDecimal.ONE.add(cmvPct.divide(CEM, MC));
            } else if (numeroLinha == 11) {
                BigDecimal pesPct = premissas.variacaoDespesaPessoalPct() != null
                        ? premissas.variacaoDespesaPessoalPct()
                        : nonNullZero(premissas.variacaoDespesasPct());
                fator = BigDecimal.ONE.add(pesPct.add(nonNullZero(premissas.inflacaoReajustePct())).divide(CEM, MC));
            } else if (numeroLinha >= 8 && numeroLinha <= 10) {
                BigDecimal despPct = nonNullZero(premissas.variacaoDespesasPct())
                        .add(nonNullZero(premissas.inflacaoReajustePct()));
                fator = BigDecimal.ONE.add(despPct.divide(CEM, MC));
            }
        }
        BigDecimal resultado = scale2(valorBase.multiply(fator, MC));
        if (!LINHAS_SINALIZADAS.contains(numeroLinha) && resultado.compareTo(BigDecimal.ZERO) < 0) {
            resultado = ZERO;
        }
        if (resultado.abs().compareTo(LIMITE_DECIMAL_15_2) > 0) {
            throw new IllegalArgumentException("Premissas geraram valor projetado acima da capacidade numerica permitida.");
        }
        return resultado;
    }

    private void preencherSubtotaisDre(
            List<YearMonth> meses,
            Map<Integer, Map<YearMonth, BigDecimal>> porLinhaMes) {
        for (int num : LINHAS_DERIVADAS) {
            porLinhaMes.putIfAbsent(num, new LinkedHashMap<>());
        }
        for (YearMonth ym : meses) {
            Map<Integer, BigDecimal> mesMap = new LinkedHashMap<>();
            for (int num = 1; num <= 17; num++) {
                mesMap.put(num, porLinhaMes.getOrDefault(num, Map.of()).get(ym));
            }
            derivarSubtotaisDoMes(mesMap);
            for (int num : LINHAS_DERIVADAS) {
                porLinhaMes.get(num).put(ym, mesMap.get(num));
            }
        }
    }

    private void derivarSubtotaisDoMes(Map<Integer, BigDecimal> m) {
        BigDecimal l1 = m.get(1);
        BigDecimal l2 = m.get(2);
        BigDecimal l3 = m.get(3);
        BigDecimal l4 = m.get(4);
        BigDecimal l5 = (l1 != null && l2 != null && l3 != null && l4 != null)
                ? scale2(l1.subtract(l2).subtract(l3).subtract(l4))
                : null;
        m.put(5, l5);

        BigDecimal l6 = m.get(6);
        BigDecimal l7 = (l5 != null && l6 != null) ? scale2(l5.subtract(l6)) : null;
        m.put(7, l7);

        BigDecimal l8 = m.get(8);
        BigDecimal l9 = m.get(9);
        BigDecimal l10 = m.get(10);
        BigDecimal l11 = m.get(11);
        BigDecimal l12 = m.get(12);
        BigDecimal l13 = (l7 != null && l8 != null && l9 != null && l10 != null && l11 != null && l12 != null)
                ? scale2(l7.subtract(l8.add(l9).add(l10).add(l11)).add(l12))
                : null;
        m.put(13, l13);

        BigDecimal l14 = m.get(14);
        BigDecimal l15 = (l13 != null && l14 != null) ? scale2(l13.add(l14)) : null;
        m.put(15, l15);

        BigDecimal l16 = m.get(16);
        BigDecimal l17 = (l15 != null && l16 != null) ? scale2(l15.subtract(l16)) : null;
        m.put(17, l17);
    }

    private void derivarSubtotaisMapaLinha(Map<Integer, BigDecimal> m) {
        derivarSubtotaisDoMes(m);
    }

    private void preencherOrcadoRealizadoSubtotais(
            List<YearMonth> meses,
            Optional<ContextoOrcamentoAprovado> orcamento,
            Map<Integer, Map<YearMonth, BigDecimal>> orcMap,
            List<ContextoDreMes> historicoDre,
            Map<Integer, Map<YearMonth, BigDecimal>> realMap) {
        for (int num : LINHAS_DERIVADAS) {
            orcMap.putIfAbsent(num, new LinkedHashMap<>());
            realMap.putIfAbsent(num, new LinkedHashMap<>());
        }
        Map<YearMonth, ContextoDreMes> dreByYm = new LinkedHashMap<>();
        for (ContextoDreMes dm : historicoDre) {
            dreByYm.put(dm.competencia(), dm);
        }
        for (YearMonth ym : meses) {
            if (orcamento.isPresent()) {
                Map<Integer, BigDecimal> om = orcamento.get().porMesLinha().get(ym);
                for (int num : LINHAS_DERIVADAS) {
                    orcMap.get(num).put(ym, om != null ? om.get(num) : null);
                }
            } else {
                for (int num : LINHAS_DERIVADAS) {
                    orcMap.get(num).put(ym, null);
                }
            }
            ContextoDreMes dm = dreByYm.get(ym);
            for (int num : LINHAS_DERIVADAS) {
                realMap.get(num).put(ym, (dm != null && dm.valoresPorLinha() != null)
                        ? dm.valoresPorLinha().get(num)
                        : null);
            }
        }
    }

    private List<ForecastDreLinhaDTO> montarDreLinhasDto(
            List<DefinicaoLinhaDre> estrutura17Linhas,
            List<YearMonth> meses,
            TipoCenarioForecast cenarioAtivo,
            MetodoForecast metodoPrincipal,
            int mesesHistEfetivos,
            Map<Integer, ResultadoSerieProjetada> resultadosBase,
            Map<Integer, Map<YearMonth, BigDecimal>> realMap,
            Map<Integer, Map<YearMonth, BigDecimal>> otimMap,
            Map<Integer, Map<YearMonth, BigDecimal>> pessMap,
            Map<Integer, Map<YearMonth, BigDecimal>> persMap,
            Map<Integer, Map<YearMonth, BigDecimal>> orcMap,
            Map<Integer, Map<YearMonth, BigDecimal>> realizedRefMap,
            Map<Integer, List<ForecastContaProjetadaDTO>> contasDtoPorLinha,
            Set<String> limitacoes) {

        Map<Integer, Map<YearMonth, BigDecimal>> ativa = selecionarMatrizCenario(
                cenarioAtivo, realMap, otimMap, pessMap, persMap);
        BigDecimal baseVertical = somarNullable(ativa.get(5).values());

        List<ForecastDreLinhaDTO> dtos = new ArrayList<>(17);
        for (DefinicaoLinhaDre def : estrutura17Linhas) {
            int num = def.numero();
            boolean derivada = LINHAS_DERIVADAS.contains(num);
            ResultadoSerieProjetada resBase = resultadosBase.get(num);

            List<ForecastCelulaMensalDTO> celulas = new ArrayList<>(meses.size());
            boolean temNull = false;
            for (int i = 0; i < meses.size(); i++) {
                YearMonth ym = meses.get(i);
                BigDecimal vReal = realMap.get(num).get(ym);
                BigDecimal vOtim = otimMap.get(num).get(ym);
                BigDecimal vPess = pessMap.get(num).get(ym);
                BigDecimal vPers = persMap.get(num).get(ym);
                BigDecimal vOrc = orcMap.get(num).get(ym);
                BigDecimal vRealRef = realizedRefMap.get(num).get(ym);
                if (vReal == null) {
                    temNull = true;
                }
                PontoSerieProjetada ponto = resBase != null ? resBase.pontos().get(i) : null;
                celulas.add(new ForecastCelulaMensalDTO(
                        ym.toString(),
                        ym.format(MES_ROTULO),
                        vReal,
                        vOtim,
                        vPess,
                        vPers,
                        vOrc,
                        vRealRef,
                        ponto != null ? ponto.confiabilidade()
                                : (vReal == null ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                                        : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO),
                        ponto != null ? ponto.metodoAplicado() : metodoPrincipal,
                        ponto != null ? ponto.explicacao()
                                : "Subtotal calculado exclusivamente por equacao contabil da DRE."));
            }

            BigDecimal totReal = somarNullable(realMap.get(num).values());
            BigDecimal totOtim = somarNullable(otimMap.get(num).values());
            BigDecimal totPess = somarNullable(pessMap.get(num).values());
            BigDecimal totPers = somarNullable(persMap.get(num).values());
            BigDecimal totOrc = somarNullable(orcMap.get(num).values());
            BigDecimal totAtiva = somarNullable(ativa.get(num).values());

            BigDecimal avPct = (totAtiva != null && baseVertical != null && baseVertical.compareTo(BigDecimal.ZERO) > 0)
                    ? scale2(totAtiva.multiply(CEM, MC).divide(baseVertical, MC))
                    : null;

            StatusConfiabilidadeIndicador confLinha = resBase != null
                    ? resBase.confiabilidade()
                    : (temNull ? StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                            : StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO);
            if (derivada && temNull) {
                limitacoes.add("Subtotal " + def.titulo() + " nao totalizado em parte do horizonte por dados insuficientes em linha contribuinte.");
            }

            dtos.add(new ForecastDreLinhaDTO(
                    num,
                    def.codigo(),
                    def.titulo(),
                    def.tipoLinha(),
                    def.sinal(),
                    resBase != null ? resBase.metodoSolicitado() : metodoPrincipal,
                    resBase != null ? resBase.metodoAplicado() : metodoPrincipal,
                    confLinha,
                    resBase != null ? resBase.baseHistoricaMeses() : mesesHistEfetivos,
                    totReal,
                    totOtim,
                    totPess,
                    totPers,
                    totOrc,
                    avPct,
                    derivada ? "Derivacao matematica obrigatoria das linhas-base da DRE (sem regressao direta)."
                            : (resBase != null && !resBase.pontos().isEmpty() ? resBase.pontos().get(0).explicacao() : ""),
                    celulas,
                    contasDtoPorLinha.getOrDefault(num, List.of())));
        }
        return dtos;
    }

    private void verificarCoerenciaMargem(
            List<ContextoDreMes> historicoDre,
            List<ForecastDreLinhaDTO> linhasDto,
            Set<String> limitacoes) {
        List<ObservacaoMes> recHist = extrairSerieHistoricaLinha(historicoDre, 1);
        if (recHist.isEmpty()) {
            return;
        }
        BigDecimal mediaRec = recHist.stream().map(ObservacaoMes::valor).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(recHist.size()), MC);
        ForecastDreLinhaDTO l1 = localizarLinha(linhasDto, 1);
        ForecastDreLinhaDTO l4 = localizarLinha(linhasDto, 4);
        ForecastDreLinhaDTO l6 = localizarLinha(linhasDto, 6);
        if (l1.totalRealista() != null && !l1.meses().isEmpty() && mediaRec.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal mediaProjRec = l1.totalRealista().divide(BigDecimal.valueOf(l1.meses().size()), MC);
            BigDecimal varPct = mediaProjRec.subtract(mediaRec).abs().divide(mediaRec, MC);
            boolean estaticoTributo = l4.metodoAplicado() == MetodoForecast.MEDIA_HISTORICA
                    || l4.metodoAplicado() == MetodoForecast.MEDIA_MOVEL;
            boolean estaticoCmv = l6.metodoAplicado() == MetodoForecast.MEDIA_HISTORICA
                    || l6.metodoAplicado() == MetodoForecast.MEDIA_MOVEL;
            if (varPct.compareTo(new BigDecimal("0.10")) > 0 && (estaticoTributo || estaticoCmv)) {
                limitacoes.add("Receita bruta variou mais de 10% frente a media historica enquanto CMV/Tributos usam media estatica; avalie parametrizacao proporcional.");
            }
        }
    }

    private void gerarAlertasDreERentabilidade(
            List<ForecastDreLinhaDTO> linhasDto,
            BigDecimal margemLiqPct,
            ParametroInteligenciaAdministrativaDTO parametros,
            Optional<ContextoOrcamentoAprovado> orcamento,
            TipoCenarioForecast cenario,
            Map<Integer, Map<YearMonth, BigDecimal>> matrizAtiva,
            Map<Integer, Map<YearMonth, BigDecimal>> orcMap,
            List<ForecastAlertaRiscoDTO> alertas) {
        BigDecimal minMargem = parametros != null ? parametros.margemLiquidaMinimaPercentual() : null;
        if (margemLiqPct != null && minMargem != null && margemLiqPct.compareTo(minMargem) < 0) {
            alertas.add(new ForecastAlertaRiscoDTO(
                    "MARGEM_ABAIXO_PARAMETRO",
                    "ALTA",
                    "RENTABILIDADE",
                    "Margem liquida projetada abaixo do minimo configurado",
                    "Margem projetada (" + scale2(margemLiqPct) + "%) inferior ao piso administrativo de " + scale2(minMargem) + "%.",
                    null,
                    "Revisar markup, despesas fixas ou estrutura de CMV no planejamento."));
        }
        ForecastDreLinhaDTO lucroDto = localizarLinha(linhasDto, 17);
        BigDecimal lucroSel = selecaoTotalLinha(lucroDto, cenario);
        if (lucroSel != null && lucroSel.compareTo(BigDecimal.ZERO) < 0) {
            alertas.add(new ForecastAlertaRiscoDTO(
                    "PREJUIZO_GERENCIAL_PROJETADO",
                    "CRITICA",
                    "RESULTADO",
                    "Resultado liquido gerencial acumulado negativo",
                    "O cenario " + cenario.name() + " aponta prejuizo gerencial de " + lucroSel + " no horizonte.",
                    null,
                    "Atuar imediatamente em reducao de despesas operacionais, volume comercial ou precificacao."));
        }
        if (orcamento.isPresent()) {
            BigDecimal recFc = somarNullable(matrizAtiva.get(5).values());
            BigDecimal recOrc = somarNullable(orcMap.get(5).values());
            if (recFc != null && recOrc != null && recFc.compareTo(recOrc) < 0) {
                alertas.add(new ForecastAlertaRiscoDTO(
                        "RISCO_RECEITA_ABAIXO_ORCAMENTO",
                        "MEDIA",
                        "ORCAMENTO",
                        "Receita liquida projetada abaixo do orcamento aprovado",
                        "Forecast de receita liquida (" + recFc + ") esta " + scale2(recOrc.subtract(recFc)) + " abaixo do orcamento (" + recOrc + ").",
                        null,
                        "Acionar plano comercial corretivo para recomposicao da receita."));
            }
        }
    }

    private ForecastRiscoExercicioDTO calcularRiscoExercicio(
            Map<Integer, BigDecimal> orc,
            Map<Integer, BigDecimal> ye,
            boolean temOrcamento,
            ParametroInteligenciaAdministrativaDTO parametros,
            Set<String> limitacoes) {

        BigDecimal mbOrc = margemPct(orc.get(7), orc.get(5));
        BigDecimal mbYe = margemPct(ye.get(7), ye.get(5));
        BigDecimal moOrc = margemPct(orc.get(13), orc.get(5));
        BigDecimal moYe = margemPct(ye.get(13), ye.get(5));
        BigDecimal mlOrc = margemPct(orc.get(17), orc.get(5));
        BigDecimal mlYe = margemPct(ye.get(17), ye.get(5));
        BigDecimal minMl = parametros != null ? parametros.margemLiquidaMinimaPercentual() : null;

        boolean estouroDesp = false;
        boolean quebraRec = false;
        boolean compressao = false;
        List<ForecastAlertaRiscoDTO> alertas = new ArrayList<>();

        if (temOrcamento) {
            BigDecimal despOrc = somarParcelas(orc.get(8), orc.get(9), orc.get(10), orc.get(11));
            BigDecimal despYe = somarParcelas(ye.get(8), ye.get(9), ye.get(10), ye.get(11));
            if (despOrc != null && despYe != null && despYe.compareTo(despOrc) > 0) {
                estouroDesp = true;
                alertas.add(new ForecastAlertaRiscoDTO(
                        "ESTOURO_DESPESA_EXERCICIO", "ALTA", "ORCAMENTO",
                        "Projecao anual de despesas excede orcamento",
                        "Encerramento projetado (" + despYe + ") supera o orcamento aprovado (" + despOrc + ").",
                        null, "Aplicar contencao de despesas ate o encerramento do exercicio."));
            }
            if (orc.get(5) != null && ye.get(5) != null && ye.get(5).compareTo(orc.get(5)) < 0) {
                quebraRec = true;
                alertas.add(new ForecastAlertaRiscoDTO(
                        "QUEBRA_META_RECEITA", "ALTA", "ORCAMENTO",
                        "Projecao anual de receita liquida inferior ao orcamento",
                        "Encerramento projetado (" + ye.get(5) + ") abaixo do orcado (" + orc.get(5) + ").",
                        null, "Revisar funil de vendas e campanhas comerciais."));
            }
        }
        if ((mlOrc != null && mlYe != null && mlYe.compareTo(mlOrc) < 0)
                || (minMl != null && mlYe != null && mlYe.compareTo(minMl) < 0)) {
            compressao = true;
            alertas.add(new ForecastAlertaRiscoDTO(
                    "COMPRESSAO_MARGEM_LIQUIDA", "MEDIA", "RENTABILIDADE",
                    "Compressao de margem liquida no fechamento projetado",
                    "Margem liquida anual projetada em " + mlYe + "%.",
                    null, "Monitorar CMV e despesas financeiras."));
        }

        int scoreRisco = (estouroDesp ? 1 : 0) + (quebraRec ? 1 : 0) + (compressao ? 1 : 0);
        String nivel = switch (scoreRisco) {
            case 3 -> "CRITICO";
            case 2 -> "ALTO";
            case 1 -> "MODERADO";
            default -> "BAIXO";
        };
        if (ye.get(5) == null) {
            limitacoes.add("Margens do encerramento nao calculaveis integralmente por dados insuficientes.");
        }

        return new ForecastRiscoExercicioDTO(
                mbOrc, mbYe, diffNullable(mbYe, mbOrc),
                moOrc, moYe, diffNullable(moYe, moOrc),
                mlOrc, mlYe, diffNullable(mlYe, mlOrc),
                minMl, estouroDesp, quebraRec, compressao, nivel, alertas);
    }

    // ---- Helpers menores de composicao ----

    private List<YearMonth> listarMesesHorizonte(YearMonth inicio, int meses) {
        List<YearMonth> lista = new ArrayList<>(meses);
        for (int i = 0; i < meses; i++) {
            lista.add(inicio.plusMonths(i));
        }
        return lista;
    }

    private void coletarLimitacoesHistorico(
            List<ContextoDreMes> historicoDre,
            Optional<ContextoOrcamentoAprovado> orcamentoAprovado,
            int mesesHistoricoEfetivos,
            Set<String> limitacoesGerais) {
        if (mesesHistoricoEfetivos == 0) {
            limitacoesGerais.add("Tenant/filial sem competencias encerradas com historico operacional contabilizado.");
        }
        long semClassif = historicoDre.stream().mapToLong(ContextoDreMes::lancamentosSemClassificacao).sum();
        if (semClassif > 0) {
            limitacoesGerais.add("Existem " + semClassif + " lancamento(s) historico(s) sem classificacao contabil no plano de contas gerencial.");
        }
        for (ContextoDreMes dm : historicoDre) {
            if (dm.avisos() != null) {
                limitacoesGerais.addAll(dm.avisos());
            }
        }
        if (orcamentoAprovado.isEmpty()) {
            limitacoesGerais.add("Nenhuma versao APROVADO de Orcamento Empresarial vinculada ao escopo.");
        }
    }

    private Map<Integer, List<PlanoContasGerencial>> agruparContasPorLinha(
            List<DefinicaoLinhaDre> estrutura17Linhas,
            Collection<PlanoContasGerencial> contasEscopo) {
        Map<Integer, List<PlanoContasGerencial>> mapa = new LinkedHashMap<>();
        if (contasEscopo == null) {
            return mapa;
        }
        for (PlanoContasGerencial c : contasEscopo) {
            if (c == null || !c.isAtivo() || !c.isAceitaLancamento()
                    || c.getGrupoDre() == null || c.getGrupoDre() == GrupoDreGerencial.NAO_APLICAVEL_DRE) {
                continue;
            }
            for (DefinicaoLinhaDre def : estrutura17Linhas) {
                if (def.grupos() != null && def.grupos().contains(c.getGrupoDre())) {
                    mapa.computeIfAbsent(def.numero(), ignored -> new ArrayList<>()).add(c);
                    break;
                }
            }
        }
        return mapa;
    }

    private List<ObservacaoMes> extrairSerieHistoricaLinha(List<ContextoDreMes> historicoDre, int numeroLinha) {
        List<ObservacaoMes> list = new ArrayList<>();
        for (ContextoDreMes dm : historicoDre) {
            if (!dm.competenciaEncerrada() || !dm.possuiHistoricoOperacional() || dm.valoresPorLinha() == null) {
                continue;
            }
            BigDecimal val = dm.valoresPorLinha().get(numeroLinha);
            if (val != null) {
                list.add(new ObservacaoMes(dm.competencia(), val));
            }
        }
        return list;
    }

    private List<ObservacaoMes> extrairSerieHistoricaConta(List<ContextoDreMes> historicoDre, PlanoContasGerencial conta) {
        List<ObservacaoMes> list = new ArrayList<>();
        for (ContextoDreMes dm : historicoDre) {
            if (!dm.competenciaEncerrada() || !dm.possuiHistoricoOperacional() || dm.valoresPorLinha() == null) {
                continue;
            }
            BigDecimal val = valorContaNoMes(dm, conta);
            list.add(new ObservacaoMes(dm.competencia(), val != null ? val : ZERO));
        }
        return list;
    }

    private BigDecimal valorContaNoMes(ContextoDreMes dm, PlanoContasGerencial conta) {
        if (dm.valoresPorPlanoContaId() != null && dm.valoresPorPlanoContaId().containsKey(conta.getIdPlanoConta())) {
            return dm.valoresPorPlanoContaId().get(conta.getIdPlanoConta());
        }
        if (conta.getCodigo() != null && dm.valoresPorCodigoConta() != null
                && dm.valoresPorCodigoConta().containsKey(conta.getCodigo())) {
            return dm.valoresPorCodigoConta().get(conta.getCodigo());
        }
        return null;
    }

    private Map<YearMonth, BigDecimal> extrairMapaOrcamentoLinha(
            Optional<ContextoOrcamentoAprovado> orc,
            List<YearMonth> horizonte,
            int numeroLinha) {
        Map<YearMonth, BigDecimal> map = new LinkedHashMap<>();
        if (orc.isEmpty()) {
            return map;
        }
        for (YearMonth ym : horizonte) {
            Map<Integer, BigDecimal> porLinha = orc.get().porMesLinha().get(ym);
            if (porLinha != null) {
                map.put(ym, porLinha.get(numeroLinha));
            }
        }
        return map;
    }

    private Map<YearMonth, BigDecimal> extrairMapaOrcamentoConta(
            Optional<ContextoOrcamentoAprovado> orc,
            List<YearMonth> horizonte,
            PlanoContasGerencial conta) {
        Map<YearMonth, BigDecimal> map = new LinkedHashMap<>();
        if (orc.isEmpty()) {
            return map;
        }
        for (YearMonth ym : horizonte) {
            if (!orc.get().porMesLinha().containsKey(ym)) {
                continue;
            }
            BigDecimal v = orc.get().porMesPlanoContaId().getOrDefault(ym, Map.of()).get(conta.getIdPlanoConta());
            if (v == null && conta.getCodigo() != null) {
                v = orc.get().porMesCodigoConta().getOrDefault(ym, Map.of()).get(conta.getCodigo());
            }
            map.put(ym, v != null ? scale2(v) : ZERO);
        }
        return map;
    }

    private ForecastRegraLinhaInputDTO construirRegraDerivada(
            MetodoForecast metodo,
            ForecastRegraLinhaInputDTO modelo) {
        if (modelo == null) {
            return new ForecastRegraLinhaInputDTO(
                    null, null, null, metodo, null, null, null, Boolean.TRUE, null, null, null);
        }
        return new ForecastRegraLinhaInputDTO(
                null,
                null,
                modelo.centroCustoId(),
                metodo,
                modelo.janelaMediaMovel(),
                modelo.taxaCrescimentoPct(),
                modelo.modoCrescimento(),
                modelo.estabilizarTendencia(),
                null,
                null,
                modelo.justificativa());
    }

    private ForecastPremissasCenarioInputDTO normalizarPremissas(ForecastPremissasCenarioInputDTO p) {
        if (p == null) {
            return new ForecastPremissasCenarioInputDTO(
                    null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null, null, null);
        }
        return p;
    }

    private BigDecimal resolverFatorRecebiveis(TipoCenarioForecast cenario, ForecastPremissasCenarioInputDTO p) {
        if (cenario == TipoCenarioForecast.PERSONALIZADO && p.percentualRealizacaoRecebiveis() != null) {
            return p.percentualRealizacaoRecebiveis().divide(CEM, MC);
        }
        return switch (cenario) {
            case OTIMISTA -> BigDecimal.ONE;
            case PESSIMISTA -> new BigDecimal("0.75");
            default -> new BigDecimal("0.92");
        };
    }

    private BigDecimal resolverFatorVencidos(TipoCenarioForecast cenario, ForecastPremissasCenarioInputDTO p) {
        if (cenario == TipoCenarioForecast.PERSONALIZADO && p.percentualRecuperacaoVencidos() != null) {
            return p.percentualRecuperacaoVencidos().divide(CEM, MC);
        }
        return switch (cenario) {
            case OTIMISTA -> new BigDecimal("0.50");
            case PESSIMISTA -> BigDecimal.ZERO;
            default -> new BigDecimal("0.20");
        };
    }

    private BigDecimal resolverFatorSaidas(TipoCenarioForecast cenario, ForecastPremissasCenarioInputDTO p) {
        if (cenario == TipoCenarioForecast.PERSONALIZADO && p.percentualContingenciaSaidas() != null) {
            return p.percentualContingenciaSaidas().divide(CEM, MC);
        }
        return cenario == TipoCenarioForecast.PESSIMISTA ? new BigDecimal("1.10") : BigDecimal.ONE;
    }

    private Map<Integer, Map<YearMonth, BigDecimal>> selecionarMatrizCenario(
            TipoCenarioForecast cenario,
            Map<Integer, Map<YearMonth, BigDecimal>> real,
            Map<Integer, Map<YearMonth, BigDecimal>> otim,
            Map<Integer, Map<YearMonth, BigDecimal>> pess,
            Map<Integer, Map<YearMonth, BigDecimal>> pers) {
        return switch (cenario) {
            case OTIMISTA -> otim;
            case PESSIMISTA -> pess;
            case PERSONALIZADO -> pers;
            default -> real;
        };
    }

    private ForecastCenarioResumoDTO toResumoCenario(
            TipoCenarioForecast cenario,
            String rotulo,
            ForecastProjecaoCalculadaDTO p,
            BigDecimal lucroRealistaRef) {
        BigDecimal delta = (p.lucroLiquidoProjetado() != null && lucroRealistaRef != null)
                ? scale2(p.lucroLiquidoProjetado().subtract(lucroRealistaRef))
                : null;
        return new ForecastCenarioResumoDTO(
                cenario,
                rotulo,
                p.receitaLiquidaProjetada(),
                p.cmvProjetado(),
                p.despesasProjetadas(),
                p.resultadoOperacionalProjetado(),
                p.lucroLiquidoProjetado(),
                p.margemLiquidaProjetadaPct(),
                p.saldoCaixaFinalProjetado(),
                p.ncgFinalProjetada(),
                delta,
                p.confiabilidadeGeral());
    }

    private List<ForecastDimensaoProjetadaDTO> construirResumoCategorias(
            List<ForecastDreLinhaDTO> dreLinhasDto,
            TipoCenarioForecast cenario) {
        List<ForecastDimensaoProjetadaDTO> lista = new ArrayList<>();
        for (ForecastDreLinhaDTO l : dreLinhasDto) {
            if (LINHAS_DERIVADAS.contains(l.numeroLinha())) {
                continue;
            }
            BigDecimal ativo = selecaoTotalLinha(l, cenario);
            BigDecimal desvio = (ativo != null && l.totalOrcadoRef() != null)
                    ? scale2(ativo.subtract(l.totalOrcadoRef()))
                    : null;
            lista.add(new ForecastDimensaoProjetadaDTO(
                    (long) l.numeroLinha(),
                    l.codigoLinha(),
                    l.titulo(),
                    l.tipoLinha(),
                    l.totalRealista(),
                    l.totalOtimista(),
                    l.totalPessimista(),
                    l.totalOrcadoRef(),
                    desvio,
                    l.confiabilidade()));
        }
        return lista;
    }

    private BigDecimal selecaoTotalLinha(ForecastDreLinhaDTO l, TipoCenarioForecast cenario) {
        return switch (cenario) {
            case OTIMISTA -> l.totalOtimista();
            case PESSIMISTA -> l.totalPessimista();
            case PERSONALIZADO -> l.totalPersonalizado();
            default -> l.totalRealista();
        };
    }

    private ForecastDreLinhaDTO localizarLinha(List<ForecastDreLinhaDTO> linhas, int num) {
        return linhas.stream()
                .filter(l -> l.numeroLinha() == num)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Linha DRE ausente: " + num));
    }

    private String classificarSituacaoMeta(DefinicaoLinhaDre def, BigDecimal orc, BigDecimal ye) {
        if (orc == null || ye == null) {
            return "SEM_ORCAMENTO";
        }
        if ("DESPESA".equals(def.tipoLinha()) || "DEDUCAO".equals(def.tipoLinha())
                || "CMV".equals(def.tipoLinha()) || "TRIBUTO".equals(def.tipoLinha())) {
            return ye.compareTo(orc) <= 0 ? "DENTRO_DO_ORCAMENTO" : "ACIMA_DO_ORCAMENTO";
        }
        return ye.compareTo(orc) >= 0 ? "META_ATINGIDA" : "ABAIXO_DO_ORCAMENTO";
    }

    private StatusConfiabilidadeIndicador resolverConfiabilidadeGeral(
            List<ForecastDreLinhaDTO> linhas,
            StatusConfiabilidadeIndicador stCaixa,
            StatusConfiabilidadeIndicador stNcg) {
        boolean algumInsuf = linhas.stream().anyMatch(l -> l.confiabilidade() == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES)
                || stCaixa == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                || stNcg == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        if (algumInsuf) {
            return StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }
        if (stNcg == StatusConfiabilidadeIndicador.DADOS_DESATUALIZADOS) {
            return StatusConfiabilidadeIndicador.DADOS_DESATUALIZADOS;
        }
        return StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
    }

    private StatusConfiabilidadeIndicador piorConfiabilidade(
            StatusConfiabilidadeIndicador a,
            StatusConfiabilidadeIndicador b) {
        if (a == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES
                || b == StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES) {
            return StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES;
        }
        if (a == StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO
                || b == StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO) {
            return StatusConfiabilidadeIndicador.DIVISAO_POR_ZERO;
        }
        return a;
    }

    private ResultadoSerieProjetada resultadoInsuficiente(
            List<YearMonth> horizonte,
            int nHist,
            MetodoForecast solicitado,
            MetodoForecast aplicado,
            String motivo,
            List<String> limitacoes) {
        List<PontoSerieProjetada> pts = new ArrayList<>(horizonte.size());
        for (YearMonth ym : horizonte) {
            pts.add(new PontoSerieProjetada(
                    ym, null, solicitado, aplicado, StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, motivo));
        }
        return new ResultadoSerieProjetada(
                pts, nHist, solicitado, aplicado, StatusConfiabilidadeIndicador.DADOS_INSUFICIENTES, limitacoes);
    }

    private BigDecimal powSafe(BigDecimal base, int exp) {
        BigDecimal res = BigDecimal.ONE;
        for (int i = 0; i < exp; i++) {
            res = res.multiply(base, MC);
            if (res.abs().compareTo(new BigDecimal("1000000")) > 0) {
                throw new IllegalArgumentException("Taxa de crescimento composto excede o limite operacional.");
            }
        }
        return res;
    }

    private BigDecimal validarLimites(
            BigDecimal val,
            boolean linhaSinalizada,
            List<String> limitacoes,
            String contexto) {
        if (val == null) {
            return null;
        }
        if (!linhaSinalizada && val.compareTo(BigDecimal.ZERO) < 0) {
            limitacoes.add(contexto + " gerou valor negativo em linha nao sinalizada; ajustado para R$ 0,00.");
            return ZERO;
        }
        if (val.abs().compareTo(LIMITE_DECIMAL_15_2) > 0) {
            throw new IllegalArgumentException("Valor projetado excedeu o teto maximo de R$ 999.999.999.999,99 em " + contexto + ".");
        }
        return val;
    }

    private BigDecimal calcularFracaoDecorrida(LocalDate inicio, LocalDate fim, LocalDate hoje) {
        if (hoje.isBefore(inicio)) {
            return BigDecimal.ZERO;
        }
        if (!hoje.isBefore(fim)) {
            return BigDecimal.ONE;
        }
        long totalDias = ChronoUnit.DAYS.between(inicio, fim) + 1;
        long corridos = ChronoUnit.DAYS.between(inicio, hoje) + 1;
        return totalDias <= 0 ? BigDecimal.ONE
                : BigDecimal.valueOf(corridos).divide(BigDecimal.valueOf(totalDias), MC);
    }

    private BigDecimal margemPct(BigDecimal valor, BigDecimal recLiq) {
        if (valor == null || recLiq == null || recLiq.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return scale2(valor.multiply(CEM, MC).divide(recLiq, MC));
    }

    private BigDecimal somarNullable(Collection<BigDecimal> vals) {
        if (vals == null || vals.isEmpty()) {
            return null;
        }
        BigDecimal acc = BigDecimal.ZERO;
        for (BigDecimal v : vals) {
            if (v == null) {
                return null;
            }
            acc = acc.add(v);
        }
        return scale2(acc);
    }

    private BigDecimal somarParcelas(BigDecimal... vals) {
        BigDecimal acc = BigDecimal.ZERO;
        for (BigDecimal v : vals) {
            if (v == null) {
                return null;
            }
            acc = acc.add(v);
        }
        return scale2(acc);
    }

    private BigDecimal somarDisponiveis(BigDecimal... vals) {
        if (vals == null) {
            return null;
        }
        BigDecimal acc = BigDecimal.ZERO;
        boolean encontrou = false;
        for (BigDecimal v : vals) {
            if (v != null) {
                acc = acc.add(v);
                encontrou = true;
            }
        }
        return encontrou ? scale2(acc) : null;
    }

    private YearMonth resolverDataBaseCorteFallback(YearMonth inicioProjecao) {
        YearMonth ultimoFechado = YearMonth.now().minusMonths(1);
        YearMonth candidato = inicioProjecao.minusMonths(1);
        return candidato.isBefore(ultimoFechado) ? candidato : ultimoFechado;
    }

    private BigDecimal subtrairSeguro(BigDecimal base, BigDecimal ded) {
        if (base == null || ded == null) {
            return null;
        }
        return scale2(base.subtract(ded));
    }

    private BigDecimal parteNegativaComoPositiva(BigDecimal v) {
        if (v == null) {
            return null;
        }
        return v.compareTo(BigDecimal.ZERO) < 0 ? scale2(v.abs()) : ZERO;
    }

    private BigDecimal diffNullable(BigDecimal a, BigDecimal b) {
        return (a != null && b != null) ? scale2(a.subtract(b)) : null;
    }

    private BigDecimal nonNullZero(BigDecimal v) {
        return v == null ? ZERO : v;
    }

    private BigDecimal scale2(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal scale4(BigDecimal v) {
        return v == null ? null : v.setScale(4, RoundingMode.HALF_UP);
    }
}
