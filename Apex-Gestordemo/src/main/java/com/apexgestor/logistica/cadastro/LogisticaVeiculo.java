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
        name = "logistica_veiculo",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_veiculo_placa", columnNames = {"empresa_id", "filial_id", "placa"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaVeiculo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_veiculo")
    private Long idLogisticaVeiculo;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 16)
    private String placa;

    @Column(nullable = false, length = 80)
    private String modelo;

    @Column(name = "tipo_veiculo", nullable = false, length = 30)
    private String tipoVeiculo = "CAMINHAO_TOCO";

    @Column(name = "tara_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal taraKg = BigDecimal.ZERO;

    @Column(name = "capacidade_peso_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal capacidadePesoKg = new BigDecimal("1000.0000");

    @Column(name = "capacidade_volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal capacidadeVolumeM3 = new BigDecimal("10.000000");

    @Column(name = "capacidade_paletes", nullable = false)
    private int capacidadePaletes = 0;

    @Column(nullable = false, length = 30)
    private String status = "DISPONIVEL";

    @Column(length = 255)
    private String observacoes;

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
        if (!(o instanceof LogisticaVeiculo that)) return false;
        return idLogisticaVeiculo != null && Objects.equals(idLogisticaVeiculo, that.idLogisticaVeiculo);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
