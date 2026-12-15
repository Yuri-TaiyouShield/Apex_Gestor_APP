package com.apexgestor.logistica.separacao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "logistica_separacao_rateio")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaSeparacaoRateio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_separacao_rateio")
    private Long idLogisticaSeparacaoRateio;

    @Column(name = "separacao_item_id", nullable = false)
    private Long separacaoItemId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "agendamento_id", nullable = false)
    private Long agendamentoId;

    @Column(name = "agendamento_item_id")
    private Long agendamentoItemId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "quantidade_rateada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeRateada;

    @Column(name = "quantidade_separada_rateada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeSeparadaRateada = BigDecimal.ZERO;

    @Column(name = "quantidade_faltante_rateada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeFaltanteRateada = BigDecimal.ZERO;

    @Column(name = "quantidade_conferida_rateada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeConferidaRateada = BigDecimal.ZERO;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaSeparacaoRateio that)) return false;
        return idLogisticaSeparacaoRateio != null
                && Objects.equals(idLogisticaSeparacaoRateio, that.idLogisticaSeparacaoRateio);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
