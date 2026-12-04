package com.apexgestor.comercial.orcamento;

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
        name = "orcamento_comercial",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_orc_comercial_tenant_num", columnNames = {"empresa_id", "filial_id", "numero_orcamento"}),
                @UniqueConstraint(name = "uk_orc_comercial_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_orc_comercial_tenant_status", columnList = "empresa_id, filial_id, status, validade")
        })
public class OrcamentoComercial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_orcamento_comercial")
    private Long idOrcamentoComercial;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "numero_orcamento", nullable = false, length = 40)
    private String numeroOrcamento;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "cliente_nome", nullable = false, length = 120)
    private String clienteNome;

    @Column(name = "cliente_documento", length = 18)
    private String clienteDocumento;

    @Column(name = "cliente_telefone", length = 20)
    private String clienteTelefone;

    @Column(name = "vendedor_usuario_id", nullable = false)
    private Long vendedorUsuarioId;

    @Column(nullable = false)
    private LocalDate validade;

    @Column(name = "desconto_autorizado", nullable = false, precision = 7, scale = 4)
    private BigDecimal descontoAutorizado = BigDecimal.ZERO;

    @Column(name = "desconto_aplicado_pct", nullable = false, precision = 7, scale = 4)
    private BigDecimal descontoAplicadoPct = BigDecimal.ZERO;

    @Column(name = "valor_bruto", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorBruto = BigDecimal.ZERO;

    @Column(name = "valor_desconto", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorDesconto = BigDecimal.ZERO;

    @Column(name = "valor_frete", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorFrete = BigDecimal.ZERO;

    @Column(name = "valor_liquido", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorLiquido = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrcamentoStatus status = OrcamentoStatus.RASCUNHO;

    @Column(name = "venda_convertida_id")
    private Long vendaConvertidaId;

    @Column(name = "whatsapp_mensagem_id", length = 128)
    private String whatsappMensagemId;

    @Column(name = "whatsapp_status", length = 40)
    private String whatsappStatus;

    @Column(columnDefinition = "TEXT")
    private String observacoes;

    @Column(name = "condicao_pagamento_descricao", length = 120)
    private String condicaoPagamentoDescricao;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "criado_por", length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "aprovado_por", length = 80)
    private String aprovadoPor;

    @Column(name = "aprovado_em")
    private LocalDateTime aprovadoEm;

    @Column(name = "convertido_em")
    private LocalDateTime convertidoEm;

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
            status = OrcamentoStatus.RASCUNHO;
        }
        if (descontoAutorizado == null) {
            descontoAutorizado = BigDecimal.ZERO;
        }
        if (descontoAplicadoPct == null) {
            descontoAplicadoPct = BigDecimal.ZERO;
        }
        if (valorFrete == null) {
            valorFrete = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdOrcamentoComercial() {
        return idOrcamentoComercial;
    }

    public void setIdOrcamentoComercial(Long idOrcamentoComercial) {
        this.idOrcamentoComercial = idOrcamentoComercial;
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

    public String getNumeroOrcamento() {
        return numeroOrcamento;
    }

    public void setNumeroOrcamento(String numeroOrcamento) {
        this.numeroOrcamento = numeroOrcamento;
    }

    public Long getClienteId() {
        return clienteId;
    }

    public void setClienteId(Long clienteId) {
        this.clienteId = clienteId;
    }

    public String getClienteNome() {
        return clienteNome;
    }

    public void setClienteNome(String clienteNome) {
        this.clienteNome = clienteNome;
    }

    public String getClienteDocumento() {
        return clienteDocumento;
    }

    public void setClienteDocumento(String clienteDocumento) {
        this.clienteDocumento = clienteDocumento;
    }

    public String getClienteTelefone() {
        return clienteTelefone;
    }

    public void setClienteTelefone(String clienteTelefone) {
        this.clienteTelefone = clienteTelefone;
    }

    public Long getVendedorUsuarioId() {
        return vendedorUsuarioId;
    }

    public void setVendedorUsuarioId(Long vendedorUsuarioId) {
        this.vendedorUsuarioId = vendedorUsuarioId;
    }

    public LocalDate getValidade() {
        return validade;
    }

    public void setValidade(LocalDate validade) {
        this.validade = validade;
    }

    public BigDecimal getDescontoAutorizado() {
        return descontoAutorizado;
    }

    public void setDescontoAutorizado(BigDecimal descontoAutorizado) {
        this.descontoAutorizado = descontoAutorizado;
    }

    public BigDecimal getDescontoAplicadoPct() {
        return descontoAplicadoPct;
    }

    public void setDescontoAplicadoPct(BigDecimal descontoAplicadoPct) {
        this.descontoAplicadoPct = descontoAplicadoPct;
    }

    public BigDecimal getValorBruto() {
        return valorBruto;
    }

    public void setValorBruto(BigDecimal valorBruto) {
        this.valorBruto = valorBruto;
    }

    public BigDecimal getValorDesconto() {
        return valorDesconto;
    }

    public void setValorDesconto(BigDecimal valorDesconto) {
        this.valorDesconto = valorDesconto;
    }

    public BigDecimal getValorFrete() {
        return valorFrete;
    }

    public void setValorFrete(BigDecimal valorFrete) {
        this.valorFrete = valorFrete;
    }

    public BigDecimal getValorLiquido() {
        return valorLiquido;
    }

    public void setValorLiquido(BigDecimal valorLiquido) {
        this.valorLiquido = valorLiquido;
    }

    public OrcamentoStatus getStatus() {
        return status;
    }

    public void setStatus(OrcamentoStatus status) {
        this.status = status;
    }

    public Long getVendaConvertidaId() {
        return vendaConvertidaId;
    }

    public void setVendaConvertidaId(Long vendaConvertidaId) {
        this.vendaConvertidaId = vendaConvertidaId;
    }

    public String getWhatsappMensagemId() {
        return whatsappMensagemId;
    }

    public void setWhatsappMensagemId(String whatsappMensagemId) {
        this.whatsappMensagemId = whatsappMensagemId;
    }

    public String getWhatsappStatus() {
        return whatsappStatus;
    }

    public void setWhatsappStatus(String whatsappStatus) {
        this.whatsappStatus = whatsappStatus;
    }

    public String getObservacoes() {
        return observacoes;
    }

    public void setObservacoes(String observacoes) {
        this.observacoes = observacoes;
    }

    public String getCondicaoPagamentoDescricao() {
        return condicaoPagamentoDescricao;
    }

    public void setCondicaoPagamentoDescricao(String condicaoPagamentoDescricao) {
        this.condicaoPagamentoDescricao = condicaoPagamentoDescricao;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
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

    public String getAprovadoPor() {
        return aprovadoPor;
    }

    public void setAprovadoPor(String aprovadoPor) {
        this.aprovadoPor = aprovadoPor;
    }

    public LocalDateTime getAprovadoEm() {
        return aprovadoEm;
    }

    public void setAprovadoEm(LocalDateTime aprovadoEm) {
        this.aprovadoEm = aprovadoEm;
    }

    public LocalDateTime getConvertidoEm() {
        return convertidoEm;
    }

    public void setConvertidoEm(LocalDateTime convertidoEm) {
        this.convertidoEm = convertidoEm;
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
        if (!(o instanceof OrcamentoComercial that)) {
            return false;
        }
        return idOrcamentoComercial != null && Objects.equals(idOrcamentoComercial, that.idOrcamentoComercial);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
