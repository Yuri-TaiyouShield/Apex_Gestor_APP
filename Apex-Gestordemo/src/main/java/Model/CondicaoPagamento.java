package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "Condicoes_Pagamento")
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class CondicaoPagamento {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_condicao_pagamento")
    private Long idCondicaoPagamento;

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(name = "tipo_pagamento", nullable = false, length = 40)
    private String tipoPagamento;

    @Column(name = "quantidade_parcelas", nullable = false)
    private Integer quantidadeParcelas;

    @Column(name = "prazo_dias", nullable = false)
    private Integer prazoDias;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal percentual;

    @Column(length = 255)
    private String restricoes;

    @Column(nullable = false)
    private Integer status;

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
        CondicaoPagamento that = (CondicaoPagamento) o;
        return getIdCondicaoPagamento() != null && Objects.equals(getIdCondicaoPagamento(), that.getIdCondicaoPagamento());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
