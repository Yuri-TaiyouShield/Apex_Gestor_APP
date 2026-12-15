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

/**
 * Premissa auditavel vinculada a uma versao de forecast, preservando justificativa e autoria.
 */
@Entity
@Audited
@Table(
        name = "forecast_premissa",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fc_premissa_dim",
                        columnNames = {
                                "forecast_versao_id",
                                "categoria_driver",
                                "escopo",
                                "target_codigo_chave",
                                "filial_alocacao_chave",
                                "plano_conta_chave",
                                "centro_custo_chave",
                                "competencia_chave"
                        })
        },
        indexes = {
                @Index(
                        name = "idx_fc_prem_versao_ativo",
                        columnList = "forecast_versao_id, ativo, ordem_aplicacao"),
                @Index(
                        name = "idx_fc_prem_tenant_escopo",
                        columnList = "empresa_id, filial_id, escopo, categoria_driver")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ForecastPremissa {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_forecast_premissa")
    private Long idForecastPremissa;

    @Column(name = "forecast_versao_id", nullable = false)
    private Long forecastVersaoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Enumerated(EnumType.STRING)
    @Column(name = "categoria_driver", nullable = false, length = 48)
    private CategoriaPremissaForecast categoriaDriver;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private EscopoPremissaForecast escopo;

    @Column(name = "target_codigo", length = 64)
    private String targetCodigo;

    @Column(name = "target_codigo_chave", nullable = false, length = 64)
    private String targetCodigoChave = "";

    @Column(name = "filial_alocacao_id")
    private Long filialAlocacaoId;

    @Column(name = "filial_alocacao_chave", nullable = false)
    private Long filialAlocacaoChave = 0L;

    @Column(name = "plano_conta_id")
    private Long planoContaId;

    @Column(name = "plano_conta_chave", nullable = false)
    private Long planoContaChave = 0L;

    @Column(name = "centro_custo_id")
    private Long centroCustoId;

    @Column(name = "centro_custo_chave", nullable = false)
    private Long centroCustoChave = 0L;

    @Column(name = "competencia_ano_mes", length = 7)
    private String competenciaAnoMes;

    @Column(name = "competencia_chave", nullable = false, length = 7)
    private String competenciaChave = "";

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_associado", length = 40)
    private MetodoForecast metodoAssociado;

    @Column(name = "janela_movel")
    private Integer janelaMovel;

    @Enumerated(EnumType.STRING)
    @Column(name = "modo_crescimento", length = 24)
    private ModoCrescimentoForecast modoCrescimento;

    @Column(name = "estabilizar_tendencia")
    private Boolean estabilizarTendencia;

    @Column(name = "valor_percentual", precision = 12, scale = 4)
    private BigDecimal valorPercentual;

    @Column(name = "valor_absoluto", precision = 15, scale = 2)
    private BigDecimal valorAbsoluto;

    @Column(name = "fator_multiplicador", nullable = false, precision = 12, scale = 4)
    private BigDecimal fatorMultiplicador = BigDecimal.ONE;

    @Column(nullable = false, length = 32)
    private String origem = "MANUAL_GESTOR";

    @Column(nullable = false, length = 600)
    private String justificativa;

    @Column(name = "ordem_aplicacao", nullable = false)
    private Integer ordemAplicacao = 100;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_por_usuario_id")
    private Long criadoPorUsuarioId;

    @Column(name = "criado_por_login", nullable = false, length = 80)
    private String criadoPorLogin;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_por_login", length = 80)
    private String atualizadoPorLogin;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        syncChaves();
        if (fatorMultiplicador == null) {
            fatorMultiplicador = BigDecimal.ONE;
        }
        if (origem == null || origem.isBlank()) {
            origem = "MANUAL_GESTOR";
        }
        if (ordemAplicacao == null) {
            ordemAplicacao = 100;
        }
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
        if (version == null) {
            version = 0L;
        }
    }

    @PreUpdate
    void preUpdate() {
        syncChaves();
        atualizadoEm = LocalDateTime.now();
    }

    private void syncChaves() {
        targetCodigoChave = targetCodigo == null ? "" : targetCodigo;
        filialAlocacaoChave = filialAlocacaoId == null ? 0L : filialAlocacaoId;
        planoContaChave = planoContaId == null ? 0L : planoContaId;
        centroCustoChave = centroCustoId == null ? 0L : centroCustoId;
        competenciaChave = competenciaAnoMes == null ? "" : competenciaAnoMes;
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
        ForecastPremissa that = (ForecastPremissa) o;
        return getIdForecastPremissa() != null && Objects.equals(getIdForecastPremissa(), that.getIdForecastPremissa());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
