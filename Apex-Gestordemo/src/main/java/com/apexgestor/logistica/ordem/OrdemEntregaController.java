package com.apexgestor.logistica.ordem;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.ordem.OrdemEntregaDtos.*;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/logistica", "/api/v1/logistica"})
@Tag(name = "Logistica Ordem de Entrega", description = "Emissao de ordem de entrega, volumes, documentos vinculados, reagendamento pos-ordem, QR opaco e PDF operacional")
public class OrdemEntregaController {

    private static final Set<String> SORTS_ORDEM = Set.of(
            "emitidaEm", "dataProgramada", "numeroOrdem", "status", "criadoEm", "clienteNome");

    private final OrdemEntregaService ordemService;
    private final OrdemEntregaPdfGenerator pdfGenerator;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public OrdemEntregaController(
            OrdemEntregaService ordemService,
            OrdemEntregaPdfGenerator pdfGenerator,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.ordemService = ordemService;
        this.pdfGenerator = pdfGenerator;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/ordens-entrega")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar ordens de entrega paginadas com filtros por status, cliente, venda, agendamento e periodo")
    public PageResponse<OrdemEntregaResponse> listar(
            @RequestParam(required = false) OrdemEntregaStatus status,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long vendaId,
            @RequestParam(required = false) Long agendamentoId,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "listar ordens de entrega");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, SORTS_ORDEM,
                Sort.by(Sort.Order.desc("emitidaEm")));
        return ordemService.listar(
                status, clienteId, vendaId, agendamentoId, dataInicio, dataFim, q,
                scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/ordens-entrega/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Obter ordem de entrega detalhada com itens, volumes e documentos")
    public OrdemEntregaResponse obter(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "consultar ordem de entrega");
        return ordemService.obter(id, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/ordens-entrega/qr/{token}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar ordem de entrega por QR token opaco autenticado respeitando tenant e RBAC")
    public OrdemEntregaResponse obterPorQr(@PathVariable String token, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "consultar ordem de entrega por QR");
        return ordemService.obterPorQrToken(token, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/ordens-entrega")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Gerar ordem de entrega a partir de agendamentos, separacao ou vendas (suporta agrupamento multi-pedido)")
    public ResponseEntity<OrdemEntregaResponse> gerar(
            @Valid @RequestBody CriarOrdemEntregaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_ORDER_ISSUE, "emitir ordem de entrega");
        CriarOrdemEntregaRequest effective = (body.idempotencyKey() == null && headerIdemp != null)
                ? new CriarOrdemEntregaRequest(
                        body.vendaId(), body.vendaIds(), body.agendamentoId(), body.agendamentoIds(),
                        body.separacaoLoteId(), body.enderecoEntregaId(), body.regiaoId(), body.rotaId(),
                        body.janelaId(), body.dataProgramada(), body.destinatarioNome(), body.destinatarioTelefone(),
                        body.enderecoEntregaResumo(), body.enderecoReferencia(), body.enderecoInstrucoesAcesso(),
                        body.transporteResumo(), body.quantidadeVolumes(), body.observacaoMotorista(),
                        body.instrucoesManuseio(), body.observacoesInternas(), body.itens(), body.volumes(), headerIdemp)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ordemService.gerarOrdem(
                        effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req));
    }

    @PostMapping("/ordens-entrega/{id}/volumes/gerar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Gerar automaticamente N volumes etiquetados para a ordem de entrega")
    public OrdemEntregaResponse gerarVolumes(
            @PathVariable Long id,
            @Valid @RequestBody GerarVolumesRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_ORDER_ISSUE, "gerar volumes ordem entrega");
        return ordemService.gerarVolumes(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @PostMapping("/ordens-entrega/{id}/volumes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Adicionar volume individual com etiqueta a ordem de entrega")
    public OrdemEntregaResponse adicionarVolume(
            @PathVariable Long id,
            @Valid @RequestBody CriarVolumeRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_ORDER_ISSUE, "adicionar volume ordem entrega");
        return ordemService.adicionarVolume(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @DeleteMapping("/ordens-entrega/{id}/volumes/{volumeId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Remover volume nao carregado da ordem de entrega")
    public OrdemEntregaResponse removerVolume(
            @PathVariable Long id,
            @PathVariable Long volumeId,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_ORDER_ISSUE, "remover volume ordem entrega");
        return ordemService.removerVolume(id, volumeId, scope.empresaId(), scope.filialId(), req);
    }

    @PostMapping("/ordens-entrega/{id}/documentos")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Vincular documento fiscal ou operacional a ordem de entrega")
    public OrdemEntregaResponse vincularDocumento(
            @PathVariable Long id,
            @Valid @RequestBody VincularDocumentoRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_ORDER_ISSUE, "vincular documento ordem entrega");
        return ordemService.vincularDocumento(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @DeleteMapping("/ordens-entrega/{id}/documentos/{docId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Remover vinculo de documento da ordem de entrega")
    public OrdemEntregaResponse removerDocumento(
            @PathVariable Long id,
            @PathVariable Long docId,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_ORDER_ISSUE, "remover documento ordem entrega");
        return ordemService.removerDocumento(id, docId, scope.empresaId(), scope.filialId(), req);
    }

    @PutMapping("/ordens-entrega/{id}/reagendar-destino")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Alterar data, janela ou endereco apos emissao da ordem com calculo de impacto e auditoria")
    public OrdemEntregaResponse reagendarDestino(
            @PathVariable Long id,
            @Valid @RequestBody ReagendarDestinoOrdemRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_SCHEDULE_MANAGE, "reagendar destino ordem entrega");
        return ordemService.reagendarDestino(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/ordens-entrega/{id}/cancelar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Cancelar ordem de entrega pre-transporte")
    public OrdemEntregaResponse cancelar(
            @PathVariable Long id,
            @Valid @RequestBody CancelarOrdemEntregaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOGISTICS_CANCEL_AUTHORIZE, "cancelar ordem entrega");
        return ordemService.cancelar(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @GetMapping(value = "/ordens-entrega/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Gerar PDF operacional da ordem de entrega (OpenPDF + QR Code ZXing, sem valores financeiros)")
    public ResponseEntity<byte[]> gerarPdf(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "gerar pdf ordem entrega");
        OrdemEntregaResponse ordem = ordemService.registrarReimpressaoPdf(id, scope.empresaId(), scope.filialId(), req);
        byte[] pdf = pdfGenerator.gerarPdf(ordem);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"ordem-entrega-" + ordem.numeroOrdem() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    private ComercialTenantSupport.TenantScope require(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }
}
