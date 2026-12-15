package com.apexgestor.logistica.relatorio;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import com.apexgestor.shared.security.CsvSanitizer;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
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

@Component
public class LogisticaRelatorioExportService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;

    public LogisticaRelatorioExportService(EmpresaRepository empresaRepository, FilialRepository filialRepository) {
        this.empresaRepository = empresaRepository;
        this.filialRepository = filialRepository;
    }

    public byte[] exportarCsv(RelatorioLogisticoResponse relatorio) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        List<ColunaRelatorioDto> colunas = relatorio.colunas();
        for (int i = 0; i < colunas.size(); i++) {
            if (i > 0) sb.append(';');
            sb.append(CsvSanitizer.formatCsvField(colunas.get(i).titulo(), ';'));
        }
        sb.append("\r\n");

        for (Map<String, Object> linha : relatorio.linhas()) {
            for (int i = 0; i < colunas.size(); i++) {
                if (i > 0) sb.append(';');
                Object val = linha.get(colunas.get(i).chave());
                sb.append(CsvSanitizer.formatCsvField(val == null ? "" : String.valueOf(val), ';'));
            }
            sb.append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportarPdf(RelatorioLogisticoResponse relatorio, Long empresaId, Long filialId) {
        String empresaNome = empresaId != null
                ? empresaRepository.findById(empresaId).map(Empresa::getRazaoSocial).orElse("Apex Gestor")
                : "Apex Gestor";
        String filialNome = filialId != null
                ? filialRepository.findById(filialId).map(Filial::getNome).orElse("Filial #" + filialId)
                : "";

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 24, 24, 28, 28);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font titleFont = new Font(Font.HELVETICA, 14, Font.BOLD, new Color(15, 23, 42));
            Font subFont = new Font(Font.HELVETICA, 9, Font.NORMAL, new Color(71, 85, 105));
            Font headerFont = new Font(Font.HELVETICA, 8, Font.BOLD, Color.WHITE);
            Font cellFont = new Font(Font.HELVETICA, 8, Font.NORMAL, new Color(30, 41, 59));
            Font resumoFont = new Font(Font.HELVETICA, 8, Font.BOLD, new Color(15, 23, 42));

            Paragraph header = new Paragraph(empresaNome + (filialNome.isBlank() ? "" : " - " + filialNome), subFont);
            doc.add(header);

            Paragraph title = new Paragraph("RELATORIO LOGISTICO: " + relatorio.titulo().toUpperCase(), titleFont);
            title.setSpacingBefore(2);
            doc.add(title);

            String periodo = (relatorio.dataInicio() != null ? relatorio.dataInicio().format(DATE_FMT) : "-")
                    + " a " + (relatorio.dataFim() != null ? relatorio.dataFim().format(DATE_FMT) : "-");
            Paragraph meta = new Paragraph(
                    relatorio.descricao() + " | Periodo: " + periodo
                            + " | Gerado em: " + relatorio.geradoEm().format(DT_FMT)
                            + " | Registros: " + relatorio.totalRegistros(),
                    subFont);
            meta.setSpacingAfter(8);
            doc.add(meta);

            if (relatorio.resumo() != null && !relatorio.resumo().isEmpty()) {
                StringBuilder resLine = new StringBuilder("Resumo: ");
                boolean first = true;
                for (Map.Entry<String, Object> e : relatorio.resumo().entrySet()) {
                    if (!first) resLine.append("  |  ");
                    resLine.append(e.getKey()).append(": ").append(e.getValue());
                    first = false;
                }
                Paragraph resumoP = new Paragraph(resLine.toString(), resumoFont);
                resumoP.setSpacingAfter(8);
                doc.add(resumoP);
            }

            List<ColunaRelatorioDto> colunas = relatorio.colunas();
            if (!colunas.isEmpty()) {
                PdfPTable table = new PdfPTable(colunas.size());
                table.setWidthPercentage(100f);
                table.setHeaderRows(1);

                for (ColunaRelatorioDto col : colunas) {
                    PdfPCell hCell = new PdfPCell(new Phrase(col.titulo(), headerFont));
                    hCell.setBackgroundColor(new Color(15, 23, 42));
                    hCell.setPadding(5);
                    hCell.setHorizontalAlignment(Element.ALIGN_LEFT);
                    table.addCell(hCell);
                }

                if (relatorio.linhas().isEmpty()) {
                    PdfPCell emptyCell = new PdfPCell(new Phrase("Nenhum registro encontrado para os filtros informados.", cellFont));
                    emptyCell.setColspan(colunas.size());
                    emptyCell.setPadding(8);
                    emptyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                    table.addCell(emptyCell);
                } else {
                    boolean zebra = false;
                    for (Map<String, Object> linha : relatorio.linhas()) {
                        Color bg = zebra ? new Color(248, 250, 252) : Color.WHITE;
                        for (ColunaRelatorioDto col : colunas) {
                            Object val = linha.get(col.chave());
                            PdfPCell cell = new PdfPCell(new Phrase(val == null ? "-" : String.valueOf(val), cellFont));
                            cell.setBackgroundColor(bg);
                            cell.setPadding(4);
                            table.addCell(cell);
                        }
                        zebra = !zebra;
                    }
                }
                doc.add(table);
            }

            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF do relatorio logistico " + relatorio.tipo(), ex);
        }
    }
}
