package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.util.List;

public record ForecastAcuraciaResponseDTO(
        Long forecastId,
        Long versaoAvaliadaId,
        String dataBaseCorte,
        List<String> competenciasAvaliadas,
        List<ForecastAcuraciaLinhaDTO> indicadoresPorLinha,
        List<ForecastAcuraciaVersaoDTO> comparativoVersoesAnteriores,
        StatusConfiabilidadeIndicador statusConfiabilidade,
        List<String> limitacoes) {
}
