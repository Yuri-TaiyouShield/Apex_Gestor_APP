package com.apexgestor.comercial.orcamento;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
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
 * Gerador de proposta comercial em PDF via OpenPDF 3.0.7.
 */
@Component
public class OrcamentoPdfGenerator {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public record OrcamentoPdfContext(
            String empresaRazaoSocial,
            String empresaCnpj,
            String filialNome,
            String filialEndereco,
            String vendedorNome,
            boolean segundaVia) {

        public static OrcamentoPdfContext empty(boolean segundaVia) {
            return new OrcamentoPdfContext(null, null, null, null, null, segundaVia);
        }
    }

    public byte[] gerarProposta(OrcamentoComercial orcamento, List<OrcamentoComercialItem> itens) {
        return gerarProposta(orcamento, itens, OrcamentoPdfContext.empty(false));
    }

    public byte[] gerarProposta(
            OrcamentoComercial orcamento,
            List<OrcamentoComercialItem> itens,
            OrcamentoPdfContext context) {
        OrcamentoPdfContext ctx = context != null ? context : OrcamentoPdfContext.empty(false);
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(document, baos);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 13, Font.BOLD);
            Font badgeFont = new Font(Font.HELVETICA, 10, Font.BOLD, new Color(160, 32, 32));
            Font headerFont = new Font(Font.HELVETICA, 8, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 8, Font.NORMAL);
            Font smallBoldFont = new Font(Font.HELVETICA, 8, Font.BOLD);

            if (ctx.segundaVia()) {
                Paragraph viaBanner = new Paragraph("2ª VIA", badgeFont);
                viaBanner.setAlignment(Element.ALIGN_RIGHT);
                viaBanner.setSpacingAfter(2f);
                document.add(viaBanner);
            }

            Paragraph titulo = new Paragraph(
                    "PROPOSTA COMERCIAL " + nonBlank(orcamento.getNumeroOrcamento(), "#" + orcamento.getIdOrcamentoComercial())
                            + (ctx.segundaVia() ? " (2ª VIA)" : ""),
                    titleFont);
            titulo.setSpacingAfter(4f);
            document.add(titulo);

            Paragraph semValor = new Paragraph("DOCUMENTO COMERCIAL SEM VALOR FISCAL", badgeFont);
            semValor.setSpacingAfter(8f);
            document.add(semValor);

            PdfPTable emitenteBox = new PdfPTable(1);
            emitenteBox.setWidthPercentage(100);
            emitenteBox.setSpacingAfter(8f);
            StringBuilder emitenteText = new StringBuilder();
            emitenteText.append("Empresa/Filial: ")
                    .append(nonBlank(ctx.empresaRazaoSocial(), "APEX GESTOR"));
            if (ctx.filialNome() != null && !ctx.filialNome().isBlank()) {
                emitenteText.append(" | ").append(ctx.filialNome().trim());
            }
            emitenteText.append("\nCNPJ: ").append(formatDocumento(ctx.empresaCnpj(), "Nao informado"));
            if (ctx.filialEndereco() != null && !ctx.filialEndereco().isBlank()) {
                emitenteText.append("\nEndereco: ").append(ctx.filialEndereco().trim());
            }
            PdfPCell emitenteCell = new PdfPCell(new Phrase(emitenteText.toString(), bodyFont));
            emitenteCell.setPadding(6f);
            emitenteBox.addCell(emitenteCell);
            document.add(emitenteBox);

            PdfPTable metaBox = new PdfPTable(new float[]{1.2f, 1.0f});
            metaBox.setWidthPercentage(100);
            metaBox.setSpacingAfter(10f);

            StringBuilder clienteText = new StringBuilder();
            clienteText.append("Cliente: ").append(nonBlank(orcamento.getClienteNome(), "Nao identificado"));
            clienteText.append("\nCPF/CNPJ: ").append(formatDocumento(orcamento.getClienteDocumento(), "Nao informado"));
            clienteText.append("\nTelefone: ").append(nonBlank(orcamento.getClienteTelefone(), "Nao informado"));
            PdfPCell clienteCell = new PdfPCell(new Phrase(clienteText.toString(), bodyFont));
            clienteCell.setPadding(6f);
            metaBox.addCell(clienteCell);

            String emissaoStr = orcamento.getCriadoEm() != null
                    ? orcamento.getCriadoEm().format(DATETIME_BR)
                    : "-";
            String validadeStr = orcamento.getValidade() != null
                    ? orcamento.getValidade().format(DATE_BR)
                    : "-";
            String vendedorLabel = nonBlank(
                    ctx.vendedorNome(),
                    orcamento.getVendedorUsuarioId() != null ? "Usuario #" + orcamento.getVendedorUsuarioId() : "-");
            String metaRight = "Emissao: " + emissaoStr
                    + "\nValidade: " + validadeStr
                    + "\nVendedor: " + vendedorLabel
                    + "\nStatus: " + orcamento.getStatus().name()
                    + "\nCondicao: " + nonBlank(orcamento.getCondicaoPagamentoDescricao(), "A combinar");
            PdfPCell infoCell = new PdfPCell(new Phrase(metaRight, bodyFont));
            infoCell.setPadding(6f);
            metaBox.addCell(infoCell);
            document.add(metaBox);

            PdfPTable table = new PdfPTable(new float[]{0.5f, 1.0f, 2.7f, 1.1f, 1.1f, 1.0f, 1.2f});
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            table.setSpacingAfter(10f);

            addHeaderCell(table, "#", headerFont, Element.ALIGN_CENTER);
            addHeaderCell(table, "Codigo", headerFont, Element.ALIGN_LEFT);
            addHeaderCell(table, "Descricao", headerFont, Element.ALIGN_LEFT);
            addHeaderCell(table, "Qtd / UN", headerFont, Element.ALIGN_RIGHT);
            addHeaderCell(table, "Vlr. Unit.", headerFont, Element.ALIGN_RIGHT);
            addHeaderCell(table, "Desconto", headerFont, Element.ALIGN_RIGHT);
            addHeaderCell(table, "Subtotal", headerFont, Element.ALIGN_RIGHT);

            for (OrcamentoComercialItem item : itens) {
                addBodyCell(table, String.valueOf(item.getOrdem()), bodyFont, Element.ALIGN_CENTER);
                addBodyCell(table, nonBlank(item.getCodigoItem(), "-"), bodyFont, Element.ALIGN_LEFT);
                addBodyCell(table, item.getDescricaoItem(), bodyFont, Element.ALIGN_LEFT);
                addBodyCell(
                        table,
                        formatQuantidade(item.getQuantidade()) + " " + nonBlank(item.getUnidadeMedida(), "UN"),
                        bodyFont,
                        Element.ALIGN_RIGHT);
                addBodyCell(table, formatBrl(item.getValorUnitario()), bodyFont, Element.ALIGN_RIGHT);
                String descText = formatBrl(item.getValorDesconto());
                if (item.getDescontoPercentual() != null && item.getDescontoPercentual().signum() > 0) {
                    descText = descText + " (" + formatPercent(item.getDescontoPercentual()) + ")";
                }
                addBodyCell(table, descText, bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(table, formatBrl(item.getValorTotal()), bodyFont, Element.ALIGN_RIGHT);
            }
            document.add(table);

            PdfPTable totalsTable = new PdfPTable(new float[]{1f, 1f, 1f, 1f});
            totalsTable.setWidthPercentage(100);
            totalsTable.setSpacingAfter(10f);
            addBodyCell(totalsTable, "Bruto: " + formatBrl(orcamento.getValorBruto()), bodyFont, Element.ALIGN_LEFT);
            addBodyCell(
                    totalsTable,
                    "Desconto (" + formatPercent(orcamento.getDescontoAplicadoPct()) + "): "
                            + formatBrl(orcamento.getValorDesconto()),
                    bodyFont,
                    Element.ALIGN_LEFT);
            addBodyCell(totalsTable, "Frete: " + formatBrl(orcamento.getValorFrete()), bodyFont, Element.ALIGN_LEFT);
            addBodyCell(totalsTable, "Total Liquido: " + formatBrl(orcamento.getValorLiquido()), smallBoldFont, Element.ALIGN_RIGHT);
            document.add(totalsTable);

            if (orcamento.getObservacoes() != null && !orcamento.getObservacoes().isBlank()) {
                Paragraph obs = new Paragraph("Observacoes: " + orcamento.getObservacoes().trim(), bodyFont);
                obs.setSpacingAfter(8f);
                document.add(obs);
            }

            Paragraph rodape = new Paragraph(
                    "DOCUMENTO COMERCIAL SEM VALOR FISCAL - Sujeito a disponibilidade de estoque no faturamento.",
                    bodyFont);
            rodape.setAlignment(Element.ALIGN_CENTER);
            document.add(rodape);

            document.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF da proposta comercial.", ex);
        }
    }

    private void addHeaderCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5f);
        cell.setBackgroundColor(new Color(238, 241, 245));
        cell.setHorizontalAlignment(align);
        table.addCell(cell);
    }

    private void addBodyCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setPadding(4f);
        cell.setHorizontalAlignment(align);
        table.addCell(cell);
    }

    private static String formatBrl(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        NumberFormat brl = NumberFormat.getCurrencyInstance(PT_BR);
        return brl.format(safe).replace('\u00A0', ' ');
    }

    private static String formatQuantidade(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value.setScale(4, RoundingMode.HALF_UP);
        DecimalFormat df = new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(PT_BR));
        return df.format(safe);
    }

    private static String formatPercent(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(PT_BR));
        return df.format(safe) + "%";
    }

    private static String formatDocumento(String doc, String fallback) {
        if (doc == null || doc.isBlank()) {
            return fallback;
        }
        String d = doc.replaceAll("\\D", "");
        if (d.length() == 14) {
            return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8)
                    + "/" + d.substring(8, 12) + "-" + d.substring(12, 14);
        }
        if (d.length() == 11) {
            return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9, 11);
        }
        return doc.trim();
    }

    private static String nonBlank(String val, String fallback) {
        return val != null && !val.isBlank() ? val.trim() : fallback;
    }
}
