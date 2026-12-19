package DTO;

import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import java.math.BigDecimal;

public record ForecastCenarioResumoDTO(
        TipoCenarioForecast cenario,
        String rotulo,
        BigDecimal receitaLiquidaTotal,
        BigDecimal cmvTotal,
        BigDecimal despesasTotais,
        BigDecimal resultadoOperacionalTotal,
        BigDecimal lucroLiquidoTotal,
        BigDecimal margemLiquidaMediaPct,
        BigDecimal saldoCaixaFinal,
        BigDecimal ncgFinal,
        BigDecimal deltaLucroVsRealista,
        StatusConfiabilidadeIndicador confiabilidade) {
}
