package com.apexgestor.logistica.config;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_parametro_filial",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_param_filial", columnNames = {"empresa_id", "filial_id"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaParametroFilial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_parametro_filial")
    private Long idLogisticaParametroFilial;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "politica_estoque", nullable = false, length = 40)
    private String politicaEstoque = "BAIXA_CAIXA_COM_CUSTODIA";

    @Column(name = "reservar_pre_caixa", nullable = false)
    private boolean reservarPreCaixa = true;

    @Column(name = "exigir_conferencia_cega", nullable = false)
    private boolean exigirConferenciaCega = false;

    @Column(name = "exigir_sod_separacao_conferencia", nullable = false)
    private boolean exigirSodSeparacaoConferencia = true;

    @Column(name = "bloquear_sobrecarga_veiculo", nullable = false)
    private boolean bloquearSobrecargaVeiculo = true;

    @Column(name = "tolerancia_sobrecarga_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal toleranciaSobrecargaPct = BigDecimal.ZERO;

    @Column(name = "permitir_agendamento_parcial", nullable = false)
    private boolean permitirAgendamentoParcial = true;

    @Column(name = "prazo_minimo_horas_agendamento", nullable = false)
    private int prazoMinimoHorasAgendamento = 2;

    @Column(name = "prazo_validade_retirada_dias", nullable = false)
    private int prazoValidadeRetiradaDias = 7;

    @Column(name = "sla_separacao_minutos", nullable = false)
    private int slaSeparacaoMinutos = 120;

    @Column(name = "sla_expedicao_minutos", nullable = false)
    private int slaExpedicaoMinutos = 60;

    @Column(name = "peso_limite_retirada_imediata_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoLimiteRetiradaImediataKg = new BigDecimal("30.0000");

    @Column(name = "volume_limite_retirada_imediata_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeLimiteRetiradaImediataM3 = new BigDecimal("0.150000");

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
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaParametroFilial that)) return false;
        return idLogisticaParametroFilial != null
                && Objects.equals(idLogisticaParametroFilial, that.idLogisticaParametroFilial);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
