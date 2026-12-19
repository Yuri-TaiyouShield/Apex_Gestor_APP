package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "financial_audit_event", indexes = {
        @Index(name = "idx_fin_audit_alvo", columnList = "alvo_tipo, alvo_id"),
        @Index(name = "idx_fin_audit_evento_data", columnList = "tipo_evento, criado_em"),
        @Index(name = "idx_fin_audit_ator", columnList = "ator_login")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class FinancialAuditEvent {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_financial_audit_event")
    private Long idFinancialAuditEvent;

    @Column(name = "tipo_evento", nullable = false, length = 80)
    private String tipoEvento;

    @Column(name = "alvo_tipo", nullable = false, length = 80)
    private String alvoTipo;

    @Column(name = "alvo_id")
    private Long alvoId;

    @Column(name = "ator_login", nullable = false, length = 120)
    private String atorLogin;

    @Column(name = "valor_anterior", length = 255)
    private String valorAnterior;

    @Column(name = "valor_novo", length = 255)
    private String valorNovo;

    @Column(name = "metadados", columnDefinition = "TEXT")
    private String metadados;

    @Column(name = "metadados_hash", length = 128)
    private String metadadosHash;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "filial_id")
    private Long filialId;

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
        FinancialAuditEvent that = (FinancialAuditEvent) o;
        return getIdFinancialAuditEvent() != null && Objects.equals(getIdFinancialAuditEvent(), that.getIdFinancialAuditEvent());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
