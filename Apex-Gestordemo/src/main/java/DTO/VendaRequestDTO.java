package DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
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
        String observacaoFinanceira,
        @DecimalMin(value = "0.00") BigDecimal valorFrete,
        @Size(max = 30) String tipoEntrega,
        Long enderecoEntregaId,
        Boolean reservarEstoque,
        LocalDate dataEntregaPrevista,
        Long janelaEntregaId) {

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
                empresaId, filialId, itens, pagamentos, "VALOR", null, null, null, null,
                null, null, null, null, null, null);
    }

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
            List<PagamentoDTO> pagamentos,
            String descontoTipo,
            BigDecimal descontoPercentual,
            String motivoDesconto,
            String observacaoEntrega,
            String observacaoFinanceira) {
        this(clienteId, usuarioId, desconto, observacao, caixaSessaoId, condicaoPagamentoId,
                empresaId, filialId, itens, pagamentos, descontoTipo, descontoPercentual,
                motivoDesconto, observacaoEntrega, observacaoFinanceira, null, null, null, null, null, null);
    }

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
            List<PagamentoDTO> pagamentos,
            String descontoTipo,
            BigDecimal descontoPercentual,
            String motivoDesconto,
            String observacaoEntrega,
            String observacaoFinanceira,
            BigDecimal valorFrete,
            String tipoEntrega,
            Long enderecoEntregaId,
            Boolean reservarEstoque) {
        this(clienteId, usuarioId, desconto, observacao, caixaSessaoId, condicaoPagamentoId,
                empresaId, filialId, itens, pagamentos, descontoTipo, descontoPercentual,
                motivoDesconto, observacaoEntrega, observacaoFinanceira,
                valorFrete, tipoEntrega, enderecoEntregaId, reservarEstoque, null, null);
    }

    public record ItemDTO(
            @NotNull Long produtoId,
            @NotNull @DecimalMin(value = "0.0001") BigDecimal quantidade,
            @Size(max = 20) String descontoTipo,
            @DecimalMin(value = "0.00") BigDecimal descontoValor,
            @DecimalMin(value = "0.00") BigDecimal descontoPercentual,
            @Size(max = 10) String unidadeVenda,
            @Size(max = 30) String modalidadeEntrega,
            @DecimalMin(value = "0.0000") BigDecimal qtdRetiradaImediata,
            @DecimalMin(value = "0.0000") BigDecimal qtdRetiradaExpedicao,
            @DecimalMin(value = "0.0000") BigDecimal qtdEntregaDomicilio) {

        public ItemDTO(Long produtoId, BigDecimal quantidade) {
            this(produtoId, quantidade, null, null, null, null, null, null, null, null);
        }

        public ItemDTO(
                Long produtoId,
                BigDecimal quantidade,
                String descontoTipo,
                BigDecimal descontoValor,
                BigDecimal descontoPercentual) {
            this(produtoId, quantidade, descontoTipo, descontoValor, descontoPercentual,
                    null, null, null, null, null);
        }

        public ItemDTO(
                Long produtoId,
                BigDecimal quantidade,
                String descontoTipo,
                BigDecimal descontoValor,
                BigDecimal descontoPercentual,
                String unidadeVenda) {
            this(produtoId, quantidade, descontoTipo, descontoValor, descontoPercentual,
                    unidadeVenda, null, null, null, null);
        }
    }

    public record PagamentoDTO(
            @NotNull Long formaPagamentoId,
            @DecimalMin(value = "0.01") BigDecimal valorPago,
            Integer numeroParcelas) {
    }
}
