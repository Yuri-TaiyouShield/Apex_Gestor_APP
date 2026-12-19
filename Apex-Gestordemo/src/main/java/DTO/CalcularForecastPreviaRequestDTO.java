package DTO;

import Model.MetodoForecast;
import Model.TipoCenarioForecast;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CalcularForecastPreviaRequestDTO(
        @NotNull @Min(2000) @Max(2100) Integer anoReferencia,
        @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "Competencia deve estar no formato YYYY-MM.")
        @Size(min = 7, max = 7) String competenciaInicio,
        @NotNull @Min(1) @Max(24) Integer horizonteMeses,
        TipoCenarioForecast tipoCenario,
        MetodoForecast metodoPrincipal,
        @Min(3) @Max(36) Integer janelaHistoricaMeses,
        Boolean consolidarFiliais,
        Boolean permitirRebaixamentoMetodo,
        Long filialFiltroId,
        Long centroCustoFiltroId,
        Long orcamentoReferenciaId,
        Long versaoOrcamentoRefId,
        @Valid ForecastPremissasCenarioInputDTO premissasCenario,
        @Size(max = 1000) @Valid List<ForecastRegraLinhaInputDTO> regrasLinhas) {
}
