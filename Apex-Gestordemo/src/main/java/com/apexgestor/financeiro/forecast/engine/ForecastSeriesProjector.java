package com.apexgestor.financeiro.forecast.engine;

import static com.apexgestor.financeiro.forecast.engine.ForecastEngineMath.*;

import DTO.ForecastRegraLinhaInputDTO;
import Model.MetodoForecast;
import Model.ModoCrescimentoForecast;
import Model.StatusConfiabilidadeIndicador;
import Service.ForecastCalculoEngine.ObservacaoMes;
import Service.ForecastCalculoEngine.PontoSerieProjetada;
import Service.ForecastCalculoEngine.ResultadoSerieProjetada;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Projetor estatistico de series temporais do Forecast (7 metodos deterministicos).
 */
@Component
public class ForecastSeriesProjector {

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
}
