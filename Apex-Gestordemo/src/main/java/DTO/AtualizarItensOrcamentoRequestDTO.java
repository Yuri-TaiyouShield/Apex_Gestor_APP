package DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AtualizarItensOrcamentoRequestDTO(
        @NotNull Long version,
        @NotNull List<@Valid OrcamentoItemInputDTO> itens,
        @Size(max = 500) String justificativaRevisao) {
}
