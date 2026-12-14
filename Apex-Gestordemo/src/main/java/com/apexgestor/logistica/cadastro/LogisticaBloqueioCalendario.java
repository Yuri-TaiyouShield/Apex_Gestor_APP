package com.apexgestor.logistica.cadastro;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_bloqueio_calendario")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaBloqueioCalendario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_bloqueio_calendario")
    private Long idLogisticaBloqueioCalendario;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "data_bloqueio", nullable = false)
    private LocalDate dataBloqueio;

    @Column(name = "janela_id")
    private Long janelaId;

    @Column(name = "regiao_id")
    private Long regiaoId;

    @Column(nullable = false, length = 200)
    private String motivo;

    @Column(name = "tipo_bloqueio", nullable = false, length = 30)
    private String tipoBloqueio = "FERIADO";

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
        if (!(o instanceof LogisticaBloqueioCalendario that)) return false;
        return idLogisticaBloqueioCalendario != null
                && Objects.equals(idLogisticaBloqueioCalendario, that.idLogisticaBloqueioCalendario);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
