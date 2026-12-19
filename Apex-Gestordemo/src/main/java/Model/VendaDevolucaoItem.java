package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "Venda_Devolucao_Item")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class VendaDevolucaoItem {
    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venda_devolucao_item")
    private Long idVendaDevolucaoItem;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "devolucao_id", nullable = false)
    private VendaDevolucao devolucao;
    @Column(name = "produto_original_id", nullable = false)
    private Long produtoOriginalId;
    @Column(name = "produto_novo_id")
    private Long produtoNovoId;
    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidade;
    @Column(name = "valor_unitario", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorUnitario;
    @Column(name = "custo_unitario", precision = 15, scale = 4)
    private BigDecimal custoUnitario;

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
        VendaDevolucaoItem that = (VendaDevolucaoItem) o;
        return getIdVendaDevolucaoItem() != null && Objects.equals(getIdVendaDevolucaoItem(), that.getIdVendaDevolucaoItem());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
