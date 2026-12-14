package com.apexgestor.logistica.separacao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_conferencia")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaConferencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_conferencia")
    private Long idLogisticaConferencia;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "lote_id", nullable = false)
    private Long loteId;

    @Column(name = "conferente_usuario_id")
    private Long conferenteUsuarioId;

    @Column(name = "conferencia_cega", nullable = false)
    private boolean conferenciaCega = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ConferenciaStatus status = ConferenciaStatus.EM_CONFERENCIA;

    @Column(name = "volumes_esperados")
    private Integer volumesEsperados;

    @Column(name = "volumes_conferidos")
    private Integer volumesConferidos;

    @Column(length = 500)
    private String observacoes;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "iniciado_em", nullable = false)
    private LocalDateTime iniciadoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (iniciadoEm == null) {
            iniciadoEm = now;
        }
        if (criadoEm == null) {
            criadoEm = now;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaConferencia that)) return false;
        return idLogisticaConferencia != null
                && Objects.equals(idLogisticaConferencia, that.idLogisticaConferencia);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
