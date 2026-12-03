package DTO;

import java.math.BigDecimal;
import java.util.List;

public record ForecastRiscoExercicioDTO(
        BigDecimal margemBrutaOrcadaPct,
        BigDecimal margemBrutaProjetadaPct,
        BigDecimal desvioMargemBrutaPp,
        BigDecimal margemOperacionalOrcadaPct,
        BigDecimal margemOperacionalProjetadaPct,
        BigDecimal desvioMargemOperacionalPp,
        BigDecimal margemLiquidaOrcadaPct,
        BigDecimal margemLiquidaProjetadaPct,
        BigDecimal desvioMargemLiquidaPp,
        BigDecimal margemLiquidaMinimaParametroPct,
        boolean riscoEstouroDespesa,
        boolean riscoQuebraReceita,
        boolean riscoCompressaoMargem,
        String nivelRiscoExercicio,
        List<ForecastAlertaRiscoDTO> alertas) {
}
