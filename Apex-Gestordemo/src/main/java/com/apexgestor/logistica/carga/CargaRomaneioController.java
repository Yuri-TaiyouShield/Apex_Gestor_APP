package com.apexgestor.logistica.carga;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.carga.CargaRomaneioDtos.*;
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
@Tag(name = "Logistica Cargas, Romaneios e Expedicao", description = "Planejamento de cargas, capacidade, FIFO/LIFO, romaneio consolidado por cliente, checklist de saida, carregamento e autorizacao de despacho")
public class CargaRomaneioController {

    private static final Set<String> SORTS_CARGA = Set.of(
            "dataProgramada", "criadoEm", "numeroRomaneio", "status", "pesoTotalKg");

    private final CargaRomaneioService cargaService;
    private final ExpedicaoCarregamentoService expedicaoService;
    private final RomaneioPdfGenerator pdfGenerator;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public CargaRomaneioController(
            CargaRomaneioService cargaService,
            ExpedicaoCarregamentoService expedicaoService,
            RomaneioPdfGenerator pdfGenerator,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.cargaService = cargaService;
        this.expedicaoService = expedicaoService;
        this.pdfGenerator = pdfGenerator;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/cargas")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar cargas/romaneios paginados com filtros por status, veiculo, motorista, rota e periodo")
    public PageResponse<CargaResponse> listar(
            @RequestParam(required = false) CargaStatus status,
            @RequestParam(required = false) Long veiculoId,
            @RequestParam(required = false) Long motoristaId,
            @RequestParam(required = false) Long rotaId,
            @RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "listar cargas");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, SORTS_CARGA,
                Sort.by(Sort.Order.desc("dataProgramada"), Sort.Order.desc("criadoEm")));
        return cargaService.listar(
                status, veiculoId, motoristaId, rotaId, dataInicio, dataFim, q,
                scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/cargas/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Obter detalhes da carga/romaneio com capacidade, equipe, paradas FIFO/LIFO e registros de carregamento")
    public CargaResponse obter(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "consultar carga");
        return cargaService.obter(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/cargas")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Criar carga/romaneio validando capacidade do veiculo e conflito de alocacao")
    public ResponseEntity<CargaResponse> criar(
            @Valid @RequestBody CriarCargaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOAD_PLAN, "criar carga romaneio");
        CriarCargaRequest effective = (body.idempotencyKey() == null && headerIdemp != null)
                ? new CriarCargaRequest(
                        body.dataProgramada(), body.horarioPrevistoSaida(), body.veiculoId(), body.motoristaId(),
                        body.rotaId(), body.regiaoId(), body.ajudanteIds(), body.ordemEntregaIds(),
                        body.capacidadeVolumesMax(), body.autorizarSobrecarga(), body.sobrecargaJustificativa(),
                        body.observacoes(), headerIdemp)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cargaService.criarCarga(
                        effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req));
    }

    @PutMapping("/cargas/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Atualizar dados da carga, frota, equipe e validacao de capacidade")
    public CargaResponse atualizar(
            @PathVariable Long id,
            @Valid @RequestBody AtualizarCargaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.MANIFEST_MANAGE, "atualizar carga romaneio");
        return cargaService.atualizarCarga(id, body, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/cargas/{id}/ordens")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Adicionar ordens de entrega a carga validando capacidade e recalculando FIFO/LIFO")
    public CargaResponse adicionarOrdens(
            @PathVariable Long id,
            @Valid @RequestBody AdicionarOrdensCargaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOAD_PLAN, "adicionar ordens a carga");
        return cargaService.adicionarOrdens(id, body, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @DeleteMapping("/cargas/{id}/ordens/{ordemId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Remover ordem de entrega ainda nao carregada da carga")
    public CargaResponse removerOrdem(
            @PathVariable Long id,
            @PathVariable Long ordemId,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOAD_PLAN, "remover ordem da carga");
        return cargaService.removerOrdem(id, ordemId, scope.empresaId(), scope.filialId(), req);
    }

    @PutMapping("/cargas/{id}/paradas/reordenar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Reordenar sequencia de paradas FIFO recalculando automaticamente ordem de carregamento LIFO")
    public CargaResponse reordenarParadas(
            @PathVariable Long id,
            @Valid @RequestBody ReordenarParadasRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOAD_PLAN, "reordenar paradas da carga");
        return cargaService.reordenarParadas(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @PostMapping("/cargas/{id}/cancelar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Cancelar carga pre-transito")
    public CargaResponse cancelar(
            @PathVariable Long id,
            @Valid @RequestBody CancelarCargaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOGISTICS_CANCEL_AUTHORIZE, "cancelar carga");
        return cargaService.cancelarCarga(id, body, scope.empresaId(), scope.filialId(), req);
    }

    @GetMapping("/cargas/{id}/romaneio-clientes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Romaneio consolidado por cliente (multi-pedidos do mesmo cliente com rastreio por venda)")
    public RomaneioConsolidadoClientesResponse romaneioPorCliente(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "consultar romaneio consolidado por cliente");
        return cargaService.gerarRomaneioConsolidadoClientes(id, scope.empresaId(), scope.filialId());
    }

    @GetMapping(value = "/cargas/{id}/romaneio/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Gerar PDF do romaneio (FIFO ou consolidado por cliente) com QR Code ZXing e auditoria de reimpressao")
    public ResponseEntity<byte[]> romaneioPdf(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean agruparPorCliente,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "gerar pdf romaneio carga");
        CargaResponse carga = cargaService.registrarReimpressaoPdf(
                id, agruparPorCliente ? "ROMANEIO_CLIENTES" : "ROMANEIO", scope.empresaId(), scope.filialId(), req);
        RomaneioConsolidadoClientesResponse consolidado = agruparPorCliente
                ? cargaService.gerarRomaneioConsolidadoClientes(id, scope.empresaId(), scope.filialId())
                : null;
        byte[] pdf = pdfGenerator.gerarRomaneioPdf(carga, agruparPorCliente, consolidado);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"romaneio-" + carga.numeroRomaneio() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping(value = "/cargas/{id}/carregamento/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Gerar PDF do plano de carregamento em ordem LIFO com QR Code ZXing e auditoria de reimpressao")
    public ResponseEntity<byte[]> carregamentoPdf(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "gerar pdf plano carregamento LIFO");
        CargaResponse carga = cargaService.registrarReimpressaoPdf(
                id, "CARREGAMENTO_LIFO", scope.empresaId(), scope.filialId(), req);
        byte[] pdf = pdfGenerator.gerarPlanoCarregamentoLifoPdf(carga);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"carregamento-lifo-" + carga.numeroRomaneio() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    // --- Expedicao e Carregamento ---

    @GetMapping("/cargas/{id}/checklist-saida")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Avaliar os 9 itens obrigatorios do checklist de saida da carga")
    public ChecklistSaidaResponse checklistSaida(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "consultar checklist saida carga");
        return expedicaoService.avaliarChecklistSaida(id, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/cargas/{id}/carregamento/iniciar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Iniciar operacao de carregamento na expedicao")
    public CargaResponse iniciarCarregamento(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOADING_CONFIRM, "iniciar carregamento carga");
        return expedicaoService.iniciarCarregamento(id, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/cargas/{id}/carregamento/registrar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar carregamento por ordem, item ou volume com bipagem e idempotencia")
    public CargaResponse registrarCarregamento(
            @PathVariable Long id,
            @Valid @RequestBody RegistrarCarregamentoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOADING_CONFIRM, "registrar carregamento carga");
        RegistrarCarregamentoRequest effective = (body.idempotencyKey() == null && headerIdemp != null)
                ? new RegistrarCarregamentoRequest(
                        body.ordemEntregaId(), body.volumeId(), body.produtoId(), body.codigoBarrasLido(),
                        body.quantidadeCarregada(), body.carregarOrdemCompleta(), body.divergencia(),
                        body.observacao(), headerIdemp)
                : body;
        return expedicaoService.registrarCarregamento(
                id, effective, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/cargas/{id}/carregamento/finalizar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Finalizar carregamento marcando carga e ordens como CARREGADA")
    public CargaResponse finalizarCarregamento(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) FinalizarCarregamentoRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOADING_CONFIRM, "finalizar carregamento carga");
        return expedicaoService.finalizarCarregamento(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/cargas/{id}/autorizar-saida")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Autorizar saida da carga (DISPATCH_AUTHORIZE) validando checklist 100% e com idempotencia forte")
    public CargaResponse autorizarSaida(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) AutorizarSaidaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DISPATCH_AUTHORIZE, "autorizar saida carga");
        AutorizarSaidaRequest effective;
        if (body == null) {
            effective = new AutorizarSaidaRequest(null, headerIdemp);
        } else if (body.idempotencyKey() == null && headerIdemp != null) {
            effective = new AutorizarSaidaRequest(body.observacao(), headerIdemp);
        } else {
            effective = body;
        }
        return expedicaoService.autorizarSaida(
                id, effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    private ComercialTenantSupport.TenantScope require(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }
}
