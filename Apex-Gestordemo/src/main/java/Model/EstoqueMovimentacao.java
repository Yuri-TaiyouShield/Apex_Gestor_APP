package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "Estoque_Movimentacao")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class EstoqueMovimentacao {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_movimentacao")
    private Long idMovimentacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoMovimentacaoEstoque tipo;

    @Column(nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "saldo_anterior", nullable = false, precision = 15, scale = 4)
    private BigDecimal saldoAnterior;

    @Column(name = "saldo_posterior", nullable = false, precision = 15, scale = 4)
    private BigDecimal saldoPosterior;

    @Column(name = "unidade_movimentacao", length = 10)
    private String unidadeMovimentacao;

    @Column(name = "fator_conversao", nullable = false, precision = 18, scale = 6)
    private BigDecimal fatorConversao = BigDecimal.ONE;

    @Column(name = "referencia_tipo", length = 60)
    private String referenciaTipo;

    @Column(name = "referencia_id")
    private Long referenciaId;

    @Column(length = 255)
    private String motivo;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "filial_id")
    private Long filialId;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "custo_unitario", precision = 15, scale = 4)
    private BigDecimal custoUnitario;

    @Column(name = "custo_medio_anterior", precision = 15, scale = 4)
    private BigDecimal custoMedioAnterior;

    @Column(name = "custo_medio_posterior", precision = 15, scale = 4)
    private BigDecimal custoMedioPosterior;

    @Column(name = "valor_total_custo", precision = 15, scale = 2)
    private BigDecimal valorTotalCusto;

    @Column(name = "filial_destino_id")
    private Long filialDestinoId;

    @Column(name = "produto_destino_id")
    private Long produtoDestinoId;

    @Column(name = "movimentacao_relacionada_id")
    private Long movimentacaoRelacionadaId;

    @Column(nullable = false)
    private boolean estornada = false;

    @Column(name = "estornada_em")
    private LocalDateTime estornadaEm;

    @Column(name = "estornada_por_usuario_id")
    private Long estornadaPorUsuarioId;

    @PrePersist
    void prePersist() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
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
        EstoqueMovimentacao that = (EstoqueMovimentacao) o;
        return getIdMovimentacao() != null && Objects.equals(getIdMovimentacao(), that.getIdMovimentacao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
