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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "comissao_regra",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_comissao_regra_tenant_cod", columnNames = {"empresa_id", "filial_id", "codigo"})
        },
        indexes = {
                @Index(name = "idx_comissao_regra_tenant_escopo", columnList = "empresa_id, filial_id, escopo, ativo")
        })
public class ComissaoRegra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comissao_regra")
    private Long idComissaoRegra;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 40)
    private String codigo;

    @Column(nullable = false, length = 120)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComissaoEscopo escopo;

    @Column(nullable = false)
    private Integer prioridade = 100;

    @Column(name = "campanha_codigo", length = 40)
    private String campanhaCodigo;

    @Column(name = "vendedor_usuario_id")
    private Long vendedorUsuarioId;

    @Column(name = "produto_id")
    private Long produtoId;

    @Column(name = "categoria_id")
    private Long categoriaId;

    @Column(name = "percentual_comissao", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualComissao;

    @Column(name = "valor_fixo_unidade", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorFixoUnidade = BigDecimal.ZERO;

    @Column(name = "meta_valor_minimo", precision = 15, scale = 2)
    private BigDecimal metaValorMinimo;

    @Column(name = "bonus_meta_percentual", nullable = false, precision = 7, scale = 4)
    private BigDecimal bonusMetaPercentual = BigDecimal.ZERO;

    @Column(name = "vigencia_inicio", nullable = false)
    private LocalDate vigenciaInicio;

    @Column(name = "vigencia_fim")
    private LocalDate vigenciaFim;

    @Column(nullable = false)
    private boolean ativo = true;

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
        if (prioridade == null) {
            prioridade = 100;
        }
        if (valorFixoUnidade == null) {
            valorFixoUnidade = BigDecimal.ZERO;
        }
        if (bonusMetaPercentual == null) {
            bonusMetaPercentual = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    void onUpdate() {
        atualizadoEm = LocalDateTime.now();
    }

    public Long getIdComissaoRegra() {
        return idComissaoRegra;
    }

    public void setIdComissaoRegra(Long idComissaoRegra) {
        this.idComissaoRegra = idComissaoRegra;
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

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public ComissaoEscopo getEscopo() {
        return escopo;
    }

    public void setEscopo(ComissaoEscopo escopo) {
        this.escopo = escopo;
    }

    public Integer getPrioridade() {
        return prioridade;
    }

    public void setPrioridade(Integer prioridade) {
        this.prioridade = prioridade;
    }

    public String getCampanhaCodigo() {
        return campanhaCodigo;
    }

    public void setCampanhaCodigo(String campanhaCodigo) {
        this.campanhaCodigo = campanhaCodigo;
    }

    public Long getVendedorUsuarioId() {
        return vendedorUsuarioId;
    }

    public void setVendedorUsuarioId(Long vendedorUsuarioId) {
        this.vendedorUsuarioId = vendedorUsuarioId;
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

    public BigDecimal getPercentualComissao() {
        return percentualComissao;
    }

    public void setPercentualComissao(BigDecimal percentualComissao) {
        this.percentualComissao = percentualComissao;
    }

    public BigDecimal getValorFixoUnidade() {
        return valorFixoUnidade;
    }

    public void setValorFixoUnidade(BigDecimal valorFixoUnidade) {
        this.valorFixoUnidade = valorFixoUnidade;
    }

    public BigDecimal getMetaValorMinimo() {
        return metaValorMinimo;
    }

    public void setMetaValorMinimo(BigDecimal metaValorMinimo) {
        this.metaValorMinimo = metaValorMinimo;
    }

    public BigDecimal getBonusMetaPercentual() {
        return bonusMetaPercentual;
    }

    public void setBonusMetaPercentual(BigDecimal bonusMetaPercentual) {
        this.bonusMetaPercentual = bonusMetaPercentual;
    }

    public LocalDate getVigenciaInicio() {
        return vigenciaInicio;
    }

    public void setVigenciaInicio(LocalDate vigenciaInicio) {
        this.vigenciaInicio = vigenciaInicio;
    }

    public LocalDate getVigenciaFim() {
        return vigenciaFim;
    }

    public void setVigenciaFim(LocalDate vigenciaFim) {
        this.vigenciaFim = vigenciaFim;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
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
        if (!(o instanceof ComissaoRegra that)) {
            return false;
        }
        return idComissaoRegra != null && Objects.equals(idComissaoRegra, that.idComissaoRegra);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
