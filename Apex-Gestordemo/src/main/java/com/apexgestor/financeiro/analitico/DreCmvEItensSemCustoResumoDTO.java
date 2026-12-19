package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao agregada unica de CMV e contagem de itens sem custo de vendas finalizadas.
 */
public record DreCmvEItensSemCustoResumoDTO(
        BigDecimal totalCmv,
        Long vendasComCmv,
        Long itensSemCusto) {

    public DreCmvEItensSemCustoResumoDTO {
        totalCmv = totalCmv == null ? BigDecimal.ZERO : totalCmv;
        vendasComCmv = vendasComCmv == null ? 0L : vendasComCmv;
        itensSemCusto = itensSemCusto == null ? 0L : itensSemCusto;
    }
}
