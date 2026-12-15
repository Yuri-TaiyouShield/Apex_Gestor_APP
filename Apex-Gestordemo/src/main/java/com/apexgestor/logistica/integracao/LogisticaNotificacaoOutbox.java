package com.apexgestor.logistica.integracao;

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
        name = "logistica_notificacao_outbox",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_notif_outbox_idemp", columnNames = {"empresa_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaNotificacaoOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_notificacao_outbox")
    private Long idLogisticaNotificacaoOutbox;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Enumerated(EnumType.STRING)
    @Column(name = "evento_tipo", nullable = false, length = 40)
    private NotificacaoLogisticaEventoTipo eventoTipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificacaoLogisticaCanal canal;

    @Column(name = "referencia_tipo", length = 40)
    private String referenciaTipo;

    @Column(name = "referencia_id")
    private Long referenciaId;

    @Column(length = 180)
    private String destinatario;

    @Column(length = 200)
    private String assunto;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificacaoOutboxStatus status = NotificacaoOutboxStatus.PENDENTE;

    @Column(nullable = false)
    private int tentativas = 0;

    @Column(name = "proxima_tentativa_em")
    private LocalDateTime proximaTentativaEm;

    @Column(name = "ultimo_erro", length = 500)
    private String ultimoErro;

    @Column(name = "enviada_em")
    private LocalDateTime enviadaEm;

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
            status = NotificacaoOutboxStatus.PENDENTE;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaNotificacaoOutbox that)) return false;
        return idLogisticaNotificacaoOutbox != null
                && Objects.equals(idLogisticaNotificacaoOutbox, that.idLogisticaNotificacaoOutbox);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
