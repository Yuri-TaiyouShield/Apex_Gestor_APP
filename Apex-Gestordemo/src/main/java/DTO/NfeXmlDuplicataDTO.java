package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record NfeXmlDuplicataDTO(
        String numero,
        LocalDate vencimento,
        @NotNull @DecimalMin("0.01") BigDecimal valor) {
}
