package DTO;

import java.math.BigDecimal;

public record OrcamentoSerieMensalDTO(
        String competenciaAnoMes,
        String rotuloMes,
        boolean competenciaEncerrada,
        BigDecimal receitaOrcada,
        BigDecimal receitaRealizada,
        BigDecimal despesaOrcada,
        BigDecimal despesaRealizada,
        BigDecimal despesaComprometida,
        BigDecimal lucroOrcado,
        BigDecimal lucroRealizado,
        BigDecimal lucroProjetado) {
}
