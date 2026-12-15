package DTO;

import Model.TipoPeriodicidadeOrcamento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record CriarOrcamentoRequestDTO(
        @NotBlank @Size(max = 40) String codigo,
        @NotBlank @Size(max = 140) String nome,
        @Size(max = 500) String descricao,
        @NotNull TipoPeriodicidadeOrcamento periodicidade,
        @NotNull @Min(2000) @Max(2100) Integer anoReferencia,
        @Min(1) @Max(12) Integer periodoReferencia,
        Boolean escopoMultifilial,
        Long centroCustoPadraoId,
        Boolean preencherBaseHistorica,
        @DecimalMin("-95.00") BigDecimal percentualAjusteBaseHistorica,
        List<@Valid OrcamentoItemInputDTO> itens,
        @Size(max = 128) String idempotencyKey) {
}
