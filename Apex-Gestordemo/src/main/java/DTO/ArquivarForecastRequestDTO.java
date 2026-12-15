package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ArquivarForecastRequestDTO(
        @NotNull Long version,
        @NotBlank @Size(min = 5, max = 600) String justificativa) {
}
