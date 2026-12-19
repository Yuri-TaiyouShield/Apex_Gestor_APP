package DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EstornarEstoqueMovimentacaoRequestDTO(
        @NotBlank(message = "Motivo do estorno e obrigatorio.")
        @Size(min = 5, max = 255, message = "Motivo do estorno deve ter entre 5 e 255 caracteres.")
        String motivo) {
}
