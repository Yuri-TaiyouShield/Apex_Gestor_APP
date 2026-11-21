package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record OrcamentoItemInputDTO(
        @NotNull Long planoContaId,
        Long centroCustoId,
        Long filialAlocacaoId,
        @NotBlank @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$") String competenciaAnoMes,
        @NotNull @DecimalMin("0.00") BigDecimal valorOrcado,
        @Size(max = 400) String observacao) {
}
