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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "pix_cobranca",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_pix_cobranca_tenant_txid", columnNames = {"empresa_id", "filial_id", "txid"}),
                @UniqueConstraint(name = "uk_pix_cobranca_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"}),
                @UniqueConstraint(name = "uk_pix_cobranca_tenant_wh_idemp", columnNames = {"empresa_id", "filial_id", "webhook_idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_pix_cobranca_tenant_status", columnList = "empresa_id, filial_id, status, expiracao"),
                @Index(name = "idx_pix_cobranca_venda", columnList = "empresa_id, filial_id, venda_id")
        })
public class PixCobranca {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pix_cobranca")
    private Long idPixCobranca;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(nullable = false, length = 35)
    private String txid;

    @Column(name = "chave_pix", nullable = false, length = 120)
    private String chavePix;

    @Column(name = "nome_recebedor", nullable = false, length = 120)
    private String nomeRecebedor;

    @Column(name = "cidade_recebedor", nullable = false, length = 60)
    private String cidadeRecebedor;

    @Column(nullable = false, length = 40)
    private String provedor = "SANDBOX";

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "valor_devolvido", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorDevolvido = BigDecimal.ZERO;

    @Column(name = "qr_code_copia_e_cola", nullable = false, columnDefinition = "TEXT")
    private String qrCodeCopiaECola;

    @Column(name = "location_url", length = 255)
    private String locationUrl;

    @Column(nullable = false)
    private LocalDateTime expiracao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PixStatus status = PixStatus.ATIVA;

    @Column(name = "e2e_id", length = 64)
    private String e2eId;

    @Column(name = "pagador_nome", length = 120)
    private String pagadorNome;

    @Column(name = "pagador_documento_mascarado", length = 32)
    private String pagadorDocumentoMascarado;

    @Column(name = "webhook_idempotency_key", length = 128)
    private String webhookIdempotencyKey;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "pago_em")
    private LocalDateTime pagoEm;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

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
        if (valorDevolvido == null) {
            valorDevolvido = BigDecimal.ZERO;
        }
        if (status == null) {
            status = PixStatus.ATIVA;
        }
        if (provedor == null || provedor.isBlank()) {
            provedor = "SANDBOX";
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdPixCobranca() {
        return idPixCobranca;
    }

    public void setIdPixCobranca(Long idPixCobranca) {
        this.idPixCobranca = idPixCobranca;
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

    public Long getVendaId() {
        return vendaId;
    }

    public void setVendaId(Long vendaId) {
        this.vendaId = vendaId;
    }

    public Long getClienteId() {
        return clienteId;
    }

    public void setClienteId(Long clienteId) {
        this.clienteId = clienteId;
    }

    public String getTxid() {
        return txid;
    }

    public void setTxid(String txid) {
        this.txid = txid;
    }

    public String getChavePix() {
        return chavePix;
    }

    public void setChavePix(String chavePix) {
        this.chavePix = chavePix;
    }

    public String getNomeRecebedor() {
        return nomeRecebedor;
    }

    public void setNomeRecebedor(String nomeRecebedor) {
        this.nomeRecebedor = nomeRecebedor;
    }

    public String getCidadeRecebedor() {
        return cidadeRecebedor;
    }

    public void setCidadeRecebedor(String cidadeRecebedor) {
        this.cidadeRecebedor = cidadeRecebedor;
    }

    public String getProvedor() {
        return provedor;
    }

    public void setProvedor(String provedor) {
        this.provedor = provedor;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public BigDecimal getValorDevolvido() {
        return valorDevolvido;
    }

    public void setValorDevolvido(BigDecimal valorDevolvido) {
        this.valorDevolvido = valorDevolvido;
    }

    public String getQrCodeCopiaECola() {
        return qrCodeCopiaECola;
    }

    public void setQrCodeCopiaECola(String qrCodeCopiaECola) {
        this.qrCodeCopiaECola = qrCodeCopiaECola;
    }

    public String getLocationUrl() {
        return locationUrl;
    }

    public void setLocationUrl(String locationUrl) {
        this.locationUrl = locationUrl;
    }

    public LocalDateTime getExpiracao() {
        return expiracao;
    }

    public void setExpiracao(LocalDateTime expiracao) {
        this.expiracao = expiracao;
    }

    public PixStatus getStatus() {
        return status;
    }

    public void setStatus(PixStatus status) {
        this.status = status;
    }

    public String getE2eId() {
        return e2eId;
    }

    public void setE2eId(String e2eId) {
        this.e2eId = e2eId;
    }

    public String getPagadorNome() {
        return pagadorNome;
    }

    public void setPagadorNome(String pagadorNome) {
        this.pagadorNome = pagadorNome;
    }

    public String getPagadorDocumentoMascarado() {
        return pagadorDocumentoMascarado;
    }

    public void setPagadorDocumentoMascarado(String pagadorDocumentoMascarado) {
        this.pagadorDocumentoMascarado = pagadorDocumentoMascarado;
    }

    public String getWebhookIdempotencyKey() {
        return webhookIdempotencyKey;
    }

    public void setWebhookIdempotencyKey(String webhookIdempotencyKey) {
        this.webhookIdempotencyKey = webhookIdempotencyKey;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public LocalDateTime getPagoEm() {
        return pagoEm;
    }

    public void setPagoEm(LocalDateTime pagoEm) {
        this.pagoEm = pagoEm;
    }

    public LocalDateTime getCanceladoEm() {
        return canceladoEm;
    }

    public void setCanceladoEm(LocalDateTime canceladoEm) {
        this.canceladoEm = canceladoEm;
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
        if (!(o instanceof PixCobranca that)) {
            return false;
        }
        return idPixCobranca != null && Objects.equals(idPixCobranca, that.idPixCobranca);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
