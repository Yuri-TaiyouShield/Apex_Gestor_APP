package com.apexgestor.logistica.separacao;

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
        name = "logistica_separacao_lote",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_sep_lote_cod", columnNames = {"empresa_id", "filial_id", "codigo_lote"}),
                @UniqueConstraint(name = "uk_log_sep_lote_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaSeparacaoLote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_separacao_lote")
    private Long idLogisticaSeparacaoLote;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "codigo_lote", nullable = false, length = 40)
    private String codigoLote;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_lote", nullable = false, length = 30)
    private TipoLoteSeparacao tipoLote = TipoLoteSeparacao.INDIVIDUAL;

    @Column(name = "modalidade_canal", length = 30)
    private String modalidadeCanal;

    @Column(name = "agendamento_id")
    private Long agendamentoId;

    @Column(name = "separador_usuario_id")
    private Long separadorUsuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SeparacaoStatus status = SeparacaoStatus.AGUARDANDO_SEPARACAO;

    @Column(nullable = false)
    private int prioridade = 100;

    @Column(name = "sla_limite_em")
    private LocalDateTime slaLimiteEm;

    @Column(name = "iniciado_em")
    private LocalDateTime iniciadoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    @Column(length = 500)
    private String observacoes;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "retirada_entregue_em")
    private LocalDateTime retiradaEntregueEm;

    @Column(name = "retirada_recebedor_nome", length = 120)
    private String retiradaRecebedorNome;

    @Column(name = "retirada_recebedor_doc", length = 40)
    private String retiradaRecebedorDoc;

    @Column(name = "retirada_observacoes", length = 255)
    private String retiradaObservacoes;

    @Column(name = "retirada_idempotency_key", length = 128)
    private String retiradaIdempotencyKey;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

    @Column(name = "motivo_cancelamento", length = 255)
    private String motivoCancelamento;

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
        if (!(o instanceof LogisticaSeparacaoLote that)) return false;
        return idLogisticaSeparacaoLote != null
                && Objects.equals(idLogisticaSeparacaoLote, that.idLogisticaSeparacaoLote);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
