package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "consent_audit")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ConsentAudit {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_consent_audit")
    private Long idConsentAudit;

    @Column(name = "titular_id", length = 80)
    private String titularId;

    @Column(name = "tipo_titular", nullable = false, length = 30)
    private String tipoTitular;

    @Column(name = "documento_hash", length = 128)
    private String documentoHash;

    @Column(nullable = false, length = 40)
    private String versao;

    @Column(name = "aceito_em", nullable = false)
    private LocalDateTime aceitoEm;

    @Column(nullable = false, length = 40)
    private String canal;

    @Column(name = "ip_hash", length = 128)
    private String ipHash;

    @Column(name = "user_agent_hash", length = 128)
    private String userAgentHash;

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
        ConsentAudit that = (ConsentAudit) o;
        return getIdConsentAudit() != null && Objects.equals(getIdConsentAudit(), that.getIdConsentAudit());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
