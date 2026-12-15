package com.apexgestor.financeiro.forecast.engine;

import DTO.ForecastDreLinhaDTO;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Constantes contabeis, arredondamento HALF_UP e funcoes auxiliares puras
 * compartilhadas pelos componentes do motor de Forecast.
 */
public final class ForecastEngineMath {

    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    public static final BigDecimal CEM = new BigDecimal("100");
    public static final BigDecimal LIMITE_DECIMAL_15_2 = new BigDecimal("999999999999.99");
    public static final BigDecimal DAMPING_PHI = new BigDecimal("0.85");
    public static final BigDecimal MAX_SLOPE_RATIO = new BigDecimal("0.25");
    public static final BigDecimal R2_MIN_ALERTA = new BigDecimal("0.30");
    public static final BigDecimal TRINTA = new BigDecimal("30");
    public static final MathContext MC = MathContext.DECIMAL64;
    public static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    public static final DateTimeFormatter MES_ROTULO = DateTimeFormatter.ofPattern("MMM/yy", PT_BR);

    public static final Set<Integer> LINHAS_DERIVADAS = Set.of(5, 7, 13, 15, 17);
    public static final Set<Integer> LINHAS_SINALIZADAS = Set.of(12, 14);
    public static final Set<Integer> LINHAS_RECEITA = Set.of(1);

    private ForecastEngineMath() {
    }

    public static List<YearMonth> listarMesesHorizonte(YearMonth inicio, int meses) {
        List<YearMonth> lista = new ArrayList<>(meses);
        for (int i = 0; i < meses; i++) {
            lista.add(inicio.plusMonths(i));
        }
        return lista;
    }

    public static YearMonth resolverDataBaseCorteFallback(YearMonth inicioProjecao) {
        YearMonth ultimoFechado = YearMonth.now().minusMonths(1);
        YearMonth candidato = inicioProjecao.minusMonths(1);
        return candidato.isBefore(ultimoFechado) ? candidato : ultimoFechado;
    }

    public static BigDecimal selecaoTotalLinha(ForecastDreLinhaDTO l, TipoCenarioForecast cenario) {
        return switch (cenario) {
            case OTIMISTA -> l.totalOtimista();
            case PESSIMISTA -> l.totalPessimista();
            case PERSONALIZADO -> l.totalPersonalizado();
            default -> l.totalRealista();
        };
    }

    public static ForecastDreLinhaDTO localizarLinha(List<ForecastDreLinhaDTO> linhas, int num) {
        return linhas.stream()
                .filter(l -> l.numeroLinha() == num)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Linha DRE ausente: " + num));
    }

    public static StatusConfiabilidadeIndicador piorConfiabilidade(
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

    public static BigDecimal powSafe(BigDecimal base, int exp) {
        BigDecimal res = BigDecimal.ONE;
        for (int i = 0; i < exp; i++) {
            res = res.multiply(base, MC);
            if (res.abs().compareTo(new BigDecimal("1000000")) > 0) {
                throw new IllegalArgumentException("Taxa de crescimento composto excede o limite operacional.");
            }
        }
        return res;
    }

    public static BigDecimal validarLimites(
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
            throw new IllegalArgumentException(
                    "Valor projetado excedeu o teto maximo de R$ 999.999.999.999,99 em " + contexto + ".");
        }
        return val;
    }

    public static BigDecimal calcularFracaoDecorrida(LocalDate inicio, LocalDate fim, LocalDate hoje) {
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

    public static BigDecimal margemPct(BigDecimal valor, BigDecimal recLiq) {
        if (valor == null || recLiq == null || recLiq.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return scale2(valor.multiply(CEM, MC).divide(recLiq, MC));
    }

    public static BigDecimal somarNullable(Collection<BigDecimal> vals) {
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

    public static BigDecimal somarParcelas(BigDecimal... vals) {
        BigDecimal acc = BigDecimal.ZERO;
        for (BigDecimal v : vals) {
            if (v == null) {
                return null;
            }
            acc = acc.add(v);
        }
        return scale2(acc);
    }

    public static BigDecimal somarDisponiveis(BigDecimal... vals) {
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

    public static BigDecimal subtrairSeguro(BigDecimal base, BigDecimal ded) {
        if (base == null || ded == null) {
            return null;
        }
        return scale2(base.subtract(ded));
    }

    public static BigDecimal parteNegativaComoPositiva(BigDecimal v) {
        if (v == null) {
            return null;
        }
        return v.compareTo(BigDecimal.ZERO) < 0 ? scale2(v.abs()) : ZERO;
    }

    public static BigDecimal diffNullable(BigDecimal a, BigDecimal b) {
        return (a != null && b != null) ? scale2(a.subtract(b)) : null;
    }

    public static BigDecimal nonNullZero(BigDecimal v) {
        return v == null ? ZERO : v;
    }

    public static BigDecimal scale2(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal scale4(BigDecimal v) {
        return v == null ? null : v.setScale(4, RoundingMode.HALF_UP);
    }
}
