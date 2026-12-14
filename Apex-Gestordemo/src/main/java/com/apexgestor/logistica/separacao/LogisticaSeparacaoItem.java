package com.apexgestor.logistica.separacao;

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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_separacao_item")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaSeparacaoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_separacao_item")
    private Long idLogisticaSeparacaoItem;

    @Column(name = "lote_id", nullable = false)
    private Long loteId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "agendamento_item_id")
    private Long agendamentoItemId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "unidade_medida", nullable = false, length = 12)
    private String unidadeMedida = "UN";

    @Column(name = "deposito_endereco_id")
    private Long depositoEnderecoId;

    @Column(name = "localizacao_codigo", length = 60)
    private String localizacaoCodigo;

    @Column(name = "ordem_picking", nullable = false)
    private int ordemPicking = 100;

    @Column(name = "lote_produto", length = 60)
    private String loteProduto;

    @Column(name = "validade_produto")
    private LocalDate validadeProduto;

    @Column(name = "numero_serie", length = 80)
    private String numeroSerie;

    @Column(name = "codigo_barras_lido", length = 64)
    private String codigoBarrasLido;

    @Column(name = "quantidade_solicitada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeSolicitada;

    @Column(name = "quantidade_separada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeSeparada = BigDecimal.ZERO;

    @Column(name = "quantidade_faltante", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeFaltante = BigDecimal.ZERO;

    @Column(name = "quantidade_conferida", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeConferida = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean fragil = false;

    @Column(name = "cuidados_especiais", length = 255)
    private String cuidadosEspeciais;

    @Column(name = "motivo_divergencia", length = 255)
    private String motivoDivergencia;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private EncaminhamentoDivergencia encaminhamento;

    @Column(name = "separado_por", length = 80)
    private String separadoPor;

    @Column(name = "separado_em")
    private LocalDateTime separadoEm;

    @Column(length = 255)
    private String observacoes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SeparacaoItemStatus status = SeparacaoItemStatus.PENDENTE;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaSeparacaoItem that)) return false;
        return idLogisticaSeparacaoItem != null
                && Objects.equals(idLogisticaSeparacaoItem, that.idLogisticaSeparacaoItem);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
