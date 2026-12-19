package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Projecao escalar de movimentacoes de caixa de venda no periodo para deduplicacao linear O(N).
 */
public record DreCaixaMovVendaProjecaoDTO(
        Long idCaixaMovimentacao,
        Long filialId,
        Long referenciaId,
        BigDecimal valor,
        LocalDateTime criadoEm) {

    public DreCaixaMovVendaProjecaoDTO {
        valor = valor == null ? BigDecimal.ZERO : valor;
    }
}
