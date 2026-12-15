package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.util.List;

public record ForecastComparativoExercicioResponseDTO(
        Long forecastId,
        Long versaoId,
        int anoExercicio,
        String mesCorte,
        Long orcamentoReferenciaId,
        Long versaoOrcamentoId,
        String orcamentoCodigo,
        String orcamentoStatus,
        List<ForecastComparativoExercicioLinhaDTO> linhasDre,
        List<ForecastComparativoExercicioSerieDTO> serieMensal,
        ForecastRiscoExercicioDTO riscoExercicio,
        StatusConfiabilidadeIndicador statusConfiabilidade,
        List<String> limitacoes) {
}
