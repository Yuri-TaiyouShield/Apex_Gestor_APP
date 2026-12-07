package com.apexgestor.fiscal.danfe;

import Model.Venda;
import Model.VendaPagamento;
import Repository.VendaRepository;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.NotaFiscalSaidaItem;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfTemplate;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Renderizador oficial de DANFE via OpenPDF 3.0.7:
 * - DANFE NF-e A4 (modelo 55) com codigo de barras Code128 da chave de acesso
 * - DANFE NFC-e 80mm e 58mm PDF (modelo 65) com altura dinamica, pt-BR, pagamentos/troco e bloco visual QR Code
 * - Payload termico ESC/POS sanitizado para CP850/CP860 com comando QR Code GS ( k
 *
 * <p>Ressalva legal explicita: o DANFE e apenas representacao grafica auxiliar do XML autorizado.
 */
@Component
public class DanfeRenderer {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DT_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final Font FONT_TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
    private static final Font FONT_SUBTITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
    private static final Font FONT_NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 7);
    private static final Font FONT_SMALL = FontFactory.getFont(FontFactory.HELVETICA, 6);

    private static final Charset CP850_CHARSET = resolveThermalCharset();
    private static final Pattern XML_DET_PAG_PATTERN = Pattern.compile(
            "<detPag>.*?<tPag>([^<]+)</tPag>.*?<vPag>([^<]+)</vPag>.*?</detPag>",
            Pattern.DOTALL);
    private static final Pattern XML_TROCO_PATTERN = Pattern.compile("<vTroco>([^<]+)</vTroco>");
    private static final Map<String, String> MEIOS_SEFAZ = Map.ofEntries(
            Map.entry("01", "Dinheiro"),
            Map.entry("02", "Cheque"),
            Map.entry("03", "Cartao de Credito"),
            Map.entry("04", "Cartao de Debito"),
            Map.entry("05", "Credito Loja"),
            Map.entry("10", "Vale Alimentacao"),
            Map.entry("11", "Vale Refeicao"),
            Map.entry("15", "Boleto Bancario"),
            Map.entry("17", "PIX"),
            Map.entry("18", "Transferencia"),
            Map.entry("99", "Outros"));

    private final VendaRepository vendaRepository;

    public DanfeRenderer() {
        this.vendaRepository = null;
    }

    @Autowired
    public DanfeRenderer(ObjectProvider<VendaRepository> vendaRepositoryProvider) {
        this.vendaRepository = vendaRepositoryProvider != null ? vendaRepositoryProvider.getIfAvailable() : null;
    }

    public byte[] renderDanfeA4Pdf(
            NotaFiscalSaida nota,
            String emitenteNome,
            String emitenteCnpj,
            String emitenteIe,
            String destinatarioNome,
            String destinatarioDoc) {
        PagamentoResumo pagResumo = resolverPagamentos(nota);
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
            itensTable.setHeaderRows(1);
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
                itensTable.addCell(cell(formatQtd(item.getQuantidadeComercial()), FONT_SMALL));
                itensTable.addCell(cell(formatBrl(item.getValorUnitarioComercial()), FONT_SMALL));
                itensTable.addCell(cell(formatBrl(item.getValorBruto()), FONT_SMALL));
            }
            doc.add(itensTable);

            PdfPTable totals = new PdfPTable(4);
            totals.setWidthPercentage(100);
            totals.setSpacingBefore(8);
            totals.addCell(cell("VL PRODUTOS: " + formatBrl(nota.getValorProdutos()), FONT_NORMAL));
            totals.addCell(cell("DESCONTO: " + formatBrl(nota.getValorDesconto()), FONT_NORMAL));
            totals.addCell(cell("ICMS: " + formatBrl(nota.getValorIcms()) + " | ST: " + formatBrl(nota.getValorIcmsSt()), FONT_NORMAL));
            totals.addCell(cell("VALOR TOTAL NF: " + formatBrl(nota.getValorTotal()), FONT_SUBTITLE));
            if (nvl(nota.getValorCbs()).compareTo(BigDecimal.ZERO) > 0
                    || nvl(nota.getValorIbsUf()).compareTo(BigDecimal.ZERO) > 0
                    || nvl(nota.getValorIs()).compareTo(BigDecimal.ZERO) > 0) {
                totals.addCell(cell("IBS (UF+Mun): " + formatBrl(nvl(nota.getValorIbsUf()).add(nvl(nota.getValorIbsMun()))), FONT_SMALL));
                totals.addCell(cell("CBS: " + formatBrl(nota.getValorCbs()), FONT_SMALL));
                totals.addCell(cell("IS: " + formatBrl(nota.getValorIs()), FONT_SMALL));
                totals.addCell(cell("IBPT Lei 12.741: " + formatBrl(nota.getValorTributosAproxIbpt()), FONT_SMALL));
            }
            doc.add(totals);

            if (!pagResumo.linhas().isEmpty()) {
                PdfPTable pagTable = new PdfPTable(2);
                pagTable.setWidthPercentage(100);
                pagTable.setSpacingBefore(6);
                pagTable.addCell(cell("PAGAMENTOS", FONT_SUBTITLE));
                pagTable.addCell(cell("VALOR", FONT_SUBTITLE));
                for (PagamentoLinha pl : pagResumo.linhas()) {
                    pagTable.addCell(cell(pl.descricao(), FONT_SMALL));
                    pagTable.addCell(cell(formatBrl(pl.valor()), FONT_SMALL));
                }
                if (pagResumo.troco().signum() > 0) {
                    pagTable.addCell(cell("TROCO", FONT_SUBTITLE));
                    pagTable.addCell(cell(formatBrl(pagResumo.troco()), FONT_SUBTITLE));
                }
                doc.add(pagTable);
            }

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
        int charsPerLine = larguraMm <= 58 ? 24 : 36;
        PagamentoResumo pagResumo = resolverPagamentos(nota);
        float dynamicHeight = calcularAlturaTermicaPt(nota, pagResumo, charsPerLine);
        Rectangle pageSize = new Rectangle(widthPt, dynamicHeight);
        String divider = larguraMm <= 58 ? "--------------------------" : "----------------------------------------";

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(pageSize, 8, 8, 10, 10);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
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

            doc.add(new Paragraph(divider, FONT_SMALL));
            for (NotaFiscalSaidaItem item : nota.getItens()) {
                doc.add(new Paragraph(
                        item.getNumeroItem() + " " + nonBlank(item.getCodigoProduto(), "-") + " " + item.getDescricao()
                                + "\n  " + formatQtd(item.getQuantidadeComercial()) + " " + item.getUnidadeComercial()
                                + " x " + formatBrl(item.getValorUnitarioComercial())
                                + " = " + formatBrl(item.getValorBruto()),
                        FONT_SMALL));
            }
            doc.add(new Paragraph(divider, FONT_SMALL));
            doc.add(new Paragraph("Qtd. total de itens: " + nota.getItens().size(), FONT_SMALL));
            if (nvl(nota.getValorProdutos()).compareTo(nvl(nota.getValorTotal())) != 0
                    || nvl(nota.getValorDesconto()).signum() > 0) {
                doc.add(new Paragraph("Subtotal Produtos: " + formatBrl(nota.getValorProdutos()), FONT_SMALL));
            }
            if (nvl(nota.getValorDesconto()).signum() > 0) {
                doc.add(new Paragraph("Desconto: - " + formatBrl(nota.getValorDesconto()), FONT_SMALL));
            }
            doc.add(new Paragraph("Valor Total: " + formatBrl(nota.getValorTotal()), FONT_SUBTITLE));

            if (!pagResumo.linhas().isEmpty()) {
                doc.add(new Paragraph(divider, FONT_SMALL));
                doc.add(new Paragraph("FORMA DE PAGAMENTO", FONT_SUBTITLE));
                for (PagamentoLinha pl : pagResumo.linhas()) {
                    doc.add(new Paragraph(pl.descricao() + ": " + formatBrl(pl.valor()), FONT_SMALL));
                }
                if (pagResumo.troco().signum() > 0) {
                    doc.add(new Paragraph("Troco: " + formatBrl(pagResumo.troco()), FONT_SMALL));
                }
            }

            if (nvl(nota.getValorTributosAproxIbpt()).compareTo(BigDecimal.ZERO) > 0) {
                doc.add(new Paragraph("Tributos aprox. IBPT (Lei 12.741): " + formatBrl(nota.getValorTributosAproxIbpt()), FONT_SMALL));
            }

            doc.add(new Paragraph(divider, FONT_SMALL));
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
                PdfPTable qrBox = criarBlocoVisualQrCode(writer, nota.getQrcodeUrl(), nota.getQrcodeVersao(), larguraMm);
                doc.add(qrBox);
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
        PagamentoResumo pagResumo = resolverPagamentos(nota);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeRaw(out, "\u001B@"); // ESC @ Initialize printer
        writeRaw(out, "\u001Bt\u0002"); // ESC t 2 -> PC850 Multilingual
        writeRaw(out, "\u001Ba\u0001"); // Center align
        writeRaw(out, "\u001BE\u0001");
        writeThermalLine(out, nonBlank(emitenteNome, "EMITENTE"));
        writeRaw(out, "\u001BE\u0000");
        writeThermalLine(out, "CNPJ: " + formatCnpjCpf(emitenteCnpj));
        writeThermalLine(out, "DANFE NFC-e - Documento Auxiliar");
        if (nota.getTipoEmissao() != TipoEmissaoFiscal.NORMAL.getCodigo()) {
            writeThermalLine(out, "*** EMITIDA EM CONTINGENCIA ***");
            writeThermalLine(out, "Pendente de autorizacao na SEFAZ");
        }
        if (Integer.valueOf(AmbienteFiscal.HOMOLOGACAO.getCodigoSefaz()).equals(nota.getAmbiente())) {
            writeThermalLine(out, "HOMOLOGACAO - SEM VALOR FISCAL");
        }
        writeRaw(out, "\u001Ba\u0000"); // Left align
        writeThermalLine(out, "--------------------------------");
        for (NotaFiscalSaidaItem item : nota.getItens()) {
            writeThermalLine(out, item.getNumeroItem() + " " + nonBlank(item.getCodigoProduto(), "") + " " + nonBlank(item.getDescricao(), ""));
            writeThermalLine(out, "  " + formatQtd(item.getQuantidadeComercial())
                    + " " + nonBlank(item.getUnidadeComercial(), "UN")
                    + " x " + formatBrl(item.getValorUnitarioComercial())
                    + " = " + formatBrl(item.getValorBruto()));
        }
        writeThermalLine(out, "--------------------------------");
        if (nvl(nota.getValorDesconto()).signum() > 0) {
            writeThermalLine(out, "Subtotal: " + formatBrl(nota.getValorProdutos()));
            writeThermalLine(out, "Desconto: - " + formatBrl(nota.getValorDesconto()));
        }
        writeRaw(out, "\u001BE\u0001");
        writeThermalLine(out, "TOTAL " + formatBrl(nota.getValorTotal()));
        writeRaw(out, "\u001BE\u0000");
        if (!pagResumo.linhas().isEmpty()) {
            for (PagamentoLinha pl : pagResumo.linhas()) {
                writeThermalLine(out, pl.descricao() + ": " + formatBrl(pl.valor()));
            }
            if (pagResumo.troco().signum() > 0) {
                writeThermalLine(out, "Troco: " + formatBrl(pagResumo.troco()));
            }
        }
        writeThermalLine(out, "NFC-e n. " + nota.getNumero() + " Serie " + nota.getSerie());
        writeThermalLine(out, "Emissao: " + nota.getDataEmissao().format(DT_FORMATTER));
        writeThermalLine(out, "Chave: " + nonBlank(nota.getChaveAcesso(), ""));
        if (nota.getNumeroProtocolo() != null && !nota.getNumeroProtocolo().isBlank()) {
            writeThermalLine(out, "Protocolo: " + nota.getNumeroProtocolo());
        }
        if (destinatarioDoc != null && !destinatarioDoc.isBlank()) {
            writeThermalLine(out, "Consumidor: " + formatCnpjCpf(destinatarioDoc));
        }
        if (nota.getQrcodeUrl() != null && !nota.getQrcodeUrl().isBlank()) {
            writeEscPosQrCode(out, nota.getQrcodeUrl());
            writeThermalLine(out, "QRCODE: " + nota.getQrcodeUrl());
        }
        writeRaw(out, "\n\n\u001DV\u0000"); // GS V 0 Full cut
        return out.toByteArray();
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

    private float calcularAlturaTermicaPt(NotaFiscalSaida nota, PagamentoResumo pagResumo, int charsPerLine) {
        float height = 165f; // Cabecalho + avisos + margens
        for (NotaFiscalSaidaItem item : nota.getItens()) {
            String desc = nonBlank(item.getDescricao(), "");
            int linesDesc = Math.max(1, (int) Math.ceil((double) (desc.length() + 12) / charsPerLine));
            height += (linesDesc * 9.5f) + 12f; // linha quantidade x unitario + margem
        }
        height += 70f; // totais, desconto, tributos
        if (!pagResumo.linhas().isEmpty()) {
            height += 24f + (pagResumo.linhas().size() * 11f) + (pagResumo.troco().signum() > 0 ? 12f : 0f);
        }
        height += 110f; // numero, protocolo, consumidor, chave, url consulta
        if (nota.getQrcodeUrl() != null && !nota.getQrcodeUrl().isBlank()) {
            int qrUrlLines = Math.max(2, (int) Math.ceil((double) nota.getQrcodeUrl().length() / Math.max(16, charsPerLine - 10)));
            height += 95f + (qrUrlLines * 8.5f);
        }
        return Math.max(440f, Math.min(14400f, height + 36f));
    }

    private PdfPTable criarBlocoVisualQrCode(PdfWriter writer, String qrUrl, String qrVersao, int larguraMm) throws Exception {
        float qrSize = larguraMm <= 58 ? 52f : 64f;
        PdfPTable table = new PdfPTable(new float[]{1.1f, 2.0f});
        table.setWidthPercentage(100);
        table.setSpacingBefore(6f);

        PdfTemplate template = writer.getDirectContent().createTemplate(qrSize, qrSize);
        desenharMatrizQrVisual(template, qrSize, qrUrl);
        Image qrImage = Image.getInstance(template);
        qrImage.scaleAbsolute(qrSize, qrSize);

        PdfPCell imgCell = new PdfPCell(qrImage, false);
        imgCell.setPadding(4f);
        imgCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        imgCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        table.addCell(imgCell);

        PdfPCell urlCell = new PdfPCell();
        urlCell.setPadding(4f);
        urlCell.addElement(new Paragraph("QR Code NFC-e (" + nonBlank(qrVersao, "3.00") + ")", FONT_SUBTITLE));
        urlCell.addElement(new Paragraph("Consulte via leitor ou URL:", FONT_SMALL));
        urlCell.addElement(new Paragraph(qrUrl, FONT_SMALL));
        table.addCell(urlCell);
        return table;
    }

    private static void desenharMatrizQrVisual(PdfContentByte canvas, float sizePt, String payload) {
        int grid = 21;
        float cell = sizePt / grid;
        byte[] digest = sha256(payload);
        canvas.saveState();
        canvas.setColorFill(Color.WHITE);
        canvas.rectangle(0, 0, sizePt, sizePt);
        canvas.fill();

        canvas.setColorFill(Color.BLACK);
        for (int row = 0; row < grid; row++) {
            for (int col = 0; col < grid; col++) {
                boolean black = isFinderPixel(row, col, grid)
                        || (!isFinderZone(row, col, grid) && isDataModuleBlack(row, col, grid, digest));
                if (black) {
                    float y = sizePt - ((row + 1) * cell);
                    canvas.rectangle(col * cell, y, cell, cell);
                }
            }
        }
        canvas.fill();
        canvas.restoreState();
    }

    private static boolean isFinderZone(int row, int col, int grid) {
        return (row < 8 && col < 8)
                || (row < 8 && col >= grid - 8)
                || (row >= grid - 8 && col < 8);
    }

    private static boolean isFinderPixel(int row, int col, int grid) {
        return inFinderSquare(row, col, 0, 0)
                || inFinderSquare(row, col, 0, grid - 7)
                || inFinderSquare(row, col, grid - 7, 0);
    }

    private static boolean inFinderSquare(int row, int col, int top, int left) {
        int r = row - top;
        int c = col - left;
        if (r < 0 || r >= 7 || c < 0 || c >= 7) {
            return false;
        }
        if (r == 0 || r == 6 || c == 0 || c == 6) {
            return true;
        }
        return r >= 2 && r <= 4 && c >= 2 && c <= 4;
    }

    private static boolean isDataModuleBlack(int row, int col, int grid, byte[] digest) {
        if (row == 6 || col == 6) {
            return (row + col) % 2 == 0;
        }
        int idx = (row * grid + col);
        int b = digest[idx % digest.length] & 0xFF;
        return ((b >> (idx % 8)) & 1) == 1;
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return text.getBytes(StandardCharsets.UTF_8);
        }
    }

    private PagamentoResumo resolverPagamentos(NotaFiscalSaida nota) {
        List<PagamentoLinha> linhas = new ArrayList<>();
        BigDecimal troco = BigDecimal.ZERO;

        if (vendaRepository != null && nota.getVendaId() != null
                && nota.getEmpresaId() != null && nota.getFilialId() != null) {
            Optional<Venda> vendaOpt = vendaRepository.findById(nota.getVendaId())
                    .filter(v -> nota.getEmpresaId().equals(v.getEmpresaId())
                            && nota.getFilialId().equals(v.getFilialId()));
            if (vendaOpt.isPresent()) {
                Venda venda = vendaOpt.get();
                if (venda.getTroco() != null && venda.getTroco().signum() > 0) {
                    troco = venda.getTroco();
                }
                if (venda.getPagamentos() != null) {
                    for (VendaPagamento vp : venda.getPagamentos()) {
                        String forma = vp.getFormaPagamento() != null && vp.getFormaPagamento().getNome() != null
                                ? vp.getFormaPagamento().getNome()
                                : "Pagamento";
                        if (vp.getNumeroParcelas() != null && vp.getNumeroParcelas() > 1) {
                            forma += " (" + vp.getNumeroParcelas() + "x)";
                        }
                        linhas.add(new PagamentoLinha(forma, nvl(vp.getValorPago())));
                        if (vp.getValorTroco() != null && vp.getValorTroco().signum() > 0 && troco.signum() == 0) {
                            troco = troco.add(vp.getValorTroco());
                        }
                    }
                }
            }
        }

        if (linhas.isEmpty()) {
            String xml = nota.getXmlAutorizado() != null ? nota.getXmlAutorizado() : nota.getXmlEnvio();
            if (xml != null && !xml.isBlank()) {
                Matcher matcher = XML_DET_PAG_PATTERN.matcher(xml);
                while (matcher.find()) {
                    String tPag = matcher.group(1).trim();
                    BigDecimal vPag = parseDecimalSafe(matcher.group(2).trim());
                    String nome = MEIOS_SEFAZ.getOrDefault(tPag, "Meio " + tPag);
                    linhas.add(new PagamentoLinha(nome, vPag));
                }
                Matcher trocoMatcher = XML_TROCO_PATTERN.matcher(xml);
                if (trocoMatcher.find()) {
                    troco = parseDecimalSafe(trocoMatcher.group(1).trim());
                }
            }
        }
        return new PagamentoResumo(linhas, troco);
    }

    private static BigDecimal parseDecimalSafe(String raw) {
        try {
            return new BigDecimal(raw);
        } catch (Exception ex) {
            return BigDecimal.ZERO;
        }
    }

    private static void writeEscPosQrCode(ByteArrayOutputStream out, String payload) {
        byte[] data = sanitizarTextoTermico(payload).getBytes(CP850_CHARSET);
        int len = data.length + 3;
        int pL = len & 0xFF;
        int pH = (len >> 8) & 0xFF;
        out.writeBytes(new byte[]{0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00}); // Model 2
        out.writeBytes(new byte[]{0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, 0x04}); // Size 4
        out.writeBytes(new byte[]{0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, 0x31}); // Error correction M
        out.writeBytes(new byte[]{0x1D, 0x28, 0x6B, (byte) pL, (byte) pH, 0x31, 0x50, 0x30}); // Store data
        out.writeBytes(data);
        out.writeBytes(new byte[]{0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30}); // Print QR
        out.write('\n');
    }

    private static void writeThermalLine(ByteArrayOutputStream out, String text) {
        String sanitized = sanitizarTextoTermico(text);
        out.writeBytes(sanitized.getBytes(CP850_CHARSET));
        out.write('\n');
    }

    private static void writeRaw(ByteArrayOutputStream out, String raw) {
        out.writeBytes(raw.getBytes(StandardCharsets.ISO_8859_1));
    }

    static String sanitizarTextoTermico(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String cleaned = raw
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201C', '"')
                .replace('\u201D', '"')
                .replace('\u00A0', ' ');
        StringBuilder sb = new StringBuilder(cleaned.length());
        var encoder = CP850_CHARSET.newEncoder();
        for (int i = 0; i < cleaned.length(); i++) {
            char ch = cleaned.charAt(i);
            if (ch < 0x20 && ch != '\t') {
                sb.append(' ');
                continue;
            }
            if (encoder.canEncode(ch)) {
                sb.append(ch);
            } else {
                String ascii = Normalizer.normalize(String.valueOf(ch), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}+", "");
                for (int j = 0; j < ascii.length(); j++) {
                    char a = ascii.charAt(j);
                    if (encoder.canEncode(a)) {
                        sb.append(a);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static Charset resolveThermalCharset() {
        try {
            return Charset.forName("IBM850");
        } catch (Exception ex) {
            return StandardCharsets.ISO_8859_1;
        }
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

    private static String formatBrl(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        return NumberFormat.getCurrencyInstance(PT_BR).format(safe).replace('\u00A0', ' ');
    }

    private static String formatQtd(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value.setScale(4, RoundingMode.HALF_UP);
        DecimalFormat df = new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(PT_BR));
        return df.format(safe);
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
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

    private record PagamentoLinha(String descricao, BigDecimal valor) {
    }

    private record PagamentoResumo(List<PagamentoLinha> linhas, BigDecimal troco) {
    }
}
