package com.apexgestor.fiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.NotificacaoRepository;
import com.apexgestor.fiscal.domain.ChaveAcessoGenerator;
import com.apexgestor.fiscal.domain.ChaveAcessoGenerator.ChaveGerada;
import com.apexgestor.fiscal.model.CertificadoDigitalFiscal;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.StatusCertificadoFiscal;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import com.apexgestor.fiscal.repository.CertificadoDigitalFiscalRepository;
import com.apexgestor.fiscal.vault.CertificadoDigitalService;
import com.apexgestor.fiscal.vault.CertificadoDigitalService.CertificadoResumo;
import com.apexgestor.fiscal.vault.FiscalCryptoVaultService;
import com.apexgestor.fiscal.vault.XmlSignerPort.SignatureAlgorithm;
import com.apexgestor.fiscal.vault.XmlSignerPort.SignedXmlResult;
import com.apexgestor.fiscal.xml.XmlDsigSigner;
import com.apexgestor.fiscal.xml.XmlNfe400Builder;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.DestinatarioXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.EmitenteXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.PagamentoXmlData;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import com.Apex.Apex_Gestordemo.ApexGestordemoApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(classes = ApexGestordemoApplication.class, properties = {
        "apex.seed.homologacao=true",
        "apex.security.require-auth=true",
        "apex.license.auto-trial-enabled=true"
})
@ActiveProfiles("local")
@Transactional
class CertificadoVaultAndXmlDsigTests {

    @Autowired CertificadoDigitalService certificadoService;
    @Autowired CertificadoDigitalFiscalRepository certificadoRepository;
    @Autowired FiscalCryptoVaultService cryptoVault;
    @Autowired XmlDsigSigner xmlDsigSigner;
    @Autowired XmlNfe400Builder xmlBuilder;
    @Autowired EmpresaRepository empresaRepository;
    @Autowired FilialRepository filialRepository;
    @Autowired NotificacaoRepository notificacaoRepository;

    @Test
    void cofreA1Aes256GcmRoundTripXmlDsigVerificacaoEMonitoramentoVencimento() throws Exception {
        String cnpjFilial = "11222333000181";
        Empresa empresa = new Empresa();
        empresa.setRazaoSocial("Empresa Vault Fiscal Ltda");
        empresa.setCnpj(cnpjFilial);
        empresa = empresaRepository.save(empresa);

        Filial filial = new Filial();
        filial.setEmpresa(empresa);
        filial.setNome("Filial Vault");
        filial.setCnpj(cnpjFilial);
        filial.setRazaoSocial("Empresa Vault Fiscal Ltda");
        filial.setInscricaoEstadual("110042490114");
        filial = filialRepository.save(filial);

        String pwd = "apex_test_only_pfx_pwd";
        var p12 = TestPkcs12Helper.generateSelfSignedP12("EMPRESA VAULT:" + cnpjFilial, pwd, 20);

        // Rejeita CNPJ divergente
        var p12OutroCnpj = TestPkcs12Helper.generateSelfSignedP12("OUTRA:99888777000166", pwd, 20);
        Long empId = empresa.getIdEmpresa();
        Long filId = filial.getIdFilial();
        assertThatThrownBy(() -> certificadoService.uploadCertificadoA1(
                empId, filId, p12OutroCnpj.p12Bytes(), pwd, "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("diverge do CNPJ da filial");

        // Upload valido -> armazenado criptografado com AES-256-GCM (nunca plaintext!)
        CertificadoResumo resumo = certificadoService.uploadCertificadoA1(
                empId, filId, p12.p12Bytes(), pwd, "admin");
        assertThat(resumo.ativo()).isTrue();
        assertThat(resumo.cnpjTitular()).isEqualTo(cnpjFilial);
        assertThat(resumo.status()).isEqualTo(StatusCertificadoFiscal.EXPIRANDO);

        CertificadoDigitalFiscal persisted = certificadoRepository.findById(resumo.idCertificado()).orElseThrow();
        assertThat(persisted.getPfxCipherBlob()).isNotEqualTo(p12.p12Bytes());
        assertThat(new String(persisted.getSenhaCipherBlob(), StandardCharsets.UTF_8)).doesNotContain(pwd);
        assertThat(persisted.getPfxIv()).hasSize(12);
        assertThat(persisted.getSenhaIv()).hasSize(12);

        // Assina NF-e 4.00 real com XMLDSig Enveloped + verifica assinatura criptografica
        LocalDateTime agora = LocalDateTime.now();
        ChaveGerada chave = ChaveAcessoGenerator.gerar(
                "SP", agora, cnpjFilial, ModeloDocumentoFiscal.NFE, 1, 7L, TipoEmissaoFiscal.NORMAL);
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setEmpresaId(empId);
        nota.setFilialId(filId);
        nota.setModelo("55");
        nota.setSerie(1);
        nota.setNumero(7L);
        nota.setChaveAcesso(chave.chave44());
        nota.setAmbiente(2);
        nota.setTipoEmissao(1);
        nota.setFinalidade(1);
        nota.setNaturezaOperacao("VENDA");
        nota.setDataEmissao(agora);
        nota.setValorProdutos(new BigDecimal("100.00"));
        nota.setValorTotal(new BigDecimal("100.00"));

        NotaFiscalSaidaItem item = new NotaFiscalSaidaItem();
        item.setNotaFiscalSaida(nota);
        item.setNumeroItem(1);
        item.setCodigoProduto("P01");
        item.setDescricao("Item Assinado A1");
        item.setNcm("84713012");
        item.setCfop("5102");
        item.setOrigemMercadoria(0);
        item.setUnidadeComercial("UN");
        item.setQuantidadeComercial(BigDecimal.ONE);
        item.setValorUnitarioComercial(new BigDecimal("100.00"));
        item.setUnidadeTributavel("UN");
        item.setQuantidadeTributavel(BigDecimal.ONE);
        item.setValorUnitarioTributavel(new BigDecimal("100.00"));
        item.setValorBruto(new BigDecimal("100.00"));
        item.setCsosn("102");
        nota.getItens().add(item);

        ConfiguracaoFiscalFilial cfg = new ConfiguracaoFiscalFilial();
        cfg.setCrt(1);
        cfg.setUf("SP");

        String unsignedXml = xmlBuilder.buildNfeXml(
                nota, cfg,
                new EmitenteXmlData(cnpjFilial, "EMPRESA VAULT", "VAULT", "110042490114", null, "4751201",
                        1, "SP", "3550308", "Sao Paulo", "Rua A", "10", null, "Centro", "01001000"),
                new DestinatarioXmlData("12345678909", "CONSUMIDOR", 9, null, null, "SP",
                        "3550308", "Sao Paulo", "Rua B", "20", "Centro", "01001000"),
                List.of(new PagamentoXmlData("01", new BigDecimal("100.00"), BigDecimal.ZERO)),
                chave.cNf8(), chave.digitoVerificador(), null);

        SignedXmlResult signed = xmlDsigSigner.signEnvelopedXml(
                unsignedXml, "infNFe", empId, filId, SignatureAlgorithm.RSA_SHA256);
        assertThat(signed.signedXml()).contains("<Signature", "<DigestValue>", "<X509Certificate>");
        assertThat(signed.digestValueBase64()).isNotBlank();
        assertThat(xmlDsigSigner.verifySignature(signed.signedXml(), "infNFe")).isTrue();

        // Adulterar XML invalida assinatura XMLDSig
        String tampered = signed.signedXml().replace("Item Assinado A1", "Item Adulterado");
        assertThat(xmlDsigSigner.verifySignature(tampered, "infNFe")).isFalse();

        // Monitoramento de expiracao gera notificacao para a filial
        int alertas = certificadoService.verificarVencimentosCertificados();
        assertThat(alertas).isGreaterThanOrEqualTo(1);
        assertThat(notificacaoRepository.findByEmpresaIdAndFilialIdAndStatusOrderByCriadoEmDesc(empId, filId, "PENDENTE"))
                .isNotEmpty();
    }

    @Test
    void cofreFiscalFalhaFechadoEmProdSemApexFiscalMasterKey() {
        FiscalCryptoVaultService prodVault = new FiscalCryptoVaultService();
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        ReflectionTestUtils.setField(prodVault, "environment", prodEnv);
        prodVault.setConfiguredMasterKeyForTests("");

        assertThatThrownBy(() -> prodVault.encryptUtf8("segredo"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APEX_FISCAL_MASTER_KEY");
    }
}
