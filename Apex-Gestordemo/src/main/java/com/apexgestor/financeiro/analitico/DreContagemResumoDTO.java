package com.apexgestor.financeiro.analitico;

/**
 * Projecao escalar de contagem para consultas analiticas read-only da DRE.
 */
public record DreContagemResumoDTO(Long total) {

    public DreContagemResumoDTO {
        total = total == null ? 0L : total;
    }
}
