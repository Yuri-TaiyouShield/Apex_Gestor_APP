package DTO;

import java.util.List;

public record ForecastOpcoesResponseDTO(
        int anoExercicioPadrao,
        String competenciaAtual,
        List<OrcamentoFilialOpcaoDTO> filiais,
        List<PlanoContasResponseDTO> planoContas,
        List<CentroCustoResponseDTO> centrosCusto,
        List<OrcamentoResumoDTO> orcamentosAprovados,
        List<MetodoForecastOpcaoDTO> metodos,
        List<TipoCenarioForecastOpcaoDTO> cenarios,
        ParametroInteligenciaAdministrativaDTO benchmarksLote4,
        int competenciasHistoricasComMovimento,
        boolean podeGerenciar,
        boolean podeExportar) {
}
