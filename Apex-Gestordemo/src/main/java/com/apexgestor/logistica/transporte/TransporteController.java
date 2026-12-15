package com.apexgestor.logistica.transporte;

import Service.TenantFeatureGuardService;
import com.Apex.Apex_Gestordemo.security.ApexFeature;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.logistica.transporte.ComprovanteEntregaService.EvidenciaDownload;
import com.apexgestor.logistica.transporte.TransporteDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.CacheControl;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/logistica/transporte", "/api/v1/logistica/transporte"})
@Tag(name = "Logistica Transporte e POD", description = "Acompanhamento cronologico, visao do motorista, chegada no destino, evidencias binarias LGPD, comprovante de entrega (POD), qualidade e encerramento de carga")
public class TransporteController {

    private final AcompanhamentoEntregaService acompanhamentoService;
    private final ComprovanteEntregaService comprovanteService;
    private final ComercialTenantSupport tenantSupport;
    private final TenantFeatureGuardService featureGuard;

    public TransporteController(
            AcompanhamentoEntregaService acompanhamentoService,
            ComprovanteEntregaService comprovanteService,
            ComercialTenantSupport tenantSupport,
            TenantFeatureGuardService featureGuard) {
        this.acompanhamentoService = acompanhamentoService;
        this.comprovanteService = comprovanteService;
        this.tenantSupport = tenantSupport;
        this.featureGuard = featureGuard;
    }

    @GetMapping("/ordens/{ordemId}/timeline")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar linha do tempo cronologica completa da ordem de entrega (com mascara PII quando sem PERSONAL_DATA_VIEW)")
    public TimelineOrdemResponse timeline(@PathVariable Long ordemId, HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "consultar timeline de entrega");
        boolean podeVerPii = tenantSupport.can(req, ApexPermission.PERSONAL_DATA_VIEW);
        return acompanhamentoService.obterTimelineOrdem(ordemId, scope.empresaId(), scope.filialId(), podeVerPii);
    }

    @GetMapping("/motorista/minhas-cargas")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar cargas ativas do motorista logado (ou todas da filial para gestor com MANIFEST_MANAGE) ordenadas por parada FIFO")
    public List<MotoristaCargaResponse> minhasCargas(HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "listar cargas do motorista");
        boolean isGestor = tenantSupport.can(req, ApexPermission.MANIFEST_MANAGE);
        return acompanhamentoService.listarMinhasCargas(
                scope.empresaId(), scope.filialId(), scope.userId(), isGestor);
    }

    @PostMapping("/ordens/{ordemId}/chegada")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar chegada no destino da ordem (idempotente por Idempotency-Key/clientEventId)")
    public ChegadaResponse registrarChegada(
            @PathVariable Long ordemId,
            @Valid @RequestBody(required = false) RegistrarChegadaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.POD_REGISTER, "registrar chegada no destino");
        boolean isGestor = tenantSupport.can(req, ApexPermission.MANIFEST_MANAGE);
        RegistrarChegadaRequest effective;
        if (body == null) {
            effective = new RegistrarChegadaRequest(null, null, null, null, null, null, null, headerIdemp);
        } else if (body.idempotencyKey() == null && headerIdemp != null) {
            effective = new RegistrarChegadaRequest(
                    body.observacao(), body.origem(), body.latitude(), body.longitude(),
                    body.precisaoM(), body.capturedAtClient(), body.clientEventId(), headerIdemp);
        } else {
            effective = body;
        }
        return acompanhamentoService.registrarChegada(ordemId, effective, scope, isGestor, req);
    }

    @PostMapping(value = "/evidencias", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Enviar arquivo de evidencia (foto/assinatura PNG, JPEG ou WEBP ate 5MB) via multipart/form-data")
    public ResponseEntity<EvidenciaArquivoResponse> uploadEvidenciaMultipart(
            @RequestPart("arquivo") MultipartFile arquivo,
            @RequestParam("tipoEvidencia") TipoEvidenciaArquivo tipoEvidencia,
            @RequestParam(value = "referenciaTipo", required = false) String referenciaTipo,
            @RequestParam(value = "referenciaId", required = false) Long referenciaId,
            @RequestParam(value = "retencaoDias", required = false) Integer retencaoDias,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.POD_REGISTER, "enviar evidencia logistica");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comprovanteService.uploadEvidenciaMultipart(
                        tipoEvidencia, referenciaTipo, referenciaId, retencaoDias, arquivo, scope, req));
    }

    @PostMapping(value = "/evidencias", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Enviar arquivo de evidencia (foto/assinatura PNG, JPEG ou WEBP ate 5MB) via JSON base64")
    public ResponseEntity<EvidenciaArquivoResponse> uploadEvidenciaBase64(
            @Valid @RequestBody UploadEvidenciaBase64Request body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.POD_REGISTER, "enviar evidencia logistica base64");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comprovanteService.uploadEvidenciaBase64(body, scope, req));
    }

    @GetMapping("/evidencias/{evidenciaId}/conteudo")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Download seguro de evidencia binaria validando isolamento tenant/filial (anti-IDOR)")
    public ResponseEntity<byte[]> downloadEvidencia(
            @PathVariable Long evidenciaId,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.DELIVERY_VIEW, "baixar evidencia logistica");
        EvidenciaDownload dl = comprovanteService.carregarConteudoEvidencia(
                evidenciaId, scope.empresaId(), scope.filialId());
        MediaType mediaType = MediaType.parseMediaType(dl.metadata().getMimeType());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + dl.metadata().getNomeOriginal() + "\"")
                .contentType(mediaType)
                .contentLength(dl.bytes().length)
                .body(dl.bytes());
    }

    @PostMapping("/ordens/{ordemId}/pod")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar Comprovante de Entrega (POD) integral ou parcial com idempotencia forte e zero dupla baixa de estoque")
    public ResponseEntity<ComprovanteEntregaResponse> registrarPod(
            @PathVariable Long ordemId,
            @Valid @RequestBody RegistrarPodRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdemp,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.POD_REGISTER, "registrar comprovante de entrega POD");
        boolean isGestor = tenantSupport.can(req, ApexPermission.MANIFEST_MANAGE);
        boolean podeVerPii = tenantSupport.can(req, ApexPermission.PERSONAL_DATA_VIEW);
        RegistrarPodRequest effective = (body.idempotencyKey() == null && headerIdemp != null)
                ? new RegistrarPodRequest(
                        body.recebedorNome(), body.recebedorDocumento(), body.entregueEm(),
                        body.observacoes(), body.assinaturaEvidenciaId(), body.fotoEvidenciaId(),
                        body.latitude(), body.longitude(), body.precisaoM(),
                        body.capturedAtClient(), body.clientEventId(), body.origem(),
                        body.itens(), body.questionario(), headerIdemp)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comprovanteService.registrarPod(ordemId, effective, scope, isGestor, podeVerPii, req));
    }

    @PostMapping("/ordens/{ordemId}/qualidade")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar questionario de qualidade pos-entrega (nota 1..5 e 3 indicadores)")
    public ResponseEntity<QuestionarioQualidadeResponse> registrarQualidade(
            @PathVariable Long ordemId,
            @Valid @RequestBody RegistrarQuestionarioRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.POD_REGISTER, "registrar questionario de qualidade");
        boolean podeVerPii = tenantSupport.can(req, ApexPermission.PERSONAL_DATA_VIEW);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(comprovanteService.registrarQuestionario(ordemId, body, scope, podeVerPii, req));
    }

    @PostMapping("/cargas/{cargaId}/encerrar")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Encerrar carga quando 100% das paradas estiverem integralmente entregues (bloqueia se houver parcial/retorno pendente)")
    public EncerrarCargaResponse encerrarCarga(
            @PathVariable Long cargaId,
            @Valid @RequestBody(required = false) EncerrarCargaRequest body,
            HttpServletRequest req) {
        var scope = require(req, ApexPermission.MANIFEST_MANAGE, "encerrar carga logistica");
        return comprovanteService.encerrarCarga(cargaId, body, scope, req);
    }

    private ComercialTenantSupport.TenantScope require(
            HttpServletRequest req, ApexPermission permission, String action) {
        featureGuard.requireFeature(req, ApexFeature.LOGISTICS_DELIVERY, "Logistica", action);
        tenantSupport.requirePermission(req, permission, "Logistica", action);
        return tenantSupport.requireScope(req);
    }
}
