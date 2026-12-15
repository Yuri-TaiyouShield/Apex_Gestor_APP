package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;

public record ForecastComparativoExercicioLinhaDTO(
        int numeroLinha,
        String codigoLinha,
        String titulo,
        String tipoLinha,
        BigDecimal orcadoAprovado,
        BigDecimal realizadoYtd,
        BigDecimal forecastRestante,
        BigDecimal projecaoEncerramento,
        BigDecimal desvioValorVsOrcado,
        BigDecimal desvioPercentualVsOrcado,
        String situacaoMeta,
        StatusConfiabilidadeIndicador confiabilidade) {
}
