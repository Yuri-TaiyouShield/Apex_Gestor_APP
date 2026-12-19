package DTO;

import Model.MetodoForecast;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AtualizarPremissasForecastRequestDTO(
        @NotNull Long version,
        @NotBlank @Size(min = 5, max = 600) String justificativa,
        MetodoForecast metodoPrincipal,
        @Min(3) @Max(36) Integer janelaHistoricaMeses,
        Boolean permitirRebaixamentoMetodo,
        @Valid ForecastPremissasCenarioInputDTO premissasCenario,
        @Size(max = 1000) @Valid List<ForecastRegraLinhaInputDTO> regrasLinhas) {
}
