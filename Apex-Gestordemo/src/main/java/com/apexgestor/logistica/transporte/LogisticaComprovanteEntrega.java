package com.apexgestor.logistica.transporte;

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
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_comprovante_entrega",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_pod_idemp", columnNames = {"empresa_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaComprovanteEntrega {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_comprovante_entrega")
    private Long idLogisticaComprovanteEntrega;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Column(name = "carga_id")
    private Long cargaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_entrega", nullable = false, length = 20)
    private TipoEntregaPod tipoEntrega;

    @Column(name = "recebedor_nome", nullable = false, length = 160)
    private String recebedorNome;

    @Column(name = "recebedor_documento", length = 40)
    private String recebedorDocumento;

    @Column(name = "entregue_em", nullable = false)
    private LocalDateTime entregueEm;

    @Column(length = 500)
    private String observacoes;

    @Column(name = "assinatura_evidencia_id")
    private Long assinaturaEvidenciaId;

    @Column(name = "foto_evidencia_id")
    private Long fotoEvidenciaId;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "precisao_m", precision = 10, scale = 2)
    private BigDecimal precisaoM;

    @Column(name = "captured_at_client")
    private LocalDateTime capturedAtClient;

    @Column(name = "client_event_id", length = 128)
    private String clientEventId;

    @Column(name = "registrado_por_usuario_id")
    private Long registradoPorUsuarioId;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "anonimizado_em")
    private LocalDateTime anonimizadoEm;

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
        if (entregueEm == null) {
            entregueEm = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaComprovanteEntrega that)) return false;
        return idLogisticaComprovanteEntrega != null
                && Objects.equals(idLogisticaComprovanteEntrega, that.idLogisticaComprovanteEntrega);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
