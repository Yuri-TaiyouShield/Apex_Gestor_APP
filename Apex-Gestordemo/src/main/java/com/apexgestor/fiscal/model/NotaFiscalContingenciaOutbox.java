package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "nota_fiscal_contingencia_outbox", uniqueConstraints = {
        @UniqueConstraint(name = "uk_nf_cont_nf_saida", columnNames = {"nf_saida_id"})
}, indexes = {
        @Index(name = "idx_nf_cont_due", columnList = "status, proxima_tentativa_em"),
        @Index(name = "idx_nf_cont_tenant", columnList = "empresa_id, filial_id, status, prazo_legal_ate")
})
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalContingenciaOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_contingencia_outbox")
    private Long idContingenciaOutbox;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nf_saida_id", nullable = false)
    private NotaFiscalSaida notaFiscalSaida;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "tipo_contingencia", nullable = false, length = 16)
    private String tipoContingencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private StatusContingenciaOutbox status = StatusContingenciaOutbox.PENDENTE;

    @Column(name = "prazo_legal_ate", nullable = false)
    private LocalDateTime prazoLegalAte;

    @Column(name = "alerta_prazo_emitido", nullable = false)
    private boolean alertaPrazoEmitido = false;

    @Column(nullable = false)
    private Integer tentativas = 0;

    @Column(name = "proxima_tentativa_em", nullable = false)
    private LocalDateTime proximaTentativaEm;

    @Column(name = "ultimo_erro", length = 500)
    private String ultimoErro;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "transmitido_em")
    private LocalDateTime transmitidoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (proximaTentativaEm == null) {
            proximaTentativaEm = now;
        }
    }
}
