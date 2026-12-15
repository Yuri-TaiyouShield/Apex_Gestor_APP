package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;

public record ForecastNcgMensalDTO(
        String competenciaAnoMes,
        String rotulo,
        BigDecimal pmrProjetado,
        BigDecimal pmeProjetado,
        BigDecimal pmpProjetado,
        BigDecimal cicloFinanceiroProjetado,
        BigDecimal contasReceberProjetado,
        BigDecimal estoquesProjetado,
        BigDecimal fornecedoresProjetado,
        BigDecimal ncgProjetada,
        BigDecimal variacaoNcg,
        BigDecimal cglProjetado,
        BigDecimal saldoTesourariaProjetado,
        String riscoCapitalGiro,
        StatusConfiabilidadeIndicador confiabilidade,
        String observacaoCalculo) {
}
