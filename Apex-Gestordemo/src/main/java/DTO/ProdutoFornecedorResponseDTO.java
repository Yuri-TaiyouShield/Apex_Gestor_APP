package DTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProdutoFornecedorResponseDTO(
        Long idProdutoFornecedor,
        Long fornecedorId,
        String fornecedorNome,
        String fornecedorCnpj,
        String codigoFornecedor,
        Long produtoId,
        String produtoCodigoInterno,
        String produtoDescricao,
        String unidadeCompra,
        String unidadeEstoque,
        BigDecimal fatorConversao,
        BigDecimal ultimoCusto,
        LocalDateTime ultimaCompraEm,
        boolean ativo) {
}
