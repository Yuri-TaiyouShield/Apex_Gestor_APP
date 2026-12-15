package DTO;

import java.math.BigDecimal;
import java.util.List;

public record NfeXmlItemPreviewDTO(
        int numeroItem,
        String codigoFornecedor,
        String descricaoXml,
        String eanXml,
        boolean eanValido,
        String eanTributavel,
        String ncm,
        String cfop,
        String unidadeComercial,
        BigDecimal quantidadeComercial,
        BigDecimal valorUnitarioComercial,
        String unidadeTributavel,
        BigDecimal quantidadeTributavel,
        BigDecimal valorProdutosItem,
        BigDecimal valorDescontoItem,
        BigDecimal valorFreteItem,
        BigDecimal valorSeguroItem,
        BigDecimal valorOutrosItem,
        BigDecimal valorIpiItem,
        BigDecimal valorIcmsStItem,
        BigDecimal custoAquisicaoTotal,
        String nivelReconhecimento,
        String statusConferencia,
        String mensagemReconhecimento,
        Long produtoSugeridoId,
        String produtoSugeridoCodigoInterno,
        String produtoSugeridoDescricao,
        String produtoSugeridoUnidadeEstoque,
        BigDecimal fatorConversaoSugerido,
        BigDecimal quantidadeEstoqueCalculada,
        BigDecimal custoUnitarioEfetivoCalculado,
        BigDecimal precoVendaSugerido,
        List<Long> candidatosAmbiguosIds) {
}
