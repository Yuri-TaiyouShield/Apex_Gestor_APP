package DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ProdutoRequestDTO(
        @NotBlank String descricao,
        @DecimalMin(value = "0.00") BigDecimal custo,
        String codigoBarras,
        String codigoInterno,
        String codigoOriginal,
        String marca,
        String grupo,
        String subgrupo,
        String unidadeMedida,
        String embalagem,
        LocalDateTime dataAquisicao,
        @DecimalMin(value = "0.0000") BigDecimal quantidadeEstoque,
        @DecimalMin(value = "0.0000") BigDecimal estoqueMinimo,
        @NotNull @DecimalMin(value = "0.01") BigDecimal valorVenda,
        @DecimalMin(value = "0.00") BigDecimal margem,
        String localizacao,
        String situacaoFiscal,
        String ncm,
        String cfop,
        @DecimalMin(value = "0.00") BigDecimal icms,
        @DecimalMin(value = "0.00") BigDecimal ipi,
        @DecimalMin(value = "0.00") BigDecimal pis,
        @DecimalMin(value = "0.00") BigDecimal cofins,
        String observacoes,
        Integer status,
        RefDTO fornecedor,
        RefDTO categoria,
        Long empresaId,
        Long filialId,
        String unidadeCompra,
        String unidadeVenda,
        @DecimalMin(value = "0.000001") BigDecimal fatorConversaoCompra,
        Boolean permiteVendaFracionada,
        Integer casasDecimaisQuantidade,
        @DecimalMin(value = "0.0000") BigDecimal pesoBrutoKg,
        @DecimalMin(value = "0.0000") BigDecimal pesoLiquidoKg,
        @DecimalMin(value = "0.000000") BigDecimal volumeM3,
        @DecimalMin(value = "0.00") BigDecimal alturaCm,
        @DecimalMin(value = "0.00") BigDecimal larguraCm,
        @DecimalMin(value = "0.00") BigDecimal comprimentoCm,
        Boolean fragil,
        Boolean exigeExpedicao,
        Boolean disponivelAreaVenda,
        Boolean controlaLote,
        Boolean controlaSerie,
        Boolean exigeValidade,
        @Size(max = 255) String cuidadosEspeciais) {

    public ProdutoRequestDTO(
            String descricao,
            BigDecimal custo,
            String codigoBarras,
            String codigoInterno,
            String codigoOriginal,
            String marca,
            String grupo,
            String subgrupo,
            String unidadeMedida,
            String embalagem,
            LocalDateTime dataAquisicao,
            BigDecimal quantidadeEstoque,
            BigDecimal estoqueMinimo,
            BigDecimal valorVenda,
            BigDecimal margem,
            String localizacao,
            String situacaoFiscal,
            String ncm,
            String cfop,
            BigDecimal icms,
            BigDecimal ipi,
            BigDecimal pis,
            BigDecimal cofins,
            String observacoes,
            Integer status,
            RefDTO fornecedor,
            RefDTO categoria,
            Long empresaId,
            Long filialId) {
        this(descricao, custo, codigoBarras, codigoInterno, codigoOriginal, marca, grupo, subgrupo,
                unidadeMedida, embalagem, dataAquisicao, quantidadeEstoque, estoqueMinimo, valorVenda,
                margem, localizacao, situacaoFiscal, ncm, cfop, icms, ipi, pis, cofins, observacoes,
                status, fornecedor, categoria, empresaId, filialId, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public ProdutoRequestDTO(
            String descricao,
            BigDecimal custo,
            String codigoBarras,
            String codigoInterno,
            String codigoOriginal,
            String marca,
            String grupo,
            String subgrupo,
            String unidadeMedida,
            String embalagem,
            LocalDateTime dataAquisicao,
            BigDecimal quantidadeEstoque,
            BigDecimal estoqueMinimo,
            BigDecimal valorVenda,
            BigDecimal margem,
            String localizacao,
            String situacaoFiscal,
            String ncm,
            String cfop,
            BigDecimal icms,
            BigDecimal ipi,
            BigDecimal pis,
            BigDecimal cofins,
            String observacoes,
            Integer status,
            RefDTO fornecedor,
            RefDTO categoria,
            Long empresaId,
            Long filialId,
            String unidadeCompra,
            String unidadeVenda,
            BigDecimal fatorConversaoCompra,
            Boolean permiteVendaFracionada,
            Integer casasDecimaisQuantidade) {
        this(descricao, custo, codigoBarras, codigoInterno, codigoOriginal, marca, grupo, subgrupo,
                unidadeMedida, embalagem, dataAquisicao, quantidadeEstoque, estoqueMinimo, valorVenda,
                margem, localizacao, situacaoFiscal, ncm, cfop, icms, ipi, pis, cofins, observacoes,
                status, fornecedor, categoria, empresaId, filialId, unidadeCompra, unidadeVenda,
                fatorConversaoCompra, permiteVendaFracionada, casasDecimaisQuantidade,
                null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public record RefDTO(Long idFornecedor, Long idCategoria, Long id) {
        public Long fornecedorId() {
            return idFornecedor != null ? idFornecedor : id;
        }

        public Long categoriaId() {
            return idCategoria != null ? idCategoria : id;
        }
    }
}
