package DTO;

import jakarta.validation.constraints.Size;

public record CriarNovaVersaoOrcamentoRequestDTO(
        Long versaoOrigemId,
        @Size(max = 64) String rotuloVersao,
        @Size(max = 500) String justificativaRevisao) {
}
