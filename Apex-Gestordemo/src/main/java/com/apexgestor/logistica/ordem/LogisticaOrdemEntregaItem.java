package com.apexgestor.logistica.ordem;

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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_ordem_entrega_item")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaOrdemEntregaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_ordem_entrega_item")
    private Long idLogisticaOrdemEntregaItem;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "agendamento_id")
    private Long agendamentoId;

    @Column(name = "agendamento_item_id")
    private Long agendamentoItemId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "descricao_produto", nullable = false, length = 180)
    private String descricaoProduto;

    @Column(name = "codigo_barras", length = 64)
    private String codigoBarras;

    @Column(name = "unidade_medida", nullable = false, length = 12)
    private String unidadeMedida = "UN";

    @Column(name = "quantidade_programada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeProgramada;

    @Column(name = "quantidade_carregada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeCarregada = BigDecimal.ZERO;

    @Column(name = "quantidade_entregue", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeEntregue = BigDecimal.ZERO;

    @Column(name = "quantidade_retornada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeRetornada = BigDecimal.ZERO;

    @Column(name = "peso_bruto_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoBrutoKg = BigDecimal.ZERO;

    @Column(name = "volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeM3 = BigDecimal.ZERO;

    @Column(name = "lote_produto", length = 60)
    private String loteProduto;

    @Column(name = "numero_serie", length = 80)
    private String numeroSerie;

    @Column(name = "validade_produto")
    private LocalDate validadeProduto;

    @Column(nullable = false)
    private boolean fragil = false;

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
        if (!(o instanceof LogisticaOrdemEntregaItem that)) return false;
        return idLogisticaOrdemEntregaItem != null
                && Objects.equals(idLogisticaOrdemEntregaItem, that.idLogisticaOrdemEntregaItem);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
