package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CaixaTerminalRequestDTO(
        @NotBlank @Size(max = 30) String codigo,
        @NotBlank @Size(max = 80) String nome) {
}
