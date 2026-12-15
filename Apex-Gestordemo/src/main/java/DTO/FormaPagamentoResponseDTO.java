package DTO;

import java.math.BigDecimal;

public record FormaPagamentoResponseDTO(
        Long idFormaPagamento,
        String nome,
        String descricao,
        Integer tipoPagamento,
        Integer status,
        Long empresaId,
        Long filialId,
        boolean geraRecebivel,
        boolean baixaAutomatica,
        boolean permiteParcelamento,
        int maxParcelas,
        int prazoRepasseDias,
        BigDecimal taxaPercentualPadrao,
        boolean aceitaTroco,
        String modalidadePadrao) {

    public FormaPagamentoResponseDTO(Long idFormaPagamento, String nome, String descricao,
            Integer tipoPagamento, Integer status, Long empresaId, Long filialId) {
        this(idFormaPagamento, nome, descricao, tipoPagamento, status, empresaId, filialId,
                false, true, false, 1, 0, BigDecimal.ZERO, false, "DIRETO");
    }
}
