package com.apexgestor.comercial.orcamento;

import java.io.ByteArrayOutputStream;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.openpdf.text.Document;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/**
 * Gerador de proposta comercial em PDF via OpenPDF 3.0.7.
 */
@Component
public class OrcamentoPdfGenerator {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] gerarProposta(OrcamentoComercial orcamento, List<OrcamentoComercialItem> itens) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 14, Font.BOLD);
            Font headerFont = new Font(Font.HELVETICA, 9, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 9, Font.NORMAL);
            NumberFormat brl = NumberFormat.getCurrencyInstance(PT_BR);

            Paragraph titulo = new Paragraph(
                    "APEX GESTOR - PROPOSTA COMERCIAL " + orcamento.getNumeroOrcamento(), titleFont);
            titulo.setSpacingAfter(8f);
            document.add(titulo);

            Paragraph meta = new Paragraph(
                    String.format(
                            "Cliente: %s | Validade: %s | Status: %s | Condicao: %s",
                            orcamento.getClienteNome(),
                            orcamento.getValidade().format(DATE_BR),
                            orcamento.getStatus().name(),
                            orcamento.getCondicaoPagamentoDescricao() != null
                                    ? orcamento.getCondicaoPagamentoDescricao()
                                    : "A combinar"),
                    bodyFont);
            meta.setSpacingAfter(12f);
            document.add(meta);

            PdfPTable table = new PdfPTable(new float[]{0.8f, 3.2f, 0.8f, 1.2f, 1.2f, 1.3f});
            table.setWidthPercentage(100);
            table.setSpacingAfter(12f);

            addHeaderCell(table, "#", headerFont);
            addHeaderCell(table, "Descricao", headerFont);
            addHeaderCell(table, "UN", headerFont);
            addHeaderCell(table, "Qtd.", headerFont);
            addHeaderCell(table, "Vlr. Unit.", headerFont);
            addHeaderCell(table, "Total", headerFont);

            for (OrcamentoComercialItem item : itens) {
                table.addCell(new Phrase(String.valueOf(item.getOrdem()), bodyFont));
                table.addCell(new Phrase(item.getDescricaoItem(), bodyFont));
                table.addCell(new Phrase(item.getUnidadeMedida(), bodyFont));
                table.addCell(new Phrase(item.getQuantidade().setScale(4, RoundingMode.HALF_UP).toPlainString(), bodyFont));
                table.addCell(new Phrase(brl.format(item.getValorUnitario()), bodyFont));
                table.addCell(new Phrase(brl.format(item.getValorTotal()), bodyFont));
            }
            document.add(table);

            Paragraph totais = new Paragraph(
                    String.format(
                            "Bruto: %s | Desconto (%s%%): %s | Frete: %s | Liquido: %s",
                            brl.format(orcamento.getValorBruto()),
                            orcamento.getDescontoAplicadoPct(),
                            brl.format(orcamento.getValorDesconto()),
                            brl.format(orcamento.getValorFrete()),
                            brl.format(orcamento.getValorLiquido())),
                    headerFont);
            document.add(totais);

            if (orcamento.getObservacoes() != null && !orcamento.getObservacoes().isBlank()) {
                Paragraph obs = new Paragraph("Observacoes: " + orcamento.getObservacoes(), bodyFont);
                obs.setSpacingBefore(8f);
                document.add(obs);
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF da proposta comercial.", ex);
        }
    }

    private void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5f);
        table.addCell(cell);
    }
}
