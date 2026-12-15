package com.apexgestor.comercial.crediario;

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
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "crediario_limite_cliente",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_crediario_limite_tenant_cli", columnNames = {"empresa_id", "filial_id", "cliente_id"})
        })
public class CrediarioLimiteCliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_crediario_limite")
    private Long idCrediarioLimite;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "limite_credito", nullable = false, precision = 15, scale = 2)
    private BigDecimal limiteCredito = BigDecimal.ZERO;

    @Column(name = "saldo_devedor_utilizado", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldoDevedorUtilizado = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean bloqueado = false;

    @Column(name = "motivo_bloqueio", length = 255)
    private String motivoBloqueio;

    @Column(name = "bloqueado_por", length = 80)
    private String bloqueadoPor;

    @Column(name = "bloqueado_em")
    private LocalDateTime bloqueadoEm;

    @Column(name = "ultima_analise_score")
    private Integer ultimaAnaliseScore;

    @Column(name = "ultima_analise_status", length = 40)
    private String ultimaAnaliseStatus;

    @Column(name = "ultima_analise_provedor", length = 40)
    private String ultimaAnaliseProvedor;

    @Column(name = "base_legal_lgpd", length = 120)
    private String baseLegalLgpd;

    @Column(name = "ultima_analise_em")
    private LocalDateTime ultimaAnaliseEm;

    @Column(name = "atualizado_por", length = 80)
    private String atualizadoPor;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    @PreUpdate
    void touch() {
        atualizadoEm = LocalDateTime.now();
        if (limiteCredito == null) {
            limiteCredito = BigDecimal.ZERO;
        }
        if (saldoDevedorUtilizado == null) {
            saldoDevedorUtilizado = BigDecimal.ZERO;
        }
    }

    public Long getIdCrediarioLimite() {
        return idCrediarioLimite;
    }

    public void setIdCrediarioLimite(Long idCrediarioLimite) {
        this.idCrediarioLimite = idCrediarioLimite;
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

    public Long getClienteId() {
        return clienteId;
    }

    public void setClienteId(Long clienteId) {
        this.clienteId = clienteId;
    }

    public BigDecimal getLimiteCredito() {
        return limiteCredito;
    }

    public void setLimiteCredito(BigDecimal limiteCredito) {
        this.limiteCredito = limiteCredito;
    }

    public BigDecimal getSaldoDevedorUtilizado() {
        return saldoDevedorUtilizado;
    }

    public void setSaldoDevedorUtilizado(BigDecimal saldoDevedorUtilizado) {
        this.saldoDevedorUtilizado = saldoDevedorUtilizado;
    }

    public boolean isBloqueado() {
        return bloqueado;
    }

    public void setBloqueado(boolean bloqueado) {
        this.bloqueado = bloqueado;
    }

    public String getMotivoBloqueio() {
        return motivoBloqueio;
    }

    public void setMotivoBloqueio(String motivoBloqueio) {
        this.motivoBloqueio = motivoBloqueio;
    }

    public String getBloqueadoPor() {
        return bloqueadoPor;
    }

    public void setBloqueadoPor(String bloqueadoPor) {
        this.bloqueadoPor = bloqueadoPor;
    }

    public LocalDateTime getBloqueadoEm() {
        return bloqueadoEm;
    }

    public void setBloqueadoEm(LocalDateTime bloqueadoEm) {
        this.bloqueadoEm = bloqueadoEm;
    }

    public Integer getUltimaAnaliseScore() {
        return ultimaAnaliseScore;
    }

    public void setUltimaAnaliseScore(Integer ultimaAnaliseScore) {
        this.ultimaAnaliseScore = ultimaAnaliseScore;
    }

    public String getUltimaAnaliseStatus() {
        return ultimaAnaliseStatus;
    }

    public void setUltimaAnaliseStatus(String ultimaAnaliseStatus) {
        this.ultimaAnaliseStatus = ultimaAnaliseStatus;
    }

    public String getUltimaAnaliseProvedor() {
        return ultimaAnaliseProvedor;
    }

    public void setUltimaAnaliseProvedor(String ultimaAnaliseProvedor) {
        this.ultimaAnaliseProvedor = ultimaAnaliseProvedor;
    }

    public String getBaseLegalLgpd() {
        return baseLegalLgpd;
    }

    public void setBaseLegalLgpd(String baseLegalLgpd) {
        this.baseLegalLgpd = baseLegalLgpd;
    }

    public LocalDateTime getUltimaAnaliseEm() {
        return ultimaAnaliseEm;
    }

    public void setUltimaAnaliseEm(LocalDateTime ultimaAnaliseEm) {
        this.ultimaAnaliseEm = ultimaAnaliseEm;
    }

    public String getAtualizadoPor() {
        return atualizadoPor;
    }

    public void setAtualizadoPor(String atualizadoPor) {
        this.atualizadoPor = atualizadoPor;
    }

    public LocalDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public void setAtualizadoEm(LocalDateTime atualizadoEm) {
        this.atualizadoEm = atualizadoEm;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CrediarioLimiteCliente that)) {
            return false;
        }
        return idCrediarioLimite != null && Objects.equals(idCrediarioLimite, that.idCrediarioLimite);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
