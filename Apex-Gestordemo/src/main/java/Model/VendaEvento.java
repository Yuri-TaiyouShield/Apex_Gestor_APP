package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "Venda_Evento")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class VendaEvento {
    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venda_evento")
    private Long idVendaEvento;
    @Column(name = "venda_id", nullable = false)
    private Long vendaId;
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;
    @Column(name = "filial_id", nullable = false)
    private Long filialId;
    @Column(nullable = false, length = 40)
    private String evento;
    @Column(name = "status_anterior", length = 24)
    private String statusAnterior;
    @Column(name = "status_novo", length = 24)
    private String statusNovo;
    @Column(length = 255)
    private String motivo;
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
        VendaEvento that = (VendaEvento) o;
        return getIdVendaEvento() != null && Objects.equals(getIdVendaEvento(), that.getIdVendaEvento());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
