package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record FormaPagamentoRequestDTO(
        @NotBlank @Size(max = 50) String nome,
        @NotBlank String descricao,
        @NotNull Integer tipoPagamento,
        Integer status,
        Boolean geraRecebivel,
        Boolean baixaAutomatica,
        Boolean permiteParcelamento,
        @Min(1) Integer maxParcelas,
        @Min(0) Integer prazoRepasseDias,
        @DecimalMin("0.00") BigDecimal taxaPercentualPadrao,
        Boolean aceitaTroco,
        @Size(max = 30) String modalidadePadrao) {

    public FormaPagamentoRequestDTO(String nome, String descricao, Integer tipoPagamento, Integer status) {
        this(nome, descricao, tipoPagamento, status, null, null, null, null, null, null, null, null);
    }
}
