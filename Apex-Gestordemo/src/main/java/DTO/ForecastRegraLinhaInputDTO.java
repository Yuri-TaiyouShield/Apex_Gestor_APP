package DTO;

import Model.MetodoForecast;
import Model.ModoCrescimentoForecast;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;

public record ForecastRegraLinhaInputDTO(
        @Min(1) @Max(17) Integer numeroLinhaDre,
        Long planoContaId,
        Long centroCustoId,
        @NotNull MetodoForecast metodo,
        @Min(2) @Max(12) Integer janelaMediaMovel,
        @DecimalMin("-50.00") @DecimalMax("50.00") BigDecimal taxaCrescimentoPct,
        ModoCrescimentoForecast modoCrescimento,
        Boolean estabilizarTendencia,
        @DecimalMin("-999999999999.99") @DecimalMax("999999999999.99") BigDecimal valorBaseManual,
        Map<String, @DecimalMin("-999999999999.99") @DecimalMax("999999999999.99") BigDecimal> ajustesManuaisPorMes,
        @Size(max = 600) String justificativa) {
}
