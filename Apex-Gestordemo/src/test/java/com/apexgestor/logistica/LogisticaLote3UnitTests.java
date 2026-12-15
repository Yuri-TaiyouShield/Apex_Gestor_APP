package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.xml.XmlNfe400Builder;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.DestinatarioXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.EmitenteXmlData;
import com.apexgestor.fiscal.xml.XmlNfe400Builder.PagamentoXmlData;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CapacidadeResumoResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CargaAjudanteResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CargaParadaResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CargaResponse;
import com.apexgestor.logistica.carga.CargaRomaneioService;
import com.apexgestor.logistica.carga.CargaStatus;
import com.apexgestor.logistica.carga.LogisticaCarga;
import com.apexgestor.logistica.carga.LogisticaCargaParada;
import com.apexgestor.logistica.carga.ParadaStatus;
import com.apexgestor.logistica.carga.RomaneioPdfGenerator;
import com.apexgestor.logistica.config.LogisticaParametroFilial;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemDocumentoResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemEntregaItemResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemEntregaResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemVolumeResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaPdfGenerator;
import com.apexgestor.logistica.ordem.OrdemEntregaQrSupport;
import com.apexgestor.logistica.ordem.OrdemEntregaStatus;
import com.apexgestor.logistica.ordem.TipoDocumentoOrdem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class LogisticaLote3UnitTests {

    @Test
    void sequenciaFifoCalculaLifoInversoDeterministico() {
        LogisticaCargaParada p1 = new LogisticaCargaParada();
        p1.setOrdemEntregaId(101L);
        LogisticaCargaParada p2 = new LogisticaCargaParada();
        p2.setOrdemEntregaId(102L);
        LogisticaCargaParada p3 = new LogisticaCargaParada();
        p3.setOrdemEntregaId(103L);

        CargaRomaneioService.aplicarSequenciaFifoELifo(List.of(p1, p2, p3));

        assertThat(p1.getSequenciaEntregaFifo()).isEqualTo(1);
        assertThat(p1.getOrdemCarregamentoLifo()).isEqualTo(3);
        assertThat(p2.getSequenciaEntregaFifo()).isEqualTo(2);
        assertThat(p2.getOrdemCarregamentoLifo()).isEqualTo(2);
        assertThat(p3.getSequenciaEntregaFifo()).isEqualTo(3);
        assertThat(p3.getOrdemCarregamentoLifo()).isEqualTo(1);
    }

    @Test
    void avaliacaoCapacidadeDetectaSobrecargaDePesoVolumeEVolumesComTolerancia() {
        LogisticaCarga carga = new LogisticaCarga();
        carga.setCapacidadePesoUtilKg(new BigDecimal("1000.0000"));
        carga.setCapacidadeVolumeM3(new BigDecimal("10.000000"));
        carga.setCapacidadeVolumesMax(20);
        carga.setPesoTotalKg(new BigDecimal("1050.0000"));
        carga.setVolumeTotalM3(new BigDecimal("8.000000"));
        carga.setVolumesTotais(15);

        LogisticaParametroFilial paramSemTol = new LogisticaParametroFilial();
        paramSemTol.setToleranciaSobrecargaPct(BigDecimal.ZERO);
        var semTol = CargaRomaneioService.avaliarCapacidade(carga, paramSemTol);
        assertThat(semTol.excedida()).isTrue();
        assertThat(semTol.detalhe()).contains("peso");

        LogisticaParametroFilial paramCom5Pct = new LogisticaParametroFilial();
        paramCom5Pct.setToleranciaSobrecargaPct(new BigDecimal("5.00"));
        var comTol = CargaRomaneioService.avaliarCapacidade(carga, paramCom5Pct);
        assertThat(comTol.excedida()).isFalse();

        carga.setVolumesTotais(25);
        var excessoVols = CargaRomaneioService.avaliarCapacidade(carga, paramCom5Pct);
        assertThat(excessoVols.excedida()).isTrue();
        assertThat(excessoVols.detalhe()).contains("volumes");
    }

    @Test
    void qrSupportDerivaTokenOpacoDeterministicoEHashSha256() {
        OrdemEntregaQrSupport qr = new OrdemEntregaQrSupport("unit-test-hmac-key");
        String salt = qr.newSalt();
        String token1 = qr.deriveOpaqueToken(10L, 1L, "OE-20260417-ABC123", salt);
        String token2 = qr.deriveOpaqueToken(10L, 1L, "OE-20260417-ABC123", salt);
        String tokenOutroTenant = qr.deriveOpaqueToken(11L, 1L, "OE-20260417-ABC123", salt);

        assertThat(token1).startsWith("OE-").isEqualTo(token2);
        assertThat(token1).isNotEqualTo(tokenOutroTenant);
        assertThat(qr.sha256Hex(token1)).hasSize(64).isEqualTo(qr.sha256Hex(token2));
    }

    @Test
    void pdfOrdemEntregaGeraQrCodeEOmiteValoresFinanceirosDeVenda() throws Exception {
        EmpresaRepository empRepo = mock(EmpresaRepository.class);
        FilialRepository filRepo = mock(FilialRepository.class);
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Apex Materiais Ltda");
        Filial fil = new Filial();
        fil.setNome("Matriz Brasilia");
        fil.setCnpj("11222333000181");
        when(empRepo.findById(1L)).thenReturn(Optional.of(emp));
        when(filRepo.findById(2L)).thenReturn(Optional.of(fil));

        OrdemEntregaPdfGenerator gen = new OrdemEntregaPdfGenerator(empRepo, filRepo);
        OrdemEntregaResponse ordem = new OrdemEntregaResponse(
                50L, 1L, 2L, "OE-20260417-XYZ999", "OE-OPAQUETOKEN1234567890",
                700L, List.of(700L, 701L), 10L, null, 30L, "Construtora Horizonte", "12345678000199",
                null, null, null, null, "Manha 08h-12h", OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO,
                "Carlos Recebedor", "61999998888", "Av Central, 500 - Asa Norte, Brasilia/DF",
                "Portao Azul", "Ligar 15min antes", "Caminhao ABC1D23",
                new BigDecimal("180.5000"), new BigDecimal("1.250000"), 2, new BigDecimal("987.65"),
                LocalDate.of(2026, 4, 20), "Cuidado na descarga", "Manter na horizontal", "Interna",
                1, LocalDateTime.of(2026, 4, 17, 10, 30), 1L, "gerente", 0L,
                List.of(new OrdemEntregaItemResponse(
                        1L, 700L, "VD-700", 10L, 11L, 200L, "Porcelanato 60x60", "7890001112223",
                        "CX", new BigDecimal("10.0000"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("180.5000"), new BigDecimal("1.250000"), "LT-99", "SR-01",
                        LocalDate.of(2027, 12, 31), true)),
                List.of(new OrdemVolumeResponse(
                        1L, "OE-20260417-XYZ999-V01", "OE-20260417-XYZ999 [01/02]", 1, 2,
                        new BigDecimal("90.2500"), new BigDecimal("0.625000"), "Pallet 1", false, null)),
                List.of(new OrdemDocumentoResponse(
                        1L, TipoDocumentoOrdem.NFE, 88L, "1/450", "35260411222333000181550010000004501000000019",
                        "NF-e autorizada", LocalDateTime.now())),
                null);

        byte[] pdf = gen.gerarPdf(ordem);
        assertThat(pdf).isNotEmpty();

        PdfReader reader = new PdfReader(pdf);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();

        assertThat(text).contains("ORDEM DE ENTREGA");
        assertThat(text).contains("OE-20260417-XYZ999");
        assertThat(text).contains("Porcelanato 60x60");
        assertThat(text).contains("[FRAGIL]");
        assertThat(text).contains("LT-99");
        assertThat(text).contains("COMPROVANTE DE RECEBIMENTO");
        // Protecao operacional: valor de frete/venda nao deve aparecer no PDF da ordem de entrega
        assertThat(text).doesNotContain("987.65").doesNotContain("987,65").doesNotContain("R$");
    }

    @Test
    void pdfCarregamentoLifoOrdenaParadasInversamenteAoFifo() throws Exception {
        EmpresaRepository empRepo = mock(EmpresaRepository.class);
        FilialRepository filRepo = mock(FilialRepository.class);
        when(empRepo.findById(1L)).thenReturn(Optional.empty());
        when(filRepo.findById(1L)).thenReturn(Optional.empty());

        RomaneioPdfGenerator gen = new RomaneioPdfGenerator(empRepo, filRepo);
        CargaResponse carga = new CargaResponse(
                10L, 1L, 1L, "ROM-20260417-001", "MAN-20260417-001", CargaStatus.PLANEJADA,
                1L, "ABC1D23", "Iveco Daily", 1L, "Joao Motorista", "12345678900",
                null, null, null, null, LocalDate.of(2026, 4, 20), LocalTime.of(8, 0),
                new CapacidadeResumoResponse(new BigDecimal("500"), new BigDecimal("1000"), new BigDecimal("50.00"),
                        new BigDecimal("2"), new BigDecimal("10"), new BigDecimal("20.00"), 3, 10, false, false, null, null),
                1, null, null, null, "Obs carga", "gerente", LocalDateTime.now(), 0L,
                List.of(new CargaAjudanteResponse(1L, 5L, "Pedro Ajudante", "61988887777")),
                List.of(
                        new CargaParadaResponse(1L, 11L, "OE-PRIMEIRA", OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO,
                                1, 2, 1L, "Cliente Primeiro", "End 1", null, 100, ParadaStatus.PENDENTE, false,
                                new BigDecimal("200"), new BigDecimal("1"), 1, List.of(1L), null, null),
                        new CargaParadaResponse(2L, 12L, "OE-ULTIMA", OrdemEntregaStatus.AGUARDANDO_CARREGAMENTO,
                                2, 1, 2L, "Cliente Ultimo", "End 2", null, 100, ParadaStatus.PENDENTE, false,
                                new BigDecimal("300"), new BigDecimal("1"), 2, List.of(2L), null, null)),
                List.of());

        byte[] pdf = gen.gerarPlanoCarregamentoLifoPdf(carga);
        PdfReader reader = new PdfReader(pdf);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();

        assertThat(text).contains("ORDEM LIFO");
        assertThat(text.indexOf("OE-ULTIMA")).isLessThan(text.indexOf("OE-PRIMEIRA"));
    }

    @Test
    void xmlNfe400BuilderRefleteModFrete0ComFreteEModFrete9SemTransporte() {
        XmlNfe400Builder builder = new XmlNfe400Builder();
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setModelo("55");
        nota.setSerie(1);
        nota.setNumero(10L);
        nota.setChaveAcesso("35260411222333000181550010000000101123456789");
        nota.setAmbiente(2);
        nota.setTipoEmissao(1);
        nota.setFinalidade(1);
        nota.setNaturezaOperacao("VENDA DE MERCADORIA");
        nota.setDataEmissao(LocalDateTime.of(2026, 4, 17, 12, 0));
        nota.setValorProdutos(new BigDecimal("100.00"));
        nota.setValorFrete(new BigDecimal("25.00"));
        nota.setValorTotal(new BigDecimal("125.00"));

        NotaFiscalSaidaItem item = new NotaFiscalSaidaItem();
        item.setNumeroItem(1);
        item.setCodigoProduto("P1");
        item.setDescricao("Cimento CP-II");
        item.setNcm("25232910");
        item.setCfop("5102");
        item.setUnidadeComercial("SC");
        item.setQuantidadeComercial(BigDecimal.ONE);
        item.setValorUnitarioComercial(new BigDecimal("100.00"));
        item.setUnidadeTributavel("SC");
        item.setQuantidadeTributavel(BigDecimal.ONE);
        item.setValorUnitarioTributavel(new BigDecimal("100.00"));
        item.setValorBruto(new BigDecimal("100.00"));
        item.setValorFrete(new BigDecimal("25.00"));
        nota.setItens(List.of(item));

        EmitenteXmlData emit = new EmitenteXmlData("11222333000181", "Emitente", "Emit", "123456789",
                null, null, 1, "SP", "3550308", "Sao Paulo", "Av Paulista", "100", null, "Centro", "01001000");
        DestinatarioXmlData dest = new DestinatarioXmlData("12345678909", "Cliente", 9, null, null,
                "SP", "3550308", "Sao Paulo", "Rua B", "10", "Centro", "01001000");
        List<PagamentoXmlData> pags = List.of(new PagamentoXmlData("01", new BigDecimal("125.00"), BigDecimal.ZERO));

        String xmlComFrete = builder.buildNfeXml(nota, new ConfiguracaoFiscalFilial(), emit, dest, pags, "12345678", 9, null);
        assertThat(xmlComFrete).contains("<modFrete>0</modFrete>").contains("<vFrete>25.00</vFrete>");

        nota.setValorFrete(BigDecimal.ZERO);
        item.setValorFrete(BigDecimal.ZERO);
        nota.setValorTotal(new BigDecimal("100.00"));
        String xmlSemFrete = builder.buildNfeXml(nota, new ConfiguracaoFiscalFilial(), emit, dest, pags, "12345678", 9, null);
        assertThat(xmlSemFrete).contains("<modFrete>9</modFrete>");

        // Entrega domicilio mesmo com frete gratis (valorFrete=0) recebe modFreteOverride="0"
        String xmlEntregaGratis = builder.buildNfeXml(
                nota, new ConfiguracaoFiscalFilial(), emit, dest, pags, "12345678", 9, null, "0");
        assertThat(xmlEntregaGratis).contains("<modFrete>0</modFrete>");
    }
}
