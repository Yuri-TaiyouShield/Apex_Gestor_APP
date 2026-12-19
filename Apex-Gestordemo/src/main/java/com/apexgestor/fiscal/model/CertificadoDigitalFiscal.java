package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "certificado_digital_fiscal", indexes = {
        @Index(name = "idx_cert_fiscal_tenant", columnList = "empresa_id, filial_id, ativo, valido_ate"),
        @Index(name = "idx_cert_fiscal_fp", columnList = "empresa_id, filial_id, sha256_fingerprint")
})
@Getter
@Setter
@NoArgsConstructor
public class CertificadoDigitalFiscal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_certificado")
    private Long idCertificado;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false, length = 16)
    private String tipo = "A1_PKCS12";

    @Column(name = "alias_certificado", length = 120)
    private String aliasCertificado;

    @Column(name = "cnpj_titular", nullable = false, length = 14)
    private String cnpjTitular;

    @Column(name = "razao_social_titular", length = 160)
    private String razaoSocialTitular;

    @Column(name = "numero_serie", nullable = false, length = 128)
    private String numeroSerie;

    @Column(name = "emissor_dn", length = 255)
    private String emissorDn;

    @Column(name = "valido_de", nullable = false)
    private LocalDateTime validoDe;

    @Column(name = "valido_ate", nullable = false)
    private LocalDateTime validoAte;

    @Lob
    @Column(name = "pfx_cipher_blob", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] pfxCipherBlob;

    @Column(name = "pfx_iv", nullable = false, columnDefinition = "VARBINARY(16)")
    private byte[] pfxIv;

    @Column(name = "senha_cipher_blob", nullable = false, columnDefinition = "VARBINARY(512)")
    private byte[] senhaCipherBlob;

    @Column(name = "senha_iv", nullable = false, columnDefinition = "VARBINARY(16)")
    private byte[] senhaIv;

    @Column(name = "kek_version", nullable = false, length = 20)
    private String kekVersion;

    @Column(name = "sha256_fingerprint", nullable = false, length = 64)
    private String sha256Fingerprint;

    @Column(nullable = false)
    private boolean ativo = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private StatusCertificadoFiscal status = StatusCertificadoFiscal.ATIVO;

    @Column(name = "ultimo_alerta_em")
    private LocalDateTime ultimoAlertaEm;

    @Column(name = "ultimo_alerta_dias")
    private Integer ultimoAlertaDias;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "criado_por", nullable = false, length = 80)
    private String criadoPor;

    @Column(name = "revogado_em")
    private LocalDateTime revogadoEm;

    @Column(name = "revogado_por", length = 80)
    private String revogadoPor;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }
}
