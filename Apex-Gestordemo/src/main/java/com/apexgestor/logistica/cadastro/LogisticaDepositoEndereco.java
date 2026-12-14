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
        name = "logistica_deposito_endereco",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_dep_end_cod", columnNames = {"empresa_id", "filial_id", "codigo"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaDepositoEndereco {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_deposito_endereco")
    private Long idLogisticaDepositoEndereco;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 60)
    private String deposito = "PRINCIPAL";

    @Column(nullable = false, length = 30)
    private String rua;

    @Column(length = 30)
    private String predio;

    @Column(length = 30)
    private String nivel;

    @Column(length = 30)
    private String apartamento;

    @Column(name = "tipo_area", nullable = false, length = 30)
    private String tipoArea = "EXPEDICAO";

    @Column(name = "capacidade_peso_kg", precision = 12, scale = 4)
    private BigDecimal capacidadePesoKg;

    @Column(name = "capacidade_volume_m3", precision = 12, scale = 6)
    private BigDecimal capacidadeVolumeM3;

    @Column(name = "ordem_picking", nullable = false)
    private int ordemPicking = 100;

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
        if (!(o instanceof LogisticaDepositoEndereco that)) return false;
        return idLogisticaDepositoEndereco != null
                && Objects.equals(idLogisticaDepositoEndereco, that.idLogisticaDepositoEndereco);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
