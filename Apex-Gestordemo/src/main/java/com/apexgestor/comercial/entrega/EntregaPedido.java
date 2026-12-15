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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "entrega_pedido",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_entrega_tenant_rastreio", columnNames = {"empresa_id", "filial_id", "codigo_rastreio"}),
                @UniqueConstraint(name = "uk_entrega_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_entrega_tenant_status", columnList = "empresa_id, filial_id, status, prazo"),
                @Index(name = "idx_entrega_tenant_venda", columnList = "empresa_id, filial_id, venda_id")
        })
public class EntregaPedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_entrega_pedido")
    private Long idEntregaPedido;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "orcamento_id")
    private Long orcamentoId;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "codigo_rastreio", nullable = false, length = 40)
    private String codigoRastreio;

    @Column(name = "destinatario_nome", nullable = false, length = 120)
    private String destinatarioNome;

    @Column(name = "destinatario_telefone", length = 20)
    private String destinatarioTelefone;

    @Column(nullable = false, length = 500)
    private String endereco;

    @Column(length = 80)
    private String cidade;

    @Column(length = 2)
    private String uf;

    @Column(length = 10)
    private String cep;

    @Column(nullable = false)
    private LocalDateTime prazo;

    @Column(length = 120)
    private String responsavel;

    @Column(name = "veiculo_placa", length = 16)
    private String veiculoPlaca;

    @Column(name = "rota_codigo", length = 40)
    private String rotaCodigo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EntregaStatus status = EntregaStatus.PENDENTE;

    @Column(name = "comprovante_url", length = 500)
    private String comprovanteUrl;

    @Column(name = "recebedor_nome", length = 120)
    private String recebedorNome;

    @Column(name = "recebedor_documento", length = 20)
    private String recebedorDocumento;

    @Column(name = "quantidade_total_itens", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantidadeTotalItens = BigDecimal.ZERO;

    @Column(name = "estoque_reservado_baixado", nullable = false)
    private boolean estoqueReservadoBaixado = false;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "despacho_idempotency_key", length = 128)
    private String despachoIdempotencyKey;

    @Column(name = "confirmacao_idempotency_key", length = 128)
    private String confirmacaoIdempotencyKey;

    @Column(name = "cancelamento_idempotency_key", length = 128)
    private String cancelamentoIdempotencyKey;

    @Column(name = "despachado_em")
    private LocalDateTime despachadoEm;

    @Column(name = "entregue_em")
    private LocalDateTime entregueEm;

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
        if (status == null) {
            status = EntregaStatus.PENDENTE;
        }
        if (quantidadeTotalItens == null) {
            quantidadeTotalItens = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdEntregaPedido() {
        return idEntregaPedido;
    }

    public void setIdEntregaPedido(Long idEntregaPedido) {
        this.idEntregaPedido = idEntregaPedido;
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

    public Long getOrcamentoId() {
        return orcamentoId;
    }

    public void setOrcamentoId(Long orcamentoId) {
        this.orcamentoId = orcamentoId;
    }

    public Long getClienteId() {
        return clienteId;
    }

    public void setClienteId(Long clienteId) {
        this.clienteId = clienteId;
    }

    public String getCodigoRastreio() {
        return codigoRastreio;
    }

    public void setCodigoRastreio(String codigoRastreio) {
        this.codigoRastreio = codigoRastreio;
    }

    public String getDestinatarioNome() {
        return destinatarioNome;
    }

    public void setDestinatarioNome(String destinatarioNome) {
        this.destinatarioNome = destinatarioNome;
    }

    public String getDestinatarioTelefone() {
        return destinatarioTelefone;
    }

    public void setDestinatarioTelefone(String destinatarioTelefone) {
        this.destinatarioTelefone = destinatarioTelefone;
    }

    public String getEndereco() {
        return endereco;
    }

    public void setEndereco(String endereco) {
        this.endereco = endereco;
    }

    public String getCidade() {
        return cidade;
    }

    public void setCidade(String cidade) {
        this.cidade = cidade;
    }

    public String getUf() {
        return uf;
    }

    public void setUf(String uf) {
        this.uf = uf;
    }

    public String getCep() {
        return cep;
    }

    public void setCep(String cep) {
        this.cep = cep;
    }

    public LocalDateTime getPrazo() {
        return prazo;
    }

    public void setPrazo(LocalDateTime prazo) {
        this.prazo = prazo;
    }

    public String getResponsavel() {
        return responsavel;
    }

    public void setResponsavel(String responsavel) {
        this.responsavel = responsavel;
    }

    public String getVeiculoPlaca() {
        return veiculoPlaca;
    }

    public void setVeiculoPlaca(String veiculoPlaca) {
        this.veiculoPlaca = veiculoPlaca;
    }

    public String getRotaCodigo() {
        return rotaCodigo;
    }

    public void setRotaCodigo(String rotaCodigo) {
        this.rotaCodigo = rotaCodigo;
    }

    public EntregaStatus getStatus() {
        return status;
    }

    public void setStatus(EntregaStatus status) {
        this.status = status;
    }

    public String getComprovanteUrl() {
        return comprovanteUrl;
    }

    public void setComprovanteUrl(String comprovanteUrl) {
        this.comprovanteUrl = comprovanteUrl;
    }

    public String getRecebedorNome() {
        return recebedorNome;
    }

    public void setRecebedorNome(String recebedorNome) {
        this.recebedorNome = recebedorNome;
    }

    public String getRecebedorDocumento() {
        return recebedorDocumento;
    }

    public void setRecebedorDocumento(String recebedorDocumento) {
        this.recebedorDocumento = recebedorDocumento;
    }

    public BigDecimal getQuantidadeTotalItens() {
        return quantidadeTotalItens;
    }

    public void setQuantidadeTotalItens(BigDecimal quantidadeTotalItens) {
        this.quantidadeTotalItens = quantidadeTotalItens;
    }

    public boolean isEstoqueReservadoBaixado() {
        return estoqueReservadoBaixado;
    }

    public void setEstoqueReservadoBaixado(boolean estoqueReservadoBaixado) {
        this.estoqueReservadoBaixado = estoqueReservadoBaixado;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getDespachoIdempotencyKey() {
        return despachoIdempotencyKey;
    }

    public void setDespachoIdempotencyKey(String despachoIdempotencyKey) {
        this.despachoIdempotencyKey = despachoIdempotencyKey;
    }

    public String getConfirmacaoIdempotencyKey() {
        return confirmacaoIdempotencyKey;
    }

    public void setConfirmacaoIdempotencyKey(String confirmacaoIdempotencyKey) {
        this.confirmacaoIdempotencyKey = confirmacaoIdempotencyKey;
    }

    public String getCancelamentoIdempotencyKey() {
        return cancelamentoIdempotencyKey;
    }

    public void setCancelamentoIdempotencyKey(String cancelamentoIdempotencyKey) {
        this.cancelamentoIdempotencyKey = cancelamentoIdempotencyKey;
    }

    public LocalDateTime getDespachadoEm() {
        return despachadoEm;
    }

    public void setDespachadoEm(LocalDateTime despachadoEm) {
        this.despachadoEm = despachadoEm;
    }

    public LocalDateTime getEntregueEm() {
        return entregueEm;
    }

    public void setEntregueEm(LocalDateTime entregueEm) {
        this.entregueEm = entregueEm;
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
        if (!(o instanceof EntregaPedido that)) {
            return false;
        }
        return idEntregaPedido != null && Objects.equals(idEntregaPedido, that.idEntregaPedido);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
