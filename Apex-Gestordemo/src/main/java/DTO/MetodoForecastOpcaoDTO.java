package DTO;

import Model.MetodoForecast;

public record MetodoForecastOpcaoDTO(
        MetodoForecast codigo,
        String nome,
        String descricao,
        int minimoMesesHistorico,
        boolean requerOrcamentoAprovado) {
}
