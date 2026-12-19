package com.apexgestor.pagamentos.pix;

import Service.JwtTokenService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import com.apexgestor.pagamentos.config.PagamentosTenantSupport;
import com.apexgestor.pagamentos.pix.PixDtos.CriarPixCobrancaRequest;
import com.apexgestor.pagamentos.pix.PixDtos.PixCobrancaResponse;
import com.apexgestor.pagamentos.pix.PixDtos.PixConciliacaoResumoResponse;
import com.apexgestor.pagamentos.pix.PixDtos.PixDevolucaoResponse;
import com.apexgestor.pagamentos.pix.PixDtos.PixWebhookRequest;
import com.apexgestor.pagamentos.pix.PixDtos.PixWebhookResponse;
import com.apexgestor.pagamentos.pix.PixDtos.SolicitarPixDevolucaoRequest;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/pagamentos/pix", "/api/pagamentos/pix"})
@Tag(name = "Pagamentos PIX", description = "Cobranca PIX dinamica EMV BR Code, webhook HMAC/mTLS, devolucoes e conciliacao")
public class PixCobrancaController {

    private static final Set<String> ALLOWED_SORTS = Set.of("criadoEm", "expiracao", "valor", "status", "idPixCobranca");

    private final PixCobrancaService pixCobrancaService;
    private final PagamentosTenantSupport tenantSupport;
    private final PagamentosProperties properties;

    public PixCobrancaController(
            PixCobrancaService pixCobrancaService,
            PagamentosTenantSupport tenantSupport,
            PagamentosProperties properties) {
        this.pixCobrancaService = pixCobrancaService;
        this.tenantSupport = tenantSupport;
        this.properties = properties;
    }

    @PostMapping("/cobrancas")
    @PreAuthorize("hasAnyRole('CAIXA','VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Criar cobranca PIX dinamica com BR Code CRC16-CCITT")
    public ResponseEntity<PixCobrancaResponse> criarCobranca(
            @Valid @RequestBody CriarPixCobrancaRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_RECEIVE, "PagamentosPIX", "criar cobranca PIX");
        var scope = tenantSupport.requireScope(request);
        CriarPixCobrancaRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new CriarPixCobrancaRequest(
                        body.vendaId(),
                        body.clienteId(),
                        body.chavePix(),
                        body.nomeRecebedor(),
                        body.cidadeRecebedor(),
                        body.valor(),
                        body.expiracaoSegundos(),
                        body.provedor(),
                        headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pixCobrancaService.criarCobranca(effective, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @GetMapping("/cobrancas")
    @PreAuthorize("hasAnyRole('CAIXA','VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Listar cobrancas PIX paginadas do tenant")
    public PageResponse<PixCobrancaResponse> listar(
            @RequestParam(required = false) PixStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "PagamentosPIX", "listar cobrancas PIX");
        var scope = tenantSupport.requireScope(request);
        Pageable pageable = PaginationUtils.toPageable(
                page, size, sort, ALLOWED_SORTS, Sort.by(Sort.Direction.DESC, "criadoEm"));
        return pixCobrancaService.listar(status, scope.empresaId(), scope.filialId(), pageable);
    }

    @GetMapping("/cobrancas/{id}")
    @PreAuthorize("hasAnyRole('CAIXA','VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar status de cobranca PIX por ID")
    public PixCobrancaResponse consultarPorId(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "PagamentosPIX", "consultar cobranca PIX");
        var scope = tenantSupport.requireScope(request);
        return pixCobrancaService.consultarPorId(id, scope.empresaId(), scope.filialId());
    }

    @GetMapping("/cobrancas/txid/{txid}")
    @PreAuthorize("hasAnyRole('CAIXA','VENDEDOR','SUPERVISOR','FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Consultar status de cobranca PIX por txid")
    public PixCobrancaResponse consultarPorTxid(@PathVariable String txid, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_HISTORY_VIEW, "PagamentosPIX", "consultar cobranca PIX por txid");
        var scope = tenantSupport.requireScope(request);
        return pixCobrancaService.consultarPorTxid(txid, scope.empresaId(), scope.filialId());
    }

    @PostMapping("/webhook")
    @Operation(summary = "Processar webhook PIX com validacao HMAC-SHA256/mTLS e idempotencia")
    public ResponseEntity<PixWebhookResponse> webhook(
            @Valid @RequestBody PixWebhookRequest body,
            @RequestHeader(value = "X-Apex-Pix-Signature", required = false) String apexPixSignature,
            @RequestHeader(value = "X-Pix-Signature", required = false) String pixSignature,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String webhookSignature,
            HttpServletRequest request) {
        Long expectedEmpresaId = null;
        Long expectedFilialId = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getDetails() instanceof JwtTokenService.JwtClaims claims) {
            expectedEmpresaId = claims.empresaId();
            expectedFilialId = claims.filialId();
        }
        String signature = firstNonBlank(apexPixSignature, pixSignature, webhookSignature);
        String mtlsVerify = request.getHeader(properties.getPix().getMtlsVerifyHeader());
        String mtlsFingerprint = request.getHeader(properties.getPix().getMtlsFingerprintHeader());
        String canonicalPayload = body.txid() + "|" + body.e2eId() + "|" + body.valorPago().toPlainString();
        return ResponseEntity.ok(pixCobrancaService.processarWebhook(
                canonicalPayload,
                body,
                signature,
                mtlsVerify,
                mtlsFingerprint,
                expectedEmpresaId,
                expectedFilialId,
                request));
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate;
            }
        }
        return null;
    }

    @PostMapping("/cobrancas/{id}/devolucoes")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','SUPERVISOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Solicitar devolucao total ou parcial de cobranca PIX")
    public ResponseEntity<PixDevolucaoResponse> solicitarDevolucao(
            @PathVariable Long id,
            @Valid @RequestBody SolicitarPixDevolucaoRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_RETURN, "PagamentosPIX", "solicitar devolucao PIX");
        var scope = tenantSupport.requireScope(request);
        SolicitarPixDevolucaoRequest effective = (body.idempotencyKey() == null && headerIdempotencyKey != null)
                ? new SolicitarPixDevolucaoRequest(body.valor(), body.motivo(), headerIdempotencyKey)
                : body;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pixCobrancaService.solicitarDevolucao(
                        id, effective, scope.empresaId(), scope.filialId(), scope.userLogin(), request));
    }

    @PostMapping("/cobrancas/{id}/cancelar")
    @PreAuthorize("hasAnyRole('CAIXA','SUPERVISOR','FINANCEIRO','FINANCAS','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Cancelar cobranca PIX ativa")
    public PixCobrancaResponse cancelar(@PathVariable Long id, HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.SALE_CANCEL, "PagamentosPIX", "cancelar cobranca PIX");
        var scope = tenantSupport.requireScope(request);
        return pixCobrancaService.cancelarCobranca(id, scope.empresaId(), scope.filialId(), request);
    }

    @GetMapping("/conciliacao")
    @PreAuthorize("hasAnyRole('FINANCEIRO','FINANCAS','AUDITOR','CONTADOR','GESTOR','GERENTE','ADMIN','ADMINISTRACAO','ADMIN_MASTER','DONO','DONO_GERENTE','SYSADMIN')")
    @Operation(summary = "Resumo de conciliacao PIX do periodo")
    public PixConciliacaoResumoResponse conciliacao(
            @RequestParam(required = false) LocalDateTime inicio,
            @RequestParam(required = false) LocalDateTime fim,
            HttpServletRequest request) {
        tenantSupport.requirePermission(request, ApexPermission.FINANCE_VIEW, "PagamentosPIX", "consultar conciliacao PIX");
        var scope = tenantSupport.requireScope(request);
        return pixCobrancaService.resumoConciliacao(inicio, fim, scope.empresaId(), scope.filialId());
    }
}
