package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "data_erasure_log")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class DataErasureLog {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_data_erasure_log")
    private Long idDataErasureLog;

    @Column(name = "titular_hash", nullable = false, length = 128)
    private String titularHash;

    @Column(nullable = false, length = 120)
    private String motivo;

    @Column(name = "operador_login", length = 80)
    private String operadorLogin;

    @Column(name = "executado_em", nullable = false)
    private LocalDateTime executadoEm;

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
        DataErasureLog that = (DataErasureLog) o;
        return getIdDataErasureLog() != null && Objects.equals(getIdDataErasureLog(), that.getIdDataErasureLog());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
