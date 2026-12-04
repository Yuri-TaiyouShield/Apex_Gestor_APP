package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "Consentimento_Privacidade")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ConsentimentoPrivacidade {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_consentimento")
    private Long idConsentimento;

    @Column(name = "titular_id", nullable = false, length = 80)
    private String titularId;

    @Column(name = "tipo_titular", nullable = false, length = 40)
    private String tipoTitular;

    @Column(name = "documento_hash", length = 128)
    private String documentoHash;

    @Column(nullable = false, length = 120)
    private String finalidade;

    @Column(name = "versao_termo", nullable = false, length = 20)
    private String versaoTermo;

    @Column(nullable = false, length = 40)
    private String origem;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "aceito_em", nullable = false)
    private LocalDateTime aceitoEm;

    @Column(name = "revogado_em")
    private LocalDateTime revogadoEm;

    private Long empresaId;
    private Long filialId;

    @PrePersist
    public void prePersist() {
        if (aceitoEm == null) {
            aceitoEm = LocalDateTime.now();
        }
        if (status == null || status.isBlank()) {
            status = "ATIVO";
        }
    }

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
        ConsentimentoPrivacidade that = (ConsentimentoPrivacidade) o;
        return getIdConsentimento() != null && Objects.equals(getIdConsentimento(), that.getIdConsentimento());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
