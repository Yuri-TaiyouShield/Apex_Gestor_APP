package com.apexgestor.logistica.ordem;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemDocumentoResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemEntregaItemResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemEntregaResponse;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.OrdemVolumeResponse;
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

/**
 * Gerador operacional da Ordem de Entrega em PDF (OpenPDF + QR Code ZXing ISO-18004).
 * Protecao operacional: NAO exibe precos unitarios, subtotais ou valores financeiros da venda.
 */
@Component
public class OrdemEntregaPdfGenerator {

    private static final DateTimeFormatter FMT_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FMT_DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color COR_PRIMARIA = new Color(22, 54, 92);
    private static final Color COR_HEADER_BG = new Color(235, 240, 246);

    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;

    public OrdemEntregaPdfGenerator(
            EmpresaRepository empresaRepository,
            FilialRepository filialRepository) {
        this.empresaRepository = empresaRepository;
        this.filialRepository = filialRepository;
    }

    public byte[] gerarPdf(OrdemEntregaResponse ordem) {
        Empresa empresa = empresaRepository.findById(ordem.empresaId()).orElse(null);
        Filial filial = filialRepository.findById(ordem.filialId()).orElse(null);

        String nomeEmpresa = empresa != null && empresa.getRazaoSocial() != null
                ? empresa.getRazaoSocial() : "Empresa #" + ordem.empresaId();
        String nomeFilial = filial != null && filial.getNome() != null
                ? filial.getNome() : "Filial #" + ordem.filialId();
        String cnpjFilial = filial != null && filial.getCnpj() != null ? filial.getCnpj() : "-";

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font fontMarca = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, COR_PRIMARIA);
            Font fontTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, COR_PRIMARIA);
            Font fontSub = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.BLACK);
            Font fontNormal = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font fontSmall = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);

            // Cabecalho institucional + QR Code opaco ISO-18004
            PdfPTable header = new PdfPTable(new float[] {4.2f, 1.3f});
            header.setWidthPercentage(100);

            PdfPCell info = new PdfPCell();
            info.setBorder(PdfPCell.NO_BORDER);
            info.addElement(new Paragraph("APEX GESTOR | LOGISTICA & EXPEDICAO", fontMarca));
            info.addElement(new Paragraph("ORDEM DE ENTREGA — " + ordem.numeroOrdem(), fontTitulo));
            info.addElement(new Paragraph(nomeEmpresa + " | " + nomeFilial + " | CNPJ: " + cnpjFilial, fontSub));
            String dataProg = ordem.dataProgramada() != null ? ordem.dataProgramada().format(FMT_DATA) : "-";
            String emitida = ordem.emitidaEm() != null ? ordem.emitidaEm().format(FMT_DATA_HORA) : "-";
            info.addElement(new Paragraph(
                    "Status: " + ordem.status()
                            + "   |   Data Programada: " + dataProg
                            + "   |   Janela: " + nvlStr(ordem.janelaNome(), "-")
                            + "   |   Via/Reimpressao: #" + Math.max(1, ordem.reimpressoesCount()),
                    fontNormal));
            info.addElement(new Paragraph(
                    "Emitida em: " + emitida + " por " + nvlStr(ordem.emitidaPor(), "sistema")
                            + "   |   Peso Total: " + fmtDec(ordem.pesoTotalKg()) + " kg"
                            + "   |   Volume Total: " + fmtDec(ordem.volumeTotalM3()) + " m3"
                            + "   |   Volumes: " + ordem.quantidadeVolumes(),
                    fontSmall));
            header.addCell(info);

            Image qrImg = Image.getInstance(gerarQrCodePng(ordem.qrToken(), 120));
            qrImg.scaleToFit(84, 84);
            PdfPCell qrCell = new PdfPCell();
            qrCell.setBorder(PdfPCell.NO_BORDER);
            qrCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            qrCell.addElement(qrImg);
            Paragraph qrLabel = new Paragraph("QR Operacional", fontSmall);
            qrLabel.setAlignment(Element.ALIGN_RIGHT);
            qrCell.addElement(qrLabel);
            header.addCell(qrCell);
            doc.add(header);

            doc.add(new Paragraph(" ", fontSmall));

            // Dados de Cliente, Destino e Transporte
            PdfPTable destinoTable = new PdfPTable(new float[] {1f, 1f});
            destinoTable.setWidthPercentage(100);
            addHeaderCell(destinoTable, "DESTINATARIO / CLIENTE", fontSub);
            addHeaderCell(destinoTable, "ENDERECO DE ENTREGA E TRANSPORTE", fontSub);

            StringBuilder clienteTxt = new StringBuilder();
            clienteTxt.append("Cliente: ").append(nvlStr(ordem.clienteNome(), "-")).append("\n");
            clienteTxt.append("Documento: ").append(nvlStr(ordem.clienteDocumento(), "-")).append("\n");
            clienteTxt.append("Recebedor Previsto: ").append(nvlStr(ordem.destinatarioNome(), "-")).append("\n");
            clienteTxt.append("Telefone: ").append(nvlStr(ordem.destinatarioTelefone(), "-"));
            addBodyCell(destinoTable, clienteTxt.toString(), fontSmall);

            StringBuilder endTxt = new StringBuilder();
            endTxt.append("Endereco: ").append(nvlStr(ordem.enderecoEntregaResumo(), "-")).append("\n");
            if (ordem.enderecoReferencia() != null && !ordem.enderecoReferencia().isBlank()) {
                endTxt.append("Referencia: ").append(ordem.enderecoReferencia()).append("\n");
            }
            if (ordem.enderecoInstrucoesAcesso() != null && !ordem.enderecoInstrucoesAcesso().isBlank()) {
                endTxt.append("Acesso: ").append(ordem.enderecoInstrucoesAcesso()).append("\n");
            }
            endTxt.append("Transporte: ").append(nvlStr(ordem.transporteResumo(), "Frota Propria / A definir"));
            addBodyCell(destinoTable, endTxt.toString(), fontSmall);
            doc.add(destinoTable);

            doc.add(new Paragraph(" ", fontSmall));

            // Itens da Ordem (SEM valores financeiros)
            doc.add(new Paragraph("ITENS PARA ENTREGA (CONFERENCIA OPERACIONAL — SEM VALORES COMERCIAIS)", fontSub));
            PdfPTable itensTable = new PdfPTable(new float[] {1.0f, 2.8f, 1.2f, 0.6f, 0.9f, 1.7f});
            itensTable.setWidthPercentage(100);
            addHeaderCell(itensTable, "Pedido", fontSmall);
            addHeaderCell(itensTable, "Produto", fontSmall);
            addHeaderCell(itensTable, "Cod. Barras", fontSmall);
            addHeaderCell(itensTable, "UN", fontSmall);
            addHeaderCell(itensTable, "Qtd.", fontSmall);
            addHeaderCell(itensTable, "Lote / Serie / Validade", fontSmall);

            for (OrdemEntregaItemResponse it : ordem.itens()) {
                addBodyCell(itensTable, nvlStr(it.numeroVenda(), "#" + it.vendaId()), fontSmall);
                String desc = it.descricaoProduto() + (it.fragil() ? "\n[FRAGIL]" : "");
                addBodyCell(itensTable, desc, fontSmall);
                addBodyCell(itensTable, nvlStr(it.codigoBarras(), "-"), fontSmall);
                addBodyCell(itensTable, nvlStr(it.unidadeMedida(), "UN"), fontSmall);
                addBodyCell(itensTable, fmtDec(it.quantidadeProgramada()), fontNormal);
                String rastreio = "L: " + nvlStr(it.loteProduto(), "-")
                        + " | S: " + nvlStr(it.numeroSerie(), "-")
                        + "\nVal: " + (it.validadeProduto() != null ? it.validadeProduto().format(FMT_DATA) : "-");
                addBodyCell(itensTable, rastreio, fontSmall);
            }
            doc.add(itensTable);

            // Volumes
            if (ordem.volumes() != null && !ordem.volumes().isEmpty()) {
                doc.add(new Paragraph(" ", fontSmall));
                doc.add(new Paragraph("VOLUMES E ETIQUETAS", fontSub));
                PdfPTable volTable = new PdfPTable(new float[] {1.8f, 1.8f, 0.9f, 0.9f, 2.2f});
                volTable.setWidthPercentage(100);
                addHeaderCell(volTable, "Codigo Volume", fontSmall);
                addHeaderCell(volTable, "Etiqueta", fontSmall);
                addHeaderCell(volTable, "Peso (kg)", fontSmall);
                addHeaderCell(volTable, "Vol. (m3)", fontSmall);
                addHeaderCell(volTable, "Descricao", fontSmall);
                for (OrdemVolumeResponse v : ordem.volumes()) {
                    addBodyCell(volTable, v.codigoVolume(), fontSmall);
                    addBodyCell(volTable, v.etiquetaCodigo(), fontSmall);
                    addBodyCell(volTable, fmtDec(v.pesoKg()), fontSmall);
                    addBodyCell(volTable, fmtDec(v.volumeM3()), fontSmall);
                    addBodyCell(volTable, nvlStr(v.descricao(), "-"), fontSmall);
                }
                doc.add(volTable);
            }

            // Documentos Relacionados
            if (ordem.documentos() != null && !ordem.documentos().isEmpty()) {
                doc.add(new Paragraph(" ", fontSmall));
                StringBuilder docsLine = new StringBuilder("Documentos vinculados: ");
                for (int i = 0; i < ordem.documentos().size(); i++) {
                    OrdemDocumentoResponse d = ordem.documentos().get(i);
                    if (i > 0) docsLine.append("  |  ");
                    docsLine.append(d.tipoDocumento()).append(" ").append(nvlStr(d.numeroDocumento(), "-"));
                    if (d.chaveAcesso() != null && !d.chaveAcesso().isBlank()) {
                        docsLine.append(" (Chave: ").append(d.chaveAcesso()).append(")");
                    }
                }
                doc.add(new Paragraph(docsLine.toString(), fontSmall));
            }

            // Observacoes operacionais
            if (ordem.instrucoesManuseio() != null && !ordem.instrucoesManuseio().isBlank()) {
                doc.add(new Paragraph("Instrucoes de Manuseio: " + ordem.instrucoesManuseio(), fontSmall));
            }
            if (ordem.observacaoMotorista() != null && !ordem.observacaoMotorista().isBlank()) {
                doc.add(new Paragraph("Observacoes ao Motorista: " + ordem.observacaoMotorista(), fontSmall));
            }

            doc.add(new Paragraph(" ", fontSmall));

            // Assinaturas: Expedicao + Recebedor
            PdfPTable sigTable = new PdfPTable(new float[] {1f, 1f});
            sigTable.setWidthPercentage(100);
            addHeaderCell(sigTable, "LIBERACAO DA EXPEDICAO", fontSmall);
            addHeaderCell(sigTable, "COMPROVANTE DE RECEBIMENTO (CLIENTE)", fontSmall);
            addBodyCell(sigTable,
                    "\nResponsavel Expedicao: ___________________________\n\n"
                            + "Data/Hora Saida: ____/____/______  ____:____\n\n"
                            + "Conferido por: ___________________________________",
                    fontSmall);
            addBodyCell(sigTable,
                    "\nNome Recebedor: _________________________________\n\n"
                            + "Documento (RG/CPF): _____________________________\n\n"
                            + "Data/Hora: ____/____/______  ____:____  Ass.: ______",
                    fontSmall);
            doc.add(sigTable);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF da ordem de entrega.", ex);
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
        cell.setBackgroundColor(COR_HEADER_BG);
        cell.setPadding(5f);
        table.addCell(cell);
    }

    private void addBodyCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setPadding(4f);
        table.addCell(cell);
    }

    private String fmtDec(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }

    private String nvlStr(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }
}
