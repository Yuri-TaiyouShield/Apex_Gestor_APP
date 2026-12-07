package com.apexgestor.fiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.apexgestor.fiscal.danfe.DanfeRenderer;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import java.awt.image.BufferedImage;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;

class DanfeQrCodeRealTests {

    private final DanfeRenderer renderer = new DanfeRenderer();

    @Test
    void danfeNfce80mmE58mmEmbutemQrCodeIso18004RealDecodificavelViaPdfBoxEZxing() throws Exception {
        String urlV3 = "https://www.nfce.fazenda.sp.gov.br/NFCeConsultaPublica/Paginas/ConsultaQRCode.aspx"
                + "?p=35261211222333000181650010000043211000043219|3|2|1|A1B2C3D4E5F60718293A4B5C6D7E8F901234567890ABCDEF";
        String urlV2 = "https://www.fazenda.pr.gov.br/nfce/qrcode"
                + "?p=41261211222333000181650010000001231000001235|2|2|01|9F8E7D6C5B4A3210FEDCBA9876543210";

        assertPdfQrRoundTrip(urlV3, "3.00", 80);
        assertPdfQrRoundTrip(urlV3, "3.00", 58);
        assertPdfQrRoundTrip(urlV2, "2.00", 80);
        assertPdfQrRoundTrip(urlV2, "2.00", 58);
    }

    @Test
    void rejeitaPayloadQrVazioOuNulo() throws Exception {
        NotaFiscalSaida nota = criarNfce("https://www.nfce.fazenda.sp.gov.br/qrcode?p=123", "3.00");
        nota.setQrcodeUrl("   ");
        byte[] pdf = renderer.renderDanfeNfceTermicaPdf(nota, "Apex Loja", "11222333000181", null, 80);
        assertThat(pdf).isNotEmpty();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(extractImagesFromPage(document.getPage(0))).isEmpty();
        }

        assertThatThrownBy(() -> DanfeRenderer.gerarQrCodePng("   ", 280))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DanfeRenderer.gerarQrCodePng(null, 280))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private void assertPdfQrRoundTrip(String expectedQrUrl, String qrVersao, int larguraMm) throws Exception {
        NotaFiscalSaida nota = criarNfce(expectedQrUrl, qrVersao);
        byte[] pdfBytes = renderer.renderDanfeNfceTermicaPdf(
                nota,
                "Apex Comercio de Teste Ltda",
                "11222333000181",
                "12345678909",
                larguraMm);

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);

            List<BufferedImage> embeddedImages = extractImagesFromPage(document.getPage(0));
            assertThat(embeddedImages)
                    .as("DANFE NFC-e %dmm deve conter imagem XObject do QR Code", larguraMm)
                    .hasSize(1);

            BufferedImage qrImage = embeddedImages.get(0);
            assertQuietZoneIsWhite(qrImage, larguraMm);

            Result decodedFromXObject = decodeQrCode(qrImage);
            assertThat(decodedFromXObject.getBarcodeFormat()).isEqualTo(BarcodeFormat.QR_CODE);
            assertThat(decodedFromXObject.getText()).isEqualTo(expectedQrUrl);

            // Também valida renderização raster da página inteira via PDFBox
            BufferedImage renderedPage = new PDFRenderer(document).renderImageWithDPI(0, 260f);
            Result decodedFromPage = decodeQrCode(renderedPage);
            assertThat(decodedFromPage.getBarcodeFormat()).isEqualTo(BarcodeFormat.QR_CODE);
            assertThat(decodedFromPage.getText()).isEqualTo(expectedQrUrl);
        }
    }

    private static List<BufferedImage> extractImagesFromPage(PDPage page) throws Exception {
        List<BufferedImage> images = new ArrayList<>();
        PDResources resources = page.getResources();
        for (COSName name : resources.getXObjectNames()) {
            PDXObject xObject = resources.getXObject(name);
            if (xObject instanceof PDImageXObject imageXObject) {
                images.add(imageXObject.getImage());
            }
        }
        return images;
    }

    private static Result decodeQrCode(BufferedImage image) throws Exception {
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE));
        hints.put(DecodeHintType.CHARACTER_SET, "UTF-8");

        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        return new MultiFormatReader().decode(bitmap, hints);
    }

    private static void assertQuietZoneIsWhite(BufferedImage img, int larguraMm) {
        int w = img.getWidth();
        int h = img.getHeight();
        assertThat(w).isGreaterThanOrEqualTo(180);
        assertThat(h).isGreaterThanOrEqualTo(180);

        int whiteRgb = 0xFFFFFF;
        assertThat(img.getRGB(0, 0) & 0xFFFFFF).as("top-left quiet zone %dmm", larguraMm).isEqualTo(whiteRgb);
        assertThat(img.getRGB(w - 1, 0) & 0xFFFFFF).as("top-right quiet zone %dmm", larguraMm).isEqualTo(whiteRgb);
        assertThat(img.getRGB(0, h - 1) & 0xFFFFFF).as("bottom-left quiet zone %dmm", larguraMm).isEqualTo(whiteRgb);
        assertThat(img.getRGB(w - 1, h - 1) & 0xFFFFFF).as("bottom-right quiet zone %dmm", larguraMm).isEqualTo(whiteRgb);
    }

    private static NotaFiscalSaida criarNfce(String qrUrl, String qrVersao) {
        NotaFiscalSaida nfce = new NotaFiscalSaida();
        nfce.setEmpresaId(1L);
        nfce.setFilialId(1L);
        nfce.setModelo("65");
        nfce.setSerie(1);
        nfce.setNumero(4321L);
        nfce.setAmbiente(AmbienteFiscal.HOMOLOGACAO.getCodigoSefaz());
        nfce.setTipoEmissao(1);
        nfce.setStatusSefaz(StatusNotaFiscal.AUTORIZADA);
        nfce.setNaturezaOperacao("VENDA AO CONSUMIDOR");
        nfce.setDataEmissao(LocalDateTime.of(2026, 12, 7, 10, 15, 0));
        nfce.setChaveAcesso("35261211222333000181650010000043211000043219");
        nfce.setNumeroProtocolo("135260000009999");
        nfce.setValorProdutos(new BigDecimal("49.90"));
        nfce.setValorDesconto(BigDecimal.ZERO);
        nfce.setValorTotal(new BigDecimal("49.90"));
        nfce.setQrcodeVersao(qrVersao);
        nfce.setUrlConsultaChave("https://www.nfce.fazenda.sp.gov.br/consulta");
        nfce.setQrcodeUrl(qrUrl);
        nfce.setXmlEnvio("<NFe><infNFe><pag><detPag><tPag>17</tPag><vPag>49.90</vPag></detPag></pag></infNFe></NFe>");

        NotaFiscalSaidaItem item = new NotaFiscalSaidaItem();
        item.setNotaFiscalSaida(nfce);
        item.setNumeroItem(1);
        item.setCodigoProduto("CAFE-01");
        item.setDescricao("Cafe Especial Torrado 500g");
        item.setNcm("09012100");
        item.setCfop("5102");
        item.setUnidadeComercial("UN");
        item.setQuantidadeComercial(new BigDecimal("1.0000"));
        item.setValorUnitarioComercial(new BigDecimal("49.9000"));
        item.setValorBruto(new BigDecimal("49.90"));
        nfce.setItens(List.of(item));
        return nfce;
    }
}
