package com.apexgestor.comercial.crediario;

import Model.Empresa;
import Model.Filial;
import Model.Venda;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import Repository.VendaRepository;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.repository.ConfiguracaoFiscalFilialRepository;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Gerador de Carne de Crediario em PDF via OpenPDF 3.0.7.
 */
@Component
public class CarnePdfGenerator {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final EmpresaRepository empresaRepository;
    private final FilialRepository filialRepository;
    private final VendaRepository vendaRepository;
    private final ConfiguracaoFiscalFilialRepository configFiscalRepository;

    public CarnePdfGenerator() {
        this.empresaRepository = null;
        this.filialRepository = null;
        this.vendaRepository = null;
        this.configFiscalRepository = null;
    }

    @Autowired
    public CarnePdfGenerator(
            ObjectProvider<EmpresaRepository> empresaRepository,
            ObjectProvider<FilialRepository> filialRepository,
            ObjectProvider<VendaRepository> vendaRepository,
            ObjectProvider<ConfiguracaoFiscalFilialRepository> configFiscalRepository) {
        this.empresaRepository = empresaRepository != null ? empresaRepository.getIfAvailable() : null;
        this.filialRepository = filialRepository != null ? filialRepository.getIfAvailable() : null;
        this.vendaRepository = vendaRepository != null ? vendaRepository.getIfAvailable() : null;
        this.configFiscalRepository = configFiscalRepository != null ? configFiscalRepository.getIfAvailable() : null;
    }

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
            Font subTitleFont = new Font(Font.HELVETICA, 9, Font.BOLD);
            Font labelFont = new Font(Font.HELVETICA, 8, Font.BOLD);
            Font bodyFont = new Font(Font.HELVETICA, 9, Font.NORMAL);

            EmitenteInfo emitente = resolverEmitente(contrato.getEmpresaId(), contrato.getFilialId());
            String vendaRef = resolverReferenciaVenda(contrato);

            Paragraph header = new Paragraph(
                    emitente.razaoSocial() + " - CARNE DE CREDIARIO PROPRIO | CONTRATO " + contrato.getNumeroContrato(),
                    titleFont);
            header.setSpacingAfter(4f);
            document.add(header);

            StringBuilder emitenteLinha = new StringBuilder();
            emitenteLinha.append("Filial: ").append(emitente.filialNome())
                    .append(" | CNPJ: ").append(emitente.cnpj());
            if (emitente.endereco() != null) {
                emitenteLinha.append(" | Endereco: ").append(emitente.endereco());
            }
            emitenteLinha.append(" | ").append(vendaRef);
            Paragraph emitenteP = new Paragraph(emitenteLinha.toString(), subTitleFont);
            emitenteP.setSpacingAfter(4f);
            document.add(emitenteP);

            Paragraph info = new Paragraph(
                    String.format(
                            "Cliente: %s (%s) | Valor Financiado: %s | Parcelas: %dx | Multa Atraso: %s | Mora: %s a.m.",
                            nomeCliente,
                            documentoMascarado,
                            formatBrl(contrato.getValorFinanciado()),
                            contrato.getQuantidadeParcelas(),
                            formatPercent(contrato.getMultaAtraso()),
                            formatPercent(contrato.getJurosMora())),
                    bodyFont);
            info.setSpacingAfter(12f);
            document.add(info);

            for (CrediarioParcela parcela : parcelas) {
                PdfPTable table = new PdfPTable(new float[]{1.2f, 2.8f});
                table.setWidthPercentage(100);
                table.setSpacingAfter(10f);
                table.setKeepTogether(true);
                table.setSplitRows(false);
                table.setSplitLate(false);

                PdfPCell canhoto = new PdfPCell();
                canhoto.setPadding(6f);
                canhoto.addElement(new Phrase("CANHOTO DO CLIENTE", labelFont));
                canhoto.addElement(new Paragraph(emitente.razaoSocial() + " | " + vendaRef, bodyFont));
                canhoto.addElement(new Paragraph("Contrato: " + contrato.getNumeroContrato(), bodyFont));
                canhoto.addElement(new Paragraph(
                        "Parcela: " + parcela.getNumeroParcela() + "/" + parcela.getTotalParcelas(), bodyFont));
                canhoto.addElement(new Paragraph("Vencimento: " + parcela.getDataVencimento().format(DATE_BR), bodyFont));
                canhoto.addElement(new Paragraph("Valor: " + formatBrl(parcela.getValorOriginal()), bodyFont));
                canhoto.addElement(new Paragraph("Status: " + parcela.getStatus().name(), bodyFont));
                table.addCell(canhoto);

                PdfPCell ficha = new PdfPCell();
                ficha.setPadding(6f);
                ficha.addElement(new Phrase("FICHA DE CAIXA / RECEBIMENTO", labelFont));
                ficha.addElement(new Paragraph(emitente.razaoSocial() + " (" + emitente.cnpj() + ") | " + vendaRef, bodyFont));
                ficha.addElement(new Paragraph("Cliente: " + nomeCliente + " (" + documentoMascarado + ")", bodyFont));
                ficha.addElement(new Paragraph(
                        "Parcela " + parcela.getNumeroParcela() + "/" + parcela.getTotalParcelas()
                                + " | Vencimento: " + parcela.getDataVencimento().format(DATE_BR),
                        bodyFont));
                ficha.addElement(new Paragraph(
                        "Valor Original: " + formatBrl(parcela.getValorOriginal())
                                + " | Saldo Devedor: " + formatBrl(parcela.getSaldoDevedor()),
                        bodyFont));
                ficha.addElement(new Paragraph(
                        "Apos vencimento: multa de " + formatPercent(contrato.getMultaAtraso()) + " + mora "
                                + formatPercent(contrato.getJurosMora()) + " a.m. pro-rata.",
                        bodyFont));
                table.addCell(ficha);

                document.add(table);
            }

            Paragraph rodape = new Paragraph(
                    "DOCUMENTO COMERCIAL SEM VALOR FISCAL - Emitido eletronicamente pelo Apex Gestor.", bodyFont);
            rodape.setAlignment(Element.ALIGN_RIGHT);
            document.add(rodape);
            document.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF do carne de crediario.", ex);
        }
    }

    private EmitenteInfo resolverEmitente(Long empresaId, Long filialId) {
        Optional<Empresa> empresaOpt = (empresaRepository != null && empresaId != null)
                ? empresaRepository.findById(empresaId)
                : Optional.empty();
        Optional<Filial> filialOpt = (filialRepository != null && empresaId != null && filialId != null)
                ? filialRepository.findByIdFilialAndEmpresaIdEmpresa(filialId, empresaId)
                : Optional.empty();
        Optional<ConfiguracaoFiscalFilial> cfgOpt = (configFiscalRepository != null && empresaId != null && filialId != null)
                ? configFiscalRepository.findByEmpresaIdAndFilialId(empresaId, filialId)
                : Optional.empty();

        String razao = filialOpt.map(Filial::getRazaoSocial).filter(s -> s != null && !s.isBlank())
                .orElseGet(() -> empresaOpt.map(Empresa::getRazaoSocial).orElse("APEX GESTOR"));
        String filialNome = filialOpt.map(Filial::getNome).filter(s -> s != null && !s.isBlank())
                .orElse(filialId != null ? "Filial #" + filialId : "Matriz");
        String cnpjRaw = filialOpt.map(Filial::getCnpj).filter(s -> s != null && !s.isBlank())
                .orElseGet(() -> empresaOpt.map(Empresa::getCnpj).orElse(null));
        String cnpj = formatDocumento(cnpjRaw);
        String endereco = cfgOpt.map(this::formatEndereco).orElse(null);
        return new EmitenteInfo(razao, filialNome, cnpj, endereco);
    }

    private String resolverReferenciaVenda(CrediarioContrato contrato) {
        if (contrato.getVendaId() == null) {
            return "Venda: N/A";
        }
        if (vendaRepository != null && contrato.getEmpresaId() != null && contrato.getFilialId() != null) {
            Optional<Venda> vendaOpt = vendaRepository.findById(contrato.getVendaId())
                    .filter(v -> contrato.getEmpresaId().equals(v.getEmpresaId())
                            && contrato.getFilialId().equals(v.getFilialId()));
            if (vendaOpt.isPresent() && vendaOpt.get().getNumeroVenda() != null) {
                return "Venda: " + vendaOpt.get().getNumeroVenda() + " (#" + contrato.getVendaId() + ")";
            }
        }
        return "Venda #" + contrato.getVendaId();
    }

    private String formatEndereco(ConfiguracaoFiscalFilial cfg) {
        List<String> parts = new ArrayList<>();
        if (cfg.getLogradouro() != null && !cfg.getLogradouro().isBlank()) {
            String log = cfg.getLogradouro().trim();
            if (cfg.getNumero() != null && !cfg.getNumero().isBlank()) {
                log += ", " + cfg.getNumero().trim();
            }
            parts.add(log);
        }
        if (cfg.getCidade() != null && !cfg.getCidade().isBlank()) {
            String cid = cfg.getCidade().trim();
            if (cfg.getUf() != null && !cfg.getUf().isBlank()) {
                cid += "/" + cfg.getUf().trim().toUpperCase(Locale.ROOT);
            }
            parts.add(cid);
        }
        return parts.isEmpty() ? null : String.join(" - ", parts);
    }

    private static String formatBrl(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        return NumberFormat.getCurrencyInstance(PT_BR).format(safe).replace('\u00A0', ' ');
    }

    private static String formatPercent(BigDecimal value) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(PT_BR));
        return df.format(safe) + "%";
    }

    private static String formatDocumento(String doc) {
        if (doc == null || doc.isBlank()) {
            return "Nao informado";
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

    private record EmitenteInfo(String razaoSocial, String filialNome, String cnpj, String endereco) {
    }
}
