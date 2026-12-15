package com.apexgestor.logistica.custodia;

import Model.ModalidadeEntrega;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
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
        name = "logistica_custodia_movimento",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_custodia_emp_idemp", columnNames = {"empresa_id", "idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaCustodiaMovimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_custodia_movimento")
    private Long idLogisticaCustodiaMovimento;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "agendamento_id")
    private Long agendamentoId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ModalidadeEntrega modalidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_movimento", nullable = false, length = 40)
    private TipoMovimentoCustodia tipoMovimento;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_custodia", nullable = false, length = 30)
    private CustodiaStatus statusCustodia;

    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "codigo_retirada", length = 16)
    private String codigoRetirada;

    @Column(length = 255)
    private String observacao;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaCustodiaMovimento that)) return false;
        return idLogisticaCustodiaMovimento != null
                && Objects.equals(idLogisticaCustodiaMovimento, that.idLogisticaCustodiaMovimento);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
