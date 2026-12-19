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
import java.time.LocalDateTime;
import org.hibernate.envers.Audited;

/**
 * Cabecalho de planejamento de forecast financeiro multiempresa e multifilial.
 */
@Entity
@Audited
@Table(
        name = "forecast_planejamento",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_fc_plan_codigo", columnNames = {"empresa_id", "filial_id", "codigo"}),
                @UniqueConstraint(name = "uk_fc_plan_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(
                        name = "idx_fc_plan_tenant_ano",
                        columnList = "empresa_id, filial_id, ano_referencia, ativo"),
                @Index(name = "idx_fc_plan_orc_ref", columnList = "orcamento_referencia_id")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ForecastPlanejamento {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_forecast_planejamento")
    private Long idForecastPlanejamento;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "escopo_multifilial", nullable = false)
    private boolean escopoMultifilial = false;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 140)
    private String nome;

    @Column(length = 500)
    private String descricao;

    @Column(name = "ano_referencia", nullable = false)
    private Integer anoReferencia;

    @Column(name = "horizonte_meses_padrao", nullable = false)
    private Integer horizonteMesesPadrao = 12;

    @Column(name = "centro_custo_padrao_id")
    private Long centroCustoPadraoId;

    @Column(name = "orcamento_referencia_id")
    private Long orcamentoReferenciaId;

    @Column(name = "versao_publicada_id")
    private Long versaoPublicadaId;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_por_usuario_id")
    private Long criadoPorUsuarioId;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_por", length = 80)
    private String atualizadoPor;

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
        if (horizonteMesesPadrao == null) {
            horizonteMesesPadrao = 12;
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
        ForecastPlanejamento that = (ForecastPlanejamento) o;
        return getIdForecastPlanejamento() != null && Objects.equals(getIdForecastPlanejamento(), that.getIdForecastPlanejamento());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
