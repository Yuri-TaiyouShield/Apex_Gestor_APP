package com.apexgestor.fiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.apexgestor.fiscal.domain.ChaveAcessoGenerator;
import com.apexgestor.fiscal.domain.ChaveAcessoGenerator.ChaveGerada;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.RegraTributariaFiscal;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import com.apexgestor.fiscal.repository.IbptTabelaTributosRepository;
import com.apexgestor.fiscal.repository.RegraTributariaFiscalRepository;
import com.apexgestor.fiscal.tax.TributacaoCalculator;
import com.apexgestor.fiscal.tax.TributacaoCalculator.ItemFiscalInput;
import com.apexgestor.fiscal.tax.TributacaoCalculator.ItemTributadoResult;
import com.apexgestor.fiscal.xml.NfceQrCodeGenerator;
import com.apexgestor.fiscal.xml.NfceQrCodeGenerator.QrCodeResult;
import com.apexgestor.fiscal.xml.XmlNfe400Builder;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.DestinatarioXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.EmitenteXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.PagamentoXmlData;
import com.apexgestor.fiscal.xml.XsdSchemaValidator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ChaveAcessoAndXmlBuilderTests {

    @Test
    void geraEValidaChaveAcesso44DigitosMod11() {
        LocalDateTime emissao = LocalDateTime.of(2026, 11, 20, 14, 30, 0);
        ChaveGerada gerada = ChaveAcessoGenerator.gerar(
                "SP", emissao, "11222333000181",
                ModeloDocumentoFiscal.NFE, 1, 105L, TipoEmissaoFiscal.NORMAL);

        assertThat(gerada.chave44()).hasSize(44).matches("\\d{44}");
        assertThat(gerada.chave44()).startsWith("35261111222333000181550010000001051");
        assertThat(ChaveAcessoGenerator.isChaveValida(gerada.chave44())).isTrue();

        int dvOriginal = gerada.chave44().charAt(43) - '0';
        String adulterada = gerada.chave44().substring(0, 43) + ((dvOriginal + 1) % 10);
        assertThat(ChaveAcessoGenerator.isChaveValida(adulterada)).isFalse();
    }

    @Test
    void constroiXmlNfe400SemRtcPorPadraoEComRtcNt2025002QuandoConfigurado() {
        RegraTributariaFiscalRepository regraRepo = Mockito.mock(RegraTributariaFiscalRepository.class);
        IbptTabelaTributosRepository ibptRepo = Mockito.mock(IbptTabelaTributosRepository.class);
        TributacaoCalculator calculator = new TributacaoCalculator(regraRepo, ibptRepo);

        RegraTributariaFiscal regraRtc = new RegraTributariaFiscal();
        regraRtc.setRegimeTributario(3);
        regraRtc.setTipoOperacao("VENDA_INTERNA");
        regraRtc.setCfop("5102");
        regraRtc.setCstIcms("00");
        regraRtc.setAliqIcms(new BigDecimal("18.0000"));
        regraRtc.setCstPis("01");
        regraRtc.setAliqPis(new BigDecimal("1.6500"));
        regraRtc.setCstCofins("01");
        regraRtc.setAliqCofins(new BigDecimal("7.6000"));
        regraRtc.setCClassTrib("000001");
        regraRtc.setCstIbsCbs("000");
        regraRtc.setAliqCbs(new BigDecimal("0.9000"));
        regraRtc.setAliqIbsUf(new BigDecimal("0.1000"));
        regraRtc.setAliqIbsMun(BigDecimal.ZERO);
        regraRtc.setAliqIs(new BigDecimal("1.0000"));
        regraRtc.setVigenciaInicio(LocalDate.of(2026, 1, 1));
        regraRtc.setPrioridade(10);
        regraRtc.setAtivo(true);

        Mockito.when(regraRepo.findByEmpresaIdAndFilialIdAndAtivoTrueOrderByPrioridadeAscIdRegraTributariaAsc(1L, 1L))
                .thenReturn(List.of(regraRtc));
        Mockito.when(ibptRepo.findFirstByNcmAndExTipiAndUfAndVigenciaInicioLessThanEqualAndVigenciaFimGreaterThanEqualOrderByVigenciaInicioDesc(
                Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
                .thenReturn(Optional.empty());

        ItemFiscalInput input = new ItemFiscalInput(
                10L, "SKU-10", "7891234567895", "Produto Teste RTC", "84713012",
                null, null, 0, "UN", new BigDecimal("2.0000"), new BigDecimal("100.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        // Sem Reforma Tributaria habilitada -> nao inventa nem emite CBS/IBS/IS
        ItemTributadoResult semRtc = calculator.calcularItem(
                1L, 1L, 3, "SP", "SP", "VENDA_INTERNA", LocalDate.of(2026, 11, 20), false, input);
        assertThat(semRtc.incluirReformaTributariaNoXml()).isFalse();
        assertThat(semRtc.valorCbs()).isEqualByComparingTo("0.00");
        assertThat(semRtc.valorIbsUf()).isEqualByComparingTo("0.00");

        // Com Reforma Tributaria habilitada e regra vigente -> calcula estritamente pelas aliquotas configuradas
        ItemTributadoResult comRtc = calculator.calcularItem(
                1L, 1L, 3, "SP", "SP", "VENDA_INTERNA", LocalDate.of(2026, 11, 20), true, input);
        assertThat(comRtc.incluirReformaTributariaNoXml()).isTrue();
        assertThat(comRtc.valorCbs()).isEqualByComparingTo("1.80");
        assertThat(comRtc.valorIbsUf()).isEqualByComparingTo("0.20");
        assertThat(comRtc.valorIs()).isEqualByComparingTo("2.00");

        ChaveGerada chave = ChaveAcessoGenerator.gerar(
                "SP", LocalDateTime.of(2026, 11, 20, 15, 0), "11222333000181",
                ModeloDocumentoFiscal.NFE, 1, 1L, TipoEmissaoFiscal.NORMAL);

        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setEmpresaId(1L);
        nota.setFilialId(1L);
        nota.setModelo("55");
        nota.setSerie(1);
        nota.setNumero(1L);
        nota.setChaveAcesso(chave.chave44());
        nota.setAmbiente(2);
        nota.setTipoEmissao(1);
        nota.setFinalidade(1);
        nota.setNaturezaOperacao("VENDA DE MERCADORIA");
        nota.setDataEmissao(LocalDateTime.of(2026, 11, 20, 15, 0));
        nota.setValorProdutos(new BigDecimal("200.00"));
        nota.setValorIcms(comRtc.valorIcms());
        nota.setValorPis(comRtc.valorPis());
        nota.setValorCofins(comRtc.valorCofins());
        nota.setValorCbs(comRtc.valorCbs());
        nota.setValorIbsUf(comRtc.valorIbsUf());
        nota.setValorIbsMun(comRtc.valorIbsMun());
        nota.setValorIs(comRtc.valorIs());
        nota.setValorTotal(new BigDecimal("200.00"));

        NotaFiscalSaidaItem nfItem = new NotaFiscalSaidaItem();
        nfItem.setNotaFiscalSaida(nota);
        nfItem.setNumeroItem(1);
        nfItem.setCodigoProduto("SKU-10");
        nfItem.setGtin("7891234567895");
        nfItem.setDescricao("Produto Teste RTC");
        nfItem.setNcm("84713012");
        nfItem.setCfop(comRtc.cfop());
        nfItem.setOrigemMercadoria(0);
        nfItem.setUnidadeComercial("UN");
        nfItem.setQuantidadeComercial(new BigDecimal("2.0000"));
        nfItem.setValorUnitarioComercial(new BigDecimal("100.0000"));
        nfItem.setUnidadeTributavel("UN");
        nfItem.setQuantidadeTributavel(new BigDecimal("2.0000"));
        nfItem.setValorUnitarioTributavel(new BigDecimal("100.0000"));
        nfItem.setValorBruto(new BigDecimal("200.00"));
        nfItem.setCstIcms(comRtc.cstIcms());
        nfItem.setBaseIcms(comRtc.baseIcms());
        nfItem.setAliqIcms(comRtc.aliqIcms());
        nfItem.setValorIcms(comRtc.valorIcms());
        nfItem.setCstPis(comRtc.cstPis());
        nfItem.setValorPis(comRtc.valorPis());
        nfItem.setCstCofins(comRtc.cstCofins());
        nfItem.setValorCofins(comRtc.valorCofins());
        nfItem.setCClassTrib(comRtc.cClassTrib());
        nfItem.setCstIbsCbs(comRtc.cstIbsCbs());
        nfItem.setBaseIbsCbs(comRtc.baseIbsCbs());
        nfItem.setAliqCbs(comRtc.aliqCbs());
        nfItem.setValorCbs(comRtc.valorCbs());
        nfItem.setAliqIbsUf(comRtc.aliqIbsUf());
        nfItem.setValorIbsUf(comRtc.valorIbsUf());
        nfItem.setAliqIbsMun(comRtc.aliqIbsMun());
        nfItem.setValorIbsMun(comRtc.valorIbsMun());
        nfItem.setAliqIs(comRtc.aliqIs());
        nfItem.setValorIs(comRtc.valorIs());
        nota.getItens().add(nfItem);

        ConfiguracaoFiscalFilial cfg = new ConfiguracaoFiscalFilial();
        cfg.setCrt(3);
        cfg.setUf("SP");

        XmlNfe400Builder builder = new XmlNfe400Builder();
        String xml = builder.buildNfeXml(
                nota,
                cfg,
                new EmitenteXmlData("11222333000181", "APEX TESTE LTDA", "APEX", "110042490114",
                        null, "4751201", 3, "SP", "3550308", "Sao Paulo", "Av Paulista", "100", null, "Bela Vista", "01310100"),
                new DestinatarioXmlData("99888777000166", "CLIENTE TESTE", 1, "110042490114",
                        "cli@teste.local", "SP", "3550308", "Sao Paulo", "Rua A", "10", "Centro", "01001000"),
                List.of(new PagamentoXmlData("03", new BigDecimal("200.00"), BigDecimal.ZERO)),
                chave.cNf8(),
                chave.digitoVerificador(),
                null);

        assertThat(xml).contains("<infNFe", "versao=\"4.00\"");
        assertThat(xml).contains("<IBSCBS>", "<cClassTrib>000001</cClassTrib>", "<vCBS>1.80</vCBS>", "<IBSCBSTot>");
        assertThat(xml).contains("<IS>", "<vIS>2.00</vIS>", "<ISTot>");

        XsdSchemaValidator validator = new XsdSchemaValidator();
        assertThat(validator.validateNfeXml(xml).valid()).isTrue();

        String xxePayload = "<?xml version=\"1.0\"?><!DOCTYPE foo [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><NFe/>";
        assertThatThrownBy(() -> validator.validateOrThrow(xxePayload))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void geraQrCodeNfceVersao2ComCscEVersao3Nt2025001SemCsc() throws Exception {
        NfceQrCodeGenerator qrGen = new NfceQrCodeGenerator();
        LocalDateTime agora = LocalDateTime.of(2026, 11, 20, 18, 5, 0);
        ChaveGerada chave = ChaveAcessoGenerator.gerar(
                "SP", agora, "11222333000181", ModeloDocumentoFiscal.NFCE, 1, 22L, TipoEmissaoFiscal.NORMAL);

        QrCodeResult v2Online = qrGen.gerar(
                "SP", AmbienteFiscal.HOMOLOGACAO, chave.chave44(), "2.00", false,
                agora, new BigDecimal("50.00"), null, null, null,
                "000001", "TOKEN-CSC-HOMOLOG", null);
        assertThat(v2Online.versao()).isEqualTo("2.00");
        assertThat(v2Online.qrCodeUrl()).contains("?p=" + chave.chave44() + "|2|2|1|");

        QrCodeResult v3Online = qrGen.gerar(
                "SP", AmbienteFiscal.HOMOLOGACAO, chave.chave44(), "3.00", false,
                agora, new BigDecimal("50.00"), null, null, null,
                null, null, null);
        assertThat(v3Online.versao()).isEqualTo("3.00");
        assertThat(v3Online.qrCodeUrl()).endsWith("?p=" + chave.chave44() + "|3|2");

        var p12 = TestPkcs12Helper.generateSelfSignedP12("APEX TESTE:11222333000181", "test-only-pwd", 30);
        QrCodeResult v3Offline = qrGen.gerar(
                "SP", AmbienteFiscal.HOMOLOGACAO, chave.chave44(), "3.00", true,
                agora, new BigDecimal("50.00"), null, "2", "12345678909",
                null, null, p12.privateKey());
        assertThat(v3Offline.versao()).isEqualTo("3.00");
        assertThat(v3Offline.qrCodeUrl()).contains(chave.chave44() + "|3|2|20|50.00|2|12345678909|");
    }
}
