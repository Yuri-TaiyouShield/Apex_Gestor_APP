package com.apexgestor.logistica.agendamento;

import Model.ModalidadeEntrega;
import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.agendamento.LogisticaAgendamentoDtos.*;
import com.apexgestor.logistica.custodia.AgendamentoStatus;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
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
@RequestMapping({"/api/logistica", "/api/v1/logistica"})
@Tag(name = "Logistica Agendamentos", description = "Disponibilidade de janelas, pedidos pendentes, agendamentos hibridos e calendario")
public class LogisticaAgendamentoController {

    private static final Set<String> SORTS_AGENDAMENTO = Set.of(
            "criadoEm", "dataAgendada", "status", "modalidade", "codigoAgendamento");
    private static final Set<String> SORTS_PENDENTES = Set.of("dataVenda", "numeroVenda", "idVenda");

    private final LogisticaAgendamentoService service;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public LogisticaAgendamentoController(
            LogisticaAgendamentoService service,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.service = service;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/disponibilidade")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar disponibilidade de janelas por data e regiao")
    public List<DisponibilidadeSlotResponse> disponibilidade(
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long regiaoId,
            @RequestParam(required = false) ModalidadeEntrega modalidade,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "consultar disponibilidade");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", "consultar disponibilidade");
        var scope = tenantSupport.requireScope(req);
        return service.consultarDisponibilidade(
                dataInicio, dataFim, regiaoId, modalidade, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/pedidos-pendentes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar vendas com saldo pendente de agendamento logistico")
    public PageResponse<PedidoPendenteAgendamentoResponse> pedidosPendentes(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long vendaId,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "listar pedidos pendentes");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", "listar pedidos pendentes");
        var scope = tenantSupport.requireScope(req);
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_PENDENTES, Sort.by(Sort.Direction.DESC, "dataVenda"));
        return service.listarPedidosPendentes(
                q, vendaId, clienteId, tenantSupport.sellerScopeUserIdIfRestricted(req),
                scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/agendamentos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar agendamentos logisticos paginados")
    public PageResponse<AgendamentoResponse> listar(
            @RequestParam(required = false) AgendamentoStatus status,
            @RequestParam(required = false) ModalidadeEntrega modalidade,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long vendaId,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long regiaoId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "listar agendamentos");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", "listar agendamentos");
        var scope = tenantSupport.requireScope(req);
        Pageable pageable = PaginationUtils.toPageable(page, size, sort, SORTS_AGENDAMENTO, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return service.listar(status, modalidade, dataInicio, dataFim, vendaId, clienteId, regiaoId, q,
                tenantSupport.sellerScopeUserIdIfRestricted(req), scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/agendamentos/calendario")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar visao de calendario de agendamentos e bloqueios")
    public List<CalendarioAgendamentoDiaResponse> calendario(
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Long regiaoId,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "consultar calendario");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", "consultar calendario");
        var scope = tenantSupport.requireScope(req);
        return service.calendario(
                dataInicio, dataFim, regiaoId, tenantSupport.sellerScopeUserIdIfRestricted(req),
                scope.empresaId(), scope.filialId());
    }

    @GetMapping("/agendamentos/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar agendamento logistico por ID")
    public AgendamentoResponse consultar(@PathVariable Long id, HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "consultar agendamento");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_VIEW, "Logistica", "consultar agendamento");
        var scope = tenantSupport.requireScope(req);
        return service.consultar(
                id, tenantSupport.sellerScopeUserIdIfRestricted(req), scope.empresaId(), scope.filialId());
    }

    @PostMapping("/agendamentos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Criar agendamento logistico (suporta split hibrido nas 3 modalidades) com idempotencia e lock de capacidade")
    public ResponseEntity<AgendamentoResponse> criar(
            @Valid @RequestBody CriarAgendamentoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "criar agendamento");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_SCHEDULE, "Logistica", "criar agendamento");
        var scope = tenantSupport.requireScope(req);
        CriarAgendamentoRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new CriarAgendamentoRequest(
                        body.vendaId(), body.modalidade(), body.dataAgendada(), body.janelaId(),
                        body.regiaoId(), body.rotaId(), body.enderecoEntregaId(),
                        body.destinatarioNome(), body.destinatarioTelefone(), body.enderecoResumo(),
                        body.itens(), headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.criarAgendamento(
                        effective, tenantSupport.sellerScopeUserIdIfRestricted(req),
                        scope.empresaId(), scope.filialId(), scope.userLogin(), req));
    }

    @PostMapping("/agendamentos/{id}/reagendar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Reagendar entrega liberando o slot anterior e alocando o novo slot")
    public AgendamentoResponse reagendar(
            @PathVariable Long id,
            @Valid @RequestBody ReagendarAgendamentoRequest body,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "reagendar entrega");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_SCHEDULE_MANAGE, "Logistica", "reagendar entrega");
        var scope = tenantSupport.requireScope(req);
        return service.reagendar(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @PostMapping("/agendamentos/{id}/cancelar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Cancelar agendamento logistico e liberar slot de capacidade")
    public AgendamentoResponse cancelar(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelarAgendamentoRequest body,
            HttpServletRequest req) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", "cancelar agendamento");
        tenantSupport.requirePermission(req, ApexPermission.DELIVERY_SCHEDULE_CANCEL, "Logistica", "cancelar agendamento");
        var scope = tenantSupport.requireScope(req);
        return service.cancelar(
                id, body, tenantSupport.sellerScopeUserIdIfRestricted(req),
                scope.empresaId(), scope.filialId(), scope.userLogin(), req);
    }
}
