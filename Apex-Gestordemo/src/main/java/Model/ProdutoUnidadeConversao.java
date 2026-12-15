package Model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;

@Entity
@Table(name = "produto_unidade_conversao", uniqueConstraints = {
    @UniqueConstraint(name = "uk_prod_conv_tenant_ctx", columnNames = {"empresa_id", "filial_id", "produto_id", "unidade_origem", "contexto"})
}, indexes = {
    @Index(name = "idx_prod_conv_produto", columnList = "empresa_id, filial_id, produto_id, contexto, ativo"),
    @Index(name = "idx_prod_conv_barras", columnList = "empresa_id, filial_id, codigo_barras_embalagem")
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ProdutoUnidadeConversao {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_produto_unidade_conversao")
    private Long idProdutoUnidadeConversao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @ToString.Include
    @Column(name = "unidade_origem", nullable = false, length = 10)
    private String unidadeOrigem;

    @ToString.Include
    @Column(name = "unidade_destino", nullable = false, length = 10)
    private String unidadeDestino;

    @ToString.Include
    @Column(nullable = false, length = 20)
    private String contexto;

    @Column(name = "fator_conversao", nullable = false, precision = 18, scale = 6)
    private BigDecimal fatorConversao;

    @Column(name = "codigo_barras_embalagem", length = 32)
    private String codigoBarrasEmbalagem;

    @Column(name = "preco_venda_especifico", precision = 12, scale = 2)
    private BigDecimal precoVendaEspecifico;

    @Column(name = "padrao_contexto", nullable = false)
    private boolean padraoContexto = false;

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
        ProdutoUnidadeConversao that = (ProdutoUnidadeConversao) o;
        return getIdProdutoUnidadeConversao() != null
                && Objects.equals(getIdProdutoUnidadeConversao(), that.getIdProdutoUnidadeConversao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
