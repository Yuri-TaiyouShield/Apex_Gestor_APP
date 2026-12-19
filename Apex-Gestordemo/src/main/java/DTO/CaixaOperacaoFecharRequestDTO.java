package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CaixaOperacaoFecharRequestDTO(
        @DecimalMin("0.00") BigDecimal totalConferidoDinheiro,
        @DecimalMin("0.00") BigDecimal totalConferidoPix,
        @DecimalMin("0.00") BigDecimal totalConferidoCartao,
        @DecimalMin("0.00") BigDecimal totalConferidoOutros,
        Boolean conferenciaConfirmada,
        @Size(max = 500) String justificativaFechamento,
        Boolean excecaoAdministrativa) {
}
