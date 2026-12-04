package com.apexgestor.fiscal.danfe;

import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.Barcode128;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/**
 * Renderizador oficial de DANFE via OpenPDF 3.0.7:
 * - DANFE NF-e A4 (modelo 55) com codigo de barras Code128 da chave de acesso
 * - DANFE NFC-e 80mm e 58mm PDF (modelo 65) + payload termico ESC/POS
 *
 * <p>Ressalva legal explicita: o DANFE e apenas representacao grafica auxiliar do XML autorizado.
 */
@Component
public class DanfeRenderer {

    private static final DateTimeFormatter DT_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final Font FONT_TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
    private static final Font FONT_SUBTITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
    private static final Font FONT_NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 7);
    private static final Font FONT_SMALL = FontFactory.getFont(FontFactory.HELVETICA, 6);

    public byte[] renderDanfeA4Pdf(
            NotaFiscalSaida nota,
            String emitenteNome,
            String emitenteCnpj,
            String emitenteIe,
            String destinatarioNome,
            String destinatarioDoc) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 24, 24, 24, 24);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            doc.open();

            if (nota.getTipoEmissao() != TipoEmissaoFiscal.NORMAL.getCodigo()) {
                Paragraph contBanner = new Paragraph(
                        "EMITIDA EM CONTINGENCIA (" + TipoEmissaoFiscal.fromCodigo(nota.getTipoEmissao()).getDescricao()
                                + ") - Pendente de autorizacao definitiva na SEFAZ",
                        FONT_SUBTITLE);
                contBanner.setAlignment(Element.ALIGN_CENTER);
                doc.add(contBanner);
            }
            if (Integer.valueOf(AmbienteFiscal.HOMOLOGACAO.getCodigoSefaz()).equals(nota.getAmbiente())) {
                Paragraph homol = new Paragraph(
                        "AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL", FONT_SUBTITLE);
                homol.setAlignment(Element.ALIGN_CENTER);
                doc.add(homol);
            }

            PdfPTable header = new PdfPTable(3);
            header.setWidthPercentage(100);
            header.setWidths(new float[]{40f, 25f, 35f});

            header.addCell(cell(
                    nonBlank(emitenteNome, "EMITENTE")
                            + "\nCNPJ: " + formatCnpjCpf(emitenteCnpj)
                            + "\nIE: " + nonBlank(emitenteIe, "ISENTO"),
                    FONT_NORMAL));

            header.addCell(cell(
                    "DANFE\nDocumento Auxiliar da Nota Fiscal Eletronica\n"
                            + "0 - ENTRADA / 1 - SAIDA: 1\n"
                            + "N. " + nota.getNumero() + " | Serie " + nota.getSerie(),
                    FONT_SUBTITLE));

            PdfPCell chaveCell = new PdfPCell();
            chaveCell.setPadding(4);
            Barcode128 barcode = new Barcode128();
            barcode.setCode(nota.getChaveAcesso());
            barcode.setCodeType(Barcode128.CODE128);
            barcode.setBarHeight(24f);
            Image barcodeImg = barcode.createImageWithBarcode(writer.getDirectContent(), null, null);
            barcodeImg.scalePercent(75);
            chaveCell.addElement(barcodeImg);
            chaveCell.addElement(new Paragraph("CHAVE DE ACESSO:\n" + formatChave(nota.getChaveAcesso()), FONT_SMALL));
            header.addCell(chaveCell);
            doc.add(header);

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.setSpacingBefore(6);
            meta.addCell(cell("NATUREZA DA OPERACAO: " + nota.getNaturezaOperacao(), FONT_NORMAL));
            meta.addCell(cell("PROTOCOLO DE AUTORIZACAO: "
                    + nonBlank(nota.getNumeroProtocolo(), "PENDENTE / CONTINGENCIA")
                    + " (" + nota.getStatusSefaz() + ")", FONT_NORMAL));
            meta.addCell(cell("DESTINATARIO: " + nonBlank(destinatarioNome, "CONSUMIDOR FINAL")
                    + " | DOC: " + formatCnpjCpf(destinatarioDoc), FONT_NORMAL));
            meta.addCell(cell("DATA EMISSAO: " + nota.getDataEmissao().format(DT_FORMATTER), FONT_NORMAL));
            doc.add(meta);

            PdfPTable itensTable = new PdfPTable(8);
            itensTable.setWidthPercentage(100);
            itensTable.setSpacingBefore(8);
            itensTable.setWidths(new float[]{10f, 32f, 10f, 8f, 7f, 10f, 11f, 12f});
            for (String h : new String[]{"COD", "DESCRICAO", "NCM", "CFOP", "UN", "QTD", "VL UNIT", "VL TOTAL"}) {
                itensTable.addCell(cell(h, FONT_SUBTITLE));
            }
            for (NotaFiscalSaidaItem item : nota.getItens()) {
                itensTable.addCell(cell(item.getCodigoProduto(), FONT_SMALL));
                itensTable.addCell(cell(item.getDescricao(), FONT_SMALL));
                itensTable.addCell(cell(item.getNcm(), FONT_SMALL));
                itensTable.addCell(cell(item.getCfop(), FONT_SMALL));
                itensTable.addCell(cell(item.getUnidadeComercial(), FONT_SMALL));
                itensTable.addCell(cell(item.getQuantidadeComercial().toPlainString(), FONT_SMALL));
                itensTable.addCell(cell("R$ " + item.getValorUnitarioComercial().toPlainString(), FONT_SMALL));
                itensTable.addCell(cell("R$ " + item.getValorBruto().toPlainString(), FONT_SMALL));
            }
            doc.add(itensTable);

            PdfPTable totals = new PdfPTable(4);
            totals.setWidthPercentage(100);
            totals.setSpacingBefore(8);
            totals.addCell(cell("VL PRODUTOS: R$ " + nota.getValorProdutos(), FONT_NORMAL));
            totals.addCell(cell("DESCONTO: R$ " + nota.getValorDesconto(), FONT_NORMAL));
            totals.addCell(cell("ICMS: R$ " + nota.getValorIcms() + " | ST: R$ " + nota.getValorIcmsSt(), FONT_NORMAL));
            totals.addCell(cell("VALOR TOTAL NF: R$ " + nota.getValorTotal(), FONT_SUBTITLE));
            if (nota.getValorCbs().compareTo(BigDecimal.ZERO) > 0
                    || nota.getValorIbsUf().compareTo(BigDecimal.ZERO) > 0
                    || nota.getValorIs().compareTo(BigDecimal.ZERO) > 0) {
                totals.addCell(cell("IBS (UF+Mun): R$ " + nota.getValorIbsUf().add(nota.getValorIbsMun()), FONT_SMALL));
                totals.addCell(cell("CBS: R$ " + nota.getValorCbs(), FONT_SMALL));
                totals.addCell(cell("IS: R$ " + nota.getValorIs(), FONT_SMALL));
                totals.addCell(cell("IBPT Lei 12.741: R$ " + nota.getValorTributosAproxIbpt(), FONT_SMALL));
            }
            doc.add(totals);

            Paragraph disclaimer = new Paragraph(
                    "DANFE e representacao grafica auxiliar. A validade juridica e fiscal depende do arquivo XML assinado e autorizado pela SEFAZ.",
                    FONT_SMALL);
            disclaimer.setSpacingBefore(8);
            doc.add(disclaimer);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar DANFE A4 PDF.", ex);
        }
    }

    public byte[] renderDanfeNfceTermicaPdf(
            NotaFiscalSaida nota,
            String emitenteNome,
            String emitenteCnpj,
            String destinatarioDoc,
            int larguraMm) {
        float widthPt = larguraMm <= 58 ? 164f : 226f;
        Rectangle pageSize = new Rectangle(widthPt, 680f);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(pageSize, 8, 8, 10, 10);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addCentered(doc, nonBlank(emitenteNome, "EMITENTE"), FONT_SUBTITLE);
            addCentered(doc, "CNPJ: " + formatCnpjCpf(emitenteCnpj), FONT_SMALL);
            addCentered(doc, "DANFE NFC-e - Documento Auxiliar", FONT_SUBTITLE);
            addCentered(doc, "Nao permite aproveitamento de credito de ICMS", FONT_SMALL);

            if (nota.getTipoEmissao() == TipoEmissaoFiscal.OFFLINE_NFCE.getCodigo()
                    || nota.getTipoEmissao() != TipoEmissaoFiscal.NORMAL.getCodigo()) {
                addCentered(doc, "EMITIDA EM CONTINGENCIA", FONT_TITLE);
                addCentered(doc, "Pendente de autorizacao em ate 24 horas", FONT_SMALL);
            }
            if (Integer.valueOf(AmbienteFiscal.HOMOLOGACAO.getCodigoSefaz()).equals(nota.getAmbiente())) {
                addCentered(doc, "EMITIDA EM HOMOLOGACAO - SEM VALOR FISCAL", FONT_SMALL);
            }

            doc.add(new Paragraph("----------------------------------------", FONT_SMALL));
            for (NotaFiscalSaidaItem item : nota.getItens()) {
                doc.add(new Paragraph(
                        item.getNumeroItem() + " " + item.getCodigoProduto() + " " + item.getDescricao()
                                + "\n  " + item.getQuantidadeComercial() + " " + item.getUnidadeComercial()
                                + " x R$ " + item.getValorUnitarioComercial() + " = R$ " + item.getValorBruto(),
                        FONT_SMALL));
            }
            doc.add(new Paragraph("----------------------------------------", FONT_SMALL));
            doc.add(new Paragraph("Qtd. total de itens: " + nota.getItens().size(), FONT_SMALL));
            doc.add(new Paragraph("Valor Total: R$ " + nota.getValorTotal(), FONT_SUBTITLE));
            if (nota.getValorTributosAproxIbpt().compareTo(BigDecimal.ZERO) > 0) {
                doc.add(new Paragraph("Tributos aprox. IBPT (Lei 12.741): R$ " + nota.getValorTributosAproxIbpt(), FONT_SMALL));
            }

            doc.add(new Paragraph("NFC-e n. " + nota.getNumero() + " Serie " + nota.getSerie()
                    + " Emissao " + nota.getDataEmissao().format(DT_FORMATTER), FONT_SMALL));
            if (nota.getNumeroProtocolo() != null && !nota.getNumeroProtocolo().isBlank()) {
                doc.add(new Paragraph("Protocolo: " + nota.getNumeroProtocolo(), FONT_SMALL));
            }
            doc.add(new Paragraph("Consumidor: " + (destinatarioDoc == null || destinatarioDoc.isBlank()
                    ? "NAO IDENTIFICADO" : formatCnpjCpf(destinatarioDoc)), FONT_SMALL));
            doc.add(new Paragraph("Chave: " + formatChave(nota.getChaveAcesso()), FONT_SMALL));
            doc.add(new Paragraph("Consulte pela Chave em: " + nonBlank(nota.getUrlConsultaChave(), "Portal SEFAZ"), FONT_SMALL));
            if (nota.getQrcodeUrl() != null && !nota.getQrcodeUrl().isBlank()) {
                doc.add(new Paragraph("QR Code (" + nonBlank(nota.getQrcodeVersao(), "3.00") + "): " + nota.getQrcodeUrl(), FONT_SMALL));
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar DANFE NFC-e PDF.", ex);
        }
    }

    public byte[] renderEscPosPayload(
            NotaFiscalSaida nota,
            String emitenteNome,
            String emitenteCnpj,
            String destinatarioDoc) {
        StringBuilder sb = new StringBuilder();
        sb.append("\u001B@"); // ESC @ Initialize printer
        sb.append("\u001Ba\u0001"); // Center align
        sb.append("\u001BE\u0001").append(nonBlank(emitenteNome, "EMITENTE")).append("\n\u001BE\u0000");
        sb.append("CNPJ: ").append(formatCnpjCpf(emitenteCnpj)).append("\n");
        sb.append("DANFE NFC-e - Documento Auxiliar\n");
        if (nota.getTipoEmissao() != TipoEmissaoFiscal.NORMAL.getCodigo()) {
            sb.append("*** EMITIDA EM CONTINGENCIA ***\n");
            sb.append("Pendente de autorizacao na SEFAZ\n");
        }
        sb.append("\u001Ba\u0000"); // Left align
        sb.append("--------------------------------\n");
        for (NotaFiscalSaidaItem item : nota.getItens()) {
            sb.append(item.getNumeroItem()).append(" ")
                    .append(item.getDescricao()).append("\n")
                    .append("  ").append(item.getQuantidadeComercial())
                    .append(" ").append(item.getUnidadeComercial())
                    .append(" x ").append(item.getValorUnitarioComercial())
                    .append(" = ").append(item.getValorBruto()).append("\n");
        }
        sb.append("--------------------------------\n");
        sb.append("\u001BE\u0001TOTAL R$ ").append(nota.getValorTotal()).append("\u001BE\u0000\n");
        sb.append("NFC-e n. ").append(nota.getNumero()).append(" Serie ").append(nota.getSerie()).append("\n");
        sb.append("Chave: ").append(nota.getChaveAcesso()).append("\n");
        if (nota.getNumeroProtocolo() != null) {
            sb.append("Protocolo: ").append(nota.getNumeroProtocolo()).append("\n");
        }
        if (destinatarioDoc != null && !destinatarioDoc.isBlank()) {
            sb.append("Consumidor: ").append(formatCnpjCpf(destinatarioDoc)).append("\n");
        }
        if (nota.getQrcodeUrl() != null && !nota.getQrcodeUrl().isBlank()) {
            sb.append("QRCODE: ").append(nota.getQrcodeUrl()).append("\n");
        }
        sb.append("\n\n\u001DV\u0000"); // GS V 0 Full cut
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] renderByModelo(
            NotaFiscalSaida nota,
            String emitenteNome,
            String emitenteCnpj,
            String emitenteIe,
            String destinatarioNome,
            String destinatarioDoc,
            Integer larguraMm) {
        if (ModeloDocumentoFiscal.NFCE.getCodigo().equals(nota.getModelo())) {
            int width = larguraMm != null && larguraMm <= 58 ? 58 : 80;
            return renderDanfeNfceTermicaPdf(nota, emitenteNome, emitenteCnpj, destinatarioDoc, width);
        }
        return renderDanfeA4Pdf(nota, emitenteNome, emitenteCnpj, emitenteIe, destinatarioNome, destinatarioDoc);
    }

    private static void addCentered(Document doc, String text, Font font) throws Exception {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        doc.add(p);
    }

    private static PdfPCell cell(String text, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, font));
        c.setPadding(4);
        return c;
    }

    private static String formatChave(String chave) {
        if (chave == null || chave.length() != 44) {
            return nonBlank(chave, "");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 44; i += 4) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(chave, i, i + 4);
        }
        return sb.toString();
    }

    private static String formatCnpjCpf(String doc) {
        if (doc == null || doc.isBlank()) {
            return "";
        }
        String d = doc.replaceAll("\\D", "");
        if (d.length() == 14) {
            return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8)
                    + "/" + d.substring(8, 12) + "-" + d.substring(12, 14);
        }
        if (d.length() == 11) {
            return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9, 11);
        }
        return doc;
    }

    private static String nonBlank(String val, String fallback) {
        return val != null && !val.isBlank() ? val.trim() : fallback;
    }
}
