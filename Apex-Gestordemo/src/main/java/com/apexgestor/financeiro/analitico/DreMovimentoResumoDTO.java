package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao agregada de valores e contagens por conta gerencial para consultas DRE.
 */
public record DreMovimentoResumoDTO(
        Long planoContaId,
        BigDecimal totalValor,
        long quantidade) {

    public DreMovimentoResumoDTO {
        totalValor = totalValor == null ? BigDecimal.ZERO : totalValor;
    }
}
