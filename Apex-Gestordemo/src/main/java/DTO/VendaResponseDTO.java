package DTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record VendaResponseDTO(
        Long idVenda,
        Long clienteId,
        String clienteNome,
        Long usuarioId,
        String usuarioNome,
        String numeroVenda,
        String status,
        BigDecimal valorTotal,
        BigDecimal desconto,
        String observacao,
        Long empresaId,
        Long filialId,
        Long caixaSessaoId,
        Long condicaoPagamentoId,
        Long formaPagamentoRealId,
        BigDecimal valorRecebido,
        BigDecimal troco,
        BigDecimal diferenca,
        LocalDateTime dataVenda,
        LocalDateTime enviadoCaixaEm,
        LocalDateTime recebidoCaixaEm,
        LocalDateTime finalizadoEm,
        String motivoRecusa,
        List<ItemDTO> itens,
        List<PagamentoDTO> pagamentos,
        BigDecimal valorBruto,
        String descontoTipo,
        BigDecimal descontoPercentual,
        String motivoDesconto,
        String observacaoEntrega,
        String observacaoFinanceira,
        BigDecimal valorPagoParcial,
        BigDecimal valorSaldoPendente,
        BigDecimal valorFrete,
        String tipoEntrega,
        Long enderecoEntregaId) {

    public VendaResponseDTO(
            Long idVenda,
            Long clienteId,
            String clienteNome,
            Long usuarioId,
            String usuarioNome,
            String numeroVenda,
            String status,
            BigDecimal valorTotal,
            BigDecimal desconto,
            String observacao,
            Long empresaId,
            Long filialId,
            Long caixaSessaoId,
            Long condicaoPagamentoId,
            Long formaPagamentoRealId,
            BigDecimal valorRecebido,
            BigDecimal troco,
            BigDecimal diferenca,
            LocalDateTime dataVenda,
            LocalDateTime enviadoCaixaEm,
            LocalDateTime recebidoCaixaEm,
            LocalDateTime finalizadoEm,
            String motivoRecusa,
            List<ItemDTO> itens,
            List<PagamentoDTO> pagamentos) {
        this(idVenda, clienteId, clienteNome, usuarioId, usuarioNome, numeroVenda, status,
                valorTotal, desconto, observacao, empresaId, filialId, caixaSessaoId,
                condicaoPagamentoId, formaPagamentoRealId, valorRecebido, troco, diferenca,
                dataVenda, enviadoCaixaEm, recebidoCaixaEm, finalizadoEm, motivoRecusa,
                itens, pagamentos, valorTotal, "VALOR", BigDecimal.ZERO, null, null, null, null, null,
                BigDecimal.ZERO, null, null);
    }

    public VendaResponseDTO(
            Long idVenda,
            Long clienteId,
            String clienteNome,
            Long usuarioId,
            String usuarioNome,
            String numeroVenda,
            String status,
            BigDecimal valorTotal,
            BigDecimal desconto,
            String observacao,
            Long empresaId,
            Long filialId,
            Long caixaSessaoId,
            Long condicaoPagamentoId,
            Long formaPagamentoRealId,
            BigDecimal valorRecebido,
            BigDecimal troco,
            BigDecimal diferenca,
            LocalDateTime dataVenda,
            LocalDateTime enviadoCaixaEm,
            LocalDateTime recebidoCaixaEm,
            LocalDateTime finalizadoEm,
            String motivoRecusa,
            List<ItemDTO> itens,
            List<PagamentoDTO> pagamentos,
            BigDecimal valorBruto,
            String descontoTipo,
            BigDecimal descontoPercentual,
            String motivoDesconto,
            String observacaoEntrega,
            String observacaoFinanceira,
            BigDecimal valorPagoParcial,
            BigDecimal valorSaldoPendente) {
        this(idVenda, clienteId, clienteNome, usuarioId, usuarioNome, numeroVenda, status,
                valorTotal, desconto, observacao, empresaId, filialId, caixaSessaoId,
                condicaoPagamentoId, formaPagamentoRealId, valorRecebido, troco, diferenca,
                dataVenda, enviadoCaixaEm, recebidoCaixaEm, finalizadoEm, motivoRecusa,
                itens, pagamentos, valorBruto, descontoTipo, descontoPercentual, motivoDesconto,
                observacaoEntrega, observacaoFinanceira, valorPagoParcial, valorSaldoPendente,
                BigDecimal.ZERO, null, null);
    }

    public record ItemDTO(
            Long produtoId,
            String descricao,
            BigDecimal quantidade,
            BigDecimal precoUnitario,
            BigDecimal precoTotal,
            BigDecimal valorBruto,
            String descontoTipo,
            BigDecimal descontoPercentual,
            BigDecimal descontoValor,
            String unidadeVenda,
            BigDecimal fatorConversaoVenda,
            BigDecimal quantidadeEstoqueBaixada,
            String modalidadeEntrega,
            BigDecimal qtdRetiradaImediata,
            BigDecimal qtdRetiradaExpedicao,
            BigDecimal qtdEntregaDomicilio) {

        public ItemDTO(Long produtoId, String descricao, BigDecimal quantidade, BigDecimal precoUnitario,
                BigDecimal precoTotal) {
            this(produtoId, descricao, quantidade, precoUnitario, precoTotal, precoTotal, "VALOR", BigDecimal.ZERO,
                    BigDecimal.ZERO, null, BigDecimal.ONE, quantidade, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        public ItemDTO(
                Long produtoId,
                String descricao,
                BigDecimal quantidade,
                BigDecimal precoUnitario,
                BigDecimal precoTotal,
                BigDecimal valorBruto,
                String descontoTipo,
                BigDecimal descontoPercentual,
                BigDecimal descontoValor) {
            this(produtoId, descricao, quantidade, precoUnitario, precoTotal, valorBruto, descontoTipo,
                    descontoPercentual, descontoValor, null, BigDecimal.ONE, quantidade, null,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        public ItemDTO(
                Long produtoId,
                String descricao,
                BigDecimal quantidade,
                BigDecimal precoUnitario,
                BigDecimal precoTotal,
                BigDecimal valorBruto,
                String descontoTipo,
                BigDecimal descontoPercentual,
                BigDecimal descontoValor,
                String unidadeVenda,
                BigDecimal fatorConversaoVenda,
                BigDecimal quantidadeEstoqueBaixada) {
            this(produtoId, descricao, quantidade, precoUnitario, precoTotal, valorBruto, descontoTipo,
                    descontoPercentual, descontoValor, unidadeVenda, fatorConversaoVenda, quantidadeEstoqueBaixada,
                    null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
    }

    public record PagamentoDTO(
            Long idVendaPagamento,
            Long formaPagamentoId,
            String nome,
            BigDecimal valorPago,
            Integer numeroParcelas,
            Long creditoId,
            String statusPagamento,
            BigDecimal taxaPercentual,
            BigDecimal valorTaxa,
            BigDecimal valorLiquido,
            String bandeira,
            String codigoAutorizacao,
            String nsu,
            LocalDate dataVencimento) {

        public PagamentoDTO(Long formaPagamentoId, String nome, BigDecimal valorPago, Integer numeroParcelas,
                Long creditoId) {
            this(null, formaPagamentoId, nome, valorPago, numeroParcelas, creditoId, "RECEBIDO",
                    BigDecimal.ZERO, BigDecimal.ZERO, valorPago, null, null, null, null);
        }
    }
}
