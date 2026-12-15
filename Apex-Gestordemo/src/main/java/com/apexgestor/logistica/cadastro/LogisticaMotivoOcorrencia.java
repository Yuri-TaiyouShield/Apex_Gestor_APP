package com.apexgestor.logistica.cadastro;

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
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_motivo_ocorrencia",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_motivo_ocorr_cod", columnNames = {"empresa_id", "filial_id", "codigo"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaMotivoOcorrencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_motivo_ocorrencia")
    private Long idLogisticaMotivoOcorrencia;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 160)
    private String descricao;

    @Column(nullable = false, length = 30)
    private String categoria = "ENTREGA";

    @Column(name = "exige_foto", nullable = false)
    private boolean exigeFoto = false;

    @Column(name = "permite_reagendamento", nullable = false)
    private boolean permiteReagendamento = true;

    @Column(name = "gera_estorno_estoque", nullable = false)
    private boolean geraEstornoEstoque = false;

    @Column(nullable = false)
    private boolean ativo = true;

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
        if (!(o instanceof LogisticaMotivoOcorrencia that)) return false;
        return idLogisticaMotivoOcorrencia != null
                && Objects.equals(idLogisticaMotivoOcorrencia, that.idLogisticaMotivoOcorrencia);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
