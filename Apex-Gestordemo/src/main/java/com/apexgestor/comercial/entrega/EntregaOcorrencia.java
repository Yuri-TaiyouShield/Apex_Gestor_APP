package com.apexgestor.comercial.entrega;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "entrega_ocorrencia",
        indexes = {
                @Index(name = "idx_entrega_ocorr_entrega", columnList = "entrega_id, ocorrido_em")
        })
public class EntregaOcorrencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_entrega_ocorrencia")
    private Long idEntregaOcorrencia;

    @Column(name = "entrega_id", nullable = false)
    private Long entregaId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EntregaOcorrenciaTipo tipo;

    @Column(nullable = false, length = 500)
    private String descricao;

    @Column(name = "quantidade_afetada", precision = 15, scale = 4)
    private BigDecimal quantidadeAfetada;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "registrado_por", length = 80)
    private String registradoPor;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "ocorrido_em", nullable = false)
    private LocalDateTime ocorridoEm;

    @PrePersist
    void onCreate() {
        if (ocorridoEm == null) {
            ocorridoEm = LocalDateTime.now();
        }
    }

    public Long getIdEntregaOcorrencia() {
        return idEntregaOcorrencia;
    }

    public void setIdEntregaOcorrencia(Long idEntregaOcorrencia) {
        this.idEntregaOcorrencia = idEntregaOcorrencia;
    }

    public Long getEntregaId() {
        return entregaId;
    }

    public void setEntregaId(Long entregaId) {
        this.entregaId = entregaId;
    }

    public Long getEmpresaId() {
        return empresaId;
    }

    public void setEmpresaId(Long empresaId) {
        this.empresaId = empresaId;
    }

    public Long getFilialId() {
        return filialId;
    }

    public void setFilialId(Long filialId) {
        this.filialId = filialId;
    }

    public EntregaOcorrenciaTipo getTipo() {
        return tipo;
    }

    public void setTipo(EntregaOcorrenciaTipo tipo) {
        this.tipo = tipo;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public BigDecimal getQuantidadeAfetada() {
        return quantidadeAfetada;
    }

    public void setQuantidadeAfetada(BigDecimal quantidadeAfetada) {
        this.quantidadeAfetada = quantidadeAfetada;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public String getRegistradoPor() {
        return registradoPor;
    }

    public void setRegistradoPor(String registradoPor) {
        this.registradoPor = registradoPor;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public LocalDateTime getOcorridoEm() {
        return ocorridoEm;
    }

    public void setOcorridoEm(LocalDateTime ocorridoEm) {
        this.ocorridoEm = ocorridoEm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof EntregaOcorrencia that)) {
            return false;
        }
        return idEntregaOcorrencia != null && Objects.equals(idEntregaOcorrencia, that.idEntregaOcorrencia);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
