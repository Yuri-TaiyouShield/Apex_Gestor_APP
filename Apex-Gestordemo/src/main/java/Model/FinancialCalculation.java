package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import org.hibernate.envers.Audited;

import java.time.LocalDateTime;

@Entity
@Audited
@Table(name = "financial_calculation", indexes = {
        @Index(name = "idx_fin_calc_tipo_data", columnList = "tipo_calculo, criado_em"),
        @Index(name = "idx_fin_calc_ator", columnList = "ator_login")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class FinancialCalculation {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_financial_calculation")
    private Long idFinancialCalculation;

    @Column(name = "tipo_calculo", nullable = false, length = 60)
    private String tipoCalculo;

    @Column(name = "ator_login", nullable = false, length = 120)
    private String atorLogin;

    @Column(name = "input_hash", nullable = false, length = 128)
    private String inputHash;

    @Column(name = "input_snapshot", nullable = false, columnDefinition = "TEXT")
    private String inputSnapshot;

    @Column(name = "resultado_snapshot", nullable = false, columnDefinition = "TEXT")
    private String resultadoSnapshot;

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
        FinancialCalculation that = (FinancialCalculation) o;
        return getIdFinancialCalculation() != null && Objects.equals(getIdFinancialCalculation(), that.getIdFinancialCalculation());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
