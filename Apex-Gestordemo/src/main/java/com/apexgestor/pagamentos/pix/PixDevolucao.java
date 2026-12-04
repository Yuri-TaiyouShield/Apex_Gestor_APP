package com.apexgestor.pagamentos.pix;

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
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "pix_devolucao",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_pix_devolucao_tenant_ext", columnNames = {"empresa_id", "filial_id", "devolucao_id_externo"}),
                @UniqueConstraint(name = "uk_pix_devolucao_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_pix_devolucao_cobranca", columnList = "pix_cobranca_id")
        })
public class PixDevolucao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pix_devolucao")
    private Long idPixDevolucao;

    @Column(name = "pix_cobranca_id", nullable = false)
    private Long pixCobrancaId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "devolucao_id_externo", nullable = false, length = 64)
    private String devolucaoIdExterno;

    @Column(name = "rtr_id", length = 64)
    private String rtrId;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(length = 255)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PixDevolucaoStatus status = PixDevolucaoStatus.PENDENTE;

    @Column(name = "solicitado_por", length = 80)
    private String solicitadoPor;

    @Column(name = "solicitado_em", nullable = false)
    private LocalDateTime solicitadoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    @PrePersist
    void onCreate() {
        if (solicitadoEm == null) {
            solicitadoEm = LocalDateTime.now();
        }
        if (status == null) {
            status = PixDevolucaoStatus.PENDENTE;
        }
    }

    public Long getIdPixDevolucao() {
        return idPixDevolucao;
    }

    public void setIdPixDevolucao(Long idPixDevolucao) {
        this.idPixDevolucao = idPixDevolucao;
    }

    public Long getPixCobrancaId() {
        return pixCobrancaId;
    }

    public void setPixCobrancaId(Long pixCobrancaId) {
        this.pixCobrancaId = pixCobrancaId;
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

    public String getDevolucaoIdExterno() {
        return devolucaoIdExterno;
    }

    public void setDevolucaoIdExterno(String devolucaoIdExterno) {
        this.devolucaoIdExterno = devolucaoIdExterno;
    }

    public String getRtrId() {
        return rtrId;
    }

    public void setRtrId(String rtrId) {
        this.rtrId = rtrId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public PixDevolucaoStatus getStatus() {
        return status;
    }

    public void setStatus(PixDevolucaoStatus status) {
        this.status = status;
    }

    public String getSolicitadoPor() {
        return solicitadoPor;
    }

    public void setSolicitadoPor(String solicitadoPor) {
        this.solicitadoPor = solicitadoPor;
    }

    public LocalDateTime getSolicitadoEm() {
        return solicitadoEm;
    }

    public void setSolicitadoEm(LocalDateTime solicitadoEm) {
        this.solicitadoEm = solicitadoEm;
    }

    public LocalDateTime getConcluidoEm() {
        return concluidoEm;
    }

    public void setConcluidoEm(LocalDateTime concluidoEm) {
        this.concluidoEm = concluidoEm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof PixDevolucao that)) {
            return false;
        }
        return idPixDevolucao != null && Objects.equals(idPixDevolucao, that.idPixDevolucao);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
