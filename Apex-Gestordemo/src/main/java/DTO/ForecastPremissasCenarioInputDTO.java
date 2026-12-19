package DTO;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import java.util.Map;

public record ForecastPremissasCenarioInputDTO(
        @DecimalMin("-95.00") @DecimalMax("500.00") BigDecimal variacaoReceitaPct,
        @DecimalMin("-95.00") @DecimalMax("500.00") BigDecimal variacaoCmvPct,
        @DecimalMin("-95.00") @DecimalMax("500.00") BigDecimal variacaoDespesasPct,
        @DecimalMin("-50.00") @DecimalMax("50.00") BigDecimal variacaoDespesaPessoalPct,
        @DecimalMin("-50.00") @DecimalMax("50.00") BigDecimal inflacaoReajustePct,
        @DecimalMin("-95.00") @DecimalMax("500.00") BigDecimal variacaoPrecoPct,
        @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal percentualRealizacaoRecebiveis,
        @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal percentualRecuperacaoVencidos,
        @DecimalMin("50.00") @DecimalMax("300.00") BigDecimal percentualContingenciaSaidas,
        @DecimalMin("-90.00") @DecimalMax("90.00") BigDecimal deltaPmrDias,
        @DecimalMin("-90.00") @DecimalMax("90.00") BigDecimal deltaPmeDias,
        @DecimalMin("-90.00") @DecimalMax("90.00") BigDecimal deltaPmpDias,
        @DecimalMin("0.00") @DecimalMax("365.00") BigDecimal pmrFallbackDias,
        @DecimalMin("0.00") @DecimalMax("365.00") BigDecimal pmeFallbackDias,
        @DecimalMin("0.00") @DecimalMax("365.00") BigDecimal pmpFallbackDias,
        Map<Integer, @DecimalMin("0.10") @DecimalMax("5.00") BigDecimal> fatoresSazonalidadePorMes) {
}
