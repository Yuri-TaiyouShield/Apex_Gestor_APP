package com.apexgestor.fiscal.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "configuracao_fiscal_filial", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cfg_fiscal_tenant", columnNames = {"empresa_id", "filial_id"})
})
@Getter
@Setter
@NoArgsConstructor
public class ConfiguracaoFiscalFilial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_config_fiscal")
    private Long idConfigFiscal;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(nullable = false)
    private Integer crt = 1;

    @Column(name = "inscricao_municipal", length = 20)
    private String inscricaoMunicipal;

    @Column(length = 10)
    private String cnae;

    @Column(length = 2, columnDefinition = "CHAR(2)")
    private String uf;

    @Column(name = "codigo_municipio_ibge", length = 7)
    private String codigoMunicipioIbge;

    @Column(name = "codigo_pais", nullable = false, length = 4)
    private String codigoPais = "1058";

    @Column(length = 9)
    private String cep;

    @Column(length = 100)
    private String logradouro;

    @Column(length = 10)
    private String numero;

    @Column(length = 100)
    private String complemento;

    @Column(length = 100)
    private String bairro;

    @Column(length = 45)
    private String cidade;

    @Enumerated(EnumType.STRING)
    @Column(name = "ambiente_fiscal", nullable = false, length = 16)
    private AmbienteFiscal ambienteFiscal = AmbienteFiscal.HOMOLOGACAO;

    @Column(name = "serie_nfe", nullable = false)
    private Integer serieNfe = 1;

    @Column(name = "proximo_numero_nfe", nullable = false)
    private Long proximoNumeroNfe = 1L;

    @Column(name = "serie_nfce", nullable = false)
    private Integer serieNfce = 1;

    @Column(name = "proximo_numero_nfce", nullable = false)
    private Long proximoNumeroNfce = 1L;

    @Column(name = "csc_id", length = 10)
    private String cscId;

    @Column(name = "csc_token_enc", columnDefinition = "TEXT")
    private String cscTokenEnc;

    @Column(name = "csc_token_iv", columnDefinition = "VARBINARY(16)")
    private byte[] cscTokenIv;

    @Column(name = "qrcode_versao", nullable = false, length = 8)
    private String qrcodeVersao = "3.00";

    @Enumerated(EnumType.STRING)
    @Column(name = "provedor_fiscal", nullable = false, length = 30)
    private ProvedorFiscalTipo provedorFiscal = ProvedorFiscalTipo.SEFAZ_NATIVO;

    @Column(name = "provedor_endpoint", length = 255)
    private String provedorEndpoint;

    @Column(name = "provedor_config_enc", columnDefinition = "TEXT")
    private String provedorConfigEnc;

    @Column(name = "provedor_config_iv", columnDefinition = "VARBINARY(16)")
    private byte[] provedorConfigIv;

    @Column(name = "modo_contingencia", length = 16)
    private String modoContingencia;

    @Column(name = "contingencia_ativa", nullable = false)
    private boolean contingenciaAtiva = false;

    @Column(name = "contingencia_motivo", length = 255)
    private String contingenciaMotivo;

    @Column(name = "contingencia_inicio")
    private LocalDateTime contingenciaInicio;

    @Column(name = "habilitar_reforma_tributaria", nullable = false)
    private boolean habilitarReformaTributaria = false;

    @Column(name = "contador_nome", length = 100)
    private String contadorNome;

    @Column(name = "contador_cpf", length = 11)
    private String contadorCpf;

    @Column(name = "contador_crc", length = 15)
    private String contadorCrc;

    @Column(name = "contador_cnpj", length = 14)
    private String contadorCnpj;

    @Column(name = "contador_email", length = 120)
    private String contadorEmail;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Column(name = "atualizado_por", length = 80)
    private String atualizadoPor;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void prePersist() {
        if (atualizadoEm == null) {
            atualizadoEm = LocalDateTime.now();
        }
        if (codigoPais == null || codigoPais.isBlank()) {
            codigoPais = "1058";
        }
        if (qrcodeVersao == null || qrcodeVersao.isBlank()) {
            qrcodeVersao = "3.00";
        }
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = LocalDateTime.now();
    }
}
