package com.apexgestor.logistica.ocorrencia;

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
@Table(name = "logistica_retorno_item")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaRetornoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_retorno_item")
    private Long idLogisticaRetornoItem;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "retorno_id", nullable = false)
    private Long retornoId;

    @Column(name = "ordem_entrega_item_id")
    private Long ordemEntregaItemId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade_retornada", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeRetornada;

    @Enumerated(EnumType.STRING)
    @Column(name = "condicao_fisica", nullable = false, length = 30)
    private CondicaoFisicaRetorno condicaoFisica = CondicaoFisicaRetorno.AGUARDANDO_AVALIACAO;

    @Enumerated(EnumType.STRING)
    @Column(name = "acao_destino", nullable = false, length = 30)
    private AcaoDestinoRetorno acaoDestino = AcaoDestinoRetorno.AGUARDANDO_AVALIACAO;

    @Column(name = "estoque_movimentacao_id")
    private Long estoqueMovimentacaoId;

    @Column(name = "devolucao_autorizada_por_usuario_id")
    private Long devolucaoAutorizadaPorUsuarioId;

    @Column(length = 500)
    private String observacao;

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
        if (condicaoFisica == null) {
            condicaoFisica = CondicaoFisicaRetorno.AGUARDANDO_AVALIACAO;
        }
        if (acaoDestino == null) {
            acaoDestino = AcaoDestinoRetorno.AGUARDANDO_AVALIACAO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaRetornoItem that)) return false;
        return idLogisticaRetornoItem != null
                && Objects.equals(idLogisticaRetornoItem, that.idLogisticaRetornoItem);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
