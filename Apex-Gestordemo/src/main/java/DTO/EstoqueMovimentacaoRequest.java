package DTO;

import Model.TipoMovimentacaoEstoque;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class EstoqueMovimentacaoRequest {

    @NotNull
    private Long produtoId;

    @NotNull
    private TipoMovimentacaoEstoque tipo;

    @DecimalMin(value = "0.0000")
    private BigDecimal quantidade;

    @DecimalMin(value = "0.0000")
    private BigDecimal saldoContado;

    private String unidadeMovimentacao;
    private BigDecimal fatorConversao;
    private String referenciaTipo;
    private Long referenciaId;
    private String motivo;
    private Long empresaId;
    private Long filialId;
    private Long usuarioId;
    private Long filialDestinoId;
    private Long produtoDestinoId;
}
