package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "produto_fiscal_perfil", uniqueConstraints = {
        @UniqueConstraint(name = "uk_prod_fiscal_tenant", columnNames = {"empresa_id", "filial_id", "produto_id"})
})
@Getter
@Setter
@NoArgsConstructor
public class ProdutoFiscalPerfil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_produto_fiscal")
    private Long idProdutoFiscal;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(length = 10)
    private String cest;

    @Column(name = "origem_mercadoria", nullable = false)
    private Integer origemMercadoria = 0;

    @Column(name = "cst_icms", length = 4)
    private String cstIcms;

    @Column(length = 4)
    private String csosn;

    @Column(name = "cst_ipi", length = 4)
    private String cstIpi;

    @Column(name = "cst_pis", length = 4)
    private String cstPis;

    @Column(name = "cst_cofins", length = 4)
    private String cstCofins;

    @Column(name = "c_benef", length = 12)
    private String cBenef;

    @Column(name = "ex_tipi", length = 3)
    private String exTipi;

    @Column(name = "gtin_tributavel", length = 32)
    private String gtinTributavel;

    @Column(name = "unidade_tributavel", length = 10)
    private String unidadeTributavel;

    @Column(name = "fator_tributavel", nullable = false, precision = 18, scale = 6)
    private BigDecimal fatorTributavel = BigDecimal.ONE;

    @Column(name = "c_class_trib", length = 20)
    private String cClassTrib;

    @Column(name = "cst_ibs_cbs", length = 4)
    private String cstIbsCbs;

    @Column(name = "sujeito_imposto_seletivo", nullable = false)
    private boolean sujeitoImpostoSeletivo = false;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        if (atualizadoEm == null) {
            atualizadoEm = LocalDateTime.now();
        }
        if (fatorTributavel == null) {
            fatorTributavel = BigDecimal.ONE;
        }
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = LocalDateTime.now();
    }
}
