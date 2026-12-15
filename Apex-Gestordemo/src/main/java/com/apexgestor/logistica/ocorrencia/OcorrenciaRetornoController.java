package com.apexgestor.logistica.ocorrencia;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.ocorrencia.OcorrenciaRetornoDtos.*;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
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
@Tag(name = "Logistica Ocorrencias e Retornos", description = "Registro e tratativa de ocorrencias logisticas, conferencia de retorno de manifesto e triagem fisica controlada")
public class OcorrenciaRetornoController {

    private static final Set<String> SORTS_OCORRENCIA = Set.of(
            "ocorridoEm", "criadoEm", "status", "tipoCodigo", "encaminhamento");

    private static final Set<String> SORTS_RETORNO = Set.of(
            "criadoEm", "conferidoEm", "status", "cargaId");

    private final OcorrenciaLogisticaService ocorrenciaService;
    private final RetornoMercadoriaService retornoService;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public OcorrenciaRetornoController(
            OcorrenciaLogisticaService ocorrenciaService,
            RetornoMercadoriaService retornoService,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.ocorrenciaService = ocorrenciaService;
        this.retornoService = retornoService;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    // --- Ocorrencias ---

    @GetMapping("/ocorrencias")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar ocorrencias logisticas paginadas com filtros")
    public PageResponse<OcorrenciaResponse> listarOcorrencias(
            @RequestParam(required = false) StatusOcorrenciaLogistica status,
            @RequestParam(required = false) String tipoCodigo,
            @RequestParam(required = false) EncaminhamentoOcorrencia encaminhamento,
            @RequestParam(required = false) Long ordemEntregaId,
            @RequestParam(required = false) Long cargaId,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "listar ocorrencias logisticas");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, SORTS_OCORRENCIA, Sort.by(Sort.Order.desc("ocorridoEm")));
        return ocorrenciaService.listar(
                status, tipoCodigo, encaminhamento, ordemEntregaId, cargaId,
                dataInicio, dataFim, q, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/ocorrencias/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Obter detalhe de uma ocorrencia logistica")
    public OcorrenciaResponse obterOcorrencia(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "visualizar ocorrencia logistica");
        return ocorrenciaService.obter(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/ocorrencias")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar ocorrencia logistica com encaminhamento operacional (idempotente)")
    public ResponseEntity<OcorrenciaResponse> criarOcorrencia(
            @Valid @RequestBody CriarOcorrenciaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempHeader,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.OCCURRENCE_MANAGE, "registrar ocorrencia logistica");
        CriarOcorrenciaRequest effective = new CriarOcorrenciaRequest(
                body.ordemEntregaId(),
                body.cargaId(),
                body.vendaId(),
                body.motivoId(),
                body.tipoCodigo(),
                body.descricao(),
                body.encaminhamento(),
                body.evidenciaId(),
                body.ocorridoEm(),
                body.novaDataReagendamento(),
                body.novaJanelaId(),
                body.itens(),
                idempHeader != null && !idempHeader.isBlank() ? idempHeader.trim() : body.idempotencyKey());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ocorrenciaService.criarOcorrencia(
                        effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req));
    }

    @PostMapping("/ocorrencias/{id}/tratar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Tratar ou resolver ocorrencia logistica e acionar encaminhamento")
    public OcorrenciaResponse tratarOcorrencia(
            @PathVariable Long id,
            @Valid @RequestBody TratarOcorrenciaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.OCCURRENCE_MANAGE, "tratar ocorrencia logistica");
        return ocorrenciaService.tratarOcorrencia(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    // --- Retornos de Mercadoria & Triagem Fisica ---

    @GetMapping("/retornos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar retornos de mercadoria paginados com filtros")
    public PageResponse<RetornoMercadoriaResponse> listarRetornos(
            @RequestParam(required = false) StatusRetornoMercadoria status,
            @RequestParam(required = false) Long cargaId,
            @RequestParam(required = false) Long ordemEntregaId,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "listar retornos de mercadoria");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, SORTS_RETORNO, Sort.by(Sort.Order.desc("criadoEm")));
        return retornoService.listar(
                status, cargaId, ordemEntregaId, dataInicio, dataFim, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/retornos/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Obter detalhe de um retorno de mercadoria")
    public RetornoMercadoriaResponse obterRetorno(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "visualizar retorno de mercadoria");
        return retornoService.obter(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/retornos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Abrir retorno de mercadoria para carga/ordem com itens nao entregues ou recusados")
    public ResponseEntity<RetornoMercadoriaResponse> abrirRetorno(
            @Valid @RequestBody AbrirRetornoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempHeader,
            HttpServletRequest req) {
        var scope = requireAny(req, "abrir retorno de mercadoria",
                ApexPermission.OCCURRENCE_MANAGE, ApexPermission.CONFERENCE_EXECUTE);
        AbrirRetornoRequest effective = new AbrirRetornoRequest(
                body.cargaId(),
                body.ordemEntregaId(),
                body.ocorrenciaId(),
                body.observacoes(),
                body.itens(),
                idempHeader != null && !idempHeader.isBlank() ? idempHeader.trim() : body.idempotencyKey());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(retornoService.abrirRetorno(
                        effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req));
    }

    @PostMapping("/retornos/{id}/conferir")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Conferir e realizar triagem fisica dos itens retornados (idempotente)")
    public RetornoMercadoriaResponse conferirRetorno(
            @PathVariable Long id,
            @Valid @RequestBody ConferirRetornoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempHeader,
            HttpServletRequest req) {
        var scope = requireAny(req, "conferir retorno de mercadoria",
                ApexPermission.OCCURRENCE_MANAGE, ApexPermission.CONFERENCE_EXECUTE);
        ConferirRetornoRequest effective = new ConferirRetornoRequest(
                body.itens(),
                body.novaDataReagendamento(),
                body.observacoes(),
                body.encerrarCargaSeConcluido(),
                idempHeader != null && !idempHeader.isBlank() ? idempHeader.trim() : body.idempotencyKey());
        return retornoService.conferirRetorno(
                id, effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/retornos/cargas/{cargaId}/encerrar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Encerrar carga em conferencia de retorno apos todos os retornos triados")
    public RetornoMercadoriaResponse encerrarCargaRetorno(@PathVariable Long cargaId, HttpServletRequest req) {
        var scope = requireAny(req, "encerrar carga apos conferencia de retorno",
                ApexPermission.OCCURRENCE_MANAGE, ApexPermission.DISPATCH_AUTHORIZE);
        return retornoService.encerrarCargaRetorno(cargaId, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    private ComercialTenantSupport.TenantScope require(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }

    private ComercialTenantSupport.TenantScope requireAny(
            HttpServletRequest req, String action, ApexPermission... permissions) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        for (ApexPermission p : permissions) {
            if (tenantSupport.can(req, p)) {
                return tenantSupport.requireScope(req);
            }
        }
        throw new AccessDeniedException("Permissao insuficiente para " + action + ".");
    }
}
