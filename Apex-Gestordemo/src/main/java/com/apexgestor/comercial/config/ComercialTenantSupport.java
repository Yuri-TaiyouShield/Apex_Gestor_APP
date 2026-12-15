package com.apexgestor.comercial.config;

import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.JwtTokenService;
import Service.PrivacyGuardService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.shared.web.TenantContext;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class ComercialTenantSupport {

    public record TenantScope(Long empresaId, Long filialId, Long userId, String userLogin) {
    }

    private final PrivacyGuardService privacyGuardService;
    private final AuthorizationService authorizationService;
    private final AuditTrailService auditTrailService;

    public ComercialTenantSupport(
            PrivacyGuardService privacyGuardService,
            AuthorizationService authorizationService,
            AuditTrailService auditTrailService) {
        this.privacyGuardService = privacyGuardService;
        this.authorizationService = authorizationService;
        this.auditTrailService = auditTrailService;
    }

    public TenantScope requireScope(HttpServletRequest request) {
        var ctx = TenantContext.current();
        Long empresaId = ctx.map(TenantContext.Snapshot::empresaId).orElse(null);
        Long filialId = ctx.map(TenantContext.Snapshot::filialId).orElse(null);
        Long userId = ctx.map(TenantContext.Snapshot::userId).orElse(null);
        String userLogin = ctx.map(TenantContext.Snapshot::userLogin).orElse(null);

        if (request != null) {
            if (empresaId == null) {
                empresaId = privacyGuardService.currentEmpresaId(request);
            }
            if (filialId == null) {
                filialId = privacyGuardService.currentFilialId(request);
            }
            if (userId == null) {
                userId = privacyGuardService.currentUserId(request);
            }
            if (userLogin == null || userLogin.isBlank()) {
                userLogin = privacyGuardService.currentUserLogin(request);
            }
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getDetails() instanceof JwtTokenService.JwtClaims claims) {
            if (empresaId == null) {
                empresaId = claims.empresaId();
            }
            if (filialId == null) {
                filialId = claims.filialId();
            }
            if (userId == null) {
                userId = claims.userId();
            }
            if (userLogin == null || userLogin.isBlank()) {
                userLogin = claims.login();
            }
        }
        if ((userLogin == null || userLogin.isBlank()) && auth != null && auth.isAuthenticated()) {
            userLogin = auth.getName();
        }
        if (empresaId == null || empresaId <= 0) {
            throw new TenantContextMissingException("Contexto de empresa (tenant) ausente ou invalido.");
        }
        if (filialId == null || filialId <= 0) {
            throw new TenantContextMissingException("Contexto de filial ausente ou invalido.");
        }
        if (userLogin == null || userLogin.isBlank()) {
            userLogin = "sistema";
        }
        return new TenantScope(empresaId, filialId, userId, userLogin);
    }

    public void requirePermission(HttpServletRequest request, ApexPermission permission, String module, String action) {
        if (request != null) {
            authorizationService.require(request, permission, module, action);
        }
    }

    public boolean can(HttpServletRequest request, ApexPermission permission) {
        return request != null && authorizationService.can(request, permission);
    }

    public Long sellerScopeUserIdIfRestricted(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        boolean vendedor = privacyGuardService.currentRoles(request).contains("ROLE_VENDEDOR")
                && !authorizationService.can(request, ApexPermission.DELIVERY_SCHEDULE_MANAGE)
                && !authorizationService.can(request, ApexPermission.SALE_CANCEL);
        return vendedor ? privacyGuardService.currentUserId(request) : null;
    }

    public void audit(
            String acao,
            String entidade,
            Long entidadeId,
            String valorAnterior,
            String valorNovo,
            HttpServletRequest request,
            String justificativa) {
        if (request != null) {
            auditTrailService.registrarPrivacidade(
                    acao, entidade, entidadeId, "Comercial", valorAnterior, valorNovo, request, justificativa);
        } else {
            auditTrailService.registrarSistema(acao, entidade, entidadeId, valorAnterior, valorNovo);
        }
    }
}
