package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "ibpt_tabela_tributos", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ibpt_ncm_uf_vig", columnNames = {"ncm", "ex_tipi", "uf", "vigencia_inicio"})
}, indexes = {
        @Index(name = "idx_ibpt_lookup", columnList = "ncm, uf, vigencia_inicio, vigencia_fim")
})
@Getter
@Setter
@NoArgsConstructor
public class IbptTabelaTributos {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ibpt")
    private Long idIbpt;

    @Column(nullable = false, length = 10)
    private String ncm;

    @Column(name = "ex_tipi", nullable = false, length = 3)
    private String exTipi = "";

    @Column(nullable = false, length = 2, columnDefinition = "CHAR(2)")
    private String uf;

    @Column(length = 255)
    private String descricao;

    @Column(name = "aliq_nacional_federal", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqNacionalFederal;

    @Column(name = "aliq_importados_federal", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqImportadosFederal;

    @Column(name = "aliq_estadual", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqEstadual;

    @Column(name = "aliq_municipal", nullable = false, precision = 7, scale = 4)
    private BigDecimal aliqMunicipal;

    @Column(name = "vigencia_inicio", nullable = false)
    private LocalDate vigenciaInicio;

    @Column(name = "vigencia_fim", nullable = false)
    private LocalDate vigenciaFim;

    @Column(name = "versao_tabela", nullable = false, length = 30)
    private String versaoTabela;

    @Column(nullable = false, length = 80)
    private String fonte = "IBPT";
}
