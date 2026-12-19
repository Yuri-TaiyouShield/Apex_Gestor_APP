package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao agregada de despesas e contas a pagar por conta gerencial com indicadores de competencia estimada.
 */
public record DreDespesaCompetenciaResumoDTO(
        Long planoContaId,
        BigDecimal totalValor,
        Long quantidade,
        Long quantidadeCompetenciaEstimada,
        Long quantidadeCompetenciaPorVencimento) {

    public DreDespesaCompetenciaResumoDTO {
        totalValor = totalValor == null ? BigDecimal.ZERO : totalValor;
        quantidade = quantidade == null ? 0L : quantidade;
        quantidadeCompetenciaEstimada = quantidadeCompetenciaEstimada == null ? 0L : quantidadeCompetenciaEstimada;
        quantidadeCompetenciaPorVencimento = quantidadeCompetenciaPorVencimento == null ? 0L : quantidadeCompetenciaPorVencimento;
    }
}
