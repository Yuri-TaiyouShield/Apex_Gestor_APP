package DTO;

import Model.StatusVersaoOrcamento;
import Model.TipoPeriodicidadeOrcamento;
import java.time.LocalDate;
import java.util.List;

public record OrcamentoComparativoResponseDTO(
        Long orcamentoId,
        Long versaoId,
        Integer numeroVersao,
        String rotuloVersao,
        StatusVersaoOrcamento statusVersao,
        String codigoOrcamento,
        String nomeOrcamento,
        TipoPeriodicidadeOrcamento periodicidade,
        LocalDate dataInicio,
        LocalDate dataFim,
        Long empresaId,
        Long filialFiltroId,
        boolean consolidadoEmpresa,
        Long centroCustoFiltroId,
        OrcamentoIndicadoresExecucaoDTO indicadores,
        List<OrcamentoComparativoLinhaDTO> linhasHierarquicas,
        List<OrcamentoDimensaoResumoDTO> porGrupoDre,
        List<OrcamentoDimensaoResumoDTO> porCentroCusto,
        List<OrcamentoDimensaoResumoDTO> porFilial,
        List<OrcamentoSerieMensalDTO> serieMensal,
        List<String> alertasClassificacao) {
}
