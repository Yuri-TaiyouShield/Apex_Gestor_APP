package DTO;

import Model.MetodoForecast;
import Model.StatusConfiabilidadeIndicador;
import Model.StatusVersaoForecast;
import Model.TipoCenarioForecast;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ForecastVersaoResumoDTO(
        Long idForecastVersao,
        Long forecastPlanejamentoId,
        Integer numeroVersao,
        Long versaoOrigemId,
        Long orcamentoVersaoRefId,
        String rotuloVersao,
        TipoCenarioForecast cenario,
        StatusVersaoForecast status,
        MetodoForecast metodoPrincipal,
        Integer mesesHistoricoAnalisados,
        Integer horizonteMeses,
        String competenciaInicio,
        String competenciaFim,
        String dataBaseCorte,
        boolean permitirRebaixamentoMetodo,
        StatusConfiabilidadeIndicador confiabilidadeGeral,
        List<String> limitacoes,
        ForecastPremissasCenarioInputDTO premissasCenario,
        String observacoes,
        BigDecimal receitaBrutaProjetada,
        BigDecimal deducoesProjetadas,
        BigDecimal receitaLiquidaProjetada,
        BigDecimal cmvProjetado,
        BigDecimal despesasProjetadas,
        BigDecimal resultadoOperacionalProjetado,
        BigDecimal lucroLiquidoProjetado,
        BigDecimal margemLiquidaProjetadaPct,
        BigDecimal geracaoCaixaAcumulada,
        BigDecimal saldoCaixaFinalProjetado,
        BigDecimal ncgFinalProjetada,
        String usuarioGeradorLogin,
        LocalDateTime geradoEm,
        String publicadoPorLogin,
        LocalDateTime publicadoEm,
        String snapshotHashSha256,
        Long version) {
}
