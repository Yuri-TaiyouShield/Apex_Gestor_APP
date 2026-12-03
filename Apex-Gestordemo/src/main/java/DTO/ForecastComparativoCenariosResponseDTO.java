package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.util.List;

public record ForecastComparativoCenariosResponseDTO(
        Long forecastId,
        Long versaoId,
        String competenciaInicio,
        String competenciaFim,
        List<ForecastCenarioComparativoSerieDTO> serieMensal,
        List<ForecastCenarioResumoDTO> resumoPorCenario,
        StatusConfiabilidadeIndicador statusConfiabilidade,
        List<String> limitacoes) {
}
