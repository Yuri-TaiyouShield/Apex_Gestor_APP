package DTO;

import java.util.List;

public record OrcamentoDashboardResponseDTO(
        OrcamentoResumoDTO orcamentoDestaque,
        OrcamentoIndicadoresExecucaoDTO indicadores,
        List<OrcamentoSerieMensalDTO> evolucaoMensal,
        List<OrcamentoDimensaoResumoDTO> porGrupoDre,
        List<OrcamentoDimensaoResumoDTO> porCentroCusto,
        List<OrcamentoDimensaoResumoDTO> porFilial,
        List<OrcamentoComparativoLinhaDTO> topDesviosFavoraveis,
        List<OrcamentoComparativoLinhaDTO> topDesviosDesfavoraveis,
        List<OrcamentoResumoDTO> orcamentosDisponiveis,
        boolean semOrcamentoNoFiltro,
        String mensagemStatus,
        List<String> alertas) {
}
