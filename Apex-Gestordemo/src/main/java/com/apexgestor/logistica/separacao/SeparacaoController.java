package com.apexgestor.logistica.separacao;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.separacao.LogisticaSeparacaoDtos.*;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
@Tag(name = "Logistica Separacao e Conferencia", description = "Filas de picking, lote individual/onda/localizacao, bipagem, conferencia cega, SoD, PDF+QR e retirada no balcao")
public class SeparacaoController {

    private static final Set<String> SORTS_LOTE = Set.of(
            "criadoEm", "prioridade", "slaLimiteEm", "status", "codigoLote", "modalidadeCanal");

    private final SeparacaoService separacaoService;
    private final ConferenciaService conferenciaService;
    private final ListaSeparacaoPdfGenerator pdfGenerator;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public SeparacaoController(
            SeparacaoService separacaoService,
            ConferenciaService conferenciaService,
            ListaSeparacaoPdfGenerator pdfGenerator,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.separacaoService = separacaoService;
        this.conferenciaService = conferenciaService;
        this.pdfGenerator = pdfGenerator;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/separacoes/filas")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Resumo das 8 filas oficiais de separacao por canal")
    public List<SeparacaoFilaResumoResponse> filas(HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_VIEW, "consultar filas separacao");
        return separacaoService.listarFilas(scope.empresaId(), scope.filialId());
    }

    @GetMapping("/separacoes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar lotes de separacao paginados com filtros por canal, fila, pedido, cliente, produto, localizacao e datas")
    public PageResponse<SeparacaoLoteResponse> listar(
            @RequestParam(required = false) SeparacaoStatus status,
            @RequestParam(required = false) String modalidadeCanal,
            @RequestParam(required = false) TipoLoteSeparacao tipoLote,
            @RequestParam(required = false) Long separadorId,
            @RequestParam(required = false) Integer prioridade,
            @RequestParam(required = false) Long vendaId,
            @RequestParam(required = false) String numeroPedido,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) String clienteNome,
            @RequestParam(required = false) Long produtoId,
            @RequestParam(required = false) String codigoBarras,
            @RequestParam(required = false) LocalDate dataVendaInicio,
            @RequestParam(required = false) LocalDate dataVendaFim,
            @RequestParam(required = false) LocalDate dataEntregaInicio,
            @RequestParam(required = false) LocalDate dataEntregaFim,
            @RequestParam(required = false) String localizacao,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_VIEW, "listar separacoes");
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, SORTS_LOTE,
                Sort.by(Sort.Order.asc("prioridade"), Sort.Order.desc("criadoEm")));
        return separacaoService.listar(
                status, modalidadeCanal, tipoLote, separadorId, prioridade,
                vendaId, numeroPedido, clienteId, clienteNome, produtoId, codigoBarras,
                dataVendaInicio, dataVendaFim, dataEntregaInicio, dataEntregaFim, localizacao, q,
                scope.empresaId(), scope.filialId(), scope.userId(), req, pageable);
    }

    @GetMapping("/separacoes/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Obter detalhes do lote de separacao com rateio e conferencia")
    public SeparacaoLoteResponse obter(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_VIEW, "consultar separacao");
        return separacaoService.obter(id, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/separacoes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Criar lote de separacao (INDIVIDUAL, AGRUPADA/onda ou POR_LOCALIZACAO)")
    public ResponseEntity<SeparacaoLoteResponse> criar(
            @Valid @RequestBody CriarSeparacaoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_EXECUTE, "criar lote separacao");
        CriarSeparacaoRequest effective = (body.idempotencyKey() == null && headerIdemp != null)
                ? new CriarSeparacaoRequest(body.agendamentoIds(), body.tipoLote(), body.separadorUsuarioId(),
                        body.prioridade(), body.aguardarLiberacao(), body.observacoes(), headerIdemp)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(separacaoService.criarLote(
                        effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req));
    }

    @PostMapping("/separacoes/{id}/liberar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Liberar lote AGUARDANDO_LIBERACAO para AGUARDANDO_SEPARACAO")
    public SeparacaoLoteResponse liberar(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_EXECUTE, "liberar lote separacao");
        return separacaoService.liberarLote(id, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/separacoes/{id}/iniciar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Iniciar execucao de picking do lote")
    public SeparacaoLoteResponse iniciar(
            @PathVariable Long id,
            @RequestParam(required = false) Long separadorUsuarioId,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_EXECUTE, "iniciar separacao");
        return separacaoService.iniciarSeparacao(
                id, separadorUsuarioId, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/separacoes/{id}/itens/{itemId}/separar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar separacao total ou parcial de um item (com lote/validade/serie/divergencia)")
    public SeparacaoLoteResponse separarItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @Valid @RequestBody SepararItemRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_EXECUTE, "separar item");
        return separacaoService.separarItem(
                id, itemId, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/separacoes/{id}/bipar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Bipar codigo de barras (SKU ou embalagem alternativa) no lote de separacao")
    public SeparacaoLoteResponse bipar(
            @PathVariable Long id,
            @Valid @RequestBody BiparSeparacaoRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_EXECUTE, "bipar item separacao");
        return separacaoService.biparProduto(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/separacoes/{id}/finalizar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Finalizar separacao enviando para AGUARDANDO_CONFERENCIA ou SEPARACAO_PARCIAL")
    public SeparacaoLoteResponse finalizar(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) FinalizarSeparacaoRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_EXECUTE, "finalizar separacao");
        return separacaoService.finalizarSeparacao(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/separacoes/{id}/cancelar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Cancelar separacao pos-picking pre-despacho liberando alocacao/custodia")
    public SeparacaoLoteResponse cancelar(
            @PathVariable Long id,
            @Valid @RequestBody CancelarSeparacaoRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOGISTICS_CANCEL_AUTHORIZE, "cancelar separacao");
        return separacaoService.cancelarSeparacao(
                id, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/separacoes/{id}/entregar-balcao")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Confirmar entrega no balcao da expedicao (RETIRADA_EXPEDICAO) validando codigo de retirada")
    public SeparacaoLoteResponse entregarBalcao(
            @PathVariable Long id,
            @Valid @RequestBody EntregarBalcaoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.LOADING_CONFIRM, "entregar retirada balcao expedicao");
        EntregarBalcaoRequest effective = (body.idempotencyKey() == null && headerIdemp != null)
                ? new EntregarBalcaoRequest(body.codigoRetirada(), body.recebedorNome(),
                        body.recebedorDocumento(), body.observacoes(), headerIdemp)
                : body;
        return separacaoService.entregarBalcaoExpedicao(
                id, effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @GetMapping(value = "/separacoes/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Gerar PDF da lista de separacao com QR Code ISO-18004 e rateio")
    public ResponseEntity<byte[]> gerarPdf(@PathVariable Long id, HttpServletRequest req) {
        var scope = require(req, ApexPermission.PICKING_VIEW, "gerar pdf separacao");
        SeparacaoLoteResponse lote = separacaoService.obter(
                id, scope.empresaId(), scope.filialId(), scope.userId(), req);
        byte[] pdf = pdfGenerator.gerarPdf(lote);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"separacao-" + lote.codigoLote() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    // --- Conferencia ---
    @PostMapping("/separacoes/{loteId}/conferencia/iniciar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Iniciar conferencia de lote separado (com conferencia cega e SoD configuraveis)")
    public ResponseEntity<ConferenciaResponse> iniciarConferencia(
            @PathVariable Long loteId,
            @Valid @RequestBody(required = false) IniciarConferenciaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.CONFERENCE_EXECUTE, "iniciar conferencia");
        IniciarConferenciaRequest effective = (body != null && body.idempotencyKey() == null && headerIdemp != null)
                ? new IniciarConferenciaRequest(body.volumesEsperados(), body.observacoes(), headerIdemp)
                : (body == null && headerIdemp != null
                        ? new IniciarConferenciaRequest(null, null, headerIdemp) : body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(conferenciaService.iniciarConferencia(
                        loteId, effective, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req));
    }

    @GetMapping("/separacoes/{loteId}/conferencia")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Obter conferencia ativa do lote (oculta quantidades esperadas se conferencia cega)")
    public ConferenciaResponse obterConferenciaDoLote(@PathVariable Long loteId, HttpServletRequest req) {
        var scope = require(req, ApexPermission.CONFERENCE_EXECUTE, "consultar conferencia lote");
        return conferenciaService.obterConferenciaPorLote(
                loteId, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @GetMapping("/conferencias/{conferenciaId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar conferencia por ID (respeitando conferencia cega)")
    public ConferenciaResponse obterConferencia(@PathVariable Long conferenciaId, HttpServletRequest req) {
        var scope = require(req, ApexPermission.CONFERENCE_EXECUTE, "consultar conferencia");
        return conferenciaService.obterConferencia(
                conferenciaId, scope.empresaId(), scope.filialId(), scope.userId(), req);
    }

    @PostMapping("/conferencias/{conferenciaId}/registrar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar quantidades/leituras e volumes conferidos, gerando divergencias automaticas se houver")
    public ConferenciaResponse registrarConferencia(
            @PathVariable Long conferenciaId,
            @Valid @RequestBody RegistrarConferenciaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.CONFERENCE_EXECUTE, "registrar conferencia");
        return conferenciaService.registrarConferencia(
                conferenciaId, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    @PostMapping("/divergencias/{divergenciaId}/aprovar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Aprovar e resolver divergencia de separacao/conferencia com justificativa auditada")
    public DivergenciaSeparacaoResponse aprovarDivergencia(
            @PathVariable Long divergenciaId,
            @Valid @RequestBody AprovarDivergenciaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.CONFERENCE_APPROVE_DIVERGENCE, "aprovar divergencia separacao");
        return conferenciaService.aprovarDivergencia(
                divergenciaId, body, scope.empresaId(), scope.filialId(), scope.userId(), scope.userLogin(), req);
    }

    private ComercialTenantSupport.TenantScope require(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }
}
