package com.apexgestor.logistica.cadastro;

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
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_rota",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_rota_cod", columnNames = {"empresa_id", "filial_id", "codigo"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaRota {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_rota")
    private Long idLogisticaRota;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "regiao_id")
    private Long regiaoId;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(name = "dias_semana", nullable = false, length = 40)
    private String diasSemana = "SEG,TER,QUA,QUI,SEX,SAB";

    @Column(name = "turno_padrao", nullable = false, length = 20)
    private String turnoPadrao = "MANHA";

    @Column(name = "distancia_estimada_km", precision = 10, scale = 2)
    private BigDecimal distanciaEstimadaKm;

    @Column(name = "tempo_estimado_min")
    private Integer tempoEstimadoMin;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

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
        if (!(o instanceof LogisticaRota that)) return false;
        return idLogisticaRota != null && Objects.equals(idLogisticaRota, that.idLogisticaRota);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
