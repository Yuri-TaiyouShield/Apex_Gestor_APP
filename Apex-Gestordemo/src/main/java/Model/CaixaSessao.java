package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.envers.Audited;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Audited
@Table(name = "Caixa_Sessao")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class CaixaSessao {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_caixa_sessao")
    private Long idCaixaSessao;

    @Column(name = "operador_login", nullable = false, length = 80)
    private String operadorLogin;

    @Column(name = "empresa_id")
    private Long empresaId;

    @Column(name = "filial_id")
    private Long filialId;

    @Column(name = "operacao_filial_id")
    private Long operacaoFilialId;

    @Column(name = "terminal_id")
    private Long terminalId;

    @Column(name = "terminal_nome", length = 80)
    private String terminalNome;

    @Column(name = "aberto_por", length = 80)
    private String abertoPor;

    @Column(name = "fechado_por", length = 80)
    private String fechadoPor;

    @Column(name = "caixa_aberto_unico")
    private Integer caixaAbertoUnico;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CaixaStatus status;

    @Column(name = "saldo_inicial", nullable = false, precision = 12, scale = 2)
    private BigDecimal saldoInicial;

    @Column(name = "valor_troco_inicial", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorTrocoInicial = BigDecimal.ZERO;

    @Column(name = "total_vendas", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalVendas;

    @Column(name = "total_vendas_dinheiro", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalVendasDinheiro = BigDecimal.ZERO;

    @Column(name = "total_vendas_pix", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalVendasPix = BigDecimal.ZERO;

    @Column(name = "total_vendas_cartao", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalVendasCartao = BigDecimal.ZERO;

    @Column(name = "total_vendas_outros", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalVendasOutros = BigDecimal.ZERO;

    @Column(name = "total_estornos", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalEstornos = BigDecimal.ZERO;

    @Column(name = "total_suprimentos", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalSuprimentos;

    @Column(name = "total_sangrias", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalSangrias;

    @Column(name = "saldo_final", precision = 12, scale = 2)
    private BigDecimal saldoFinal;

    @Column(name = "saldo_informado", precision = 12, scale = 2)
    private BigDecimal saldoInformado;

    @Column(name = "diferenca_fechamento", precision = 12, scale = 2)
    private BigDecimal diferencaFechamento;

    @Column(name = "conferido_dinheiro", precision = 12, scale = 2)
    private BigDecimal conferidoDinheiro;

    @Column(name = "conferido_pix", precision = 12, scale = 2)
    private BigDecimal conferidoPix;

    @Column(name = "conferido_cartao", precision = 12, scale = 2)
    private BigDecimal conferidoCartao;

    @Column(name = "conferido_outros", precision = 12, scale = 2)
    private BigDecimal conferidoOutros;

    @Column(name = "conferencia_confirmada", nullable = false)
    private boolean conferenciaConfirmada = false;

    @Column(name = "justificativa_fechamento", length = 500)
    private String justificativaFechamento;

    @Column(name = "observacao_abertura", length = 255)
    private String observacaoAbertura;

    @Column(name = "aberto_em", nullable = false)
    private LocalDateTime abertoEm;

    @Column(name = "fechado_em")
    private LocalDateTime fechadoEm;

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
        CaixaSessao that = (CaixaSessao) o;
        return getIdCaixaSessao() != null && Objects.equals(getIdCaixaSessao(), that.getIdCaixaSessao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
