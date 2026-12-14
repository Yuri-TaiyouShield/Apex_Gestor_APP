package com.apexgestor.logistica.carga;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_carga",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_carga_romaneio", columnNames = {"empresa_id", "filial_id", "numero_romaneio"}),
                @UniqueConstraint(name = "uk_log_carga_manifesto", columnNames = {"empresa_id", "filial_id", "codigo_manifesto"}),
                @UniqueConstraint(name = "uk_log_carga_idemp", columnNames = {"empresa_id", "idempotency_key"}),
                @UniqueConstraint(name = "uk_log_carga_saida_idemp", columnNames = {"empresa_id", "saida_idempotency_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaCarga {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_carga")
    private Long idLogisticaCarga;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "numero_romaneio", nullable = false, length = 40)
    private String numeroRomaneio;

    @Column(name = "codigo_manifesto", nullable = false, length = 40)
    private String codigoManifesto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CargaStatus status = CargaStatus.PLANEJADA;

    @Column(name = "veiculo_id")
    private Long veiculoId;

    @Column(name = "motorista_id")
    private Long motoristaId;

    @Column(name = "rota_id")
    private Long rotaId;

    @Column(name = "regiao_id")
    private Long regiaoId;

    @Column(name = "data_programada", nullable = false)
    private LocalDate dataProgramada;

    @Column(name = "horario_previsto_saida")
    private LocalTime horarioPrevistoSaida;

    @Column(name = "peso_total_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal pesoTotalKg = BigDecimal.ZERO;

    @Column(name = "volume_total_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal volumeTotalM3 = BigDecimal.ZERO;

    @Column(name = "volumes_totais", nullable = false)
    private int volumesTotais = 0;

    @Column(name = "capacidade_peso_util_kg", nullable = false, precision = 12, scale = 4)
    private BigDecimal capacidadePesoUtilKg = BigDecimal.ZERO;

    @Column(name = "capacidade_volume_m3", nullable = false, precision = 12, scale = 6)
    private BigDecimal capacidadeVolumeM3 = BigDecimal.ZERO;

    @Column(name = "capacidade_volumes_max", nullable = false)
    private int capacidadeVolumesMax = 0;

    @Column(name = "sobrecarga_autorizada", nullable = false)
    private boolean sobrecargaAutorizada = false;

    @Column(name = "sobrecarga_justificativa", length = 500)
    private String sobrecargaJustificativa;

    @Column(name = "sobrecarga_autorizada_por_usuario_id")
    private Long sobrecargaAutorizadaPorUsuarioId;

    @Column(name = "reimpressoes_count", nullable = false)
    private int reimpressoesCount = 0;

    @Column(name = "saida_em")
    private LocalDateTime saidaEm;

    @Column(name = "saida_autorizada_por_usuario_id")
    private Long saidaAutorizadaPorUsuarioId;

    @Column(name = "saida_idempotency_key", length = 128)
    private String saidaIdempotencyKey;

    @Column(name = "encerrada_em")
    private LocalDateTime encerradaEm;

    @Column(length = 500)
    private String observacoes;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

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
        if (status == null) {
            status = CargaStatus.PLANEJADA;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaCarga that)) return false;
        return idLogisticaCarga != null && Objects.equals(idLogisticaCarga, that.idLogisticaCarga);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
