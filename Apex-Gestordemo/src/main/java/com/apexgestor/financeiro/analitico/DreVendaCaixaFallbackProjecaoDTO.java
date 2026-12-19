package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao escalar de vendas finalizadas no periodo para apuracao linear O(N) do fallback de caixa.
 */
public record DreVendaCaixaFallbackProjecaoDTO(
        Long idVenda,
        Long filialId,
        BigDecimal valorTotal) {

    public DreVendaCaixaFallbackProjecaoDTO {
        valorTotal = valorTotal == null ? BigDecimal.ZERO : valorTotal;
    }
}
