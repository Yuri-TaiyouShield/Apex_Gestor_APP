package com.apexgestor.logistica.ocorrencia;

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
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_retorno_mercadoria",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_retorno_idemp", columnNames = {"empresa_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaRetornoMercadoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_retorno_mercadoria")
    private Long idLogisticaRetornoMercadoria;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "carga_id", nullable = false)
    private Long cargaId;

    @Column(name = "ordem_entrega_id")
    private Long ordemEntregaId;

    @Column(name = "ocorrencia_id")
    private Long ocorrenciaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusRetornoMercadoria status = StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA;

    @Column(name = "conferente_usuario_id")
    private Long conferenteUsuarioId;

    @Column(name = "conferido_em")
    private LocalDateTime conferidoEm;

    @Column(length = 500)
    private String observacoes;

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
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
        if (status == null) {
            status = StatusRetornoMercadoria.AGUARDANDO_CONFERENCIA;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaRetornoMercadoria that)) return false;
        return idLogisticaRetornoMercadoria != null
                && Objects.equals(idLogisticaRetornoMercadoria, that.idLogisticaRetornoMercadoria);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
