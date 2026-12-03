package DTO;

import Model.TipoCenarioForecast;

public record TipoCenarioForecastOpcaoDTO(
        TipoCenarioForecast codigo,
        String nome,
        String descricao) {
}
