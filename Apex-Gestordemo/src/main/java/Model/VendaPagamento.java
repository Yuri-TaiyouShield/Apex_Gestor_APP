package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "venda_formas_pagamento")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class VendaPagamento {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_venda_pagamento")
    private Long idVendaPagamento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venda_id", nullable = false)
    private Venda venda;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "forma_pagamento_id", nullable = false)
    private FormaPagamento formaPagamento;

    @Column(name = "valor_pago", precision = 10, scale = 2)
    private BigDecimal valorPago;

    @Column(name = "numero_parcelas")
    private Integer numeroParcelas;

    @Column(name = "credito_id")
    private Long creditoId;

    @Column(nullable = false)
    private int ordem = 1;

    @Column(name = "status_pagamento", nullable = false, length = 30)
    private String statusPagamento = "RECEBIDO";

    @Column(name = "valor_troco", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorTroco = BigDecimal.ZERO;

    @Column(name = "taxa_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxaPercentual = BigDecimal.ZERO;

    @Column(name = "valor_taxa", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorTaxa = BigDecimal.ZERO;

    @Column(name = "valor_liquido", precision = 12, scale = 2)
    private BigDecimal valorLiquido;

    @Column(length = 40)
    private String bandeira;

    @Column(name = "codigo_autorizacao", length = 80)
    private String codigoAutorizacao;

    @Column(length = 80)
    private String nsu;

    @Column(name = "data_vencimento")
    private LocalDate dataVencimento;

    @Column(name = "registrado_por", length = 80)
    private String registradoPor;

    @Column(name = "registrado_em")
    private LocalDateTime registradoEm;

    @Column(length = 255)
    private String observacao;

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
        VendaPagamento that = (VendaPagamento) o;
        return getIdVendaPagamento() != null && Objects.equals(getIdVendaPagamento(), that.getIdVendaPagamento());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
