package DTO;

import java.math.BigDecimal;

public record OrcamentoDimensaoResumoDTO(
        Long referenciaId,
        String codigo,
        String nome,
        String tipoInterpretacao,
        BigDecimal valorOrcado,
        BigDecimal valorRealizado,
        BigDecimal valorComprometidoTotal,
        BigDecimal valorProjetado,
        BigDecimal desvioAbsoluto,
        BigDecimal desvioPercentual,
        BigDecimal saldoOrcamentario,
        BigDecimal percentualExecucao,
        String classificacaoDesvio) {
}
