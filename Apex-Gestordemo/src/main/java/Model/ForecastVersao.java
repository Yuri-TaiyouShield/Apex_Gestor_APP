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
 * Versao versionavel e imutavel apos publicacao do planejamento de forecast.
 */
@Entity
@Audited
@Table(
        name = "forecast_versao",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fc_versao_num",
                        columnNames = {"forecast_planejamento_id", "numero_versao"}),
                @UniqueConstraint(
                        name = "uk_fc_versao_idemp",
                        columnNames = {"empresa_id", "forecast_planejamento_id", "idempotency_key"}),
                @UniqueConstraint(
                        name = "uk_fc_versao_pub_idemp",
                        columnNames = {"empresa_id", "forecast_planejamento_id", "publicacao_idempotency_key"})
        },
        indexes = {
                @Index(
                        name = "idx_fc_versao_plan_status",
                        columnList = "forecast_planejamento_id, status, cenario, numero_versao"),
                @Index(
                        name = "idx_fc_versao_tenant_status",
                        columnList = "empresa_id, filial_id, status, gerado_em")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ForecastVersao {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_forecast_versao")
    private Long idForecastVersao;

    @Column(name = "forecast_planejamento_id", nullable = false)
    private Long forecastPlanejamentoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "numero_versao", nullable = false)
    private Integer numeroVersao;

    @Column(name = "versao_origem_id")
    private Long versaoOrigemId;

    @Column(name = "orcamento_versao_ref_id")
    private Long orcamentoVersaoRefId;

    @Column(name = "rotulo_versao", nullable = false, length = 64)
    private String rotuloVersao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TipoCenarioForecast cenario = TipoCenarioForecast.REALISTA;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private StatusVersaoForecast status = StatusVersaoForecast.RASCUNHO;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_principal", nullable = false, length = 40)
    private MetodoForecast metodoPrincipal = MetodoForecast.MEDIA_MOVEL;

    @Column(name = "meses_historico_analisados", nullable = false)
    private Integer mesesHistoricoAnalisados = 6;

    @Column(name = "horizonte_meses", nullable = false)
    private Integer horizonteMeses = 12;

    @Column(name = "competencia_inicio", nullable = false, length = 7)
    private String competenciaInicio;

    @Column(name = "competencia_fim", nullable = false, length = 7)
    private String competenciaFim;

    @Column(name = "data_base_corte", nullable = false, length = 7)
    private String dataBaseCorte;

    @Column(name = "permitir_rebaixamento_metodo", nullable = false)
    private boolean permitirRebaixamentoMetodo = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "confiabilidade_geral", nullable = false, length = 32)
    private StatusConfiabilidadeIndicador confiabilidadeGeral = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;

    @Column(name = "limitacoes_json", columnDefinition = "LONGTEXT")
    private String limitacoesJson;

    @Column(name = "premissas_cenario_json", columnDefinition = "LONGTEXT")
    private String premissasCenarioJson;

    @Column(length = 500)
    private String observacoes;

    @Column(name = "receita_bruta_projetada", precision = 19, scale = 2)
    private BigDecimal receitaBrutaProjetada;

    @Column(name = "deducoes_projetadas", precision = 19, scale = 2)
    private BigDecimal deducoesProjetadas;

    @Column(name = "receita_liquida_projetada", precision = 19, scale = 2)
    private BigDecimal receitaLiquidaProjetada;

    @Column(name = "cmv_projetado", precision = 19, scale = 2)
    private BigDecimal cmvProjetado;

    @Column(name = "despesas_projetadas", precision = 19, scale = 2)
    private BigDecimal despesasProjetadas;

    @Column(name = "resultado_operacional_projetado", precision = 19, scale = 2)
    private BigDecimal resultadoOperacionalProjetado;

    @Column(name = "lucro_liquido_projetado", precision = 19, scale = 2)
    private BigDecimal lucroLiquidoProjetado;

    @Column(name = "margem_liquida_projetada_pct", precision = 12, scale = 4)
    private BigDecimal margemLiquidaProjetadaPct;

    @Column(name = "geracao_caixa_acumulada", precision = 19, scale = 2)
    private BigDecimal geracaoCaixaAcumulada;

    @Column(name = "saldo_caixa_final_projetado", precision = 19, scale = 2)
    private BigDecimal saldoCaixaFinalProjetado;

    @Column(name = "ncg_final_projetada", precision = 19, scale = 2)
    private BigDecimal ncgFinalProjetada;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;

    @Column(name = "publicacao_idempotency_key", length = 128)
    private String publicacaoIdempotencyKey;

    @Column(name = "publicacao_idempotency_hash", length = 64)
    private String publicacaoIdempotencyHash;

    @Column(name = "usuario_gerador_id")
    private Long usuarioGeradorId;

    @Column(name = "usuario_gerador_login", length = 80)
    private String usuarioGeradorLogin;

    @Column(name = "gerado_em", nullable = false)
    private LocalDateTime geradoEm;

    @Column(name = "publicado_por_usuario_id")
    private Long publicadoPorUsuarioId;

    @Column(name = "publicado_por_login", length = 80)
    private String publicadoPorLogin;

    @Column(name = "publicado_em")
    private LocalDateTime publicadoEm;

    @Column(name = "snapshot_hash_sha256", length = 64)
    private String snapshotHashSha256;

    @Column(name = "snapshot_json", columnDefinition = "LONGTEXT")
    private String snapshotJson;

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
        if (geradoEm == null) {
            geradoEm = now;
        }
        if (cenario == null) {
            cenario = TipoCenarioForecast.REALISTA;
        }
        if (status == null) {
            status = StatusVersaoForecast.RASCUNHO;
        }
        if (metodoPrincipal == null) {
            metodoPrincipal = MetodoForecast.MEDIA_MOVEL;
        }
        if (confiabilidadeGeral == null) {
            confiabilidadeGeral = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        }
        if (mesesHistoricoAnalisados == null) {
            mesesHistoricoAnalisados = 6;
        }
        if (horizonteMeses == null) {
            horizonteMeses = 12;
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
        ForecastVersao that = (ForecastVersao) o;
        return getIdForecastVersao() != null && Objects.equals(getIdForecastVersao(), that.getIdForecastVersao());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
