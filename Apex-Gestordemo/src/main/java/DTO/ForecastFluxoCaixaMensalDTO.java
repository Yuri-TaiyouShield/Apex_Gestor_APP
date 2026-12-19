package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;

public record ForecastFluxoCaixaMensalDTO(
        String competenciaAnoMes,
        String rotulo,
        BigDecimal receitaCompetenciaRef,
        BigDecimal recebimentosPrevistosTitulos,
        BigDecimal recebimentosProjetadosNovasVendas,
        BigDecimal recebimentosProjetadosTotal,
        BigDecimal pagamentosPrevistosTitulos,
        BigDecimal pagamentosProjetadosNovosCustos,
        BigDecimal pagamentosProjetadosTotal,
        BigDecimal geracaoLiquidaCaixaProjetada,
        BigDecimal saldoCaixaProjetadoInicial,
        BigDecimal saldoCaixaProjetadoFinal,
        StatusConfiabilidadeIndicador confiabilidade,
        String observacaoCalculo) {
}
