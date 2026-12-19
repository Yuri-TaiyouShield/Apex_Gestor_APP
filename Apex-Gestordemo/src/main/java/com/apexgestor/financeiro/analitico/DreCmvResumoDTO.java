package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao agregada de CMV de vendas finalizadas para apuracao SQL da DRE.
 */
public record DreCmvResumoDTO(
        BigDecimal totalCmv,
        Long vendasComCmv) {

    public DreCmvResumoDTO {
        totalCmv = totalCmv == null ? BigDecimal.ZERO : totalCmv;
        vendasComCmv = vendasComCmv == null ? 0L : vendasComCmv;
    }
}
