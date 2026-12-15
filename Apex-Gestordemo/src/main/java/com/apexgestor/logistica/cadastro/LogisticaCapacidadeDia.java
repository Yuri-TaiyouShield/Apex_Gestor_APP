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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_capacidade_dia",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_log_capacidade_slot",
                        columnNames = {"empresa_id", "filial_id", "data_entrega", "janela_id", "regiao_id"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaCapacidadeDia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_capacidade_dia")
    private Long idLogisticaCapacidadeDia;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "data_entrega", nullable = false)
    private LocalDate dataEntrega;

    @Column(name = "janela_id", nullable = false)
    private Long janelaId;

    @Column(name = "regiao_id", nullable = false)
    private Long regiaoId = 0L;

    @Column(name = "capacidade_pedidos", nullable = false)
    private int capacidadePedidos;

    @Column(name = "pedidos_alocados", nullable = false)
    private int pedidosAlocados = 0;

    @Column(name = "capacidade_peso_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal capacidadePesoKg;

    @Column(name = "peso_alocado_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoAlocadoKg = BigDecimal.ZERO;

    @Column(name = "capacidade_volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal capacidadeVolumeM3;

    @Column(name = "volume_alocado_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeAlocadoM3 = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean bloqueada = false;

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
        if (regiaoId == null) {
            regiaoId = 0L;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaCapacidadeDia that)) return false;
        return idLogisticaCapacidadeDia != null
                && Objects.equals(idLogisticaCapacidadeDia, that.idLogisticaCapacidadeDia);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
