package Model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
@Getter
@Setter
@EqualsAndHashCode
@ToString
public class ProdutoVendaId implements Serializable {

    @Column(name = "produto_id")
    private Long produtoId;
    @Column(name = "venda_id")
    private Long vendaId;

    public ProdutoVendaId() {
    }

    public ProdutoVendaId(Long produtoId, Long vendaId) {
        this.produtoId = produtoId;
        this.vendaId = vendaId;
    }
}
