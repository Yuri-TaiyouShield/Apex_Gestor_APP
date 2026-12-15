package com.apexgestor.comercial.entrega;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;

@Entity
@Table(
        name = "entrega_pedido_item",
        indexes = {
                @Index(name = "idx_entrega_item_pedido", columnList = "entrega_id")
        })
public class EntregaPedidoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_entrega_pedido_item")
    private Long idEntregaPedidoItem;

    @Column(name = "entrega_id", nullable = false)
    private Long entregaId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "produto_id")
    private Long produtoId;

    @Column(name = "descricao_item", nullable = false, length = 180)
    private String descricaoItem;

    @Column(name = "unidade_medida", nullable = false, length = 12)
    private String unidadeMedida = "UN";

    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "quantidade_entregue", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeEntregue = BigDecimal.ZERO;

    @PrePersist
    void onCreate() {
        if (quantidadeEntregue == null) {
            quantidadeEntregue = BigDecimal.ZERO;
        }
    }

    public Long getIdEntregaPedidoItem() {
        return idEntregaPedidoItem;
    }

    public void setIdEntregaPedidoItem(Long idEntregaPedidoItem) {
        this.idEntregaPedidoItem = idEntregaPedidoItem;
    }

    public Long getEntregaId() {
        return entregaId;
    }

    public void setEntregaId(Long entregaId) {
        this.entregaId = entregaId;
    }

    public Long getEmpresaId() {
        return empresaId;
    }

    public void setEmpresaId(Long empresaId) {
        this.empresaId = empresaId;
    }

    public Long getFilialId() {
        return filialId;
    }

    public void setFilialId(Long filialId) {
        this.filialId = filialId;
    }

    public Long getProdutoId() {
        return produtoId;
    }

    public void setProdutoId(Long produtoId) {
        this.produtoId = produtoId;
    }

    public String getDescricaoItem() {
        return descricaoItem;
    }

    public void setDescricaoItem(String descricaoItem) {
        this.descricaoItem = descricaoItem;
    }

    public String getUnidadeMedida() {
        return unidadeMedida;
    }

    public void setUnidadeMedida(String unidadeMedida) {
        this.unidadeMedida = unidadeMedida;
    }

    public BigDecimal getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(BigDecimal quantidade) {
        this.quantidade = quantidade;
    }

    public BigDecimal getQuantidadeEntregue() {
        return quantidadeEntregue;
    }

    public void setQuantidadeEntregue(BigDecimal quantidadeEntregue) {
        this.quantidadeEntregue = quantidadeEntregue;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EntregaPedidoItem that)) {
            return false;
        }
        return idEntregaPedidoItem != null && Objects.equals(idEntregaPedidoItem, that.idEntregaPedidoItem);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
