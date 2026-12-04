package DTO;

import java.math.BigDecimal;

public record ProdutoVendaResponseDTO(Long produtoId, Long vendaId, String produtoDescricao,
        BigDecimal quantidade, BigDecimal precoUnitario, BigDecimal precoTotal) {
}
