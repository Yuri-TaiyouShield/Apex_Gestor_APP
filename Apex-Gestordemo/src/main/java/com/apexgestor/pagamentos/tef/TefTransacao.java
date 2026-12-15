package com.apexgestor.pagamentos.tef;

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
        name = "tef_transacao",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_tef_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_tef_tenant_status", columnList = "empresa_id, filial_id, status, iniciado_em"),
                @Index(name = "idx_tef_tenant_venda", columnList = "empresa_id, filial_id, venda_id"),
                @Index(name = "idx_tef_tenant_nsu", columnList = "empresa_id, filial_id, nsu_sitef, nsu_host")
        })
public class TefTransacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_tef_transacao")
    private Long idTefTransacao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "caixa_sessao_id")
    private Long caixaSessaoId;

    @Column(name = "terminal_codigo", length = 40)
    private String terminalCodigo;

    @Column(nullable = false, length = 40)
    private String provedor = "SANDBOX";

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TefModalidade modalidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_parcelamento", nullable = false, length = 30)
    private TefTipoParcelamento tipoParcelamento = TefTipoParcelamento.A_VISTA;

    @Column(nullable = false)
    private Integer parcelas = 1;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "valor_estornado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorEstornado = BigDecimal.ZERO;

    @Column(name = "nsu_host", length = 40)
    private String nsuHost;

    @Column(name = "nsu_sitef", length = 40)
    private String nsuSitef;

    @Column(length = 40)
    private String bandeira;

    @Column(name = "codigo_autorizacao", length = 40)
    private String codigoAutorizacao;

    @Column(name = "rede_adquirente", length = 60)
    private String redeAdquirente;

    @Column(name = "ultimos_digitos_cartao", length = 4)
    private String ultimosDigitosCartao;

    @Column(name = "comprovante_cliente", columnDefinition = "TEXT")
    private String comprovanteCliente;

    @Column(name = "comprovante_estabelecimento", columnDefinition = "TEXT")
    private String comprovanteEstabelecimento;

    @Column(nullable = false)
    private Integer reimpressoes = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TefStatus status = TefStatus.PENDENTE;

    @Column(name = "codigo_retorno", length = 20)
    private String codigoRetorno;

    @Column(name = "mensagem_retorno", length = 255)
    private String mensagemRetorno;

    @Column(name = "pendencia_comunicacao", nullable = false)
    private boolean pendenciaComunicacao = false;

    @Column(name = "tentativas_recuperacao", nullable = false)
    private Integer tentativasRecuperacao = 0;

    @Column(name = "iniciado_por", length = 80)
    private String iniciadoPor;

    @Column(name = "iniciado_em", nullable = false)
    private LocalDateTime iniciadoEm;

    @Column(name = "autorizado_em")
    private LocalDateTime autorizadoEm;

    @Column(name = "cancelado_em")
    private LocalDateTime canceladoEm;

    @Column(name = "atualizado_em")
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        if (iniciadoEm == null) {
            iniciadoEm = LocalDateTime.now();
        }
        if (status == null) {
            status = TefStatus.PENDENTE;
        }
        if (tipoParcelamento == null) {
            tipoParcelamento = TefTipoParcelamento.A_VISTA;
        }
        if (parcelas == null || parcelas < 1) {
            parcelas = 1;
        }
        if (valorEstornado == null) {
            valorEstornado = BigDecimal.ZERO;
        }
        if (reimpressoes == null) {
            reimpressoes = 0;
        }
        if (tentativasRecuperacao == null) {
            tentativasRecuperacao = 0;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdTefTransacao() {
        return idTefTransacao;
    }

    public void setIdTefTransacao(Long idTefTransacao) {
        this.idTefTransacao = idTefTransacao;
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

    public Long getCaixaSessaoId() {
        return caixaSessaoId;
    }

    public void setCaixaSessaoId(Long caixaSessaoId) {
        this.caixaSessaoId = caixaSessaoId;
    }

    public String getTerminalCodigo() {
        return terminalCodigo;
    }

    public void setTerminalCodigo(String terminalCodigo) {
        this.terminalCodigo = terminalCodigo;
    }

    public String getProvedor() {
        return provedor;
    }

    public void setProvedor(String provedor) {
        this.provedor = provedor;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public TefModalidade getModalidade() {
        return modalidade;
    }

    public void setModalidade(TefModalidade modalidade) {
        this.modalidade = modalidade;
    }

    public TefTipoParcelamento getTipoParcelamento() {
        return tipoParcelamento;
    }

    public void setTipoParcelamento(TefTipoParcelamento tipoParcelamento) {
        this.tipoParcelamento = tipoParcelamento;
    }

    public Integer getParcelas() {
        return parcelas;
    }

    public void setParcelas(Integer parcelas) {
        this.parcelas = parcelas;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public BigDecimal getValorEstornado() {
        return valorEstornado;
    }

    public void setValorEstornado(BigDecimal valorEstornado) {
        this.valorEstornado = valorEstornado;
    }

    public String getNsuHost() {
        return nsuHost;
    }

    public void setNsuHost(String nsuHost) {
        this.nsuHost = nsuHost;
    }

    public String getNsuSitef() {
        return nsuSitef;
    }

    public void setNsuSitef(String nsuSitef) {
        this.nsuSitef = nsuSitef;
    }

    public String getBandeira() {
        return bandeira;
    }

    public void setBandeira(String bandeira) {
        this.bandeira = bandeira;
    }

    public String getCodigoAutorizacao() {
        return codigoAutorizacao;
    }

    public void setCodigoAutorizacao(String codigoAutorizacao) {
        this.codigoAutorizacao = codigoAutorizacao;
    }

    public String getRedeAdquirente() {
        return redeAdquirente;
    }

    public void setRedeAdquirente(String redeAdquirente) {
        this.redeAdquirente = redeAdquirente;
    }

    public String getUltimosDigitosCartao() {
        return ultimosDigitosCartao;
    }

    public void setUltimosDigitosCartao(String ultimosDigitosCartao) {
        this.ultimosDigitosCartao = ultimosDigitosCartao;
    }

    public String getComprovanteCliente() {
        return comprovanteCliente;
    }

    public void setComprovanteCliente(String comprovanteCliente) {
        this.comprovanteCliente = comprovanteCliente;
    }

    public String getComprovanteEstabelecimento() {
        return comprovanteEstabelecimento;
    }

    public void setComprovanteEstabelecimento(String comprovanteEstabelecimento) {
        this.comprovanteEstabelecimento = comprovanteEstabelecimento;
    }

    public Integer getReimpressoes() {
        return reimpressoes;
    }

    public void setReimpressoes(Integer reimpressoes) {
        this.reimpressoes = reimpressoes;
    }

    public TefStatus getStatus() {
        return status;
    }

    public void setStatus(TefStatus status) {
        this.status = status;
    }

    public String getCodigoRetorno() {
        return codigoRetorno;
    }

    public void setCodigoRetorno(String codigoRetorno) {
        this.codigoRetorno = codigoRetorno;
    }

    public String getMensagemRetorno() {
        return mensagemRetorno;
    }

    public void setMensagemRetorno(String mensagemRetorno) {
        this.mensagemRetorno = mensagemRetorno;
    }

    public boolean isPendenciaComunicacao() {
        return pendenciaComunicacao;
    }

    public void setPendenciaComunicacao(boolean pendenciaComunicacao) {
        this.pendenciaComunicacao = pendenciaComunicacao;
    }

    public Integer getTentativasRecuperacao() {
        return tentativasRecuperacao;
    }

    public void setTentativasRecuperacao(Integer tentativasRecuperacao) {
        this.tentativasRecuperacao = tentativasRecuperacao;
    }

    public String getIniciadoPor() {
        return iniciadoPor;
    }

    public void setIniciadoPor(String iniciadoPor) {
        this.iniciadoPor = iniciadoPor;
    }

    public LocalDateTime getIniciadoEm() {
        return iniciadoEm;
    }

    public void setIniciadoEm(LocalDateTime iniciadoEm) {
        this.iniciadoEm = iniciadoEm;
    }

    public LocalDateTime getAutorizadoEm() {
        return autorizadoEm;
    }

    public void setAutorizadoEm(LocalDateTime autorizadoEm) {
        this.autorizadoEm = autorizadoEm;
    }

    public LocalDateTime getCanceladoEm() {
        return canceladoEm;
    }

    public void setCanceladoEm(LocalDateTime canceladoEm) {
        this.canceladoEm = canceladoEm;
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
        if (!(o instanceof TefTransacao that)) {
            return false;
        }
        return idTefTransacao != null && Objects.equals(idTefTransacao, that.idTefTransacao);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
