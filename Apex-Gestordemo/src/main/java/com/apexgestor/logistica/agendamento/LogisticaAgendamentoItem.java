package com.apexgestor.logistica.agendamento;

import Model.ModalidadeEntrega;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_agendamento_item")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaAgendamentoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_agendamento_item")
    private Long idLogisticaAgendamentoItem;

    @Column(name = "agendamento_id", nullable = false)
    private Long agendamentoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "descricao_produto", nullable = false, length = 180)
    private String descricaoProduto;

    @Column(name = "unidade_medida", nullable = false, length = 12)
    private String unidadeMedida = "UN";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ModalidadeEntrega modalidade;

    @Column(name = "quantidade_solicitada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeSolicitada;

    @Column(name = "quantidade_atendida", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeAtendida = BigDecimal.ZERO;

    @Column(name = "peso_total_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoTotalKg = BigDecimal.ZERO;

    @Column(name = "volume_total_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeTotalM3 = BigDecimal.ZERO;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaAgendamentoItem that)) return false;
        return idLogisticaAgendamentoItem != null
                && Objects.equals(idLogisticaAgendamentoItem, that.idLogisticaAgendamentoItem);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
