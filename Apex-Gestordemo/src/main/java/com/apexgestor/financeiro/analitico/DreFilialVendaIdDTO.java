package com.apexgestor.financeiro.analitico;

/**
 * Chave composta escalar (filialId, vendaId) para anti-join linear O(N) na apuracao SQL da DRE.
 */
public record DreFilialVendaIdDTO(
        Long filialId,
        Long vendaId) {
}
