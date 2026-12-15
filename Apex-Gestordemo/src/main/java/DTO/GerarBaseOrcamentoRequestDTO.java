package DTO;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record GerarBaseOrcamentoRequestDTO(
        @NotNull Long version,
        @Min(2000) @Max(2100) Integer anoHistoricoReferencia,
        @DecimalMin("-95.00") @DecimalMax("500.00") BigDecimal percentualAjuste,
        Boolean substituirItensExistentes) {
}
