package com.apexgestor.logistica.ordem;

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
        name = "logistica_ordem_volume",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_ordem_vol_cod", columnNames = {"empresa_id", "filial_id", "codigo_volume"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaOrdemVolume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_ordem_volume")
    private Long idLogisticaOrdemVolume;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Column(name = "codigo_volume", nullable = false, length = 64)
    private String codigoVolume;

    @Column(name = "etiqueta_codigo", nullable = false, length = 80)
    private String etiquetaCodigo;

    @Column(name = "numero_sequencia", nullable = false)
    private int numeroSequencia;

    @Column(name = "total_volumes", nullable = false)
    private int totalVolumes;

    @Column(name = "peso_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoKg = BigDecimal.ZERO;

    @Column(name = "volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeM3 = BigDecimal.ZERO;

    @Column(length = 200)
    private String descricao;

    @Column(nullable = false)
    private boolean carregado = false;

    @Column(name = "carregado_em")
    private LocalDateTime carregadoEm;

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
        if (!(o instanceof LogisticaOrdemVolume that)) return false;
        return idLogisticaOrdemVolume != null
                && Objects.equals(idLogisticaOrdemVolume, that.idLogisticaOrdemVolume);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
