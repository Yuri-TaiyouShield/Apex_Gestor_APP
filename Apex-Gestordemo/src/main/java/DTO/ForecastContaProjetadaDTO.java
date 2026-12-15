package DTO;

import Model.MetodoForecast;
import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;
import java.util.List;

public record ForecastContaProjetadaDTO(
        Long planoContaId,
        String codigoConta,
        String nomeConta,
        int numeroLinhaDre,
        String codigoLinhaDre,
        MetodoForecast metodoSolicitado,
        MetodoForecast metodoAplicado,
        StatusConfiabilidadeIndicador confiabilidade,
        BigDecimal totalRealista,
        BigDecimal totalOtimista,
        BigDecimal totalPessimista,
        BigDecimal totalPersonalizado,
        BigDecimal totalOrcadoRef,
        List<ForecastCelulaMensalDTO> meses,
        List<String> limitacoes) {
}
