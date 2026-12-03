package DTO;

import Model.MetodoForecast;
import Model.StatusConfiabilidadeIndicador;
import Model.TipoCenarioForecast;
import java.math.BigDecimal;
import java.util.List;

public record ForecastProjecaoCalculadaDTO(
        Integer anoReferencia,
        String competenciaInicio,
        String competenciaFim,
        String dataBaseCorte,
        int horizonteMeses,
        int mesesHistoricoSolicitados,
        int mesesHistoricoEfetivos,
        TipoCenarioForecast tipoCenario,
        MetodoForecast metodoPrincipal,
        StatusConfiabilidadeIndicador confiabilidadeGeral,
        StatusConfiabilidadeIndicador statusConfiabilidadeCaixa,
        StatusConfiabilidadeIndicador statusConfiabilidadeNcg,
        List<String> limitacoes,
        List<ForecastAlertaRiscoDTO> alertasRisco,
        BigDecimal receitaBrutaProjetada,
        BigDecimal deducoesProjetadas,
        BigDecimal receitaLiquidaProjetada,
        BigDecimal cmvProjetado,
        BigDecimal despesasProjetadas,
        BigDecimal resultadoOperacionalProjetado,
        BigDecimal lucroLiquidoProjetado,
        BigDecimal margemLiquidaProjetadaPct,
        BigDecimal geracaoCaixaAcumulada,
        BigDecimal saldoCaixaInicialBase,
        BigDecimal saldoCaixaFinalProjetado,
        BigDecimal ncgInicialBase,
        BigDecimal ncgFinalProjetada,
        BigDecimal variacaoNcgHorizonte,
        List<ForecastDreLinhaDTO> dreProjetada17Linhas,
        List<ForecastDimensaoProjetadaDTO> porCategoria,
        List<ForecastDimensaoProjetadaDTO> porCentroCusto,
        List<ForecastDimensaoProjetadaDTO> porFilial,
        List<FluxoCaixaCenarioProjecaoDTO> fluxoCaixaCurtoPrazo,
        List<ForecastFluxoCaixaMensalDTO> fluxoCaixaMensal,
        List<ForecastNcgMensalDTO> ncgMensal) {
}
