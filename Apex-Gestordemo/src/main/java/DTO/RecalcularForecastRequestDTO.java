package DTO;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RecalcularForecastRequestDTO(
        @NotNull Long version,
        @Size(max = 600) String justificativa) {
}
