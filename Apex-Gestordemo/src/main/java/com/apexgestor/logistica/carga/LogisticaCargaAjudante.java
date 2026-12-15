package com.apexgestor.logistica.carga;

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
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_carga_ajudante",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_carga_ajudante", columnNames = {"carga_id", "ajudante_id"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaCargaAjudante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_carga_ajudante")
    private Long idLogisticaCargaAjudante;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "carga_id", nullable = false)
    private Long cargaId;

    @Column(name = "ajudante_id", nullable = false)
    private Long ajudanteId;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaCargaAjudante that)) return false;
        return idLogisticaCargaAjudante != null
                && Objects.equals(idLogisticaCargaAjudante, that.idLogisticaCargaAjudante);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
