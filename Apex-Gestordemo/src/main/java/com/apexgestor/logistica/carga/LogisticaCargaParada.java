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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_carga_parada",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_carga_parada_ordem", columnNames = {"carga_id", "ordem_entrega_id"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaCargaParada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_carga_parada")
    private Long idLogisticaCargaParada;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "carga_id", nullable = false)
    private Long cargaId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Column(name = "sequencia_entrega_fifo", nullable = false)
    private int sequenciaEntregaFifo;

    @Column(name = "ordem_carregamento_lifo", nullable = false)
    private int ordemCarregamentoLifo;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "endereco_resumo", length = 500)
    private String enderecoResumo;

    @Column(name = "horario_previsto")
    private LocalTime horarioPrevisto;

    @Column(nullable = false)
    private int prioridade = 100;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_parada", nullable = false, length = 30)
    private ParadaStatus statusParada = ParadaStatus.PENDENTE;

    @Column(nullable = false)
    private boolean carregada = false;

    @Column(name = "chegada_em")
    private LocalDateTime chegadaEm;

    @Column(name = "concluida_em")
    private LocalDateTime concluidaEm;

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
        if (statusParada == null) {
            statusParada = ParadaStatus.PENDENTE;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof LogisticaCargaParada that)) return false;
        return idLogisticaCargaParada != null
                && Objects.equals(idLogisticaCargaParada, that.idLogisticaCargaParada);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
