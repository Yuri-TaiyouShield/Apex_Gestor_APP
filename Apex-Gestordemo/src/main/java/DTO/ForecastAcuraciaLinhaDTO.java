package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;
import java.util.List;

public record ForecastAcuraciaLinhaDTO(
        int numeroLinha,
        String codigoLinha,
        String titulo,
        int qtdCompetenciasAvaliadas,
        BigDecimal mae,
        BigDecimal mapePercentual,
        BigDecimal wmapePercentual,
        BigDecimal viesMedio,
        BigDecimal viesMedioPercentual,
        String classificacaoVies,
        StatusConfiabilidadeIndicador statusConfiabilidadeMape,
        List<ForecastAcuraciaCompetenciaDTO> serieMensal,
        List<String> limitacoes) {
}
