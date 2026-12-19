package DTO;

import java.math.BigDecimal;
import java.time.LocalDate;

public record VendaPagamentoResponseDTO(
        Long idVendaPagamento,
        Long vendaId,
        Long formaPagamentoId,
        String formaPagamentoNome,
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

    public VendaPagamentoResponseDTO(Long vendaId, Long formaPagamentoId, String formaPagamentoNome,
            BigDecimal valorPago, Integer numeroParcelas, Long creditoId) {
        this(null, vendaId, formaPagamentoId, formaPagamentoNome, valorPago, numeroParcelas, creditoId,
                "RECEBIDO", BigDecimal.ZERO, BigDecimal.ZERO, valorPago, null, null, null, null);
    }
}
