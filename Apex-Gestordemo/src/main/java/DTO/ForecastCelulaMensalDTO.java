package DTO;

import Model.MetodoForecast;
import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;

public record ForecastCelulaMensalDTO(
        String competenciaAnoMes,
        String rotulo,
        BigDecimal valorRealista,
        BigDecimal valorOtimista,
        BigDecimal valorPessimista,
        BigDecimal valorPersonalizado,
        BigDecimal valorOrcadoRef,
        BigDecimal valorRealizadoRef,
        StatusConfiabilidadeIndicador confiabilidade,
        MetodoForecast metodoAplicado,
        String explicacao) {
}
