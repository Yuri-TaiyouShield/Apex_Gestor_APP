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
 * Projecao mensal de fluxo de caixa e evolucao de NCG separada da receita de competencia.
 */
@Entity
@Audited
@Table(
        name = "forecast_fluxo_ncg_mensal",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_fc_fluxo_ncg_chave",
                        columnNames = {"forecast_versao_id", "filial_alocacao_chave", "competencia_ano_mes"})
        },
        indexes = {
                @Index(
                        name = "idx_fc_fluxo_versao_comp",
                        columnList = "forecast_versao_id, competencia_ano_mes"),
                @Index(
                        name = "idx_fc_fluxo_tenant_comp",
                        columnList = "empresa_id, filial_id, competencia_ano_mes")
        })
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
public class ForecastFluxoNcgMensal {

    @ToString.Include
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_forecast_fluxo_ncg_mensal")
    private Long idForecastFluxoNcgMensal;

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

    @Column(name = "competencia_ano_mes", nullable = false, length = 7)
    private String competenciaAnoMes;

    @Column(name = "receita_competencia_ref", precision = 15, scale = 2)
    private BigDecimal receitaCompetenciaRef;

    @Column(name = "recebimentos_previstos_titulos", nullable = false, precision = 15, scale = 2)
    private BigDecimal recebimentosPrevistosTitulos = BigDecimal.ZERO;

    @Column(name = "recebimentos_projetados_novas_vendas", nullable = false, precision = 15, scale = 2)
    private BigDecimal recebimentosProjetadosNovasVendas = BigDecimal.ZERO;

    @Column(name = "recebimentos_projetados_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal recebimentosProjetadosTotal = BigDecimal.ZERO;

    @Column(name = "pagamentos_previstos_titulos", nullable = false, precision = 15, scale = 2)
    private BigDecimal pagamentosPrevistosTitulos = BigDecimal.ZERO;

    @Column(name = "pagamentos_projetados_novos_custos", nullable = false, precision = 15, scale = 2)
    private BigDecimal pagamentosProjetadosNovosCustos = BigDecimal.ZERO;

    @Column(name = "pagamentos_projetados_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal pagamentosProjetadosTotal = BigDecimal.ZERO;

    @Column(name = "geracao_liquida_caixa_projetada", nullable = false, precision = 15, scale = 2)
    private BigDecimal geracaoLiquidaCaixaProjetada = BigDecimal.ZERO;

    @Column(name = "saldo_caixa_projetado_inicial", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldoCaixaProjetadoInicial = BigDecimal.ZERO;

    @Column(name = "saldo_caixa_projetado_final", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldoCaixaProjetadoFinal = BigDecimal.ZERO;

    @Column(name = "pmr_projetado", precision = 12, scale = 4)
    private BigDecimal pmrProjetado;

    @Column(name = "pme_projetado", precision = 12, scale = 4)
    private BigDecimal pmeProjetado;

    @Column(name = "pmp_projetado", precision = 12, scale = 4)
    private BigDecimal pmpProjetado;

    @Column(name = "ciclo_financeiro_projetado", precision = 12, scale = 4)
    private BigDecimal cicloFinanceiroProjetado;

    @Column(name = "contas_receber_projetado", precision = 15, scale = 2)
    private BigDecimal contasReceberProjetado;

    @Column(name = "estoques_projetado", precision = 15, scale = 2)
    private BigDecimal estoquesProjetado;

    @Column(name = "fornecedores_projetado", precision = 15, scale = 2)
    private BigDecimal fornecedoresProjetado;

    @Column(name = "ncg_projetada", precision = 15, scale = 2)
    private BigDecimal ncgProjetada;

    @Column(name = "variacao_ncg", precision = 15, scale = 2)
    private BigDecimal variacaoNcg;

    @Column(name = "cgl_projetado", precision = 15, scale = 2)
    private BigDecimal cglProjetado;

    @Column(name = "saldo_tesouraria_projetado", precision = 15, scale = 2)
    private BigDecimal saldoTesourariaProjetado;

    @Column(name = "risco_capital_giro", nullable = false, length = 32)
    private String riscoCapitalGiro = "EQUILIBRADO";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private StatusConfiabilidadeIndicador confiabilidade = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;

    @Column(name = "observacao_calculo", length = 500)
    private String observacaoCalculo;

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
        if (riscoCapitalGiro == null || riscoCapitalGiro.isBlank()) {
            riscoCapitalGiro = "EQUILIBRADO";
        }
        if (confiabilidade == null) {
            confiabilidade = StatusConfiabilidadeIndicador.SIMULADO_OU_PROJETADO;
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
        ForecastFluxoNcgMensal that = (ForecastFluxoNcgMensal) o;
        return getIdForecastFluxoNcgMensal() != null && Objects.equals(getIdForecastFluxoNcgMensal(), that.getIdForecastFluxoNcgMensal());
    }

    @Override
    public final int hashCode() {
        return this instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass().hashCode()
                : getClass().hashCode();
    }
}
