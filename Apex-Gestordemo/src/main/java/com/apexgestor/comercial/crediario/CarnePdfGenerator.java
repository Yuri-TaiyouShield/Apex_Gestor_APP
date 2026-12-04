package com.apexgestor.comercial.crediario;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/**
 * Gerador de Carne de Crediario em PDF via OpenPDF 3.0.7.
 */
@Component
public class CarnePdfGenerator {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] gerarCarne(
            CrediarioContrato contrato,
            List<CrediarioParcela> parcelas,
            String nomeCliente,
            String documentoMascarado) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 24, 24, 24, 24);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 13, Font.BOLD);
            Font labelFont = new Font(Font.HELVETICA, 8, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 9, Font.NORMAL);
            NumberFormat brl = NumberFormat.getCurrencyInstance(PT_BR);

            Paragraph header = new Paragraph(
                    "APEX GESTOR - CARNE DE CREDIARIO PROPRIO | CONTRATO " + contrato.getNumeroContrato(),
                    titleFont);
            header.setSpacingAfter(6f);
            document.add(header);

            Paragraph info = new Paragraph(
                    String.format(
                            "Cliente: %s (%s) | Valor Financiado: %s | Parcelas: %dx | Multa Atraso: %s%% | Mora: %s%% a.m.",
                            nomeCliente,
                            documentoMascarado,
                            brl.format(contrato.getValorFinanciado()),
                            contrato.getQuantidadeParcelas(),
                            contrato.getMultaAtraso(),
                            contrato.getJurosMora()),
                    bodyFont);
            info.setSpacingAfter(12f);
            document.add(info);

            for (CrediarioParcela parcela : parcelas) {
                PdfPTable table = new PdfPTable(new float[]{1.2f, 2.8f});
                table.setWidthPercentage(100);
                table.setSpacingAfter(10f);

                PdfPCell canhoto = new PdfPCell();
                canhoto.setPadding(6f);
                canhoto.addElement(new Phrase("CANHOTO DO CLIENTE", labelFont));
                canhoto.addElement(new Paragraph("Contrato: " + contrato.getNumeroContrato(), bodyFont));
                canhoto.addElement(new Paragraph(
                        "Parcela: " + parcela.getNumeroParcela() + "/" + parcela.getTotalParcelas(), bodyFont));
                canhoto.addElement(new Paragraph("Vencimento: " + parcela.getDataVencimento().format(DATE_BR), bodyFont));
                canhoto.addElement(new Paragraph("Valor: " + brl.format(parcela.getValorOriginal()), bodyFont));
                canhoto.addElement(new Paragraph("Status: " + parcela.getStatus().name(), bodyFont));
                table.addCell(canhoto);

                PdfPCell ficha = new PdfPCell();
                ficha.setPadding(6f);
                ficha.addElement(new Phrase("FICHA DE CAIXA / RECEBIMENTO", labelFont));
                ficha.addElement(new Paragraph("Cliente: " + nomeCliente + " (" + documentoMascarado + ")", bodyFont));
                ficha.addElement(new Paragraph(
                        "Parcela " + parcela.getNumeroParcela() + "/" + parcela.getTotalParcelas()
                                + " | Vencimento: " + parcela.getDataVencimento().format(DATE_BR),
                        bodyFont));
                ficha.addElement(new Paragraph(
                        "Valor Original: " + brl.format(parcela.getValorOriginal())
                                + " | Saldo Devedor: " + brl.format(parcela.getSaldoDevedor()),
                        bodyFont));
                ficha.addElement(new Paragraph(
                        "Apos vencimento: multa de " + contrato.getMultaAtraso() + "% + mora "
                                + contrato.getJurosMora() + "% a.m. pro-rata.",
                        bodyFont));
                table.addCell(ficha);

                document.add(table);
            }

            Paragraph rodape = new Paragraph("Documento emitido eletronicamente pelo Apex Gestor.", bodyFont);
            rodape.setAlignment(Element.ALIGN_RIGHT);
            document.add(rodape);
            document.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF do carne de crediario.", ex);
        }
    }
}
