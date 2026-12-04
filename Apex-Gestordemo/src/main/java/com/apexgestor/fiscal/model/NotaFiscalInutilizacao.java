package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "nota_fiscal_inutilizacao", indexes = {
        @Index(name = "idx_nf_inut_tenant", columnList = "empresa_id, filial_id, modelo, serie, ano")
})
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalInutilizacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_inutilizacao")
    private Long idInutilizacao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 2)
    private String modelo;

    @Column(nullable = false)
    private Integer serie;

    @Column(nullable = false)
    private Integer ano;

    @Column(name = "numero_inicial", nullable = false)
    private Long numeroInicial;

    @Column(name = "numero_final", nullable = false)
    private Long numeroFinal;

    @Column(nullable = false)
    private Integer ambiente;

    @Column(nullable = false, length = 255)
    private String justificativa;

    @Column(name = "status_sefaz", nullable = false, length = 30)
    private String statusSefaz;

    @Column(name = "codigo_status_sefaz", length = 10)
    private String codigoStatusSefaz;

    @Column(name = "motivo_sefaz", length = 500)
    private String motivoSefaz;

    @Column(name = "numero_protocolo", length = 30)
    private String numeroProtocolo;

    @Column(name = "xml_envio", columnDefinition = "LONGTEXT")
    private String xmlEnvio;

    @Column(name = "xml_retorno", columnDefinition = "LONGTEXT")
    private String xmlRetorno;

    @Column(name = "criado_por", nullable = false, length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @PrePersist
    void prePersist() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }
}
