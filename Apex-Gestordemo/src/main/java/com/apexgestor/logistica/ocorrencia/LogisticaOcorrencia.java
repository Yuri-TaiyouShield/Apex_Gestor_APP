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
        name = "logistica_ocorrencia",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_ocorr_idemp", columnNames = {"empresa_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaOcorrencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_ocorrencia")
    private Long idLogisticaOcorrencia;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id")
    private Long ordemEntregaId;

    @Column(name = "carga_id")
    private Long cargaId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "motivo_id")
    private Long motivoId;

    @Column(name = "tipo_codigo", nullable = false, length = 40)
    private String tipoCodigo;

    @Column(nullable = false, length = 500)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EncaminhamentoOcorrencia encaminhamento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusOcorrenciaLogistica status = StatusOcorrenciaLogistica.ABERTA;

    @Column(name = "evidencia_id")
    private Long evidenciaId;

    @Column(name = "responsavel_usuario_id")
    private Long responsavelUsuarioId;

    @Column(name = "ocorrido_em", nullable = false)
    private LocalDateTime ocorridoEm;

    @Column(name = "resolvido_em")
    private LocalDateTime resolvidoEm;

    @Column(name = "resolucao_observacao", length = 500)
    private String resolucaoObservacao;

    @Column(name = "itens_json", columnDefinition = "TEXT")
    private String itensJson;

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
        if (ocorridoEm == null) {
            ocorridoEm = now;
        }
        if (status == null) {
            status = StatusOcorrenciaLogistica.ABERTA;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaOcorrencia that)) return false;
        return idLogisticaOcorrencia != null
                && Objects.equals(idLogisticaOcorrencia, that.idLogisticaOcorrencia);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
