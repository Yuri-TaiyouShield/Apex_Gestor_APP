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
@Table(name = "produto_fornecedor", uniqueConstraints = {
        @UniqueConstraint(name = "uk_prod_forn_tenant_cod",
                columnNames = {"empresa_id", "filial_id", "fornecedor_id", "codigo_fornecedor"})
}, indexes = {
        @Index(name = "idx_prod_forn_produto", columnList = "empresa_id, filial_id, produto_id")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ProdutoFornecedor {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_produto_fornecedor")
    private Long idProdutoFornecedor;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fornecedor_id", nullable = false)
    private Fornecedor fornecedor;

    @Column(name = "codigo_fornecedor", nullable = false, length = 60)
    private String codigoFornecedor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(name = "unidade_compra", length = 20)
    private String unidadeCompra;

    @Column(name = "unidade_estoque", length = 20)
    private String unidadeEstoque;

    @Column(name = "fator_conversao", nullable = false, precision = 14, scale = 4)
    private BigDecimal fatorConversao = BigDecimal.ONE;

    @Column(name = "ultimo_custo", precision = 14, scale = 4)
    private BigDecimal ultimoCusto;

    @Column(name = "ultima_compra_em")
    private LocalDateTime ultimaCompraEm;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "atualizado_por", length = 80)
    private String atualizadoPor;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (atualizadoEm == null) {
            atualizadoEm = now;
        }
        if (fatorConversao == null) {
            fatorConversao = BigDecimal.ONE;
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
        ProdutoFornecedor that = (ProdutoFornecedor) o;
        return getIdProdutoFornecedor() != null && Objects.equals(getIdProdutoFornecedor(), that.getIdProdutoFornecedor());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
