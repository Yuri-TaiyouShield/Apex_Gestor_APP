package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PublicarForecastRequestDTO(
        @NotNull Long version,
        @NotBlank @Size(min = 5, max = 600) String justificativa,
        @Size(max = 128) String idempotencyKey) {
}
