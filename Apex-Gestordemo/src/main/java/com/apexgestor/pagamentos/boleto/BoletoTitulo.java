package com.apexgestor.pagamentos.boleto;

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
        name = "boleto_titulo",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_boleto_tenant_banco_nn",
                        columnNames = {"empresa_id", "filial_id", "codigo_banco", "nosso_numero"}),
                @UniqueConstraint(
                        name = "uk_boleto_tenant_idemp",
                        columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_boleto_tenant_status", columnList = "empresa_id, filial_id, status, data_vencimento"),
                @Index(name = "idx_boleto_codigo_barras", columnList = "empresa_id, filial_id, codigo_barras")
        })
public class BoletoTitulo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_boleto_titulo")
    private Long idBoletoTitulo;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "conta_receber_id")
    private Long contaReceberId;

    @Column(name = "codigo_banco", nullable = false, length = 3)
    private String codigoBanco;

    @Column(nullable = false, length = 10)
    private String agencia;

    @Column(name = "conta_corrente", nullable = false, length = 20)
    private String contaCorrente;

    @Column(nullable = false, length = 6)
    private String carteira;

    @Column(length = 20)
    private String convenio;

    @Column(name = "nosso_numero", nullable = false, length = 25)
    private String nossoNumero;

    @Column(name = "numero_documento", nullable = false, length = 30)
    private String numeroDocumento;

    @Column(name = "codigo_barras", nullable = false, length = 44)
    private String codigoBarras;

    @Column(name = "linha_digitavel", nullable = false, length = 60)
    private String linhaDigitavel;

    @Enumerated(EnumType.STRING)
    @Column(name = "cnab_formato", nullable = false, length = 16)
    private CnabFormato cnabFormato = CnabFormato.CNAB240;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BoletoStatus status = BoletoStatus.EMITIDO;

    @Column(name = "especie_titulo", nullable = false, length = 10)
    private String especieTitulo = "DM";

    @Column(name = "valor_nominal", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorNominal;

    @Column(name = "valor_pago", precision = 15, scale = 2)
    private BigDecimal valorPago;

    @Column(name = "valor_juros_mora_dia", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorJurosMoraDia = BigDecimal.ZERO;

    @Column(name = "valor_multa", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorMulta = BigDecimal.ZERO;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @Column(name = "data_vencimento", nullable = false)
    private LocalDate dataVencimento;

    @Column(name = "data_liquidacao")
    private LocalDate dataLiquidacao;

    @Column(name = "pagador_nome", nullable = false, length = 120)
    private String pagadorNome;

    @Column(name = "pagador_documento", nullable = false, length = 18)
    private String pagadorDocumento;

    @Column(name = "beneficiario_nome", nullable = false, length = 120)
    private String beneficiarioNome;

    @Column(name = "beneficiario_documento", nullable = false, length = 18)
    private String beneficiarioDocumento;

    @Column(length = 500)
    private String instrucoes;

    @Column(name = "motivo_rejeicao", length = 255)
    private String motivoRejeicao;

    @Column(name = "remessa_lote_id")
    private Long remessaLoteId;

    @Column(name = "retorno_lote_id")
    private Long retornoLoteId;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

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
        if (dataEmissao == null) {
            dataEmissao = LocalDate.now();
        }
        if (status == null) {
            status = BoletoStatus.EMITIDO;
        }
        if (cnabFormato == null) {
            cnabFormato = CnabFormato.CNAB240;
        }
        if (valorJurosMoraDia == null) {
            valorJurosMoraDia = BigDecimal.ZERO;
        }
        if (valorMulta == null) {
            valorMulta = BigDecimal.ZERO;
        }
        if (especieTitulo == null || especieTitulo.isBlank()) {
            especieTitulo = "DM";
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdBoletoTitulo() {
        return idBoletoTitulo;
    }

    public void setIdBoletoTitulo(Long idBoletoTitulo) {
        this.idBoletoTitulo = idBoletoTitulo;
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

    public Long getContaReceberId() {
        return contaReceberId;
    }

    public void setContaReceberId(Long contaReceberId) {
        this.contaReceberId = contaReceberId;
    }

    public String getCodigoBanco() {
        return codigoBanco;
    }

    public void setCodigoBanco(String codigoBanco) {
        this.codigoBanco = codigoBanco;
    }

    public String getAgencia() {
        return agencia;
    }

    public void setAgencia(String agencia) {
        this.agencia = agencia;
    }

    public String getContaCorrente() {
        return contaCorrente;
    }

    public void setContaCorrente(String contaCorrente) {
        this.contaCorrente = contaCorrente;
    }

    public String getCarteira() {
        return carteira;
    }

    public void setCarteira(String carteira) {
        this.carteira = carteira;
    }

    public String getConvenio() {
        return convenio;
    }

    public void setConvenio(String convenio) {
        this.convenio = convenio;
    }

    public String getNossoNumero() {
        return nossoNumero;
    }

    public void setNossoNumero(String nossoNumero) {
        this.nossoNumero = nossoNumero;
    }

    public String getNumeroDocumento() {
        return numeroDocumento;
    }

    public void setNumeroDocumento(String numeroDocumento) {
        this.numeroDocumento = numeroDocumento;
    }

    public String getCodigoBarras() {
        return codigoBarras;
    }

    public void setCodigoBarras(String codigoBarras) {
        this.codigoBarras = codigoBarras;
    }

    public String getLinhaDigitavel() {
        return linhaDigitavel;
    }

    public void setLinhaDigitavel(String linhaDigitavel) {
        this.linhaDigitavel = linhaDigitavel;
    }

    public CnabFormato getCnabFormato() {
        return cnabFormato;
    }

    public void setCnabFormato(CnabFormato cnabFormato) {
        this.cnabFormato = cnabFormato;
    }

    public BoletoStatus getStatus() {
        return status;
    }

    public void setStatus(BoletoStatus status) {
        this.status = status;
    }

    public String getEspecieTitulo() {
        return especieTitulo;
    }

    public void setEspecieTitulo(String especieTitulo) {
        this.especieTitulo = especieTitulo;
    }

    public BigDecimal getValorNominal() {
        return valorNominal;
    }

    public void setValorNominal(BigDecimal valorNominal) {
        this.valorNominal = valorNominal;
    }

    public BigDecimal getValorPago() {
        return valorPago;
    }

    public void setValorPago(BigDecimal valorPago) {
        this.valorPago = valorPago;
    }

    public BigDecimal getValorJurosMoraDia() {
        return valorJurosMoraDia;
    }

    public void setValorJurosMoraDia(BigDecimal valorJurosMoraDia) {
        this.valorJurosMoraDia = valorJurosMoraDia;
    }

    public BigDecimal getValorMulta() {
        return valorMulta;
    }

    public void setValorMulta(BigDecimal valorMulta) {
        this.valorMulta = valorMulta;
    }

    public LocalDate getDataEmissao() {
        return dataEmissao;
    }

    public void setDataEmissao(LocalDate dataEmissao) {
        this.dataEmissao = dataEmissao;
    }

    public LocalDate getDataVencimento() {
        return dataVencimento;
    }

    public void setDataVencimento(LocalDate dataVencimento) {
        this.dataVencimento = dataVencimento;
    }

    public LocalDate getDataLiquidacao() {
        return dataLiquidacao;
    }

    public void setDataLiquidacao(LocalDate dataLiquidacao) {
        this.dataLiquidacao = dataLiquidacao;
    }

    public String getPagadorNome() {
        return pagadorNome;
    }

    public void setPagadorNome(String pagadorNome) {
        this.pagadorNome = pagadorNome;
    }

    public String getPagadorDocumento() {
        return pagadorDocumento;
    }

    public void setPagadorDocumento(String pagadorDocumento) {
        this.pagadorDocumento = pagadorDocumento;
    }

    public String getBeneficiarioNome() {
        return beneficiarioNome;
    }

    public void setBeneficiarioNome(String beneficiarioNome) {
        this.beneficiarioNome = beneficiarioNome;
    }

    public String getBeneficiarioDocumento() {
        return beneficiarioDocumento;
    }

    public void setBeneficiarioDocumento(String beneficiarioDocumento) {
        this.beneficiarioDocumento = beneficiarioDocumento;
    }

    public String getInstrucoes() {
        return instrucoes;
    }

    public void setInstrucoes(String instrucoes) {
        this.instrucoes = instrucoes;
    }

    public String getMotivoRejeicao() {
        return motivoRejeicao;
    }

    public void setMotivoRejeicao(String motivoRejeicao) {
        this.motivoRejeicao = motivoRejeicao;
    }

    public Long getRemessaLoteId() {
        return remessaLoteId;
    }

    public void setRemessaLoteId(Long remessaLoteId) {
        this.remessaLoteId = remessaLoteId;
    }

    public Long getRetornoLoteId() {
        return retornoLoteId;
    }

    public void setRetornoLoteId(Long retornoLoteId) {
        this.retornoLoteId = retornoLoteId;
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
        if (!(o instanceof BoletoTitulo that)) {
            return false;
        }
        return idBoletoTitulo != null && Objects.equals(idBoletoTitulo, that.idBoletoTitulo);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
