package DTO;

public record ForecastAlertaRiscoDTO(
        String codigo,
        String severidade,
        String categoria,
        String titulo,
        String descricao,
        String competenciaReferencia,
        String acaoSugerida) {
}
