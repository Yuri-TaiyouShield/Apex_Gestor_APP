package DTO;

import Model.TipoMovimentacaoEstoque;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EstoqueMovimentacaoResponseDTO(
        Long idMovimentacao,
        Long produtoId,
        String produtoDescricao,
        TipoMovimentacaoEstoque tipo,
        BigDecimal quantidade,
        BigDecimal saldoAnterior,
        BigDecimal saldoPosterior,
        String referenciaTipo,
        Long referenciaId,
        String motivo,
        Long usuarioId,
        Long empresaId,
        Long filialId,
        LocalDateTime criadoEm,
        String unidadeMovimentacao,
        BigDecimal fatorConversao,
        Long filialDestinoId,
        Long produtoDestinoId,
        Long movimentacaoRelacionadaId,
        boolean estornada,
        LocalDateTime estornadaEm,
        Long estornadaPorUsuarioId) {

    public EstoqueMovimentacaoResponseDTO(
            Long idMovimentacao,
            Long produtoId,
            String produtoDescricao,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            Long empresaId,
            Long filialId,
            LocalDateTime criadoEm,
            String unidadeMovimentacao,
            BigDecimal fatorConversao) {
        this(idMovimentacao, produtoId, produtoDescricao, tipo, quantidade, saldoAnterior, saldoPosterior,
                referenciaTipo, referenciaId, motivo, usuarioId, empresaId, filialId, criadoEm,
                unidadeMovimentacao, fatorConversao, null, null, null, false, null, null);
    }

    public EstoqueMovimentacaoResponseDTO(
            Long idMovimentacao,
            Long produtoId,
            String produtoDescricao,
            TipoMovimentacaoEstoque tipo,
            BigDecimal quantidade,
            BigDecimal saldoAnterior,
            BigDecimal saldoPosterior,
            String referenciaTipo,
            Long referenciaId,
            String motivo,
            Long usuarioId,
            Long empresaId,
            Long filialId,
            LocalDateTime criadoEm) {
        this(idMovimentacao, produtoId, produtoDescricao, tipo, quantidade, saldoAnterior, saldoPosterior,
                referenciaTipo, referenciaId, motivo, usuarioId, empresaId, filialId, criadoEm,
                null, BigDecimal.ONE, null, null, null, false, null, null);
    }
}
