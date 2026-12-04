package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "exportacao_contabil_lote", indexes = {
        @Index(name = "idx_exp_contabil_tenant", columnList = "empresa_id, filial_id, competencia_ano_mes, tipo_exportacao")
})
@Getter
@Setter
@NoArgsConstructor
public class ExportacaoContabilLote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_exportacao")
    private Long idExportacao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "tipo_exportacao", nullable = false, length = 32)
    private String tipoExportacao;

    @Column(name = "competencia_ano_mes", nullable = false, length = 7)
    private String competenciaAnoMes;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "total_documentos", nullable = false)
    private Integer totalDocumentos = 0;

    @Column(name = "total_alertas_validacao", nullable = false)
    private Integer totalAlertasValidacao = 0;

    @Column(name = "relatorio_validacao_json", columnDefinition = "TEXT")
    private String relatorioValidacaoJson;

    @Column(name = "arquivo_sha256", length = 64)
    private String arquivoSha256;

    @Column(name = "gerado_por", nullable = false, length = 80)
    private String geradoPor;

    @Column(name = "gerado_em", nullable = false)
    private LocalDateTime geradoEm;

    @PrePersist
    void prePersist() {
        if (geradoEm == null) {
            geradoEm = LocalDateTime.now();
        }
    }
}
