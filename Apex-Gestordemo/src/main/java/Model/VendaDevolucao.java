package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Audited
@Table(name = "Venda_Devolucao")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class VendaDevolucao {
    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venda_devolucao")
    private Long idVendaDevolucao;
    @Column(name = "venda_original_id", nullable = false)
    private Long vendaOriginalId;
    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;
    @Column(name = "filial_id", nullable = false)
    private Long filialId;
    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;
    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TipoDevolucao tipo;
    @Column(nullable = false, length = 255)
    private String motivo;
    @Column(name = "valor_ajuste", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorAjuste;
    @Column(name = "criado_por", length = 80)
    private String criadoPor;
    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;
    @NotAudited
    @OneToMany(mappedBy = "devolucao", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<VendaDevolucaoItem> itens = new ArrayList<>();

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
        VendaDevolucao that = (VendaDevolucao) o;
        return getIdVendaDevolucao() != null && Objects.equals(getIdVendaDevolucao(), that.getIdVendaDevolucao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
