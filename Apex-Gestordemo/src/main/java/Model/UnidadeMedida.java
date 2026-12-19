package Model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;

@Entity
@Table(name = "unidade_medida", uniqueConstraints = {
    @UniqueConstraint(name = "uk_unidade_medida_tenant_codigo", columnNames = {"empresa_id", "filial_id", "codigo"})
}, indexes = {
    @Index(name = "idx_unidade_medida_codigo", columnList = "codigo, ativo")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class UnidadeMedida {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_unidade_medida")
    private Long idUnidadeMedida;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "filial_id")
    private Long filialId;

    @ToString.Include
    @Column(nullable = false, length = 10)
    private String codigo;

    @Column(nullable = false, length = 60)
    private String descricao;

    @Column(name = "codigo_sefaz", length = 10)
    private String codigoSefaz;

    @Column(name = "permite_fracionado", nullable = false)
    private boolean permiteFracionado = false;

    @Column(name = "casas_decimais", nullable = false)
    private int casasDecimais = 0;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
        if (version == null) {
            version = 0L;
        }
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = LocalDateTime.now();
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
        UnidadeMedida that = (UnidadeMedida) o;
        return getIdUnidadeMedida() != null && Objects.equals(getIdUnidadeMedida(), that.getIdUnidadeMedida());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
