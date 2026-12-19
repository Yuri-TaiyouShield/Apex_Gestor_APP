package DTO;

import java.math.BigDecimal;

public record ForecastCenarioComparativoSerieDTO(
        String competencia,
        String rotulo,
        BigDecimal receitaRealista,
        BigDecimal receitaOtimista,
        BigDecimal receitaPessimista,
        BigDecimal receitaPersonalizado,
        BigDecimal lucroRealista,
        BigDecimal lucroOtimista,
        BigDecimal lucroPessimista,
        BigDecimal lucroPersonalizado,
        BigDecimal caixaFinalRealista,
        BigDecimal caixaFinalOtimista,
        BigDecimal caixaFinalPessimista,
        BigDecimal ncgRealista,
        BigDecimal ncgOtimista,
        BigDecimal ncgPessimista) {
}
