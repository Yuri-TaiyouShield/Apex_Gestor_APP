package com.apexgestor.logistica.transporte;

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
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "logistica_evidencia_arquivo",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_log_evidencia_storage", columnNames = {"empresa_id", "storage_key"})
        })
@Getter
@Setter
@NoArgsConstructor
public class LogisticaEvidenciaArquivo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_logistica_evidencia_arquivo")
    private Long idLogisticaEvidenciaArquivo;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_evidencia", nullable = false, length = 30)
    private TipoEvidenciaArquivo tipoEvidencia;

    @Column(name = "referencia_tipo", length = 40)
    private String referenciaTipo;

    @Column(name = "referencia_id")
    private Long referenciaId;

    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(name = "nome_original", nullable = false, length = 180)
    private String nomeOriginal;

    @Column(name = "mime_type", nullable = false, length = 60)
    private String mimeType;

    @Column(name = "tamanho_bytes", nullable = false)
    private long tamanhoBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "retencao_ate")
    private LocalDateTime retencaoAte;

    @Column(name = "anonimizado_em")
    private LocalDateTime anonimizadoEm;

    @Column(name = "expurgado_em")
    private LocalDateTime expurgadoEm;

    @Column(name = "criado_por_usuario_id")
    private Long criadoPorUsuarioId;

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
        if (!(o instanceof LogisticaEvidenciaArquivo that)) return false;
        return idLogisticaEvidenciaArquivo != null
                && Objects.equals(idLogisticaEvidenciaArquivo, that.idLogisticaEvidenciaArquivo);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
