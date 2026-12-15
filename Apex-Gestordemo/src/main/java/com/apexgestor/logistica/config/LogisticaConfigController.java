package com.apexgestor.logistica.config;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarModalidadeRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ClassificarModalidadeResponse;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ParametroFilialRequest;
import com.apexgestor.logistica.config.LogisticaConfigDtos.ParametroFilialResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/logistica", "/api/v1/logistica"})
@Tag(name = "Logistica Configuracao", description = "Parametros logisticos da filial e motor de classificacao de 3 modalidades")
public class LogisticaConfigController {

    private final LogisticaConfigService configService;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuardService;

    public LogisticaConfigController(
            LogisticaConfigService configService,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuardService) {
        this.configService = configService;
        this.tenantSupport = tenantSupport;
        this.featureGuardService = featureGuardService;
    }

    @GetMapping("/parametros")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar ou inicializar parametros logisticos da filial")
    public ParametroFilialResponse obterParametros(HttpServletRequest request) {
        featureGuardService.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "consultar parametros logisticos");
        tenantSupport.requirePermission(request, ApexPermission.DELIVERY_VIEW, "Logistica", "consultar parametros");
        var scope = tenantSupport.requireScope(request);
        return configService.obterOuInicializar(scope.empresaId(), scope.filialId(), scope.userLogin());
    }

    @PutMapping("/parametros")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Atualizar parametros logisticos da filial")
    public ParametroFilialResponse atualizarParametros(
            @Valid @RequestBody ParametroFilialRequest body,
            HttpServletRequest request) {
        featureGuardService.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "atualizar parametros logisticos");
        tenantSupport.requirePermission(request, ApexPermission.LOGISTICS_CONFIG_MANAGE, "Logistica", "atualizar parametros");
        var scope = tenantSupport.requireScope(request);
        return configService.atualizar(body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/classificar-modalidade")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Classificar itens nas 3 modalidades de entrega/retirada com peso, cubagem e saldo vendavel")
    public ClassificarModalidadeResponse classificarModalidade(
            @Valid @RequestBody ClassificarModalidadeRequest body,
            HttpServletRequest request) {
        featureGuardService.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "classificar modalidade");
        tenantSupport.requirePermission(request, ApexPermission.DELIVERY_VIEW, "Logistica", "classificar modalidade");
        var scope = tenantSupport.requireScope(request);
        return configService.classificarModalidade(body, scope.empresaId(), scope.filialId());
    }
}
