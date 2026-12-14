package com.apexgestor.comercial.entrega;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.comercial.entrega.EntregaDtos.CancelarEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.ConfirmarEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.CriarEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.DespacharEntregaRequest;
import com.apexgestor.comercial.entrega.EntregaDtos.EntregaPedidoResponse;
import com.apexgestor.comercial.entrega.EntregaDtos.RegistrarOcorrenciaRequest;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/comercial/entregas", "/api/comercial/entregas"})
@Tag(name = "Comercial Entregas", description = "Roteirizacao, despacho, ocorrencias, comprovante de entrega e hooks de estoque/vendas")
public class EntregaPedidoController {

    private static final Set<String> ALLOWED_SORTS = Set.of("criadoEm", "prazo", "status", "codigoRastreio", "rotaCodigo");

    private final EntregaPedidoService entregaService;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public EntregaPedidoController(
            EntregaPedidoService entregaService,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.entregaService = entregaService;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','SUPERVISOR','ESTOQUISTA','DESPACHANTE','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Criar pedido de entrega com itens fracionados")
    public ResponseEntity<EntregaPedidoResponse> criar(
            @Valid @RequestBody CriarEntregaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "criar entrega");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_VIEW, "ComercialEntregas", "criar entrega");
        var scope = tenantSupport.requireScope(request);
        CriarEntregaRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new CriarEntregaRequest(
                        body.vendaId(),
                        body.orcamentoId(),
                        body.clienteId(),
                        body.destinatarioNome(),
                        body.destinatarioTelefone(),
                        body.endereco(),
                        body.cidade(),
                        body.uf(),
                        body.cep(),
                        body.prazo(),
                        body.responsavel(),
                        body.rotaCodigo(),
                        body.itens(),
                        headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(entregaService.criarEntrega(effective, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','ESTOQUISTA','DESPACHANTE','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar entregas paginadas do tenant com filtros de prazo, rota e responsavel")
    public PageResponse<EntregaPedidoResponse> listar(
            @RequestParam(required = false) EntregaStatus status,
            @RequestParam(required = false) String prazoInicio,
            @RequestParam(required = false) String prazoFim,
            @RequestParam(required = false) String rotaCodigo,
            @RequestParam(required = false) String responsavel,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "listar entregas");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_VIEW, "ComercialEntregas", "listar entregas");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORTS, Sort.by(Sort.Direction.ASC, "prazo"));
        return entregaService.listar(
                status,
                parseFilterDateTime(prazoInicio, false),
                parseFilterDateTime(prazoFim, true),
                rotaCodigo,
                responsavel,
                scope.empresaId(),
                scope.filialId(),
                pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','ESTOQUISTA','DESPACHANTE','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar pedido de entrega por ID")
    public EntregaPedidoResponse consultar(@PathVariable Long id, HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "consultar entrega");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_VIEW, "ComercialEntregas", "consultar entrega");
        var scope = tenantSupport.requireScope(request);
        return entregaService.consultar(id, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/rastreio/{codigoRastreio}")
    @PreAuthorize("hasAnyRole('VENDEDOR','CAIXA','ESTOQUISTA','DESPACHANTE','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar entrega por codigo de rastreio")
    public EntregaPedidoResponse consultarPorRastreio(
            @PathVariable String codigoRastreio, HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "rastrear entrega");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_VIEW, "ComercialEntregas", "rastrear entrega");
        var scope = tenantSupport.requireScope(request);
        return entregaService.consultarPorRastreio(codigoRastreio, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/{id}/despachar")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','DESPACHANTE','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Despachar entrega em rota")
    public EntregaPedidoResponse despachar(
            @PathVariable Long id,
            @Valid @RequestBody DespacharEntregaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "despachar entrega");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_CHANGE, "ComercialEntregas", "despachar entrega");
        var scope = tenantSupport.requireScope(request);
        return entregaService.despacharRota(
                id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request, idempotencyKey);
    }

    @PostMapping("/{id}/ocorrencias")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','DESPACHANTE','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Registrar ocorrencia de entrega")
    public EntregaPedidoResponse registrarOcorrencia(
            @PathVariable Long id,
            @Valid @RequestBody RegistrarOcorrenciaRequest body,
            HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "registrar ocorrencia entrega");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_CHANGE, "ComercialEntregas", "registrar ocorrencia entrega");
        var scope = tenantSupport.requireScope(request);
        return entregaService.registrarOcorrencia(
                id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request);
    }

    @PostMapping("/{id}/confirmar")
    @PreAuthorize("hasAnyRole('ESTOQUISTA','DESPACHANTE','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Confirmar entrega com comprovante e recebedor")
    public EntregaPedidoResponse confirmar(
            @PathVariable Long id,
            @Valid @RequestBody ConfirmarEntregaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "confirmar entrega");
        tenantSupport.requirePermission(request, ApexPermission.STOCK_CHANGE, "ComercialEntregas", "confirmar entrega");
        var scope = tenantSupport.requireScope(request);
        return entregaService.confirmarEntrega(
                id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request, idempotencyKey);
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Cancelar pedido de entrega")
    public EntregaPedidoResponse cancelar(
            @PathVariable Long id,
            @Valid @RequestBody CancelarEntregaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest request) {
        featureGuard.requireFeature(request, ApexFeature.LOGISTICS_DELIVERY, "ComercialEntregas", "cancelar entrega");
        tenantSupport.requirePermission(request, ApexPermission.SALE_CANCEL, "ComercialEntregas", "cancelar entrega");
        var scope = tenantSupport.requireScope(request);
        return entregaService.cancelarEntrega(
                id, body, scope.empresaId(), scope.filialId(), scope.userLogin(), request, idempotencyKey);
    }

    private LocalDateTime parseFilterDateTime(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            if (trimmed.length() == 10) {
                LocalDate date = LocalDate.parse(trimmed);
                return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
            }
            return LocalDateTime.parse(trimmed);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Formato de data/hora invalido para filtro de prazo: " + trimmed);
        }
    }
}
