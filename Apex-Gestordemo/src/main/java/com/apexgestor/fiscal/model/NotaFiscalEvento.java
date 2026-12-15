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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "nota_fiscal_evento", uniqueConstraints = {
        @UniqueConstraint(name = "uk_nf_evento_seq", columnNames = {"nf_saida_id", "tipo_evento", "sequencia_evento"})
}, indexes = {
        @Index(name = "idx_nf_evento_tenant", columnList = "empresa_id, filial_id, criado_em")
})
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalEvento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evento_nf")
    private Long idEventoNf;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nf_saida_id", nullable = false)
    private NotaFiscalSaida notaFiscalSaida;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "tipo_evento", nullable = false, length = 12)
    private String tipoEvento;

    @Column(name = "sequencia_evento", nullable = false)
    private Integer sequenciaEvento;

    @Column(name = "justificativa_ou_correcao", nullable = false, length = 1000)
    private String justificativaOuCorrecao;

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
