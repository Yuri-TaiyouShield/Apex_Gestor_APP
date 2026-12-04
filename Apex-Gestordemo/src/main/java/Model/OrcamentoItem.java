package Model;

import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.proxy.HibernateProxy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.envers.Audited;

@Entity
@Audited
@Table(
        name = "orcamento_item",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_orc_item_dimensao",
                        columnNames = {
                                "orcamento_versao_id",
                                "filial_alocacao_chave",
                                "plano_conta_id",
                                "centro_custo_chave",
                                "competencia_ano_mes"
                        })
        },
        indexes = {
                @Index(
                        name = "idx_orc_item_tenant_comp",
                        columnList = "empresa_id, filial_id, competencia_ano_mes, plano_conta_id")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class OrcamentoItem {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orcamento_item")
    private Long idOrcamentoItem;

    @Column(name = "orcamento_versao_id", nullable = false)
    private Long orcamentoVersaoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "filial_alocacao_id")
    private Long filialAlocacaoId;

    @Column(name = "filial_alocacao_chave", nullable = false)
    private Long filialAlocacaoChave = 0L;

    @Column(name = "plano_conta_id", nullable = false)
    private Long planoContaId;

    @Column(name = "centro_custo_id")
    private Long centroCustoId;

    @Column(name = "centro_custo_chave", nullable = false)
    private Long centroCustoChave = 0L;

    @Column(name = "competencia_ano_mes", nullable = false, length = 7)
    private String competenciaAnoMes;

    @Column(name = "valor_orcado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorOrcado = BigDecimal.ZERO;

    @Column(length = 400)
    private String observacao;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (atualizadoEm == null) {
            atualizadoEm = now;
        }
        filialAlocacaoChave = filialAlocacaoId == null ? 0L : filialAlocacaoId;
        centroCustoChave = centroCustoId == null ? 0L : centroCustoId;
        if (valorOrcado == null) {
            valorOrcado = BigDecimal.ZERO;
        }
        if (version == null) {
            version = 0L;
        }
    }

    @PreUpdate
    void preUpdate() {
        filialAlocacaoChave = filialAlocacaoId == null ? 0L : filialAlocacaoId;
        centroCustoChave = centroCustoId == null ? 0L : centroCustoId;
        if (valorOrcado == null) {
            valorOrcado = BigDecimal.ZERO;
        }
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
        OrcamentoItem that = (OrcamentoItem) o;
        return getIdOrcamentoItem() != null && Objects.equals(getIdOrcamentoItem(), that.getIdOrcamentoItem());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
