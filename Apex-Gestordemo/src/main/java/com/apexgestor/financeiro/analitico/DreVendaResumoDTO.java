package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao agregada de vendas finalizadas por conta gerencial para apuracao SQL da DRE.
 */
public record DreVendaResumoDTO(
        Long planoContaId,
        BigDecimal totalValorLiquido,
        BigDecimal totalDesconto,
        Long quantidade,
        Long quantidadeComDesconto,
        Long quantidadeCompetenciaEstimada) {

    public DreVendaResumoDTO {
        totalValorLiquido = totalValorLiquido == null ? BigDecimal.ZERO : totalValorLiquido;
        totalDesconto = totalDesconto == null ? BigDecimal.ZERO : totalDesconto;
        quantidade = quantidade == null ? 0L : quantidade;
        quantidadeComDesconto = quantidadeComDesconto == null ? 0L : quantidadeComDesconto;
        quantidadeCompetenciaEstimada = quantidadeCompetenciaEstimada == null ? 0L : quantidadeCompetenciaEstimada;
    }
}
