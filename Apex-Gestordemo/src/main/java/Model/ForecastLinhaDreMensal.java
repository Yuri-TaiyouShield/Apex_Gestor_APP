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
 * Linha mensal projetada na estrutura canonica da DRE gerencial de 17 linhas.
 */
@Entity
@Audited
@Table(
        name = "forecast_linha_dre_mensal",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fc_dre_mensal_chave",
                        columnNames = {
                                "forecast_versao_id",
                                "filial_alocacao_chave",
                                "centro_custo_chave",
                                "competencia_ano_mes",
                                "numero_linha"
                        })
        },
        indexes = {
                @Index(
                        name = "idx_fc_dre_versao_comp",
                        columnList = "forecast_versao_id, competencia_ano_mes, numero_linha"),
                @Index(
                        name = "idx_fc_dre_tenant_comp",
                        columnList = "empresa_id, filial_id, competencia_ano_mes")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ForecastLinhaDreMensal {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_forecast_linha_dre_mensal")
    private Long idForecastLinhaDreMensal;

    @Column(name = "forecast_versao_id", nullable = false)
    private Long forecastVersaoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "filial_alocacao_id")
    private Long filialAlocacaoId;

    @Column(name = "filial_alocacao_chave", nullable = false)
    private Long filialAlocacaoChave = 0L;

    @Column(name = "centro_custo_id")
    private Long centroCustoId;

    @Column(name = "centro_custo_chave", nullable = false)
    private Long centroCustoChave = 0L;

    @Column(name = "competencia_ano_mes", nullable = false, length = 7)
    private String competenciaAnoMes;

    @Column(name = "numero_linha", nullable = false)
    private Integer numeroLinha;

    @Column(name = "codigo_linha", nullable = false, length = 64)
    private String codigoLinha;

    @Column(name = "titulo_linha", nullable = false, length = 120)
    private String tituloLinha;

    @Column(name = "tipo_linha", nullable = false, length = 24)
    private String tipoLinha;

    @Column(name = "valor_realista", precision = 15, scale = 2)
    private BigDecimal valorRealista;

    @Column(name = "valor_otimista", precision = 15, scale = 2)
    private BigDecimal valorOtimista;

    @Column(name = "valor_pessimista", precision = 15, scale = 2)
    private BigDecimal valorPessimista;

    @Column(name = "valor_personalizado", precision = 15, scale = 2)
    private BigDecimal valorPersonalizado;

    @Column(name = "valor_orcado_ref", precision = 15, scale = 2)
    private BigDecimal valorOrcadoRef;

    @Column(name = "valor_realizado_ref", precision = 15, scale = 2)
    private BigDecimal valorRealizadoRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_solicitado", nullable = false, length = 40)
    private MetodoForecast metodoSolicitado;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_aplicado", nullable = false, length = 40)
    private MetodoForecast metodoAplicado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StatusConfiabilidadeIndicador confiabilidade = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;

    @Column(name = "base_historica_meses", nullable = false)
    private Integer baseHistoricaMeses = 0;

    @Column(name = "explicacao_calculo", length = 600)
    private String explicacaoCalculo;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        syncChaves();
        if (confiabilidade == null) {
            confiabilidade = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
        }
        if (baseHistoricaMeses == null) {
            baseHistoricaMeses = 0;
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
        filialAlocacaoChave = filialAlocacaoId == null ? 0L : filialAlocacaoId;
        centroCustoChave = centroCustoId == null ? 0L : centroCustoId;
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
        ForecastLinhaDreMensal that = (ForecastLinhaDreMensal) o;
        return getIdForecastLinhaDreMensal() != null && Objects.equals(getIdForecastLinhaDreMensal(), that.getIdForecastLinhaDreMensal());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
