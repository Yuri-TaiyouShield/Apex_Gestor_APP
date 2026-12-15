package com.apexgestor.logistica.relatorio;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.relatorio.LogisticaRelatorioDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping({"/api/logistica", "/api/v1/logistica"})
@Tag(name = "Logistica Dashboard, Indicadores e Relatorios", description = "Dashboard operacional com 15 contadores, indicadores OTIF/Fill Rate/Lead Time e 20 relatorios exportaveis em CSV/PDF")
public class LogisticaRelatorioController {

    private final LogisticaKpiService kpiService;
    private final LogisticaRelatorioService relatorioService;
    private final LogisticaRelatorioExportService exportService;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public LogisticaRelatorioController(
            LogisticaKpiService kpiService,
            LogisticaRelatorioService relatorioService,
            LogisticaRelatorioExportService exportService,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.kpiService = kpiService;
        this.relatorioService = relatorioService;
        this.exportService = exportService;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Dashboard operacional logistico com 15 contadores, series, percentuais e tempos medios")
    public DashboardLogisticaResponse dashboard(
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "visualizar dashboard logistico");
        return kpiService.gerarDashboard(dataInicio, dataFim, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/indicadores")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Indicadores gerenciais logisticos: OTIF, Fill Rate, Lead Time P50/P90, Ocupacao e Produtividade")
    public IndicadoresLogisticaResponse indicadores(
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOGISTICS_REPORTS_VIEW, "visualizar indicadores logisticos");
        return kpiService.calcularIndicadores(dataInicio, dataFim, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/relatorios")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Catalogo dos 20 relatorios logisticos obrigatorios")
    public List<CatalogoRelatorioItemDto> listarCatalogo(HttpServletRequest req) {
        require(req, ApexPermission.LOGISTICS_REPORTS_VIEW, "listar catalogo de relatorios logisticos");
        return relatorioService.listarCatalogo();
    }

    @GetMapping("/relatorios/{tipo}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Executar um dos 20 relatorios logisticos com filtros")
    public RelatorioLogisticoResponse executarRelatorio(
            @PathVariable TipoRelatorioLogistico tipo,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long motoristaId,
            @RequestParam(required = false) Long veiculoId,
            @RequestParam(required = false) Long regiaoId,
            @RequestParam(required = false) String status,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOGISTICS_REPORTS_VIEW, "consultar relatorio logistico " + tipo);
        FiltroRelatorioLogistico filtro = new FiltroRelatorioLogistico(
                dataInicio, dataFim, clienteId, motoristaId, veiculoId, regiaoId, status);
        return relatorioService.gerarRelatorio(tipo, filtro, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/relatorios/{tipo}/export")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Exportar relatorio logistico em CSV (sanitizado) ou PDF")
    public ResponseEntity<byte[]> exportarRelatorio(
            @PathVariable TipoRelatorioLogistico tipo,
            @RequestParam(defaultValue = "CSV") String formato,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long motoristaId,
            @RequestParam(required = false) Long veiculoId,
            @RequestParam(required = false) Long regiaoId,
            @RequestParam(required = false) String status,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOGISTICS_REPORTS_VIEW, "exportar relatorio logistico " + tipo);
        FiltroRelatorioLogistico filtro = new FiltroRelatorioLogistico(
                dataInicio, dataFim, clienteId, motoristaId, veiculoId, regiaoId, status);
        RelatorioLogisticoResponse rel = relatorioService.gerarRelatorio(
                tipo, filtro, scope.empresaId(), scope.filialId());

        String fmt = formato == null ? "CSV" : formato.trim().toUpperCase(Locale.ROOT);
        String filenameBase = "logistica-" + tipo.name().toLowerCase(Locale.ROOT);
        if ("CSV".equals(fmt)) {
            byte[] csv = exportService.exportarCsv(rel);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filenameBase + ".csv\"")
                    .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                    .body(csv);
        }
        if ("PDF".equals(fmt)) {
            byte[] pdf = exportService.exportarPdf(rel, scope.empresaId(), scope.filialId());
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filenameBase + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Formato de exportacao invalido. Utilize CSV ou PDF.");
    }

    private ComercialTenantSupport.TenantScope require(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }
}
