package com.apexgestor.financeiro.dre;

import DTO.DreContaDetalheDTO;
import DTO.DreGerencialResponseDTO;
import DTO.DreLinhaDTO;
import Service.AuditTrailService;
import Service.FinancialAuditTrailService;
import Service.PrivacyGuardService;
import com.apexgestor.shared.security.CsvSanitizer;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Servico de exportacao auditada da DRE Gerencial (CSV protegido contra formula injection e JSON).
 */
@Component
public class DreExportacaoService {

    private final FinancialAuditTrailService financialAuditTrailService;
    private final AuditTrailService auditTrailService;
    private final PrivacyGuardService privacyGuardService;

    public DreExportacaoService(
            FinancialAuditTrailService financialAuditTrailService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService) {
        this.financialAuditTrailService = financialAuditTrailService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardService;
    }

    public String renderCsvAndAudit(
            DreGerencialResponseDTO dre,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        registrarAuditoriaExportacao(dre, "CSV", empresaId, currentFilialId, request);

        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("DRE GERENCIAL - APEX GESTOR ERP\n");
        sb.append("Periodo;").append(csvSafe(dre.rotuloPeriodo()))
                .append(";Inicio;").append(dre.dataInicio())
                .append(";Fim;").append(dre.dataFim()).append("\n");
        sb.append("Escopo;").append(csvSafe(dre.filialNome()))
                .append(";Base Analise Vertical;").append(csvSafe(dre.baseAnaliseVertical())).append("\n\n");

        sb.append("Linha;Codigo;Descricao;Sinal;Valor Periodo (R$);Analise Vertical (%);Valor Comparacao (R$);Variacao (R$);Analise Horizontal (%);Status Variacao;Qtd Lancamentos\n");
        for (DreLinhaDTO linha : dre.linhas()) {
            sb.append(linha.numeroLinha()).append(';')
                    .append(csvSafe(linha.codigoLinha())).append(';')
                    .append(csvSafe(linha.titulo())).append(';')
                    .append(csvSafe(linha.sinalDemonstracao())).append(';')
                    .append(formatCsvDecimal(linha.valor())).append(';')
                    .append(formatCsvDecimal(linha.analiseVerticalPercentual())).append(';')
                    .append(formatCsvDecimal(linha.valorComparacao())).append(';')
                    .append(formatCsvDecimal(linha.variacaoAbsoluta())).append(';')
                    .append(formatCsvDecimal(linha.analiseHorizontalPercentual())).append(';')
                    .append(csvSafe(linha.statusVariacao())).append(';')
                    .append(linha.quantidadeLancamentos()).append('\n');

            appendContasCsv(sb, linha.numeroLinha(), linha.contas(), 1);
        }

        sb.append("\nResumo Gerencial;Valor\n");
        sb.append("Margem Bruta (%);").append(formatCsvDecimal(dre.indicadores().margemBrutaPercentual())).append('\n');
        sb.append("Margem Operacional (%);").append(formatCsvDecimal(dre.indicadores().margemOperacionalPercentual())).append('\n');
        sb.append("Margem Liquida (%);").append(formatCsvDecimal(dre.indicadores().margemLiquidaPercentual())).append('\n');
        sb.append("Margem de Contribuicao (R$);").append(formatCsvDecimal(dre.indicadores().margemContribuicaoValor())).append('\n');
        sb.append("Ponto de Equilibrio Contabil (R$);").append(formatCsvDecimal(dre.indicadores().pontoEquilibrioContabilReceita())).append('\n');
        sb.append("Saldo Realizado no Caixa (R$);").append(formatCsvDecimal(dre.indicadores().saldoRealizadoCaixa())).append('\n');
        sb.append("Aviso Contabil;Demonstracao gerencial por regime de competencia. Nao substitui escrituracao contabil societaria/fiscal oficial.\n");
        return sb.toString();
    }

    public DreGerencialResponseDTO auditJson(
            DreGerencialResponseDTO dre,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        registrarAuditoriaExportacao(dre, "JSON", empresaId, currentFilialId, request);
        return dre;
    }

    private void appendContasCsv(StringBuilder sb, int numeroLinha, List<DreContaDetalheDTO> contas, int depth) {
        if (contas == null || contas.isEmpty()) {
            return;
        }
        String prefix = "  ".repeat(depth);
        for (DreContaDetalheDTO c : contas) {
            sb.append(numeroLinha).append('.')
                    .append(csvSafe(c.codigo())).append(';')
                    .append(csvSafe(c.codigo())).append(';')
                    .append(csvSafe(prefix + c.codigo() + " - " + c.nome())).append(';')
                    .append(c.sintetica() ? "SINTETICA" : "ANALITICA").append(';')
                    .append(formatCsvDecimal(c.valor())).append(';')
                    .append(formatCsvDecimal(c.analiseVerticalPercentual())).append(';')
                    .append(formatCsvDecimal(c.valorComparacao())).append(';')
                    .append(formatCsvDecimal(c.variacaoAbsoluta())).append(';')
                    .append(formatCsvDecimal(c.analiseHorizontalPercentual())).append(';')
                    .append(c.classificacaoCusto() == null ? "" : c.classificacaoCusto().name()).append(';')
                    .append(c.quantidadeLancamentos()).append('\n');
            appendContasCsv(sb, numeroLinha, c.filhas(), depth + 1);
        }
    }

    private void registrarAuditoriaExportacao(
            DreGerencialResponseDTO dre,
            String formato,
            Long empresaId,
            Long currentFilialId,
            HttpServletRequest request) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("formato", formato);
        metadata.put("periodo", dre.rotuloPeriodo());
        metadata.put("dataInicio", dre.dataInicio() == null ? null : dre.dataInicio().toString());
        metadata.put("dataFim", dre.dataFim() == null ? null : dre.dataFim().toString());
        metadata.put("consolidadoEmpresa", dre.consolidadoEmpresa());
        metadata.put("filialId", dre.filialId());
        metadata.put("centroCustoId", dre.centroCustoId());
        metadata.put("receitaLiquida", dre.indicadores() == null ? null : dre.indicadores().receitaLiquida());
        metadata.put("resultadoLiquido", dre.indicadores() == null ? null : dre.indicadores().resultadoLiquidoGerencial());

        String actor = request == null ? "sistema" : privacyGuardService.currentUserLogin(request);
        financialAuditTrailService.record(
                "DRE_EXPORTADA",
                "DreGerencial",
                null,
                actor,
                null,
                formato + " " + dre.rotuloPeriodo(),
                metadata,
                empresaId,
                currentFilialId);
        auditTrailService.registrarPrivacidade(
                "DRE_EXPORTADA",
                "DreGerencial",
                null,
                "DRE Gerencial",
                null,
                "formato=" + formato + ";periodo=" + dre.rotuloPeriodo(),
                request,
                "Exportacao de demonstracao DRE Gerencial.");
    }

    private String csvSafe(String val) {
        if (val == null) {
            return "";
        }
        String cleaned = val.replace(';', ',').replace('\r', ' ').replace('\n', ' ').trim();
        return CsvSanitizer.sanitizeCell(cleaned);
    }

    private String formatCsvDecimal(BigDecimal val) {
        return val == null ? "" : DreEstruturaModelo.scale2(val).toPlainString().replace('.', ',');
    }
}
