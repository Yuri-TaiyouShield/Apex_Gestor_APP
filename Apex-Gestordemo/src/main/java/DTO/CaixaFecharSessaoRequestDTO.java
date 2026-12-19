package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CaixaFecharSessaoRequestDTO(
        @DecimalMin("0.00") BigDecimal valor,
        @DecimalMin("0.00") BigDecimal conferidoDinheiro,
        @DecimalMin("0.00") BigDecimal conferidoPix,
        @DecimalMin("0.00") BigDecimal conferidoCartao,
        @DecimalMin("0.00") BigDecimal conferidoOutros,
        Boolean conferenciaConfirmada,
        @Size(max = 500) String justificativa) {
}
