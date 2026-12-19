package Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

public final class DescontoCalculoHelper {

    public static final String TIPO_VALOR = "VALOR";
    public static final String TIPO_PERCENTUAL = "PERCENTUAL";
    public static final String TIPO_NENHUM = "NENHUM";
    private static final BigDecimal CEM = new BigDecimal("100.00");

    private DescontoCalculoHelper() {
    }

    public record ResultadoDesconto(
            BigDecimal valorBruto,
            String tipo,
            BigDecimal descontoValor,
            BigDecimal descontoPercentual,
            BigDecimal valorFinal) {
    }

    public static ResultadoDesconto calcular(
            BigDecimal valorBruto,
            String tipoSolicitado,
            BigDecimal descontoValorInformado,
            BigDecimal descontoPercentualInformado) {
        BigDecimal bruto = normalizarDinheiro(valorBruto);
        if (bruto.signum() < 0) {
            throw new IllegalArgumentException("Valor bruto nao pode ser negativo.");
        }
        if (isTipoNenhum(tipoSolicitado)) {
            if ((descontoValorInformado != null && descontoValorInformado.signum() > 0)
                    || (descontoPercentualInformado != null && descontoPercentualInformado.signum() > 0)) {
                throw new IllegalArgumentException("Tipo de desconto NENHUM nao aceita valor ou percentual positivo.");
            }
            return new ResultadoDesconto(
                    bruto,
                    TIPO_VALOR,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                    bruto);
        }
        String tipo = normalizarTipo(tipoSolicitado);
        BigDecimal valorDesconto;
        BigDecimal percentualEquivalente;

        if (TIPO_PERCENTUAL.equals(tipo)) {
            BigDecimal pct = descontoPercentualInformado == null
                    ? BigDecimal.ZERO
                    : descontoPercentualInformado.setScale(4, RoundingMode.HALF_UP);
            if (pct.signum() < 0) {
                throw new IllegalArgumentException("Percentual de desconto nao pode ser negativo.");
            }
            if (pct.compareTo(CEM) > 0) {
                throw new IllegalArgumentException("Percentual de desconto nao pode superar 100%.");
            }
            valorDesconto = bruto.multiply(pct)
                    .divide(CEM, 2, RoundingMode.HALF_UP);
            if (valorDesconto.compareTo(bruto) > 0) {
                valorDesconto = bruto;
            }
            percentualEquivalente = bruto.signum() == 0
                    ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                    : pct;
        } else {
            BigDecimal valor = descontoValorInformado == null
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : descontoValorInformado.setScale(2, RoundingMode.HALF_UP);
            if (valor.signum() < 0) {
                throw new IllegalArgumentException("Valor do desconto nao pode ser negativo.");
            }
            if (valor.compareTo(bruto) > 0) {
                throw new IllegalArgumentException("Desconto nao pode superar o valor base.");
            }
            valorDesconto = valor;
            percentualEquivalente = bruto.signum() == 0
                    ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                    : valorDesconto.multiply(CEM).divide(bruto, 4, RoundingMode.HALF_UP);
        }

        BigDecimal valorFinal = bruto.subtract(valorDesconto).setScale(2, RoundingMode.HALF_UP);
        return new ResultadoDesconto(bruto, tipo, valorDesconto, percentualEquivalente, valorFinal);
    }

    public static String normalizarTipo(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return TIPO_VALOR;
        }
        String upper = tipo.trim().toUpperCase(Locale.ROOT);
        if (TIPO_PERCENTUAL.equals(upper) || "PCT".equals(upper) || "%".equals(upper)) {
            return TIPO_PERCENTUAL;
        }
        if (TIPO_VALOR.equals(upper) || "FIXO".equals(upper) || "R$".equals(upper)
                || TIPO_NENHUM.equals(upper) || "NONE".equals(upper)) {
            return TIPO_VALOR;
        }
        throw new IllegalArgumentException("Tipo de desconto invalido: " + tipo);
    }

    private static boolean isTipoNenhum(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return false;
        }
        String upper = tipo.trim().toUpperCase(Locale.ROOT);
        return TIPO_NENHUM.equals(upper) || "NONE".equals(upper);
    }

    public static BigDecimal normalizarDinheiro(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
    }
}
