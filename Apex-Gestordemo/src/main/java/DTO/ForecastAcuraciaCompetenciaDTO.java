package DTO;

import java.math.BigDecimal;

public record ForecastAcuraciaCompetenciaDTO(
        String competencia,
        String rotulo,
        BigDecimal previsto,
        BigDecimal realizado,
        BigDecimal desvioRealizadoVsForecast,
        BigDecimal erroAbsoluto,
        BigDecimal viesForecastMinusRealizado,
        BigDecimal apePercentual) {
}
