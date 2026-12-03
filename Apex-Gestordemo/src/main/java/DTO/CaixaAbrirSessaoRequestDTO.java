package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CaixaAbrirSessaoRequestDTO(
        @DecimalMin(value = "0.00") BigDecimal valor,
        @DecimalMin(value = "0.00") BigDecimal valorTrocoInicial,
        Long terminalId,
        @Size(max = 80) String operadorLogin,
        @Size(max = 255) String observacao) {

    public CaixaAbrirSessaoRequestDTO(BigDecimal valor, String observacao) {
        this(valor, BigDecimal.ZERO, null, null, observacao);
    }
}
