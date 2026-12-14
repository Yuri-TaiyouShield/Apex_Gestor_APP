package com.apexgestor.logistica.integracao;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.NotificacaoOutboxResponse;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/logistica", "/api/v1/logistica"})
@Tag(name = "Logistica Notificacoes Outbox", description = "Trilha de notificacoes logisticas (in-app, e-mail e WhatsApp) via Transactional Outbox")
public class LogisticaNotificacaoController {

    private static final Set<String> ALLOWED_SORTS = Set.of(
            "criadoEm", "enviadaEm", "status", "eventoTipo", "canal");

    private final LogisticsNotificationOutboxService outboxService;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public LogisticaNotificacaoController(
            LogisticsNotificationOutboxService outboxService,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.outboxService = outboxService;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/notificacoes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar trilha do outbox de notificacoes logisticas da filial")
    public PageResponse<NotificacaoOutboxResponse> listar(
            @RequestParam(required = false) NotificacaoLogisticaEventoTipo eventoTipo,
            @RequestParam(required = false) NotificacaoLogisticaCanal canal,
            @RequestParam(required = false) NotificacaoOutboxStatus status,
            @RequestParam(required = false) String referenciaTipo,
            @RequestParam(required = false) Long referenciaId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "consultar notificacoes logisticas");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", "consultar notificacoes logisticas");
        var scope = tenantSupport.requireScope(req);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORTS,
                Sort.by(Sort.Order.desc("criadoEm")));
        return outboxService.listar(
                eventoTipo, canal, status, referenciaTipo, referenciaId,
                scope.empresaId(), scope.filialId(), pageable);
    }
}
