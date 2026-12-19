package com.apexgestor.comercial.crediario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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
        name = "crediario_contrato",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_cred_contrato_tenant_num", columnNames = {"empresa_id", "filial_id", "numero_contrato"}),
                @UniqueConstraint(name = "uk_cred_contrato_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_cred_contrato_tenant_cli", columnList = "empresa_id, filial_id, cliente_id, status")
        })
public class CrediarioContrato {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_crediario_contrato")
    private Long idCrediarioContrato;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "numero_contrato", nullable = false, length = 40)
    private String numeroContrato;

    @Column(name = "limite_credito", nullable = false, precision = 15, scale = 2)
    private BigDecimal limiteCredito;

    @Enumerated(EnumType.STRING)
    @Column(name = "analise_credito", nullable = false, length = 60)
    private AnaliseCreditoStatus analiseCredito;

    @Column(name = "analise_score")
    private Integer analiseScore;

    @Column(name = "provedor_consulta", length = 40)
    private String provedorConsulta;

    @Column(name = "base_legal_lgpd", nullable = false, length = 120)
    private String baseLegalLgpd;

    @Column(name = "valor_principal", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorPrincipal;

    @Column(name = "valor_entrada", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorEntrada = BigDecimal.ZERO;

    @Column(name = "valor_financiado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorFinanciado;

    @Column(name = "quantidade_parcelas", nullable = false)
    private Integer quantidadeParcelas;

    @Column(name = "taxa_juros_mensal_pct", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxaJurosMensalPct = BigDecimal.ZERO;

    @Column(name = "juros_mora", nullable = false, precision = 7, scale = 4)
    private BigDecimal jurosMora = new BigDecimal("1.0000");

    @Column(name = "multa_atraso", nullable = false, precision = 7, scale = 4)
    private BigDecimal multaAtraso = new BigDecimal("2.0000");

    @Column(name = "valor_total_contrato", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotalContrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CrediarioContratoStatus status = CrediarioContratoStatus.ATIVO;

    @Column(name = "renegociacao_ref_id")
    private Long renegociacaoRefId;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(length = 500)
    private String observacao;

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
        if (status == null) {
            status = CrediarioContratoStatus.ATIVO;
        }
        if (valorEntrada == null) {
            valorEntrada = BigDecimal.ZERO;
        }
        if (taxaJurosMensalPct == null) {
            taxaJurosMensalPct = BigDecimal.ZERO;
        }
        if (jurosMora == null) {
            jurosMora = new BigDecimal("1.0000");
        }
        if (multaAtraso == null) {
            multaAtraso = new BigDecimal("2.0000");
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdCrediarioContrato() {
        return idCrediarioContrato;
    }

    public void setIdCrediarioContrato(Long idCrediarioContrato) {
        this.idCrediarioContrato = idCrediarioContrato;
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

    public Long getVendaId() {
        return vendaId;
    }

    public void setVendaId(Long vendaId) {
        this.vendaId = vendaId;
    }

    public String getNumeroContrato() {
        return numeroContrato;
    }

    public void setNumeroContrato(String numeroContrato) {
        this.numeroContrato = numeroContrato;
    }

    public BigDecimal getLimiteCredito() {
        return limiteCredito;
    }

    public void setLimiteCredito(BigDecimal limiteCredito) {
        this.limiteCredito = limiteCredito;
    }

    public AnaliseCreditoStatus getAnaliseCredito() {
        return analiseCredito;
    }

    public void setAnaliseCredito(AnaliseCreditoStatus analiseCredito) {
        this.analiseCredito = analiseCredito;
    }

    public Integer getAnaliseScore() {
        return analiseScore;
    }

    public void setAnaliseScore(Integer analiseScore) {
        this.analiseScore = analiseScore;
    }

    public String getProvedorConsulta() {
        return provedorConsulta;
    }

    public void setProvedorConsulta(String provedorConsulta) {
        this.provedorConsulta = provedorConsulta;
    }

    public String getBaseLegalLgpd() {
        return baseLegalLgpd;
    }

    public void setBaseLegalLgpd(String baseLegalLgpd) {
        this.baseLegalLgpd = baseLegalLgpd;
    }

    public BigDecimal getValorPrincipal() {
        return valorPrincipal;
    }

    public void setValorPrincipal(BigDecimal valorPrincipal) {
        this.valorPrincipal = valorPrincipal;
    }

    public BigDecimal getValorEntrada() {
        return valorEntrada;
    }

    public void setValorEntrada(BigDecimal valorEntrada) {
        this.valorEntrada = valorEntrada;
    }

    public BigDecimal getValorFinanciado() {
        return valorFinanciado;
    }

    public void setValorFinanciado(BigDecimal valorFinanciado) {
        this.valorFinanciado = valorFinanciado;
    }

    public Integer getQuantidadeParcelas() {
        return quantidadeParcelas;
    }

    public void setQuantidadeParcelas(Integer quantidadeParcelas) {
        this.quantidadeParcelas = quantidadeParcelas;
    }

    public BigDecimal getTaxaJurosMensalPct() {
        return taxaJurosMensalPct;
    }

    public void setTaxaJurosMensalPct(BigDecimal taxaJurosMensalPct) {
        this.taxaJurosMensalPct = taxaJurosMensalPct;
    }

    public BigDecimal getJurosMora() {
        return jurosMora;
    }

    public void setJurosMora(BigDecimal jurosMora) {
        this.jurosMora = jurosMora;
    }

    public BigDecimal getMultaAtraso() {
        return multaAtraso;
    }

    public void setMultaAtraso(BigDecimal multaAtraso) {
        this.multaAtraso = multaAtraso;
    }

    public BigDecimal getValorTotalContrato() {
        return valorTotalContrato;
    }

    public void setValorTotalContrato(BigDecimal valorTotalContrato) {
        this.valorTotalContrato = valorTotalContrato;
    }

    public CrediarioContratoStatus getStatus() {
        return status;
    }

    public void setStatus(CrediarioContratoStatus status) {
        this.status = status;
    }

    public Long getRenegociacaoRefId() {
        return renegociacaoRefId;
    }

    public void setRenegociacaoRefId(Long renegociacaoRefId) {
        this.renegociacaoRefId = renegociacaoRefId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getObservacao() {
        return observacao;
    }

    public void setObservacao(String observacao) {
        this.observacao = observacao;
    }

    public String getCriadoPor() {
        return criadoPor;
    }

    public void setCriadoPor(String criadoPor) {
        this.criadoPor = criadoPor;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(LocalDateTime criadoEm) {
        this.criadoEm = criadoEm;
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
        if (!(o instanceof CrediarioContrato that)) {
            return false;
        }
        return idCrediarioContrato != null && Objects.equals(idCrediarioContrato, that.idCrediarioContrato);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
