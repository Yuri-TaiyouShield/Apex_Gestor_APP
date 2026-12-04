package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record NfeXmlItemEfetivacaoDTO(
        int numeroItem,
        @NotBlank @Size(max = 60) String codigoFornecedor,
        @Size(max = 160) String descricaoXml,
        @Size(max = 20) String eanXml,
        @Size(max = 12) String ncm,
        @Size(max = 12) String cfop,
        @Size(max = 20) String unidadeComercial,
        @NotNull @DecimalMin("0.0001") BigDecimal quantidadeComercial,
        @NotNull @DecimalMin("0.0000") BigDecimal valorUnitarioComercial,
        @Size(max = 20) String unidadeTributavel,
        BigDecimal quantidadeTributavel,
        @NotNull @DecimalMin("0.00") BigDecimal valorProdutosItem,
        @DecimalMin("0.00") BigDecimal valorDescontoItem,
        @DecimalMin("0.00") BigDecimal valorFreteItem,
        @DecimalMin("0.00") BigDecimal valorSeguroItem,
        @DecimalMin("0.00") BigDecimal valorOutrosItem,
        @DecimalMin("0.00") BigDecimal valorIpiItem,
        @DecimalMin("0.00") BigDecimal valorIcmsStItem,
        @NotBlank String acao,
        Long produtoId,
        @NotNull @DecimalMin("0.0001") BigDecimal fatorConversao,
        @Size(max = 20) String unidadeEstoque,
        @Size(max = 160) String descricaoComercial,
        Long categoriaId,
        @DecimalMin("0.01") BigDecimal precoVenda,
        @Size(max = 45) String marca,
        @DecimalMin("0.0000") BigDecimal estoqueMinimo,
        String nivelReconhecimento,
        Boolean confirmarAtualizacaoDePara) {
}
