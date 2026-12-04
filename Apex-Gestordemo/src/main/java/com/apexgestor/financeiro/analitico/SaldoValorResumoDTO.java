package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao escalar para agregacoes monetarias em consultas analiticas read-only.
 */
public record SaldoValorResumoDTO(BigDecimal total) {

    public SaldoValorResumoDTO {
        total = total == null ? BigDecimal.ZERO : total;
    }
}
