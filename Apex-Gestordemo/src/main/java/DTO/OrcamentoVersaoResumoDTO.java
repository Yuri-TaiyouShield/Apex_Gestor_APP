package DTO;

import Model.StatusVersaoOrcamento;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrcamentoVersaoResumoDTO(
        Long idOrcamentoVersao,
        Integer numeroVersao,
        Long versaoOrigemId,
        String rotuloVersao,
        StatusVersaoOrcamento status,
        boolean vigente,
        String justificativaRevisao,
        BigDecimal totalReceitasOrcadas,
        BigDecimal totalDeducoesOrcadas,
        BigDecimal totalCmvOrcado,
        BigDecimal totalDespesasOrcadas,
        BigDecimal totalInvestimentosOrcados,
        BigDecimal resultadoLiquidoOrcado,
        BigDecimal margemLiquidaOrcadaPct,
        String snapshotHash,
        Long submetidoPorUsuarioId,
        String submetidoPor,
        LocalDateTime submetidoEm,
        Long aprovadoPorUsuarioId,
        String aprovadoPor,
        LocalDateTime aprovadoEm,
        String criadoPor,
        LocalDateTime criadoEm,
        Long version) {
}
