package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "regra_tributaria_fiscal", indexes = {
        @Index(name = "idx_regra_trib_lookup", columnList = "empresa_id, filial_id, ativo, regime_tributario, tipo_operacao, prioridade")
})
@Getter
@Setter
@NoArgsConstructor
public class RegraTributariaFiscal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_regra_tributaria")
    private Long idRegraTributaria;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(name = "regime_tributario", nullable = false)
    private Integer regimeTributario;

    @Column(name = "tipo_operacao", nullable = false, length = 24)
    private String tipoOperacao;

    @Column(name = "uf_origem", length = 2, columnDefinition = "CHAR(2)")
    private String ufOrigem;

    @Column(name = "uf_destino", length = 2, columnDefinition = "CHAR(2)")
    private String ufDestino;

    @Column(name = "ncm_prefixo", length = 8)
    private String ncmPrefixo;

    @Column(length = 10)
    private String cest;

    @Column(nullable = false, length = 4)
    private String cfop;

    @Column(name = "cst_icms", length = 4)
    private String cstIcms;

    @Column(length = 4)
    private String csosn;

    @Column(name = "aliq_icms", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIcms = BigDecimal.ZERO;

    @Column(name = "reducao_bc_icms", nullable = false, precision = 7, scale = 4)
    private BigDecimal reducaoBcIcms = BigDecimal.ZERO;

    @Column(name = "aliq_fcp", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqFcp = BigDecimal.ZERO;

    @Column(name = "mva_st", nullable = false, precision = 7, scale = 4)
    private BigDecimal mvaSt = BigDecimal.ZERO;

    @Column(name = "aliq_icms_st", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIcmsSt = BigDecimal.ZERO;

    @Column(name = "cst_ipi", length = 4)
    private String cstIpi;

    @Column(name = "aliq_ipi", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIpi = BigDecimal.ZERO;

    @Column(name = "cst_pis", length = 4)
    private String cstPis;

    @Column(name = "aliq_pis", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqPis = BigDecimal.ZERO;

    @Column(name = "cst_cofins", length = 4)
    private String cstCofins;

    @Column(name = "aliq_cofins", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqCofins = BigDecimal.ZERO;

    @Column(name = "c_benef", length = 12)
    private String cBenef;

    @Column(name = "c_class_trib", length = 20)
    private String cClassTrib;

    @Column(name = "cst_ibs_cbs", length = 4)
    private String cstIbsCbs;

    @Column(name = "aliq_ibs_uf", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIbsUf = BigDecimal.ZERO;

    @Column(name = "aliq_ibs_mun", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIbsMun = BigDecimal.ZERO;

    @Column(name = "aliq_cbs", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqCbs = BigDecimal.ZERO;

    @Column(name = "aliq_is", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqIs = BigDecimal.ZERO;

    @Column(name = "vigencia_inicio", nullable = false)
    private LocalDate vigenciaInicio;

    @Column(name = "vigencia_fim")
    private LocalDate vigenciaFim;

    @Column(nullable = false)
    private Integer prioridade = 100;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (atualizadoEm == null) {
            atualizadoEm = now;
        }
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = LocalDateTime.now();
    }
}
