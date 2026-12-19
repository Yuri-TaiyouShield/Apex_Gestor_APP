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
        name = "orcamento_versao",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_orc_versao_num", columnNames = {"orcamento_id", "numero_versao"})
        },
        indexes = {
                @Index(name = "idx_orc_versao_tenant_status", columnList = "empresa_id, filial_id, status, orcamento_id")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class OrcamentoVersao {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orcamento_versao")
    private Long idOrcamentoVersao;

    @Column(name = "orcamento_id", nullable = false)
    private Long orcamentoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "numero_versao", nullable = false)
    private Integer numeroVersao;

    @Column(name = "versao_origem_id")
    private Long versaoOrigemId;

    @Column(name = "rotulo_versao", nullable = false, length = 64)
    private String rotuloVersao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private StatusVersaoOrcamento status = StatusVersaoOrcamento.RASCUNHO;

    @Column(name = "justificativa_revisao", length = 500)
    private String justificativaRevisao;

    @Column(name = "total_receitas_orcadas", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalReceitasOrcadas = BigDecimal.ZERO;

    @Column(name = "total_deducoes_orcadas", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalDeducoesOrcadas = BigDecimal.ZERO;

    @Column(name = "total_cmv_orcado", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalCmvOrcado = BigDecimal.ZERO;

    @Column(name = "total_despesas_orcadas", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalDespesasOrcadas = BigDecimal.ZERO;

    @Column(name = "total_investimentos_orcados", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalInvestimentosOrcados = BigDecimal.ZERO;

    @Column(name = "resultado_liquido_orcado", nullable = false, precision = 15, scale = 2)
    private BigDecimal resultadoLiquidoOrcado = BigDecimal.ZERO;

    @Column(name = "margem_liquida_orcada_pct", nullable = false, precision = 7, scale = 2)
    private BigDecimal margemLiquidaOrcadaPct = BigDecimal.ZERO;

    @Column(name = "snapshot_hash", length = 64)
    private String snapshotHash;

    @Column(name = "snapshot_json", columnDefinition = "LONGTEXT")
    private String snapshotJson;

    @Column(name = "submetido_por_usuario_id")
    private Long submetidoPorUsuarioId;

    @Column(name = "submetido_por", length = 80)
    private String submetidoPor;

    @Column(name = "submetido_em")
    private LocalDateTime submetidoEm;

    @Column(name = "aprovado_por_usuario_id")
    private Long aprovadoPorUsuarioId;

    @Column(name = "aprovado_por", length = 80)
    private String aprovadoPor;

    @Column(name = "aprovado_em")
    private LocalDateTime aprovadoEm;

    @Column(name = "criado_por_usuario_id")
    private Long criadoPorUsuarioId;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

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
        if (status == null) {
            status = StatusVersaoOrcamento.RASCUNHO;
        }
        if (totalReceitasOrcadas == null) {
            totalReceitasOrcadas = BigDecimal.ZERO;
        }
        if (totalDeducoesOrcadas == null) {
            totalDeducoesOrcadas = BigDecimal.ZERO;
        }
        if (totalCmvOrcado == null) {
            totalCmvOrcado = BigDecimal.ZERO;
        }
        if (totalDespesasOrcadas == null) {
            totalDespesasOrcadas = BigDecimal.ZERO;
        }
        if (totalInvestimentosOrcados == null) {
            totalInvestimentosOrcados = BigDecimal.ZERO;
        }
        if (resultadoLiquidoOrcado == null) {
            resultadoLiquidoOrcado = BigDecimal.ZERO;
        }
        if (margemLiquidaOrcadaPct == null) {
            margemLiquidaOrcadaPct = BigDecimal.ZERO;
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
        OrcamentoVersao that = (OrcamentoVersao) o;
        return getIdOrcamentoVersao() != null && Objects.equals(getIdOrcamentoVersao(), that.getIdOrcamentoVersao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
