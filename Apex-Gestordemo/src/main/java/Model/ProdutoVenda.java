package Model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.envers.Audited;
import java.math.BigDecimal;

@Entity
@Audited
@Table(name = "produto_venda")
@Data
public class ProdutoVenda {

    @EmbeddedId
    private ProdutoVendaId id;
    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("produtoId")
    @JoinColumn(name = "produto_id")
    private Produto produto;
    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("vendaId")
    @JoinColumn(name = "venda_id")
    private Venda venda;
    @Column(nullable = false)
    private int quantidade;
    @Column(name = "preco_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal precoUnitario;
    @Column(name = "custo_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal custoUnitario;
    @Column(name = "preco_total", precision = 10, scale = 2)
    private BigDecimal precoTotal;
    @Column(name = "valor_bruto", precision = 12, scale = 2)
    private BigDecimal valorBruto;
    @Column(name = "desconto_tipo", length = 20)
    private String descontoTipo;
    @Column(name = "desconto_percentual", precision = 7, scale = 4)
    private BigDecimal descontoPercentual;
    @Column(name = "desconto_valor", precision = 12, scale = 2)
    private BigDecimal descontoValor;
}
