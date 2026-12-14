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
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_historico_evento")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaHistoricoEvento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_historico_evento")
    private Long idLogisticaHistoricoEvento;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id")
    private Long ordemEntregaId;

    @Column(name = "carga_id")
    private Long cargaId;

    @Column(name = "agendamento_id")
    private Long agendamentoId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EtapaHistoricoLogistico etapa;

    @Column(name = "status_anterior", length = 40)
    private String statusAnterior;

    @Column(name = "status_novo", length = 40)
    private String statusNovo;

    @Column(length = 500)
    private String descricao;

    @Column(name = "ator_usuario_id")
    private Long atorUsuarioId;

    @Column(name = "ator_nome", length = 120)
    private String atorNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrigemEventoLogistico origem = OrigemEventoLogistico.WEB;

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

    @Column(name = "ocorrido_em", nullable = false)
    private LocalDateTime ocorridoEm;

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
        if (origem == null) {
            origem = OrigemEventoLogistico.WEB;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaHistoricoEvento that)) return false;
        return idLogisticaHistoricoEvento != null
                && Objects.equals(idLogisticaHistoricoEvento, that.idLogisticaHistoricoEvento);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
