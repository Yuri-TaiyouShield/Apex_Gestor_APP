package com.apexgestor.fiscal.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "nota_fiscal_saida", uniqueConstraints = {
        @UniqueConstraint(name = "uk_nf_saida_chave", columnNames = {"chave_acesso"}),
        @UniqueConstraint(name = "uk_nf_saida_tenant_num", columnNames = {"empresa_id", "filial_id", "modelo", "serie", "numero", "ambiente"}),
        @UniqueConstraint(name = "uk_nf_saida_tenant_idemp", columnNames = {"empresa_id", "filial_id", "idempotency_key"})
}, indexes = {
        @Index(name = "idx_nf_saida_tenant_data", columnList = "empresa_id, filial_id, data_emissao, status_sefaz"),
        @Index(name = "idx_nf_saida_venda", columnList = "empresa_id, filial_id, venda_id")
})
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalSaida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_nf_saida")
    private Long idNfSaida;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(nullable = false, length = 2)
    private String modelo;

    @Column(nullable = false)
    private Integer serie;

    @Column(nullable = false)
    private Long numero;

    @Column(name = "chave_acesso", nullable = false, length = 44)
    private String chaveAcesso;

    @Column(nullable = false)
    private Integer ambiente;

    @Column(name = "tipo_emissao", nullable = false)
    private Integer tipoEmissao = 1;

    @Column(nullable = false)
    private Integer finalidade = 1;

    @Column(name = "natureza_operacao", nullable = false, length = 60)
    private String naturezaOperacao;

    @Column(name = "data_emissao", nullable = false)
    private LocalDateTime dataEmissao;

    @Column(name = "data_saida_entrada")
    private LocalDateTime dataSaidaEntrada;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_sefaz", nullable = false, length = 30)
    private StatusNotaFiscal statusSefaz = StatusNotaFiscal.RASCUNHO;

    @Column(name = "codigo_status_sefaz", length = 10)
    private String codigoStatusSefaz;

    @Column(name = "motivo_sefaz", length = 500)
    private String motivoSefaz;

    @Column(name = "numero_recibo", length = 30)
    private String numeroRecibo;

    @Column(name = "numero_protocolo", length = 30)
    private String numeroProtocolo;

    @Column(name = "protocolo_autorizado_em")
    private LocalDateTime protocoloAutorizadoEm;

    @Column(name = "digest_value", length = 64)
    private String digestValue;

    @Column(name = "qrcode_url", columnDefinition = "TEXT")
    private String qrcodeUrl;

    @Column(name = "qrcode_versao", length = 8)
    private String qrcodeVersao;

    @Column(name = "url_consulta_chave", length = 255)
    private String urlConsultaChave;

    @Column(name = "valor_produtos", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorProdutos = BigDecimal.ZERO;

    @Column(name = "valor_desconto", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorDesconto = BigDecimal.ZERO;

    @Column(name = "valor_frete", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorFrete = BigDecimal.ZERO;

    @Column(name = "valor_seguro", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorSeguro = BigDecimal.ZERO;

    @Column(name = "valor_outros", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorOutros = BigDecimal.ZERO;

    @Column(name = "valor_icms", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIcms = BigDecimal.ZERO;

    @Column(name = "valor_icms_st", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIcmsSt = BigDecimal.ZERO;

    @Column(name = "valor_fcp", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorFcp = BigDecimal.ZERO;

    @Column(name = "valor_ipi", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIpi = BigDecimal.ZERO;

    @Column(name = "valor_pis", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorPis = BigDecimal.ZERO;

    @Column(name = "valor_cofins", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorCofins = BigDecimal.ZERO;

    @Column(name = "valor_ibs_uf", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIbsUf = BigDecimal.ZERO;

    @Column(name = "valor_ibs_mun", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIbsMun = BigDecimal.ZERO;

    @Column(name = "valor_cbs", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorCbs = BigDecimal.ZERO;

    @Column(name = "valor_is", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorIs = BigDecimal.ZERO;

    @Column(name = "valor_tributos_aprox_ibpt", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorTributosAproxIbpt = BigDecimal.ZERO;

    @Column(name = "valor_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal valorTotal = BigDecimal.ZERO;

    @Column(name = "xml_envio", columnDefinition = "LONGTEXT")
    private String xmlEnvio;

    @Column(name = "xml_autorizado", columnDefinition = "LONGTEXT")
    private String xmlAutorizado;

    @Column(name = "xml_hash_sha256", length = 64)
    private String xmlHashSha256;

    @Column(name = "provedor_fiscal", length = 30)
    private String provedorFiscal;

    @Column(name = "referencia_externa", length = 120)
    private String referenciaExterna;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Column(name = "idempotency_payload_hash", length = 64)
    private String idempotencyPayloadHash;

    @Column(name = "criado_por", nullable = false, length = 80)
    private String criadoPor;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @OneToMany(mappedBy = "notaFiscalSaida", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numeroItem ASC")
    private List<NotaFiscalSaidaItem> itens = new ArrayList<>();

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (criadoEm == null) {
            criadoEm = now;
        }
        if (atualizadoEm == null) {
            atualizadoEm = now;
        }
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = LocalDateTime.now();
    }
}
