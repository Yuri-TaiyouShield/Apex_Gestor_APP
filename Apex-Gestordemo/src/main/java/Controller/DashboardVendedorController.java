package Controller;

import DTO.DashboardVendedorDTO;
import Service.*;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Dashboard Vendedor", description = "Indicadores operacionais do vendedor autenticado")
@RequestMapping({"/api/dashboard/vendedor", "/api/v1/dashboard/vendedor"})
public class DashboardVendedorController {
    private final DashboardVendedorService dashboardVendedorService;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;
    private final TenantScopeService tenantScopeService;

    @Autowired
    public DashboardVendedorController(
            DashboardVendedorService dashboardVendedorService,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService,
            TenantScopeService tenantScopeService) {
        this.dashboardVendedorService = dashboardVendedorService;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
        this.tenantScopeService = tenantScopeService;
    }

    @GetMapping
    @Operation(summary = "Consultar dashboard do vendedor")
    public DashboardVendedorDTO dashboard(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "Dashboard", "consultar dashboard vendedor");
        Long usuarioId = privacyGuardService.currentUserId(request);
        if (usuarioId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Usuario autenticado nao identificado.");
        }
        return dashboardVendedorService.calcular(usuarioId, tenantScopeService.empresaId(request),
                tenantScopeService.filialId(request), authorizationService.can(request, ApexPermission.SALE_CANCEL));
    }
}
