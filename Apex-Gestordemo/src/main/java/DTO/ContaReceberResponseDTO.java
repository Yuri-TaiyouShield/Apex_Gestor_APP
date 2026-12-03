package DTO;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContaReceberResponseDTO(
        Long idContaReceber,
        Long vendaId,
        String numeroVenda,
        Long clienteId,
        String clienteNome,
        Long formaPagamentoId,
        String formaPagamentoNome,
        Long condicaoPagamentoId,
        Long caixaSessaoId,
        BigDecimal valorBruto,
        BigDecimal desconto,
        BigDecimal valorLiquido,
        BigDecimal valorPago,
        BigDecimal saldo,
        LocalDate vencimento,
        String status,
        Long empresaId,
        Long filialId,
        String descricao,
        Integer numeroParcela,
        Integer totalParcelas,
        String grupoParcelamento,
        String modalidadeRecebivel,
        BigDecimal taxaPercentual,
        BigDecimal valorTaxa,
        LocalDate dataPrevistaRepasse,
        Long vendaPagamentoId) {

    public ContaReceberResponseDTO(Long idContaReceber, Long vendaId, String numeroVenda,
            Long clienteId, String clienteNome, Long formaPagamentoId, String formaPagamentoNome,
            Long condicaoPagamentoId, Long caixaSessaoId, BigDecimal valorBruto, BigDecimal desconto,
            BigDecimal valorLiquido, BigDecimal valorPago, BigDecimal saldo, LocalDate vencimento,
            String status, Long empresaId, Long filialId) {
        this(idContaReceber, vendaId, numeroVenda, clienteId, clienteNome, formaPagamentoId, formaPagamentoNome,
                condicaoPagamentoId, caixaSessaoId, valorBruto, desconto, valorLiquido, valorPago, saldo,
                vencimento, status, empresaId, filialId, null, 1, 1, null, "DIRETO",
                BigDecimal.ZERO, BigDecimal.ZERO, vencimento, null);
    }
}
