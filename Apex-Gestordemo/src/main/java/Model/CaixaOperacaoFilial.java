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
@Table(name = "caixa_operacao_filial", uniqueConstraints = {
        @UniqueConstraint(name = "uk_caixa_op_filial_aberta", columnNames = {"empresa_id", "filial_id", "operacao_aberta_unica"})
})
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class CaixaOperacaoFilial {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_caixa_operacao")
    private Long idCaixaOperacao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "filial_cnpj", length = 18)
    private String filialCnpj;

    @Column(name = "operacao_aberta_unica")
    private Integer operacaoAbertaUnica;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private CaixaOperacaoStatus status;

    @Column(name = "aberto_por", nullable = false, length = 80)
    private String abertoPor;

    @Column(name = "aberto_em", nullable = false)
    private LocalDateTime abertoEm;

    @Column(name = "fechado_por", length = 80)
    private String fechadoPor;

    @Column(name = "fechado_em")
    private LocalDateTime fechadoEm;

    @Column(name = "total_esperado_dinheiro", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalEsperadoDinheiro = BigDecimal.ZERO;

    @Column(name = "total_esperado_pix", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalEsperadoPix = BigDecimal.ZERO;

    @Column(name = "total_esperado_cartao", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalEsperadoCartao = BigDecimal.ZERO;

    @Column(name = "total_esperado_outros", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalEsperadoOutros = BigDecimal.ZERO;

    @Column(name = "total_conferido_dinheiro", precision = 12, scale = 2)
    private BigDecimal totalConferidoDinheiro;

    @Column(name = "total_conferido_pix", precision = 12, scale = 2)
    private BigDecimal totalConferidoPix;

    @Column(name = "total_conferido_cartao", precision = 12, scale = 2)
    private BigDecimal totalConferidoCartao;

    @Column(name = "total_conferido_outros", precision = 12, scale = 2)
    private BigDecimal totalConferidoOutros;

    @Column(name = "total_diferenca", precision = 12, scale = 2)
    private BigDecimal totalDiferenca;

    @Column(name = "conferencia_confirmada", nullable = false)
    private boolean conferenciaConfirmada = false;

    @Column(name = "justificativa_fechamento", length = 500)
    private String justificativaFechamento;

    @Column(length = 500)
    private String observacao;

    @Version
    @Column(nullable = false)
    private Long version;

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
        CaixaOperacaoFilial that = (CaixaOperacaoFilial) o;
        return getIdCaixaOperacao() != null && Objects.equals(getIdCaixaOperacao(), that.getIdCaixaOperacao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
