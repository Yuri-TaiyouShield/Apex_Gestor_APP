package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "nota_fiscal_saida_item", indexes = {
        @Index(name = "idx_nf_saida_item_nf", columnList = "nf_saida_id, numero_item")
})
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalSaidaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_item_nf_saida")
    private Long idItemNfSaida;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nf_saida_id", nullable = false)
    private NotaFiscalSaida notaFiscalSaida;

    @Column(name = "produto_id")
    private Long produtoId;

    @Column(name = "numero_item", nullable = false)
    private Integer numeroItem;

    @Column(name = "codigo_produto", nullable = false, length = 60)
    private String codigoProduto;

    @Column(length = 32)
    private String gtin;

    @Column(nullable = false, length = 120)
    private String descricao;

    @Column(nullable = false, length = 10)
    private String ncm;

    @Column(length = 10)
    private String cest;

    @Column(nullable = false, length = 4)
    private String cfop;

    @Column(name = "origem_mercadoria", nullable = false)
    private Integer origemMercadoria = 0;

    @Column(name = "unidade_comercial", nullable = false, length = 10)
    private String unidadeComercial;

    @Column(name = "quantidade_comercial", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeComercial;

    @Column(name = "valor_unitario_comercial", nullable = false, precision = 15, scale = 4)
    private BigDecimal valorUnitarioComercial;

    @Column(name = "unidade_tributavel", nullable = false, length = 10)
    private String unidadeTributavel;

    @Column(name = "quantidade_tributavel", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeTributavel;

    @Column(name = "valor_unitario_tributavel", nullable = false, precision = 15, scale = 4)
    private BigDecimal valorUnitarioTributavel;

    @Column(name = "valor_bruto", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorBruto = BigDecimal.ZERO;

    @Column(name = "valor_desconto", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorDesconto = BigDecimal.ZERO;

    @Column(name = "valor_frete", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorFrete = BigDecimal.ZERO;

    @Column(name = "valor_seguro", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorSeguro = BigDecimal.ZERO;

    @Column(name = "valor_outros", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorOutros = BigDecimal.ZERO;

    @Column(name = "cst_icms", length = 4)
    private String cstIcms;

    @Column(length = 4)
    private String csosn;

    @Column(name = "base_icms", nullable = false, precision = 14, scale = 2)
    private BigDecimal baseIcms = BigDecimal.ZERO;

    @Column(name = "aliq_icms", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIcms = BigDecimal.ZERO;

    @Column(name = "valor_icms", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIcms = BigDecimal.ZERO;

    @Column(name = "valor_fcp", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorFcp = BigDecimal.ZERO;

    @Column(name = "base_icms_st", nullable = false, precision = 14, scale = 2)
    private BigDecimal baseIcmsSt = BigDecimal.ZERO;

    @Column(name = "valor_icms_st", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIcmsSt = BigDecimal.ZERO;

    @Column(name = "cst_ipi", length = 4)
    private String cstIpi;

    @Column(name = "valor_ipi", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIpi = BigDecimal.ZERO;

    @Column(name = "cst_pis", length = 4)
    private String cstPis;

    @Column(name = "valor_pis", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorPis = BigDecimal.ZERO;

    @Column(name = "cst_cofins", length = 4)
    private String cstCofins;

    @Column(name = "valor_cofins", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorCofins = BigDecimal.ZERO;

    @Column(name = "c_benef", length = 12)
    private String cBenef;

    @Column(name = "c_class_trib", length = 20)
    private String cClassTrib;

    @Column(name = "cst_ibs_cbs", length = 4)
    private String cstIbsCbs;

    @Column(name = "base_ibs_cbs", nullable = false, precision = 14, scale = 2)
    private BigDecimal baseIbsCbs = BigDecimal.ZERO;

    @Column(name = "aliq_ibs_uf", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIbsUf = BigDecimal.ZERO;

    @Column(name = "valor_ibs_uf", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIbsUf = BigDecimal.ZERO;

    @Column(name = "aliq_ibs_mun", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIbsMun = BigDecimal.ZERO;

    @Column(name = "valor_ibs_mun", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIbsMun = BigDecimal.ZERO;

    @Column(name = "aliq_cbs", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqCbs = BigDecimal.ZERO;

    @Column(name = "valor_cbs", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorCbs = BigDecimal.ZERO;

    @Column(name = "aliq_is", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIs = BigDecimal.ZERO;

    @Column(name = "valor_is", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIs = BigDecimal.ZERO;

    @Column(name = "valor_tributos_aprox_ibpt", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorTributosAproxIbpt = BigDecimal.ZERO;
}
