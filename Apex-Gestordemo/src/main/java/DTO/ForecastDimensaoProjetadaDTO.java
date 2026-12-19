package DTO;

import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;

public record ForecastDimensaoProjetadaDTO(
        Long idReferencia,
        String codigo,
        String nome,
        String tipoGrupo,
        BigDecimal totalRealista,
        BigDecimal totalOtimista,
        BigDecimal totalPessimista,
        BigDecimal totalOrcadoRef,
        BigDecimal desvioVsOrcado,
        StatusConfiabilidadeIndicador confiabilidade) {
}
