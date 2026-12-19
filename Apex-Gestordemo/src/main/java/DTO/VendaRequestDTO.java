package DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record VendaRequestDTO(
        @NotNull Long clienteId,
        Long usuarioId,
        @DecimalMin(value = "0.00") BigDecimal desconto,
        String observacao,
        Long caixaSessaoId,
        Long condicaoPagamentoId,
        Long empresaId,
        Long filialId,
        @NotEmpty List<@Valid ItemDTO> itens,
        List<@Valid PagamentoDTO> pagamentos,
        @Size(max = 20) String descontoTipo,
        @DecimalMin(value = "0.00") BigDecimal descontoPercentual,
        @Size(max = 255) String motivoDesconto,
        String observacaoEntrega,
        String observacaoFinanceira) {

    public VendaRequestDTO(
            Long clienteId,
            Long usuarioId,
            BigDecimal desconto,
            String observacao,
            Long caixaSessaoId,
            Long condicaoPagamentoId,
            Long empresaId,
            Long filialId,
            List<ItemDTO> itens,
            List<PagamentoDTO> pagamentos) {
        this(clienteId, usuarioId, desconto, observacao, caixaSessaoId, condicaoPagamentoId,
                empresaId, filialId, itens, pagamentos, "VALOR", null, null, null, null);
    }

    public record ItemDTO(
            @NotNull Long produtoId,
            @NotNull @DecimalMin(value = "0.0001") BigDecimal quantidade,
            @Size(max = 20) String descontoTipo,
            @DecimalMin(value = "0.00") BigDecimal descontoValor,
            @DecimalMin(value = "0.00") BigDecimal descontoPercentual,
            @Size(max = 10) String unidadeVenda) {

        public ItemDTO(Long produtoId, BigDecimal quantidade) {
            this(produtoId, quantidade, null, null, null, null);
        }

        public ItemDTO(
                Long produtoId,
                BigDecimal quantidade,
                String descontoTipo,
                BigDecimal descontoValor,
                BigDecimal descontoPercentual) {
            this(produtoId, quantidade, descontoTipo, descontoValor, descontoPercentual, null);
        }
    }

    public record PagamentoDTO(
            @NotNull Long formaPagamentoId,
            @DecimalMin(value = "0.01") BigDecimal valorPago,
            Integer numeroParcelas) {
    }
}
