package com.apexgestor.logistica.cadastro;

import Model.ModalidadeEntrega;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.time.LocalTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_janela_atendimento",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_janela_cod", columnNames = {"empresa_id", "filial_id", "codigo"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaJanelaAtendimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_janela_atendimento")
    private Long idLogisticaJanelaAtendimento;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fim", nullable = false)
    private LocalTime horaFim;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ModalidadeEntrega modalidade = ModalidadeEntrega.ENTREGA_DOMICILIO;

    @Column(name = "capacidade_pedidos", nullable = false)
    private int capacidadePedidos = 20;

    @Column(name = "capacidade_peso_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal capacidadePesoKg = new BigDecimal("5000.0000");

    @Column(name = "capacidade_volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal capacidadeVolumeM3 = new BigDecimal("30.000000");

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
        if (!(o instanceof LogisticaJanelaAtendimento that)) return false;
        return idLogisticaJanelaAtendimento != null
                && Objects.equals(idLogisticaJanelaAtendimento, that.idLogisticaJanelaAtendimento);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
