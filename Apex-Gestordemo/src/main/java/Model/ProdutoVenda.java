package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import java.math.BigDecimal;

@Entity
@Audited
@Table(name = "produto_venda")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ProdutoVenda {

    @ToString.Include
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
    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidade;
    @Column(name = "unidade_venda", length = 10)
    private String unidadeVenda;
    @Column(name = "fator_conversao_venda", nullable = false, precision = 18, scale = 6)
    private BigDecimal fatorConversaoVenda = BigDecimal.ONE;
    @Column(name = "quantidade_estoque_baixada", precision = 15, scale = 4)
    private BigDecimal quantidadeEstoqueBaixada;
    @Column(name = "preco_unitario", nullable = false, precision = 10, scale = 2)
    private BigDecimal precoUnitario;
    @Column(name = "custo_unitario", nullable = false, precision = 15, scale = 4)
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
    @Column(name = "modalidade_entrega", length = 30)
    private String modalidadeEntrega;
    @Column(name = "qtd_retirada_imediata", nullable = false, precision = 15, scale = 4)
    private BigDecimal qtdRetiradaImediata = BigDecimal.ZERO;
    @Column(name = "qtd_retirada_expedicao", nullable = false, precision = 15, scale = 4)
    private BigDecimal qtdRetiradaExpedicao = BigDecimal.ZERO;
    @Column(name = "qtd_entrega_domicilio", nullable = false, precision = 15, scale = 4)
    private BigDecimal qtdEntregaDomicilio = BigDecimal.ZERO;

    @Override
    public final boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null) {
            return false;
        }
        Class<?> oEffectiveClass = o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : o.getClass();
        Class<?> thisEffectiveClass = this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : this.getClass();
        if (thisEffectiveClass != oEffectiveClass) {
            return false;
        }
        ProdutoVenda that = (ProdutoVenda) o;
        return getId() != null && Objects.equals(getId(), that.getId());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
