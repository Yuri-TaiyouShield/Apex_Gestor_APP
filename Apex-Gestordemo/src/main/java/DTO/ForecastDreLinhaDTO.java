package DTO;

import Model.MetodoForecast;
import Model.StatusConfiabilidadeIndicador;
import java.math.BigDecimal;
import java.util.List;

public record ForecastDreLinhaDTO(
        int numeroLinha,
        String codigoLinha,
        String titulo,
        String tipoLinha,
        String sinalDemonstracao,
        MetodoForecast metodoSolicitado,
        MetodoForecast metodoAplicado,
        StatusConfiabilidadeIndicador confiabilidade,
        int baseHistoricaMeses,
        BigDecimal totalRealista,
        BigDecimal totalOtimista,
        BigDecimal totalPessimista,
        BigDecimal totalPersonalizado,
        BigDecimal totalOrcadoRef,
        BigDecimal analiseVerticalPct,
        String explicacaoCalculo,
        List<ForecastCelulaMensalDTO> meses,
        List<ForecastContaProjetadaDTO> contas) {
}
