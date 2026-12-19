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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "crediario_parcela",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_cred_parcela_contrato_num", columnNames = {"contrato_id", "numero_parcela"})
        },
        indexes = {
                @Index(name = "idx_cred_parcela_tenant_venc", columnList = "empresa_id, filial_id, status, data_vencimento"),
                @Index(name = "idx_cred_parcela_cliente", columnList = "empresa_id, filial_id, cliente_id, status")
        })
public class CrediarioParcela {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_crediario_parcela")
    private Long idCrediarioParcela;

    @Column(name = "contrato_id", nullable = false)
    private Long contratoId;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "numero_parcela", nullable = false)
    private Integer numeroParcela;

    @Column(name = "total_parcelas", nullable = false)
    private Integer totalParcelas;

    @Column(name = "data_vencimento", nullable = false)
    private LocalDate dataVencimento;

    @Column(name = "valor_original", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorOriginal;

    @Column(name = "valor_juros_mora_cobrado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorJurosMoraCobrado = BigDecimal.ZERO;

    @Column(name = "valor_multa_cobrada", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorMultaCobrada = BigDecimal.ZERO;

    @Column(name = "valor_desconto", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorDesconto = BigDecimal.ZERO;

    @Column(name = "valor_pago", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorPago = BigDecimal.ZERO;

    @Column(name = "saldo_devedor", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldoDevedor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CrediarioParcelaStatus status = CrediarioParcelaStatus.ABERTA;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;

    @Column(name = "forma_pagamento", length = 40)
    private String formaPagamento;

    @Column(name = "renegociacao_ref_id")
    private Long renegociacaoRefId;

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
            status = CrediarioParcelaStatus.ABERTA;
        }
        if (valorJurosMoraCobrado == null) {
            valorJurosMoraCobrado = BigDecimal.ZERO;
        }
        if (valorMultaCobrada == null) {
            valorMultaCobrada = BigDecimal.ZERO;
        }
        if (valorDesconto == null) {
            valorDesconto = BigDecimal.ZERO;
        }
        if (valorPago == null) {
            valorPago = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdCrediarioParcela() {
        return idCrediarioParcela;
    }

    public void setIdCrediarioParcela(Long idCrediarioParcela) {
        this.idCrediarioParcela = idCrediarioParcela;
    }

    public Long getContratoId() {
        return contratoId;
    }

    public void setContratoId(Long contratoId) {
        this.contratoId = contratoId;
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

    public Integer getNumeroParcela() {
        return numeroParcela;
    }

    public void setNumeroParcela(Integer numeroParcela) {
        this.numeroParcela = numeroParcela;
    }

    public Integer getTotalParcelas() {
        return totalParcelas;
    }

    public void setTotalParcelas(Integer totalParcelas) {
        this.totalParcelas = totalParcelas;
    }

    public LocalDate getDataVencimento() {
        return dataVencimento;
    }

    public void setDataVencimento(LocalDate dataVencimento) {
        this.dataVencimento = dataVencimento;
    }

    public BigDecimal getValorOriginal() {
        return valorOriginal;
    }

    public void setValorOriginal(BigDecimal valorOriginal) {
        this.valorOriginal = valorOriginal;
    }

    public BigDecimal getValorJurosMoraCobrado() {
        return valorJurosMoraCobrado;
    }

    public void setValorJurosMoraCobrado(BigDecimal valorJurosMoraCobrado) {
        this.valorJurosMoraCobrado = valorJurosMoraCobrado;
    }

    public BigDecimal getValorMultaCobrada() {
        return valorMultaCobrada;
    }

    public void setValorMultaCobrada(BigDecimal valorMultaCobrada) {
        this.valorMultaCobrada = valorMultaCobrada;
    }

    public BigDecimal getValorDesconto() {
        return valorDesconto;
    }

    public void setValorDesconto(BigDecimal valorDesconto) {
        this.valorDesconto = valorDesconto;
    }

    public BigDecimal getValorPago() {
        return valorPago;
    }

    public void setValorPago(BigDecimal valorPago) {
        this.valorPago = valorPago;
    }

    public BigDecimal getSaldoDevedor() {
        return saldoDevedor;
    }

    public void setSaldoDevedor(BigDecimal saldoDevedor) {
        this.saldoDevedor = saldoDevedor;
    }

    public CrediarioParcelaStatus getStatus() {
        return status;
    }

    public void setStatus(CrediarioParcelaStatus status) {
        this.status = status;
    }

    public LocalDate getDataPagamento() {
        return dataPagamento;
    }

    public void setDataPagamento(LocalDate dataPagamento) {
        this.dataPagamento = dataPagamento;
    }

    public String getFormaPagamento() {
        return formaPagamento;
    }

    public void setFormaPagamento(String formaPagamento) {
        this.formaPagamento = formaPagamento;
    }

    public Long getRenegociacaoRefId() {
        return renegociacaoRefId;
    }

    public void setRenegociacaoRefId(Long renegociacaoRefId) {
        this.renegociacaoRefId = renegociacaoRefId;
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
        if (!(o instanceof CrediarioParcela that)) {
            return false;
        }
        return idCrediarioParcela != null && Objects.equals(idCrediarioParcela, that.idCrediarioParcela);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
