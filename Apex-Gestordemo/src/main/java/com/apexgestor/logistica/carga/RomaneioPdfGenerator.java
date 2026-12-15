package com.apexgestor.logistica.carga;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CargaAjudanteResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CargaParadaResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.CargaResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.RomaneioClienteGrupoResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.RomaneioClienteItemResponse;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.RomaneioConsolidadoClientesResponse;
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
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
public class RomaneioPdfGenerator {

    private static final DateTimeFormatter FMT_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FMT_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final Color COR_PRIMARIA = new Color(22, 54, 92);
    private static final Color COR_HEADER_BG = new Color(235, 240, 246);

    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;

    public RomaneioPdfGenerator(
            EmpresaRepository empresaRepository,
            FilialRepository filialRepository) {
        this.empresaRepository = empresaRepository;
        this.filialRepository = filialRepository;
    }

    public byte[] gerarRomaneioPdf(
            CargaResponse carga,
            boolean agruparPorCliente,
            RomaneioConsolidadoClientesResponse consolidado) {
        String titulo = agruparPorCliente
                ? "ROMANEIO DE CARGA CONSOLIDADO POR CLIENTE — " + carga.numeroRomaneio()
                : "ROMANEIO / MANIFESTO DE CARGA (FIFO) — " + carga.numeroRomaneio();
        return gerarDocumento(carga, titulo, "ROMANEIO", agruparPorCliente, consolidado, false);
    }

    public byte[] gerarPlanoCarregamentoLifoPdf(CargaResponse carga) {
        String titulo = "PLANO DE CARREGAMENTO NA EXPEDICAO (ORDEM LIFO) — " + carga.numeroRomaneio();
        return gerarDocumento(carga, titulo, "CARREGAMENTO_LIFO", false, null, true);
    }

    private byte[] gerarDocumento(
            CargaResponse carga,
            String titulo,
            String tipoQr,
            boolean agruparPorCliente,
            RomaneioConsolidadoClientesResponse consolidado,
            boolean ordemLifo) {
        Empresa empresa = empresaRepository.findById(carga.empresaId()).orElse(null);
        Filial filial = filialRepository.findById(carga.filialId()).orElse(null);
        String nomeEmpresa = empresa != null && empresa.getRazaoSocial() != null
                ? empresa.getRazaoSocial() : "Empresa #" + carga.empresaId();
        String nomeFilial = filial != null && filial.getNome() != null
                ? filial.getNome() : "Filial #" + carga.filialId();

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 26, 26, 26, 26);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font fontMarca = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, COR_PRIMARIA);
            Font fontTitulo = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, COR_PRIMARIA);
            Font fontSub = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.BLACK);
            Font fontNormal = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font fontSmall = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);

            // Cabecalho + QR Code ISO-18004
            PdfPTable header = new PdfPTable(new float[] {4.2f, 1.2f});
            header.setWidthPercentage(100);

            PdfPCell info = new PdfPCell();
            info.setBorder(PdfPCell.NO_BORDER);
            info.addElement(new Paragraph("APEX GESTOR | LOGISTICA & EXPEDICAO", fontMarca));
            info.addElement(new Paragraph(titulo, fontTitulo));
            info.addElement(new Paragraph(nomeEmpresa + " | " + nomeFilial, fontSub));
            String dataProg = carga.dataProgramada() != null ? carga.dataProgramada().format(FMT_DATA) : "-";
            String horaSaida = carga.horarioPrevistoSaida() != null ? carga.horarioPrevistoSaida().format(FMT_HORA) : "-";
            info.addElement(new Paragraph(
                    "Manifesto: " + carga.codigoManifesto()
                            + "   |   Status: " + carga.status()
                            + "   |   Data: " + dataProg + " " + horaSaida
                            + "   |   Reimpressao: #" + Math.max(1, carga.reimpressoesCount()),
                    fontNormal));
            String ajudantesStr = carga.ajudantes() == null || carga.ajudantes().isEmpty()
                    ? "Nenhum"
                    : carga.ajudantes().stream().map(CargaAjudanteResponse::nome).collect(Collectors.joining(", "));
            info.addElement(new Paragraph(
                    "Veiculo: " + nvlStr(carga.veiculoPlaca(), "Nao alocado")
                            + (carga.veiculoModelo() != null ? " (" + carga.veiculoModelo() + ")" : "")
                            + "   |   Motorista: " + nvlStr(carga.motoristaNome(), "Nao alocado")
                            + "   |   Ajudantes: " + ajudantesStr,
                    fontSmall));
            if (carga.capacidade() != null) {
                var cap = carga.capacidade();
                info.addElement(new Paragraph(
                        "Peso: " + fmtDec(cap.pesoTotalKg()) + " / " + fmtDec(cap.capacidadePesoUtilKg()) + " kg (" + cap.ocupacaoPesoPct() + "%)"
                                + "   |   Cubagem: " + fmtDec(cap.volumeTotalM3()) + " / " + fmtDec(cap.capacidadeVolumeM3()) + " m3"
                                + "   |   Volumes: " + cap.volumesTotais()
                                + (cap.sobrecargaAutorizada() ? "   |   [SOBRECARGA AUTORIZADA]" : ""),
                        fontSmall));
            }
            header.addCell(info);

            String qrPayload = tipoQr + ":" + carga.numeroRomaneio()
                    + "|MAN:" + carga.codigoManifesto()
                    + "|EMP:" + carga.empresaId()
                    + "|FIL:" + carga.filialId();
            Image qrImg = Image.getInstance(gerarQrCodePng(qrPayload, 115));
            qrImg.scaleToFit(80, 80);
            PdfPCell qrCell = new PdfPCell(qrImg, false);
            qrCell.setBorder(PdfPCell.NO_BORDER);
            qrCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            header.addCell(qrCell);
            doc.add(header);

            doc.add(new Paragraph(" ", fontSmall));

            if (agruparPorCliente && consolidado != null) {
                adicionarTabelaConsolidadaPorCliente(doc, consolidado, fontSub, fontSmall);
            } else {
                adicionarTabelaParadas(doc, carga, ordemLifo, fontSub, fontSmall);
            }

            if (carga.observacoes() != null && !carga.observacoes().isBlank()) {
                doc.add(new Paragraph(" ", fontSmall));
                doc.add(new Paragraph("Observacoes da Carga: " + carga.observacoes(), fontSmall));
            }

            doc.add(new Paragraph(" ", fontSmall));
            PdfPTable sig = new PdfPTable(new float[] {1f, 1f});
            sig.setWidthPercentage(100);
            addHeaderCell(sig, "CONFERENTE / EXPEDICAO", fontSmall);
            addHeaderCell(sig, "MOTORISTA RESPONSAVEL", fontSmall);
            addBodyCell(sig, "\nNome/Assinatura: _________________________________\nData/Hora: ____/____/______  ____:____", fontSmall);
            addBodyCell(sig, "\nNome/Assinatura: _________________________________\nPlaca: " + nvlStr(carga.veiculoPlaca(), "__________") + "  Km Saida: _________", fontSmall);
            doc.add(sig);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF do romaneio/carregamento.", ex);
        }
    }

    private void adicionarTabelaParadas(
            Document doc, CargaResponse carga, boolean ordemLifo, Font fontSub, Font fontSmall) throws Exception {
        String subtitulo = ordemLifo
                ? "SEQUENCIA DE CARREGAMENTO LIFO (1 = CARREGAR PRIMEIRO / FUNDO DO BAU; ULTIMO A ENTREGAR)"
                : "SEQUENCIA DE ENTREGAS FIFO (1 = PRIMEIRA PARADA DA ROTA)";
        doc.add(new Paragraph(subtitulo, fontSub));

        List<CargaParadaResponse> paradas = carga.paradas().stream()
                .sorted(ordemLifo
                        ? Comparator.comparingInt(CargaParadaResponse::ordemCarregamentoLifo)
                        : Comparator.comparingInt(CargaParadaResponse::sequenciaEntregaFifo))
                .toList();

        PdfPTable table = new PdfPTable(new float[] {0.7f, 0.7f, 1.4f, 1.8f, 2.4f, 0.9f, 0.8f, 0.8f});
        table.setWidthPercentage(100);
        addHeaderCell(table, ordemLifo ? "LIFO" : "FIFO", fontSmall);
        addHeaderCell(table, ordemLifo ? "FIFO" : "LIFO", fontSmall);
        addHeaderCell(table, "Ordem", fontSmall);
        addHeaderCell(table, "Cliente", fontSmall);
        addHeaderCell(table, "Endereco / Pedidos", fontSmall);
        addHeaderCell(table, "Peso kg", fontSmall);
        addHeaderCell(table, "Vols", fontSmall);
        addHeaderCell(table, "Status", fontSmall);

        for (CargaParadaResponse p : paradas) {
            addBodyCell(table, String.valueOf(ordemLifo ? p.ordemCarregamentoLifo() : p.sequenciaEntregaFifo()), fontSmall);
            addBodyCell(table, String.valueOf(ordemLifo ? p.sequenciaEntregaFifo() : p.ordemCarregamentoLifo()), fontSmall);
            addBodyCell(table, nvlStr(p.numeroOrdem(), "#" + p.ordemEntregaId()), fontSmall);
            addBodyCell(table, nvlStr(p.clienteNome(), "Cliente #" + p.clienteId()), fontSmall);
            String pedidos = p.vendaIds() != null && !p.vendaIds().isEmpty()
                    ? "\nPedidos: " + p.vendaIds().stream().map(id -> "#" + id).collect(Collectors.joining(", "))
                    : "";
            addBodyCell(table, nvlStr(p.enderecoResumo(), "-") + pedidos, fontSmall);
            addBodyCell(table, fmtDec(p.pesoTotalKg()), fontSmall);
            addBodyCell(table, String.valueOf(p.quantidadeVolumes()), fontSmall);
            addBodyCell(table, p.carregada() ? "CARREGADA" : String.valueOf(p.statusParada()), fontSmall);
        }
        doc.add(table);
    }

    private void adicionarTabelaConsolidadaPorCliente(
            Document doc, RomaneioConsolidadoClientesResponse consolidado, Font fontSub, Font fontSmall) throws Exception {
        doc.add(new Paragraph(
                "CONSOLIDADO POR CLIENTE (" + consolidado.totalClientes() + " cliente(s) | "
                        + consolidado.totalOrdens() + " ordem(ns) | " + consolidado.totalPedidos() + " pedido(s))",
                fontSub));

        for (RomaneioClienteGrupoResponse cli : consolidado.clientes()) {
            doc.add(new Paragraph(" ", fontSmall));
            doc.add(new Paragraph(
                    "Parada #" + cli.primeiraSequenciaFifo() + " — " + cli.clienteNome()
                            + " | Endereco: " + nvlStr(cli.enderecoResumo(), "-"),
                    fontSub));
            doc.add(new Paragraph(
                    "Ordens: " + String.join(", ", cli.numerosOrdem())
                            + "  |  Pedidos: " + String.join(", ", cli.numerosVenda())
                            + (cli.documentosFiscais().isEmpty() ? "" : "  |  Docs: " + String.join(", ", cli.documentosFiscais()))
                            + "  |  Peso: " + fmtDec(cli.pesoTotalKg()) + " kg  |  Volumes: " + cli.volumesTotais(),
                    fontSmall));

            PdfPTable itTable = new PdfPTable(new float[] {2.8f, 0.7f, 1.0f, 2.2f});
            itTable.setWidthPercentage(100);
            addHeaderCell(itTable, "Produto", fontSmall);
            addHeaderCell(itTable, "UN", fontSmall);
            addHeaderCell(itTable, "Qtd Total", fontSmall);
            addHeaderCell(itTable, "Pedidos de Origem", fontSmall);
            for (RomaneioClienteItemResponse it : cli.itensConsolidados()) {
                addBodyCell(itTable, it.descricaoProduto() + (it.fragil() ? " [FRAGIL]" : ""), fontSmall);
                addBodyCell(itTable, it.unidadeMedida(), fontSmall);
                addBodyCell(itTable, fmtDec(it.quantidadeTotal()), fontSmall);
                addBodyCell(itTable, String.join(", ", it.numerosVenda()), fontSmall);
            }
            doc.add(itTable);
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
