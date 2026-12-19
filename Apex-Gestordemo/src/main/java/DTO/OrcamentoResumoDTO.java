package DTO;

import Model.StatusVersaoOrcamento;
import Model.TipoPeriodicidadeOrcamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record OrcamentoResumoDTO(
        Long idOrcamento,
        Long empresaId,
        Long filialId,
        String filialNome,
        String codigo,
        String nome,
        String descricao,
        TipoPeriodicidadeOrcamento periodicidade,
        Integer anoReferencia,
        Integer mesInicio,
        Integer mesFim,
        LocalDate dataInicio,
        LocalDate dataFim,
        boolean escopoMultifilial,
        Long centroCustoPadraoId,
        String centroCustoPadraoNome,
        Long versaoVigenteId,
        Integer versaoVigenteNumero,
        StatusVersaoOrcamento statusVigente,
        Integer totalVersoes,
        BigDecimal totalReceitasOrcadas,
        BigDecimal totalDespesasOrcadas,
        BigDecimal resultadoLiquidoOrcado,
        boolean periodoEncerrado,
        boolean ativo,
        String criadoPor,
        LocalDateTime criadoEm,
        Long version) {
}
