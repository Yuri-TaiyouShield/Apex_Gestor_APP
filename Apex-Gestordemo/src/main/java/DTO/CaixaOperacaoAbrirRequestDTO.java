package DTO;

import jakarta.validation.constraints.Size;

public record CaixaOperacaoAbrirRequestDTO(
        @Size(max = 500) String observacao) {
}
