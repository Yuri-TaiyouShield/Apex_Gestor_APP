package com.apexgestor.pdvsync;

import Service.AuthorizationService;
import Service.PrivacyGuardService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.pdvsync.PdvOfflineCapability.PdvOfflinePolicyRule;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncAuditView;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncBatchRequest;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncBatchResponse;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncConflictResolutionRequest;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncItemRequest;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncOperationView;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncReceiptResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/pdv/sync", "/api/pdv/sync"})
public class PdvSyncController {

    private final PdvSyncService pdvSyncService;
    private final TenantScopeService tenantScopeService;
    private final AuthorizationService authorizationService;
    private final PrivacyGuardService privacyGuardService;

    @Autowired
    public PdvSyncController(
            PdvSyncService pdvSyncService,
            TenantScopeService tenantScopeService,
            AuthorizationService authorizationService,
            PrivacyGuardService privacyGuardService) {
        this.pdvSyncService = pdvSyncService;
        this.tenantScopeService = tenantScopeService;
        this.authorizationService = authorizationService;
        this.privacyGuardService = privacyGuardService;
    }

    @GetMapping("/policy")
    public List<PdvOfflinePolicyRule> policy(HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "PDV Sync", "consultar politica offline");
        return PdvOfflineCapability.defaultPolicyMatrix();
    }

    @PostMapping("/batch")
    public ResponseEntity<PdvSyncBatchResponse> syncBatch(
            @Valid @RequestBody PdvSyncBatchRequest body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "PDV Sync", "sincronizar lote offline");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        return ResponseEntity.ok(pdvSyncService.processBatch(body, empresaId, filialId, request));
    }

    @PostMapping("/operations")
    public ResponseEntity<PdvSyncReceiptResponse> syncSingle(
            @Valid @RequestBody PdvSyncItemRequest body,
            @RequestParam(required = false) String terminalCodigo,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "PDV Sync", "sincronizar operacao offline");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        String actor = privacyGuardService.currentUserLogin(request);

        PdvSyncItemRequest effectiveBody = body;
        if (headerIdempotencyKey != null && !headerIdempotencyKey.isBlank()
                && !headerIdempotencyKey.trim().equals(body.idempotencyKey().trim())) {
            throw new IllegalArgumentException("Header Idempotency-Key diverge da chave informada no payload.");
        }
        return ResponseEntity.ok(
                pdvSyncService.processSingle(
                        terminalCodigo == null || terminalCodigo.isBlank() ? "PDV-WEB" : terminalCodigo.trim(),
                        effectiveBody, empresaId, filialId, actor, request));
    }

    @GetMapping("/operations")
    public List<PdvSyncOperationView> listOperations(
            @RequestParam(required = false) PdvSyncOperationStatus status,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_HISTORY_VIEW, "PDV Sync", "listar operacoes offline");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        return pdvSyncService.listOperations(empresaId, filialId, status);
    }

    @GetMapping("/operations/{id}/audit")
    public List<PdvSyncAuditView> listAudit(@PathVariable Long id, HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_HISTORY_VIEW, "PDV Sync", "auditar operacao offline");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        return pdvSyncService.listAudit(id, empresaId, filialId);
    }

    @PostMapping("/operations/{id}/resolve")
    public ResponseEntity<PdvSyncReceiptResponse> resolveConflict(
            @PathVariable Long id,
            @Valid @RequestBody PdvSyncConflictResolutionRequest body,
            HttpServletRequest request) {
        authorizationService.require(request, ApexPermission.SALE_CREATE, "PDV Sync", "resolver conflito offline");
        Long empresaId = tenantScopeService.empresaId(request);
        Long filialId = tenantScopeService.filialId(request);
        return ResponseEntity.ok(pdvSyncService.resolveConflict(id, body, empresaId, filialId, request));
    }
}
