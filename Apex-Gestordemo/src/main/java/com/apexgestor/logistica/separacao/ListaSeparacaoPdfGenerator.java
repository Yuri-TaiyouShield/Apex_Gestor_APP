package com.apexgestor.logistica.separacao;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.SeparacaoItemResponse;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.SeparacaoLoteResponse;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.SeparacaoRateioResponse;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

@Component
public class ListaSeparacaoPdfGenerator {

    private static final DateTimeFormatter FMT_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;

    public ListaSeparacaoPdfGenerator(
            EmpresaRepository empresaRepository,
            FilialRepository filialRepository) {
        this.empresaRepository = empresaRepository;
        this.filialRepository = filialRepository;
    }

    public byte[] gerarPdf(SeparacaoLoteResponse lote) {
        Empresa empresa = empresaRepository.findById(lote.empresaId()).orElse(null);
        Filial filial = filialRepository.findById(lote.filialId()).orElse(null);

        String nomeEmpresa = empresa != null && empresa.getRazaoSocial() != null
                ? empresa.getRazaoSocial() : "Empresa #" + lote.empresaId();
        String nomeFilial = filial != null && filial.getNome() != null
                ? filial.getNome() : "Filial #" + lote.filialId();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font fontTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.DARK_GRAY);
            Font fontSub = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK);
            Font fontNormal = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font fontSmall = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);

            // Cabecalho + QR Code ISO-18004
            PdfPTable headerTable = new PdfPTable(new float[] {4f, 1.2f});
            headerTable.setWidthPercentage(100);

            PdfPCell infoCell = new PdfPCell();
            infoCell.setBorder(PdfPCell.NO_BORDER);
            infoCell.addElement(new Paragraph("LISTA DE SEPARACAO / PICKING — " + lote.codigoLote(), fontTitulo));
            infoCell.addElement(new Paragraph(nomeEmpresa + " | " + nomeFilial, fontSub));
            infoCell.addElement(new Paragraph(
                    "Tipo: " + lote.tipoLote()
                            + "   |   Canal: " + nvlStr(lote.modalidadeCanal(), "MISTO")
                            + "   |   Status: " + lote.status()
                            + "   |   Prioridade: " + lote.prioridade(),
                    fontNormal));
            String slaStr = lote.slaLimiteEm() != null ? lote.slaLimiteEm().format(FMT_DATA_HORA) : "-";
            infoCell.addElement(new Paragraph(
                    "Separador: " + nvlStr(lote.separadorNome(), "Nao atribuido")
                            + "   |   SLA Limite: " + slaStr,
                    fontSmall));
            if (lote.observacoes() != null && !lote.observacoes().isBlank()) {
                infoCell.addElement(new Paragraph("Obs.: " + lote.observacoes(), fontSmall));
            }
            headerTable.addCell(infoCell);

            String qrContent = "LOTE:" + lote.codigoLote()
                    + "|EMP:" + lote.empresaId()
                    + "|FIL:" + lote.filialId()
                    + "|CANAL:" + nvlStr(lote.modalidadeCanal(), "MISTO");
            Image qrImg = Image.getInstance(gerarQrCodePng(qrContent, 110));
            qrImg.scaleToFit(78, 78);
            PdfPCell qrCell = new PdfPCell(qrImg, false);
            qrCell.setBorder(PdfPCell.NO_BORDER);
            qrCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            headerTable.addCell(qrCell);
            doc.add(headerTable);

            doc.add(new Paragraph(" ", fontSmall));

            // Tabela de itens ordenados por localizacao / ordem de picking
            PdfPTable table = new PdfPTable(new float[] {1.0f, 1.3f, 2.8f, 0.7f, 1.0f, 1.0f, 1.8f});
            table.setWidthPercentage(100);
            addHeaderCell(table, "Local", fontSub);
            addHeaderCell(table, "Cod/Barras", fontSub);
            addHeaderCell(table, "Produto / Cuidados", fontSub);
            addHeaderCell(table, "UN", fontSub);
            addHeaderCell(table, "Solicitada", fontSub);
            addHeaderCell(table, "Separada", fontSub);
            addHeaderCell(table, "Lote / Validade / Serie", fontSub);

            for (SeparacaoItemResponse it : lote.itens()) {
                addBodyCell(table, nvlStr(it.localizacaoCodigo(), "#" + it.ordemPicking()), fontNormal);
                String cods = nvlStr(it.codigoInterno(), "-") + "\n" + nvlStr(it.codigoBarras(), "-");
                addBodyCell(table, cods, fontSmall);

                StringBuilder desc = new StringBuilder(it.descricaoProduto());
                if (it.fragil()) {
                    desc.append("\n[FRAGIL]");
                }
                if (it.cuidadosEspeciais() != null && !it.cuidadosEspeciais().isBlank()) {
                    desc.append("\nCuidados: ").append(it.cuidadosEspeciais());
                }
                if (it.observacoes() != null && !it.observacoes().isBlank()) {
                    desc.append("\nObs: ").append(it.observacoes());
                }
                addBodyCell(table, desc.toString(), fontSmall);
                addBodyCell(table, nvlStr(it.unidadeMedida(), "UN"), fontNormal);
                addBodyCell(table, fmtQtd(it.quantidadeSolicitada()), fontNormal);
                addBodyCell(table, fmtQtd(it.quantidadeSeparada()), fontNormal);

                String rastreio = "L: " + nvlStr(it.loteProduto(), "-")
                        + "\nV: " + (it.validadeProduto() != null ? it.validadeProduto().toString() : "-")
                        + "\nS: " + nvlStr(it.numeroSerie(), "-");
                addBodyCell(table, rastreio, fontSmall);
            }
            doc.add(table);

            // Rateio por pedido (obrigatorio para rastreabilidade em separacao agrupada)
            boolean temRateio = lote.itens().stream().anyMatch(i -> i.rateios() != null && !i.rateios().isEmpty());
            if (temRateio) {
                doc.add(new Paragraph(" ", fontSmall));
                doc.add(new Paragraph("Rateio por Pedido / Agendamento", fontSub));
                PdfPTable ratTable = new PdfPTable(new float[] {2.4f, 1.4f, 1.4f, 2.0f, 1.0f, 1.0f});
                ratTable.setWidthPercentage(100);
                addHeaderCell(ratTable, "Produto", fontSmall);
                addHeaderCell(ratTable, "Pedido", fontSmall);
                addHeaderCell(ratTable, "Agendamento", fontSmall);
                addHeaderCell(ratTable, "Cliente", fontSmall);
                addHeaderCell(ratTable, "Rateada", fontSmall);
                addHeaderCell(ratTable, "Separada", fontSmall);

                for (SeparacaoItemResponse it : lote.itens()) {
                    for (SeparacaoRateioResponse r : it.rateios()) {
                        addBodyCell(ratTable, it.descricaoProduto(), fontSmall);
                        addBodyCell(ratTable, nvlStr(r.numeroVenda(), "#" + r.vendaId()), fontSmall);
                        addBodyCell(ratTable, nvlStr(r.codigoAgendamento(), "#" + r.agendamentoId()), fontSmall);
                        addBodyCell(ratTable, nvlStr(r.clienteNome(), "-"), fontSmall);
                        addBodyCell(ratTable, fmtQtd(r.quantidadeRateada()), fontSmall);
                        addBodyCell(ratTable, fmtQtd(r.quantidadeSeparadaRateada()), fontSmall);
                    }
                }
                doc.add(ratTable);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF da lista de separacao.", ex);
        }
    }

    private byte[] gerarQrCodePng(String content, int size) throws Exception {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 1);
        BitMatrix matrix = new MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(MatrixToImageWriter.toBufferedImage(matrix), "PNG", baos);
            return baos.toByteArray();
        }
    }

    private void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(235, 240, 246));
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private void addBodyCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setPadding(4f);
        table.addCell(cell);
    }

    private String fmtQtd(BigDecimal v) {
        return v == null ? "-" : v.stripTrailingZeros().toPlainString();
    }

    private String nvlStr(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }
}
