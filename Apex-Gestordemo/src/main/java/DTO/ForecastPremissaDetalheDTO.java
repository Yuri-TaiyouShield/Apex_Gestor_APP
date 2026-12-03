package DTO;

import Model.CategoriaPremissaForecast;
import Model.EscopoPremissaForecast;
import Model.MetodoForecast;
import Model.ModoCrescimentoForecast;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ForecastPremissaDetalheDTO(
        Long idForecastPremissa,
        CategoriaPremissaForecast categoriaDriver,
        EscopoPremissaForecast escopo,
        String targetCodigo,
        Long filialAlocacaoId,
        Long planoContaId,
        String planoContaCodigo,
        String planoContaNome,
        Long centroCustoId,
        String centroCustoNome,
        String competenciaAnoMes,
        MetodoForecast metodoAssociado,
        Integer janelaMovel,
        ModoCrescimentoForecast modoCrescimento,
        Boolean estabilizarTendencia,
        BigDecimal valorPercentual,
        BigDecimal valorAbsoluto,
        BigDecimal fatorMultiplicador,
        String origem,
        String justificativa,
        Integer ordemAplicacao,
        boolean ativo,
        String criadoPorLogin,
        LocalDateTime criadoEm,
        String atualizadoPorLogin,
        LocalDateTime atualizadoEm) {
}
