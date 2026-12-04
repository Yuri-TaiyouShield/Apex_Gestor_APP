package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.envers.Audited;

@Entity
@Audited
@Table(name = "Credito_Cliente")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class CreditoCliente {
    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_credito")
    private Long idCredito;
    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;
    @Column(name = "venda_origem_id", nullable = false)
    private Long vendaOrigemId;
    @Column(name = "devolucao_id", nullable = false)
    private Long devolucaoId;
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;
    @Column(name = "filial_id", nullable = false)
    private Long filialId;
    @Column(name = "valor_original", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorOriginal;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal saldo;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CreditoStatus status;
    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;
    @Version
    @Column(nullable = false)
    private Long version;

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
        CreditoCliente that = (CreditoCliente) o;
        return getIdCredito() != null && Objects.equals(getIdCredito(), that.getIdCredito());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
