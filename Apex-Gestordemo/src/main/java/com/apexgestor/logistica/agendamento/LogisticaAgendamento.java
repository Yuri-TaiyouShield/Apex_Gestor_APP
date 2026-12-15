package com.apexgestor.logistica.agendamento;

import Model.ModalidadeEntrega;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_agendamento",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_agend_codigo", columnNames = {"empresa_id", "filial_id", "codigo_agendamento"}),
                @UniqueConstraint(name = "uk_log_agend_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaAgendamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_agendamento")
    private Long idLogisticaAgendamento;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "endereco_entrega_id")
    private Long enderecoEntregaId;

    @Column(name = "regiao_id")
    private Long regiaoId;

    @Column(name = "rota_id")
    private Long rotaId;

    @Column(name = "janela_id")
    private Long janelaId;

    @Column(name = "capacidade_dia_id")
    private Long capacidadeDiaId;

    @Column(name = "codigo_agendamento", nullable = false, length = 40)
    private String codigoAgendamento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ModalidadeEntrega modalidade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AgendamentoStatus status = AgendamentoStatus.AGENDADO;

    @Column(name = "data_agendada")
    private LocalDate dataAgendada;

    @Column(name = "codigo_retirada", length = 16)
    private String codigoRetirada;

    @Column(name = "destinatario_nome", length = 120)
    private String destinatarioNome;

    @Column(name = "destinatario_telefone", length = 20)
    private String destinatarioTelefone;

    @Column(name = "endereco_resumo", length = 500)
    private String enderecoResumo;

    @Column(name = "peso_total_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoTotalKg = BigDecimal.ZERO;

    @Column(name = "volume_total_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeTotalM3 = BigDecimal.ZERO;

    @Column(name = "motivo_reagendamento", length = 255)
    private String motivoReagendamento;

    @Column(name = "motivo_cancelamento", length = 255)
    private String motivoCancelamento;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
        if (status == null) {
            status = AgendamentoStatus.AGENDADO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaAgendamento that)) return false;
        return idLogisticaAgendamento != null
                && Objects.equals(idLogisticaAgendamento, that.idLogisticaAgendamento);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
