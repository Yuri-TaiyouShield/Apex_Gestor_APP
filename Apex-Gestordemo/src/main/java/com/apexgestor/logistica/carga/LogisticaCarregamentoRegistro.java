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
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_carregamento_registro",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_carreg_reg_idemp", columnNames = {"empresa_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaCarregamentoRegistro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_carregamento_registro")
    private Long idLogisticaCarregamentoRegistro;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "carga_id", nullable = false)
    private Long cargaId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Column(name = "volume_id")
    private Long volumeId;

    @Column(name = "produto_id")
    private Long produtoId;

    @Column(name = "codigo_barras_lido", length = 80)
    private String codigoBarrasLido;

    @Column(name = "quantidade_carregada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeCarregada = BigDecimal.ZERO;

    @Column(length = 255)
    private String divergencia;

    @Column(length = 255)
    private String observacao;

    @Column(name = "operador_usuario_id")
    private Long operadorUsuarioId;

    @Column(name = "iniciado_em", nullable = false)
    private LocalDateTime iniciadoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (iniciadoEm == null) {
            iniciadoEm = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaCarregamentoRegistro that)) return false;
        return idLogisticaCarregamentoRegistro != null
                && Objects.equals(idLogisticaCarregamentoRegistro, that.idLogisticaCarregamentoRegistro);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
