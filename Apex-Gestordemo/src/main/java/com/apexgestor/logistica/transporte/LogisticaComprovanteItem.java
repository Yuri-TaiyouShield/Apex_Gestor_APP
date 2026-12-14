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
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_comprovante_item")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaComprovanteItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_comprovante_item")
    private Long idLogisticaComprovanteItem;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "comprovante_id", nullable = false)
    private Long comprovanteId;

    @Column(name = "ordem_entrega_item_id", nullable = false)
    private Long ordemEntregaItemId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade_programada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeProgramada;

    @Column(name = "quantidade_entregue", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeEntregue = BigDecimal.ZERO;

    @Column(name = "quantidade_nao_entregue", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeNaoEntregue = BigDecimal.ZERO;

    @Column(name = "motivo_nao_entrega", length = 255)
    private String motivoNaoEntrega;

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
        if (!(o instanceof LogisticaComprovanteItem that)) return false;
        return idLogisticaComprovanteItem != null
                && Objects.equals(idLogisticaComprovanteItem, that.idLogisticaComprovanteItem);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
