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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_motorista",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_motorista_cpf", columnNames = {"empresa_id", "filial_id", "cpf"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaMotorista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_motorista")
    private Long idLogisticaMotorista;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 18)
    private String cpf;

    @Column(nullable = false, length = 24)
    private String cnh;

    @Column(name = "categoria_cnh", nullable = false, length = 10)
    private String categoriaCnh;

    @Column(name = "validade_cnh", nullable = false)
    private LocalDate validadeCnh;

    @Column(length = 20)
    private String telefone;

    @Column(nullable = false, length = 30)
    private String status = "DISPONIVEL";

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
        if (!(o instanceof LogisticaMotorista that)) return false;
        return idLogisticaMotorista != null && Objects.equals(idLogisticaMotorista, that.idLogisticaMotorista);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
