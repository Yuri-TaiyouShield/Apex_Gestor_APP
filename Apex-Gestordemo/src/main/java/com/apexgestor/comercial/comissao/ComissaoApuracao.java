package com.apexgestor.comercial.comissao;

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
        name = "comissao_apuracao",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_comissao_apuracao_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_comissao_apur_vendedor_comp", columnList = "empresa_id, filial_id, vendedor_usuario_id, competencia_ano_mes, status"),
                @Index(name = "idx_comissao_apur_venda", columnList = "empresa_id, filial_id, venda_id")
        })
public class ComissaoApuracao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comissao_apuracao")
    private Long idComissaoApuracao;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id", nullable = false)
    private Long vendaId;

    @Column(name = "venda_item_id")
    private Long vendaItemId;

    @Column(name = "vendedor_usuario_id", nullable = false)
    private Long vendedorUsuarioId;

    @Column(name = "regra_id")
    private Long regraId;

    @Column(name = "regra_codigo", length = 40)
    private String regraCodigo;

    @Enumerated(EnumType.STRING)
    @Column(name = "escopo_aplicado", nullable = false, length = 30)
    private ComissaoEscopo escopoAplicado;

    @Column(name = "produto_id")
    private Long produtoId;

    @Column(name = "categoria_id")
    private Long categoriaId;

    @Column(name = "campanha_codigo", length = 40)
    private String campanhaCodigo;

    @Column(name = "competencia_ano_mes", nullable = false, length = 7)
    private String competenciaAnoMes;

    @Column(name = "base_calculo", nullable = false, precision = 15, scale = 2)
    private BigDecimal baseCalculo;

    @Column(name = "percentual_aplicado", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualAplicado;

    @Column(name = "valor_comissao_base", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorComissaoBase;

    @Column(name = "percentual_bonus_meta", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualBonusMeta = BigDecimal.ZERO;

    @Column(name = "valor_bonus_meta", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorBonusMeta = BigDecimal.ZERO;

    @Column(name = "valor_total_comissao", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotalComissao;

    @Column(name = "valor_estornado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorEstornado = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComissaoStatus status = ComissaoStatus.PENDENTE_APROVACAO;

    @Column(name = "referencia_devolucao_id")
    private Long referenciaDevolucaoId;

    @Column(name = "motivo_estorno", length = 255)
    private String motivoEstorno;

    @Column(name = "aprovado_por", length = 80)
    private String aprovadoPor;

    @Column(name = "aprovado_em")
    private LocalDateTime aprovadoEm;

    @Column(name = "estornado_por", length = 80)
    private String estornadoPor;

    @Column(name = "estornado_em")
    private LocalDateTime estornadoEm;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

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
            status = ComissaoStatus.PENDENTE_APROVACAO;
        }
        if (percentualBonusMeta == null) {
            percentualBonusMeta = BigDecimal.ZERO;
        }
        if (valorBonusMeta == null) {
            valorBonusMeta = BigDecimal.ZERO;
        }
        if (valorEstornado == null) {
            valorEstornado = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdComissaoApuracao() {
        return idComissaoApuracao;
    }

    public void setIdComissaoApuracao(Long idComissaoApuracao) {
        this.idComissaoApuracao = idComissaoApuracao;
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

    public Long getVendaItemId() {
        return vendaItemId;
    }

    public void setVendaItemId(Long vendaItemId) {
        this.vendaItemId = vendaItemId;
    }

    public Long getVendedorUsuarioId() {
        return vendedorUsuarioId;
    }

    public void setVendedorUsuarioId(Long vendedorUsuarioId) {
        this.vendedorUsuarioId = vendedorUsuarioId;
    }

    public Long getRegraId() {
        return regraId;
    }

    public void setRegraId(Long regraId) {
        this.regraId = regraId;
    }

    public String getRegraCodigo() {
        return regraCodigo;
    }

    public void setRegraCodigo(String regraCodigo) {
        this.regraCodigo = regraCodigo;
    }

    public ComissaoEscopo getEscopoAplicado() {
        return escopoAplicado;
    }

    public void setEscopoAplicado(ComissaoEscopo escopoAplicado) {
        this.escopoAplicado = escopoAplicado;
    }

    public Long getProdutoId() {
        return produtoId;
    }

    public void setProdutoId(Long produtoId) {
        this.produtoId = produtoId;
    }

    public Long getCategoriaId() {
        return categoriaId;
    }

    public void setCategoriaId(Long categoriaId) {
        this.categoriaId = categoriaId;
    }

    public String getCampanhaCodigo() {
        return campanhaCodigo;
    }

    public void setCampanhaCodigo(String campanhaCodigo) {
        this.campanhaCodigo = campanhaCodigo;
    }

    public String getCompetenciaAnoMes() {
        return competenciaAnoMes;
    }

    public void setCompetenciaAnoMes(String competenciaAnoMes) {
        this.competenciaAnoMes = competenciaAnoMes;
    }

    public BigDecimal getBaseCalculo() {
        return baseCalculo;
    }

    public void setBaseCalculo(BigDecimal baseCalculo) {
        this.baseCalculo = baseCalculo;
    }

    public BigDecimal getPercentualAplicado() {
        return percentualAplicado;
    }

    public void setPercentualAplicado(BigDecimal percentualAplicado) {
        this.percentualAplicado = percentualAplicado;
    }

    public BigDecimal getValorComissaoBase() {
        return valorComissaoBase;
    }

    public void setValorComissaoBase(BigDecimal valorComissaoBase) {
        this.valorComissaoBase = valorComissaoBase;
    }

    public BigDecimal getPercentualBonusMeta() {
        return percentualBonusMeta;
    }

    public void setPercentualBonusMeta(BigDecimal percentualBonusMeta) {
        this.percentualBonusMeta = percentualBonusMeta;
    }

    public BigDecimal getValorBonusMeta() {
        return valorBonusMeta;
    }

    public void setValorBonusMeta(BigDecimal valorBonusMeta) {
        this.valorBonusMeta = valorBonusMeta;
    }

    public BigDecimal getValorTotalComissao() {
        return valorTotalComissao;
    }

    public void setValorTotalComissao(BigDecimal valorTotalComissao) {
        this.valorTotalComissao = valorTotalComissao;
    }

    public BigDecimal getValorEstornado() {
        return valorEstornado;
    }

    public void setValorEstornado(BigDecimal valorEstornado) {
        this.valorEstornado = valorEstornado;
    }

    public ComissaoStatus getStatus() {
        return status;
    }

    public void setStatus(ComissaoStatus status) {
        this.status = status;
    }

    public Long getReferenciaDevolucaoId() {
        return referenciaDevolucaoId;
    }

    public void setReferenciaDevolucaoId(Long referenciaDevolucaoId) {
        this.referenciaDevolucaoId = referenciaDevolucaoId;
    }

    public String getMotivoEstorno() {
        return motivoEstorno;
    }

    public void setMotivoEstorno(String motivoEstorno) {
        this.motivoEstorno = motivoEstorno;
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

    public String getEstornadoPor() {
        return estornadoPor;
    }

    public void setEstornadoPor(String estornadoPor) {
        this.estornadoPor = estornadoPor;
    }

    public LocalDateTime getEstornadoEm() {
        return estornadoEm;
    }

    public void setEstornadoEm(LocalDateTime estornadoEm) {
        this.estornadoEm = estornadoEm;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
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
        if (!(o instanceof ComissaoApuracao that)) {
            return false;
        }
        return idComissaoApuracao != null && Objects.equals(idComissaoApuracao, that.idComissaoApuracao);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
