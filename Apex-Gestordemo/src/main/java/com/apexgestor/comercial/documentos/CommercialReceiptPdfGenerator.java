package com.apexgestor.comercial.documentos;

import Model.ProdutoVenda;
import Model.Venda;
import Model.VendaPagamento;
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
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/**
 * Gerador unificado de comprovantes comerciais de venda em A4, 80mm e 58mm com suporte a 2a via.
 */
@Component
public class CommercialReceiptPdfGenerator {

    public enum FormatoComprovante {
        A4,
        MM_80,
        MM_58;

        public static FormatoComprovante parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return A4;
            }
            String norm = raw.trim().toUpperCase(Locale.ROOT);
            return switch (norm) {
                case "A4" -> A4;
                case "80MM", "80" -> MM_80;
                case "58MM", "58" -> MM_58;
                default -> throw new IllegalArgumentException(
                        "Formato de comprovante invalido: '" + raw + "'. Use A4, 80MM ou 58MM.");
            };
        }
    }

    public record EmitenteComprovante(
            String razaoSocial,
            String cnpj,
            String filialNome,
            String endereco) {
    }

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATETIME_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    public byte[] gerarComprovante(
            Venda venda,
            EmitenteComprovante emitente,
            FormatoComprovante formato,
            boolean segundaVia) {
        if (formato == FormatoComprovante.A4) {
            return gerarA4(venda, emitente, segundaVia);
        }
        int larguraMm = formato == FormatoComprovante.MM_58 ? 58 : 80;
        return gerarTermico(venda, emitente, larguraMm, segundaVia);
    }

    private byte[] gerarA4(Venda venda, EmitenteComprovante emitente, boolean segundaVia) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = new Font(Font.HELVETICA, 13, Font.BOLD);
            Font badgeFont = new Font(Font.HELVETICA, 10, Font.BOLD, new Color(160, 32, 32));
            Font headerFont = new Font(Font.HELVETICA, 8, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 8, Font.NORMAL);

            if (segundaVia) {
                Paragraph via = new Paragraph("2ª VIA", badgeFont);
                via.setAlignment(Element.ALIGN_RIGHT);
                doc.add(via);
            }

            String numDoc = nonBlank(venda.getNumeroVenda(), "#" + venda.getIdVenda());
            Paragraph titulo = new Paragraph(
                    "COMPROVANTE DE VENDA " + numDoc + (segundaVia ? " (2ª VIA)" : ""), titleFont);
            titulo.setSpacingAfter(4f);
            doc.add(titulo);

            Paragraph semValor = new Paragraph("DOCUMENTO COMERCIAL SEM VALOR FISCAL", badgeFont);
            semValor.setSpacingAfter(8f);
            doc.add(semValor);

            PdfPTable emitenteBox = new PdfPTable(1);
            emitenteBox.setWidthPercentage(100);
            emitenteBox.setSpacingAfter(8f);
            StringBuilder emitText = new StringBuilder();
            emitText.append("Empresa/Filial: ").append(nonBlank(emitente.razaoSocial(), "APEX GESTOR"));
            if (emitente.filialNome() != null && !emitente.filialNome().isBlank()) {
                emitText.append(" | ").append(emitente.filialNome());
            }
            emitText.append("\nCNPJ: ").append(formatDocumento(emitente.cnpj(), "Nao informado"));
            if (emitente.endereco() != null && !emitente.endereco().isBlank()) {
                emitText.append("\nEndereco: ").append(emitente.endereco());
            }
            PdfPCell emitCell = new PdfPCell(new Phrase(emitText.toString(), bodyFont));
            emitCell.setPadding(6f);
            emitenteBox.addCell(emitCell);
            doc.add(emitenteBox);

            PdfPTable metaBox = new PdfPTable(new float[]{1.2f, 1.0f});
            metaBox.setWidthPercentage(100);
            metaBox.setSpacingAfter(10f);

            String clienteNome = venda.getCliente() != null ? nonBlank(venda.getCliente().getNomeRazao(), "Consumidor Final") : "Consumidor Final";
            String clienteDoc = venda.getCliente() != null ? formatDocumento(venda.getCliente().getCpfCnpj(), "Nao informado") : "Nao informado";
            String clienteTel = venda.getCliente() != null ? nonBlank(venda.getCliente().getTelefone(), "Nao informado") : "Nao informado";
            PdfPCell cliCell = new PdfPCell(new Phrase(
                    "Cliente: " + clienteNome + "\nCPF/CNPJ: " + clienteDoc + "\nTelefone: " + clienteTel,
                    bodyFont));
            cliCell.setPadding(6f);
            metaBox.addCell(cliCell);

            String vendedor = venda.getUsuario() != null ? nonBlank(venda.getUsuario().getNome(), "-") : "-";
            String dataStr = venda.getDataVenda() != null ? venda.getDataVenda().format(DATETIME_BR) : "-";
            String statusStr = venda.getStatusOperacional() != null ? venda.getStatusOperacional().name() : "REGISTRADA";
            PdfPCell infoCell = new PdfPCell(new Phrase(
                    "Documento: " + numDoc + "\nEmissao: " + dataStr + "\nVendedor: " + vendedor + "\nStatus: " + statusStr,
                    bodyFont));
            infoCell.setPadding(6f);
            metaBox.addCell(infoCell);
            doc.add(metaBox);

            PdfPTable itemsTable = new PdfPTable(new float[]{0.5f, 1.0f, 2.7f, 1.1f, 1.1f, 1.0f, 1.2f});
            itemsTable.setWidthPercentage(100);
            itemsTable.setHeaderRows(1);
            itemsTable.setSpacingAfter(10f);
            addHeaderCell(itemsTable, "#", headerFont, Element.ALIGN_CENTER);
            addHeaderCell(itemsTable, "Codigo", headerFont, Element.ALIGN_LEFT);
            addHeaderCell(itemsTable, "Descricao", headerFont, Element.ALIGN_LEFT);
            addHeaderCell(itemsTable, "Qtd / UN", headerFont, Element.ALIGN_RIGHT);
            addHeaderCell(itemsTable, "Vlr. Unit.", headerFont, Element.ALIGN_RIGHT);
            addHeaderCell(itemsTable, "Desconto", headerFont, Element.ALIGN_RIGHT);
            addHeaderCell(itemsTable, "Subtotal", headerFont, Element.ALIGN_RIGHT);

            List<ProdutoVenda> itens = venda.getItens() != null ? venda.getItens() : List.of();
            int idx = 1;
            for (ProdutoVenda pv : itens) {
                String cod = pv.getProduto() != null ? nonBlank(pv.getProduto().getCodigoInterno(), "-") : "-";
                String desc = pv.getProduto() != null ? nonBlank(pv.getProduto().getDescricao(), "Item") : "Item";
                String un = nonBlank(pv.getUnidadeVenda(),
                        pv.getProduto() != null ? nonBlank(pv.getProduto().getUnidadeMedida(), "UN") : "UN");
                addBodyCell(itemsTable, String.valueOf(idx++), bodyFont, Element.ALIGN_CENTER);
                addBodyCell(itemsTable, cod, bodyFont, Element.ALIGN_LEFT);
                addBodyCell(itemsTable, desc, bodyFont, Element.ALIGN_LEFT);
                addBodyCell(itemsTable, formatQuantidade(pv.getQuantidade()) + " " + un, bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, formatBrl(pv.getPrecoUnitario()), bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, formatBrl(pv.getDescontoValor()), bodyFont, Element.ALIGN_RIGHT);
                addBodyCell(itemsTable, formatBrl(pv.getPrecoTotal()), bodyFont, Element.ALIGN_RIGHT);
            }
            doc.add(itemsTable);

            PdfPTable totals = new PdfPTable(new float[]{1f, 1f, 1f});
            totals.setWidthPercentage(100);
            totals.setSpacingAfter(10f);
            BigDecimal bruto = venda.getValorBruto() != null ? venda.getValorBruto() : venda.getValorTotal();
            addBodyCell(totals, "Valor Bruto: " + formatBrl(bruto), bodyFont, Element.ALIGN_LEFT);
            addBodyCell(totals, "Desconto: " + formatBrl(venda.getDesconto()), bodyFont, Element.ALIGN_LEFT);
            addBodyCell(totals, "Total Liquido: " + formatBrl(venda.getValorTotal()), headerFont, Element.ALIGN_RIGHT);
            doc.add(totals);

            List<VendaPagamento> pags = venda.getPagamentos() != null ? venda.getPagamentos() : List.of();
            if (!pags.isEmpty()) {
                PdfPTable pagTable = new PdfPTable(new float[]{2.5f, 1.0f, 1.2f});
                pagTable.setWidthPercentage(100);
                pagTable.setHeaderRows(1);
                pagTable.setSpacingAfter(10f);
                addHeaderCell(pagTable, "Forma de Pagamento", headerFont, Element.ALIGN_LEFT);
                addHeaderCell(pagTable, "Parcelas", headerFont, Element.ALIGN_CENTER);
                addHeaderCell(pagTable, "Valor", headerFont, Element.ALIGN_RIGHT);
                for (VendaPagamento vp : pags) {
                    String nomeForma = vp.getFormaPagamento() != null ? nonBlank(vp.getFormaPagamento().getNome(), "Pagamento") : "Pagamento";
                    int parcelas = vp.getNumeroParcelas() != null && vp.getNumeroParcelas() > 0 ? vp.getNumeroParcelas() : 1;
                    addBodyCell(pagTable, nomeForma, bodyFont, Element.ALIGN_LEFT);
                    addBodyCell(pagTable, parcelas + "x", bodyFont, Element.ALIGN_CENTER);
                    addBodyCell(pagTable, formatBrl(vp.getValorPago()), bodyFont, Element.ALIGN_RIGHT);
                }
                doc.add(pagTable);
                if (venda.getTroco() != null && venda.getTroco().signum() > 0) {
                    doc.add(new Paragraph("Troco: " + formatBrl(venda.getTroco()), headerFont));
                }
            }

            if (venda.getObservacao() != null && !venda.getObservacao().isBlank()) {
                Paragraph obs = new Paragraph("Observacoes: " + venda.getObservacao().trim(), bodyFont);
                obs.setSpacingBefore(6f);
                doc.add(obs);
            }
            if (venda.getObservacaoEntrega() != null && !venda.getObservacaoEntrega().isBlank()) {
                doc.add(new Paragraph("Obs. Entrega: " + venda.getObservacaoEntrega().trim(), bodyFont));
            }

            Paragraph footer = new Paragraph("DOCUMENTO COMERCIAL SEM VALOR FISCAL", bodyFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            footer.setSpacingBefore(10f);
            doc.add(footer);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar comprovante de venda A4.", ex);
        }
    }

    private byte[] gerarTermico(Venda venda, EmitenteComprovante emitente, int larguraMm, boolean segundaVia) {
        float widthPt = larguraMm <= 58 ? 164f : 226f;
        int charsPerLine = larguraMm <= 58 ? 24 : 36;
        String divider = larguraMm <= 58 ? "--------------------------" : "----------------------------------------";
        float heightPt = calcularAlturaTermicaPt(venda, charsPerLine);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(new Rectangle(widthPt, heightPt), 8, 8, 10, 10);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = new Font(Font.HELVETICA, 8, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 6.5f, Font.NORMAL);
            Font boldFont = new Font(Font.HELVETICA, 6.5f, Font.BOLD);

            if (segundaVia) {
                addCentered(doc, "*** 2ª VIA ***", titleFont);
            }
            addCentered(doc, nonBlank(emitente.razaoSocial(), "APEX GESTOR"), titleFont);
            if (emitente.filialNome() != null && !emitente.filialNome().isBlank()) {
                addCentered(doc, emitente.filialNome(), bodyFont);
            }
            addCentered(doc, "CNPJ: " + formatDocumento(emitente.cnpj(), "Nao informado"), bodyFont);
            if (emitente.endereco() != null && !emitente.endereco().isBlank()) {
                addCentered(doc, emitente.endereco(), bodyFont);
            }
            addCentered(doc, "COMPROVANTE DE VENDA", titleFont);
            addCentered(doc, "DOCUMENTO COMERCIAL SEM VALOR FISCAL", boldFont);

            doc.add(new Paragraph(divider, bodyFont));
            String numDoc = nonBlank(venda.getNumeroVenda(), "#" + venda.getIdVenda());
            String dataStr = venda.getDataVenda() != null ? venda.getDataVenda().format(DATETIME_BR) : "-";
            String vendedor = venda.getUsuario() != null ? nonBlank(venda.getUsuario().getNome(), "-") : "-";
            doc.add(new Paragraph("Doc: " + numDoc + " | Emissao: " + dataStr, bodyFont));
            doc.add(new Paragraph("Vendedor: " + vendedor, bodyFont));

            String clienteNome = venda.getCliente() != null ? nonBlank(venda.getCliente().getNomeRazao(), "Consumidor Final") : "Consumidor Final";
            String clienteDoc = venda.getCliente() != null ? formatDocumento(venda.getCliente().getCpfCnpj(), "Nao informado") : "Nao informado";
            doc.add(new Paragraph("Cliente: " + clienteNome + " (" + clienteDoc + ")", bodyFont));
            doc.add(new Paragraph(divider, bodyFont));

            List<ProdutoVenda> itens = venda.getItens() != null ? venda.getItens() : List.of();
            int idx = 1;
            for (ProdutoVenda pv : itens) {
                String desc = pv.getProduto() != null ? nonBlank(pv.getProduto().getDescricao(), "Item") : "Item";
                String un = nonBlank(pv.getUnidadeVenda(),
                        pv.getProduto() != null ? nonBlank(pv.getProduto().getUnidadeMedida(), "UN") : "UN");
                doc.add(new Paragraph(
                        idx++ + " " + desc + "\n  "
                                + formatQuantidade(pv.getQuantidade()) + " " + un
                                + " x " + formatBrl(pv.getPrecoUnitario())
                                + " = " + formatBrl(pv.getPrecoTotal()),
                        bodyFont));
            }
            doc.add(new Paragraph(divider, bodyFont));
            BigDecimal bruto = venda.getValorBruto() != null ? venda.getValorBruto() : venda.getValorTotal();
            doc.add(new Paragraph("Bruto: " + formatBrl(bruto), bodyFont));
            if (venda.getDesconto() != null && venda.getDesconto().signum() > 0) {
                doc.add(new Paragraph("Desconto: - " + formatBrl(venda.getDesconto()), bodyFont));
            }
            doc.add(new Paragraph("TOTAL LIQUIDO: " + formatBrl(venda.getValorTotal()), titleFont));

            List<VendaPagamento> pags = venda.getPagamentos() != null ? venda.getPagamentos() : List.of();
            if (!pags.isEmpty()) {
                doc.add(new Paragraph(divider, bodyFont));
                doc.add(new Paragraph("PAGAMENTOS", boldFont));
                for (VendaPagamento vp : pags) {
                    String nomeForma = vp.getFormaPagamento() != null ? nonBlank(vp.getFormaPagamento().getNome(), "Pagamento") : "Pagamento";
                    int parcelas = vp.getNumeroParcelas() != null && vp.getNumeroParcelas() > 1 ? vp.getNumeroParcelas() : 1;
                    String sufixo = parcelas > 1 ? " (" + parcelas + "x)" : "";
                    doc.add(new Paragraph(nomeForma + sufixo + ": " + formatBrl(vp.getValorPago()), bodyFont));
                }
                if (venda.getTroco() != null && venda.getTroco().signum() > 0) {
                    doc.add(new Paragraph("Troco: " + formatBrl(venda.getTroco()), boldFont));
                }
            }

            if (venda.getObservacao() != null && !venda.getObservacao().isBlank()) {
                doc.add(new Paragraph(divider, bodyFont));
                doc.add(new Paragraph("Obs: " + venda.getObservacao().trim(), bodyFont));
            }

            doc.add(new Paragraph(divider, bodyFont));
            addCentered(doc, "Obrigado pela preferencia!", bodyFont);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar comprovante termico de venda.", ex);
        }
    }

    private float calcularAlturaTermicaPt(Venda venda, int charsPerLine) {
        float h = 190f;
        List<ProdutoVenda> itens = venda.getItens() != null ? venda.getItens() : List.of();
        for (ProdutoVenda pv : itens) {
            String desc = pv.getProduto() != null ? nonBlank(pv.getProduto().getDescricao(), "Item") : "Item";
            int lines = Math.max(1, (int) Math.ceil((double) (desc.length() + 4) / charsPerLine));
            h += (lines * 9f) + 12f;
        }
        List<VendaPagamento> pags = venda.getPagamentos() != null ? venda.getPagamentos() : List.of();
        h += pags.size() * 11f + 60f;
        if (venda.getObservacao() != null && !venda.getObservacao().isBlank()) {
            int obsLines = Math.max(1, (int) Math.ceil((double) venda.getObservacao().length() / charsPerLine));
            h += obsLines * 9f + 16f;
        }
        return Math.max(380f, Math.min(14400f, h + 30f));
    }

    private static void addCentered(Document doc, String text, Font font) throws Exception {
        Paragraph p = new Paragraph(text, font);
        p.setAlignment(Element.ALIGN_CENTER);
        doc.add(p);
    }

    private static void addHeaderCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5f);
        cell.setBackgroundColor(new Color(238, 241, 245));
        cell.setHorizontalAlignment(align);
        table.addCell(cell);
    }

    private static void addBodyCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setPadding(4f);
        cell.setHorizontalAlignment(align);
        table.addCell(cell);
    }

    private static String formatBrl(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        return NumberFormat.getCurrencyInstance(PT_BR).format(safe).replace('\u00A0', ' ');
    }

    private static String formatQuantidade(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value.setScale(4, RoundingMode.HALF_UP);
        DecimalFormat df = new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(PT_BR));
        return df.format(safe);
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
