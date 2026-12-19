package DTO;

import java.util.List;

public record ForecastDetalheResponseDTO(
        ForecastResumoDTO planejamento,
        ForecastVersaoResumoDTO versaoSelecionada,
        List<ForecastVersaoResumoDTO> versoes,
        List<ForecastPremissaDetalheDTO> premissas,
        ForecastProjecaoCalculadaDTO projecao,
        boolean podeEditar,
        boolean podePublicar,
        boolean podeExportar) {
}
