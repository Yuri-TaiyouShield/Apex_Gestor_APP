package com.apexgestor.logistica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import com.apexgestor.logistica.relatorio.LogisticaKpiService;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioExportService;
import com.apexgestor.logistica.relatorio.TipoRelatorioLogistico;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

class LogisticaLote5UnitTests {

    @Test
    void catalogoPossuiExatamente20RelatoriosObrigatoriosComTituloEDescricao() {
        assertThat(TipoRelatorioLogistico.values()).hasSize(20);
        for (TipoRelatorioLogistico tipo : TipoRelatorioLogistico.values()) {
            assertThat(tipo.getTitulo()).isNotBlank();
            assertThat(tipo.getDescricao()).isNotBlank();
        }
    }

    @Test
    void calculoPercentisP50EP90EMediaEOcupacaoEfetiva() {
        List<BigDecimal> leadTimes = List.of(
                new BigDecimal("2.00"),
                new BigDecimal("4.00"),
                new BigDecimal("6.00"),
                new BigDecimal("8.00"),
                new BigDecimal("20.00"));

        assertThat(LogisticaKpiService.media(leadTimes)).isEqualByComparingTo("8.00");
        assertThat(LogisticaKpiService.calcularPercentil(leadTimes, 50)).isEqualByComparingTo("6.00");
        assertThat(LogisticaKpiService.calcularPercentil(leadTimes, 90)).isEqualByComparingTo("15.20");
        assertThat(LogisticaKpiService.calcularPercentil(List.of(), 50)).isEqualByComparingTo("0.00");
        assertThat(LogisticaKpiService.calcularPercentil(List.of(new BigDecimal("5.5")), 90)).isEqualByComparingTo("5.50");

        // Carga 1: 80% peso, 40% volume -> efetiva 80%
        // Carga 2: 50% peso, 90% volume -> efetiva 90%
        // Medias: peso 65%, volume 65%, efetiva 85%
        List<CargaOcupacaoResumo> cargas = List.of(
                new CargaOcupacaoResumo(1L, 1L, 1L, 1L, LocalDate.now(),
                        new BigDecimal("800"), new BigDecimal("1000"),
                        new BigDecimal("4"), new BigDecimal("10"), null, null),
                new CargaOcupacaoResumo(2L, 1L, 1L, 1L, LocalDate.now(),
                        new BigDecimal("500"), new BigDecimal("1000"),
                        new BigDecimal("9"), new BigDecimal("10"), null, null));
        var ocup = LogisticaKpiService.calcularOcupacaoMedia(cargas);
        assertThat(ocup.pesoMedia()).isEqualByComparingTo("65.00");
        assertThat(ocup.volumeMedia()).isEqualByComparingTo("65.00");
        assertThat(ocup.efetivaMedia()).isEqualByComparingTo("85.00");
    }

    @Test
    void exportacaoCsvSanitizaFormulaInjectionEPdfGeraDocumentoLegivel() throws Exception {
        EmpresaRepository empRepo = mock(EmpresaRepository.class);
        FilialRepository filRepo = mock(FilialRepository.class);
        Empresa emp = new Empresa();
        emp.setRazaoSocial("Apex Logistica SA");
        Filial fil = new Filial();
        fil.setNome("CD Brasilia");
        when(empRepo.findById(1L)).thenReturn(Optional.of(emp));
        when(filRepo.findById(2L)).thenReturn(Optional.of(fil));

        LogisticaRelatorioExportService exportService = new LogisticaRelatorioExportService(empRepo, filRepo);
        RelatorioLogisticoResponse rel = new RelatorioLogisticoResponse(
                TipoRelatorioLogistico.ENTREGAS_PERIODO,
                TipoRelatorioLogistico.ENTREGAS_PERIODO.getTitulo(),
                TipoRelatorioLogistico.ENTREGAS_PERIODO.getDescricao(),
                LocalDate.of(2026, 4, 1),
                LocalDate.of(2026, 4, 30),
                LocalDateTime.of(2026, 4, 20, 10, 0),
                2,
                Map.of("totalOrdens", 2),
                List.of(
                        new ColunaRelatorioDto("ordem", "Ordem"),
                        new ColunaRelatorioDto("cliente", "Cliente"),
                        new ColunaRelatorioDto("obs", "Obs")),
                List.of(
                        Map.of("ordem", "OE-001", "cliente", "=SUM(A1:A5)", "obs", "+cmd|' /C calc'!A0"),
                        Map.of("ordem", "OE-002", "cliente", "Construtora Alfa", "obs", "@HYPERLINK(\"http://x\")")));

        byte[] csvBytes = exportService.exportarCsv(rel);
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csv).contains("'=SUM(A1:A5)").contains("'+cmd|").contains("'@HYPERLINK");
        assertThat(csv).contains("OE-001").contains("Construtora Alfa");

        byte[] pdfBytes = exportService.exportarPdf(rel, 1L, 2L);
        assertThat(pdfBytes).isNotEmpty();
        PdfReader reader = new PdfReader(pdfBytes);
        String pdfText = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertThat(pdfText).contains("RELATORIO LOGISTICO").contains("ENTREGAS POR PERIODO").contains("OE-001").contains("Construtora Alfa");
    }
}
