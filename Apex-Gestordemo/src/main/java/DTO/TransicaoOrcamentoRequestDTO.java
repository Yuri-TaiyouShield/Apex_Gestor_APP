package DTO;

import Model.AcaoOrcamentoAprovacao;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TransicaoOrcamentoRequestDTO(
        @NotNull AcaoOrcamentoAprovacao acao,
        @NotNull Long version,
        @Size(max = 600) String parecer,
        @Size(max = 128) String idempotencyKey) {
}
