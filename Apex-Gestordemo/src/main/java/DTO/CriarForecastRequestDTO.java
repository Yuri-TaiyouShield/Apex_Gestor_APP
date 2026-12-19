package DTO;

import Model.MetodoForecast;
import Model.TipoCenarioForecast;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CriarForecastRequestDTO(
        @NotBlank @Size(max = 40) String codigo,
        @NotBlank @Size(max = 140) String nome,
        @Size(max = 500) String descricao,
        @NotNull @Min(2000) @Max(2100) Integer anoReferencia,
        @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "Competencia deve estar no formato YYYY-MM.")
        @Size(min = 7, max = 7) String competenciaInicio,
        @NotNull @Min(1) @Max(24) Integer horizonteMeses,
        @NotNull TipoCenarioForecast tipoCenario,
        @NotNull MetodoForecast metodoPrincipal,
        @Min(3) @Max(36) Integer janelaHistoricaMeses,
        Boolean escopoMultifilial,
        Boolean permitirRebaixamentoMetodo,
        Long filialAlocacaoId,
        Long centroCustoPadraoId,
        Long orcamentoReferenciaId,
        Long versaoOrcamentoRefId,
        @Valid ForecastPremissasCenarioInputDTO premissasCenario,
        @Size(max = 1000) @Valid List<ForecastRegraLinhaInputDTO> regrasLinhas,
        @Size(max = 500) String observacoes,
        @Size(max = 128) String idempotencyKey) {
}
