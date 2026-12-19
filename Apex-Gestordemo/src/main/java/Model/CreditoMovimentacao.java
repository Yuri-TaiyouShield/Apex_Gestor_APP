package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "Credito_Movimentacao")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class CreditoMovimentacao {
    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_credito_movimentacao")
    private Long idCreditoMovimentacao;
    @Column(name = "credito_id", nullable = false)
    private Long creditoId;
    @Column(name = "venda_id")
    private Long vendaId;
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;
    @Column(name = "filial_id", nullable = false)
    private Long filialId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CreditoMovimentoTipo tipo;
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal valor;
    @Column(name = "usuario_login", length = 80)
    private String usuarioLogin;
    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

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
        CreditoMovimentacao that = (CreditoMovimentacao) o;
        return getIdCreditoMovimentacao() != null && Objects.equals(getIdCreditoMovimentacao(), that.getIdCreditoMovimentacao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
