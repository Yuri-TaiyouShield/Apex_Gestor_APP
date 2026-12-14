package com.apexgestor.logistica.transporte;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_questionario_qualidade")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaQuestionarioQualidade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_questionario_qualidade")
    private Long idLogisticaQuestionarioQualidade;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Column(name = "comprovante_id")
    private Long comprovanteId;

    @Column(name = "nota_geral", nullable = false)
    private int notaGeral;

    @Column(name = "pontualidade_ok", nullable = false)
    private boolean pontualidadeOk = true;

    @Column(name = "integridade_ok", nullable = false)
    private boolean integridadeOk = true;

    @Column(name = "atendimento_ok", nullable = false)
    private boolean atendimentoOk = true;

    @Column(length = 500)
    private String comentario;

    @Column(name = "respondido_por", length = 120)
    private String respondidoPor;

    @Column(name = "respondido_em", nullable = false)
    private LocalDateTime respondidoEm;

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
        if (respondidoEm == null) {
            respondidoEm = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaQuestionarioQualidade that)) return false;
        return idLogisticaQuestionarioQualidade != null
                && Objects.equals(idLogisticaQuestionarioQualidade, that.idLogisticaQuestionarioQualidade);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
