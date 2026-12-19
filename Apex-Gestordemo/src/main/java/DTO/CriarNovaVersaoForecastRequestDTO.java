package DTO;

import Model.TipoCenarioForecast;
import jakarta.validation.constraints.Size;

public record CriarNovaVersaoForecastRequestDTO(
        Long versaoOrigemId,
        @Size(max = 64) String rotuloVersao,
        TipoCenarioForecast tipoCenario,
        @Size(min = 5, max = 600) String justificativa,
        @Size(max = 128) String idempotencyKey) {
}
