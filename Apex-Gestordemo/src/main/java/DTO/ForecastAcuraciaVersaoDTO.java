package DTO;

import Model.StatusConfiabilidadeIndicador;
import Model.StatusVersaoForecast;
import java.math.BigDecimal;

public record ForecastAcuraciaVersaoDTO(
        Long versaoId,
        Integer numeroVersao,
        String rotuloVersao,
        StatusVersaoForecast status,
        String dataBaseCorte,
        int competenciasAvaliadas,
        BigDecimal receitaMae,
        BigDecimal receitaMapePct,
        BigDecimal lucroMae,
        BigDecimal lucroViesMedio,
        StatusConfiabilidadeIndicador statusConfiabilidade) {
}
