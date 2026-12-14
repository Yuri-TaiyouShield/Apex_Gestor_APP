package com.apexgestor.logistica.ordem;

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
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "logistica_ordem_documento")
@Getter
@Setter
@NoArgsConstructor
public class LogisticaOrdemDocumento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_ordem_documento")
    private Long idLogisticaOrdemDocumento;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "ordem_entrega_id", nullable = false)
    private Long ordemEntregaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 30)
    private TipoDocumentoOrdem tipoDocumento;

    @Column(name = "referencia_id")
    private Long referenciaId;

    @Column(name = "numero_documento", length = 64)
    private String numeroDocumento;

    @Column(name = "chave_acesso", length = 64)
    private String chaveAcesso;

    @Column(length = 255)
    private String observacao;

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
        if (!(o instanceof LogisticaOrdemDocumento that)) return false;
        return idLogisticaOrdemDocumento != null
                && Objects.equals(idLogisticaOrdemDocumento, that.idLogisticaOrdemDocumento);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
