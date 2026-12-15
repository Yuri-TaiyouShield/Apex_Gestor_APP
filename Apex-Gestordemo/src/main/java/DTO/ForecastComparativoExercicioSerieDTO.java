package DTO;

import java.math.BigDecimal;

public record ForecastComparativoExercicioSerieDTO(
        String competencia,
        String rotulo,
        boolean competenciaEncerrada,
        BigDecimal receitaOrcada,
        BigDecimal receitaRealizada,
        BigDecimal receitaForecast,
        BigDecimal receitaEncerramento,
        BigDecimal lucroOrcado,
        BigDecimal lucroRealizado,
        BigDecimal lucroForecast,
        BigDecimal lucroEncerramento,
        BigDecimal caixaFinalProjetado,
        BigDecimal ncgProjetada) {
}
