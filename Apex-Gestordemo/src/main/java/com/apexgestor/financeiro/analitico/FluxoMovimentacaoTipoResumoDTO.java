package com.apexgestor.financeiro.analitico;

import Model.TipoMovimentacaoFinanceira;
import java.math.BigDecimal;

/**
 * Projecao agregada por tipo de movimentacao financeira no ledger.
 */
public record FluxoMovimentacaoTipoResumoDTO(
        TipoMovimentacaoFinanceira tipoMovimentacao,
        BigDecimal totalLiquido,
        BigDecimal totalTaxa,
        long quantidade) {

    public FluxoMovimentacaoTipoResumoDTO {
        totalLiquido = totalLiquido == null ? BigDecimal.ZERO : totalLiquido;
        totalTaxa = totalTaxa == null ? BigDecimal.ZERO : totalTaxa;
    }
}
