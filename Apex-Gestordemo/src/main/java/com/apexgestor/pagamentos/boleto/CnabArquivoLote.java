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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
        name = "cnab_arquivo_lote",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_cnab_lote_tenant_hash",
                        columnNames = {"empresa_id", "filial_id", "tipo_arquivo", "hash_sha256"})
        },
        indexes = {
                @Index(name = "idx_cnab_lote_tenant", columnList = "empresa_id, filial_id, codigo_banco, tipo_arquivo, criado_em")
        })
public class CnabArquivoLote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cnab_lote")
    private Long idCnabLote;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "codigo_banco", nullable = false, length = 3)
    private String codigoBanco;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_arquivo", nullable = false, length = 16)
    private CnabTipoArquivo tipoArquivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CnabFormato formato;

    @Column(name = "sequencial_arquivo", nullable = false)
    private Long sequencialArquivo;

    @Column(name = "nome_arquivo", nullable = false, length = 160)
    private String nomeArquivo;

    @Column(name = "hash_sha256", nullable = false, length = 64)
    private String hashSha256;

    @Column(name = "quantidade_registros", nullable = false)
    private Integer quantidadeRegistros = 0;

    @Column(name = "quantidade_liquidados", nullable = false)
    private Integer quantidadeLiquidados = 0;

    @Column(name = "quantidade_baixados", nullable = false)
    private Integer quantidadeBaixados = 0;

    @Column(name = "quantidade_rejeitados", nullable = false)
    private Integer quantidadeRejeitados = 0;

    @Column(name = "valor_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    @Column(name = "conteudo_arquivo", nullable = false, columnDefinition = "LONGTEXT")
    private String conteudoArquivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CnabLoteStatus status;

    @Column(name = "processado_por", length = 80)
    private String processadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "processado_em")
    private LocalDateTime processadoEm;

    @PrePersist
    void onCreate() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
        if (valorTotal == null) {
            valorTotal = BigDecimal.ZERO;
        }
    }

    public Long getIdCnabLote() {
        return idCnabLote;
    }

    public void setIdCnabLote(Long idCnabLote) {
        this.idCnabLote = idCnabLote;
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

    public String getCodigoBanco() {
        return codigoBanco;
    }

    public void setCodigoBanco(String codigoBanco) {
        this.codigoBanco = codigoBanco;
    }

    public CnabTipoArquivo getTipoArquivo() {
        return tipoArquivo;
    }

    public void setTipoArquivo(CnabTipoArquivo tipoArquivo) {
        this.tipoArquivo = tipoArquivo;
    }

    public CnabFormato getFormato() {
        return formato;
    }

    public void setFormato(CnabFormato formato) {
        this.formato = formato;
    }

    public Long getSequencialArquivo() {
        return sequencialArquivo;
    }

    public void setSequencialArquivo(Long sequencialArquivo) {
        this.sequencialArquivo = sequencialArquivo;
    }

    public String getNomeArquivo() {
        return nomeArquivo;
    }

    public void setNomeArquivo(String nomeArquivo) {
        this.nomeArquivo = nomeArquivo;
    }

    public String getHashSha256() {
        return hashSha256;
    }

    public void setHashSha256(String hashSha256) {
        this.hashSha256 = hashSha256;
    }

    public Integer getQuantidadeRegistros() {
        return quantidadeRegistros;
    }

    public void setQuantidadeRegistros(Integer quantidadeRegistros) {
        this.quantidadeRegistros = quantidadeRegistros;
    }

    public Integer getQuantidadeLiquidados() {
        return quantidadeLiquidados;
    }

    public void setQuantidadeLiquidados(Integer quantidadeLiquidados) {
        this.quantidadeLiquidados = quantidadeLiquidados;
    }

    public Integer getQuantidadeBaixados() {
        return quantidadeBaixados;
    }

    public void setQuantidadeBaixados(Integer quantidadeBaixados) {
        this.quantidadeBaixados = quantidadeBaixados;
    }

    public Integer getQuantidadeRejeitados() {
        return quantidadeRejeitados;
    }

    public void setQuantidadeRejeitados(Integer quantidadeRejeitados) {
        this.quantidadeRejeitados = quantidadeRejeitados;
    }

    public BigDecimal getValorTotal() {
        return valorTotal;
    }

    public void setValorTotal(BigDecimal valorTotal) {
        this.valorTotal = valorTotal;
    }

    public String getConteudoArquivo() {
        return conteudoArquivo;
    }

    public void setConteudoArquivo(String conteudoArquivo) {
        this.conteudoArquivo = conteudoArquivo;
    }

    public CnabLoteStatus getStatus() {
        return status;
    }

    public void setStatus(CnabLoteStatus status) {
        this.status = status;
    }

    public String getProcessadoPor() {
        return processadoPor;
    }

    public void setProcessadoPor(String processadoPor) {
        this.processadoPor = processadoPor;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(LocalDateTime criadoEm) {
        this.criadoEm = criadoEm;
    }

    public LocalDateTime getProcessadoEm() {
        return processadoEm;
    }

    public void setProcessadoEm(LocalDateTime processadoEm) {
        this.processadoEm = processadoEm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CnabArquivoLote that)) {
            return false;
        }
        return idCnabLote != null && Objects.equals(idCnabLote, that.idCnabLote);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
