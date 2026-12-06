package com.Apex.Apex_Gestordemo;

import DTO.LicenseValidationResponseDTO;
import Model.EmpresaPlanoLicenca;
import Model.LicenseActivation;
import Repository.EmpresaPlanoLicencaRepository;
import Repository.LicenseActivationRepository;
import Service.DataProtectionService;
import Service.JwtTokenService;
import Service.LicenseService;
import com.Apex.Apex_Gestordemo.web.RequestTraceFilter;
import com.apexgestor.security.LicenseResponseSanitizerAdvice;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@ConditionalOnProperty(name = "apex.license.enforcement.enabled", havingValue = "true", matchIfMissing = true)
public class LicenseEnforcementFilter extends OncePerRequestFilter {

    public static final String LICENSE_KEY_HEADER = "X-Apex-License-Key";
    public static final String DEVICE_FINGERPRINT_HEADER = "X-Apex-Device-Fingerprint";
    public static final String APP_ID_HEADER = "X-Apex-App-Id";

    private static final Set<String> PUBLIC_API_PREFIXES = Set.of(
            "/api/auth/",
            "/api/licenses/",
            "/api/privacy/consents"
    );

    private static final String PIX_WEBHOOK_PATH = "/api/pagamentos/pix/webhook";

    private final LicenseService licenseService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private LicenseActivationRepository licenseActivationRepository;

    @Autowired(required = false)
    private EmpresaPlanoLicencaRepository empresaPlanoLicencaRepository;

    @Autowired(required = false)
    private DataProtectionService dataProtectionService;

    @Autowired(required = false)
    private JwtTokenService jwtTokenService;

    @Autowired
    public LicenseEnforcementFilter(LicenseService licenseService) {
        this(licenseService, new ObjectMapper().findAndRegisterModules());
    }

    public LicenseEnforcementFilter(LicenseService licenseService, ObjectMapper objectMapper) {
        this.licenseService = licenseService;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper().findAndRegisterModules();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String normalizedUri = normalizeApiPath(request.getRequestURI());
        if (normalizedUri == null || !normalizedUri.startsWith("/api/")) {
            return true;
        }
        if (PIX_WEBHOOK_PATH.equals(normalizedUri) && "POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        return PUBLIC_API_PREFIXES.stream().anyMatch(normalizedUri::startsWith);
    }

    private static String normalizeApiPath(String uri) {
        if (uri == null) {
            return null;
        }
        if (uri.startsWith("/api/v1/")) {
            return "/api/" + uri.substring("/api/v1/".length());
        }
        return uri;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String licenseKey = request.getHeader(LICENSE_KEY_HEADER);
        LicenseValidationResponseDTO license = licenseService.checkActivation(
                licenseKey,
                request.getHeader(DEVICE_FINGERPRINT_HEADER),
                request.getHeader(APP_ID_HEADER),
                request.getHeader("X-Client-Platform")
        );

        if (!license.valid()) {
            response.setStatus(402);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(LicenseResponseSanitizerAdvice.redactInvalid(license)));
            return;
        }

        Long jwtEmpresaId = resolveAuthenticatedEmpresaId(request);
        if (jwtEmpresaId != null && isCrossTenantLicense(licenseKey, license, jwtEmpresaId)) {
            writeForbiddenTenantMismatch(request, response);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isCrossTenantLicense(
            String rawLicenseKey,
            LicenseValidationResponseDTO license,
            Long jwtEmpresaId) {
        if (rawLicenseKey == null || rawLicenseKey.isBlank() || dataProtectionService == null) {
            return false;
        }
        String licenseHash = dataProtectionService.hash(rawLicenseKey.trim());
        if (licenseActivationRepository != null) {
            List<LicenseActivation> activations = licenseActivationRepository
                    .findByLicenseKeyHashAndStatus(licenseHash, "ACTIVE");
            boolean anyBoundToTenant = activations.stream().anyMatch(a -> a.getEmpresaId() != null);
            boolean matchesJwtTenant = activations.stream()
                    .anyMatch(a -> Objects.equals(a.getEmpresaId(), jwtEmpresaId));
            if (anyBoundToTenant && !matchesJwtTenant) {
                return true;
            }
        }
        if (empresaPlanoLicencaRepository != null) {
            List<EmpresaPlanoLicenca> boundPlans = empresaPlanoLicencaRepository.findByLicenseKeyHash(licenseHash);
            boolean anyPlanBound = boundPlans.stream().anyMatch(p -> p.getEmpresaId() != null);
            boolean matchesPlanTenant = boundPlans.stream()
                    .anyMatch(p -> Objects.equals(p.getEmpresaId(), jwtEmpresaId));
            if (anyPlanBound && !matchesPlanTenant) {
                return true;
            }
            if (license.tenantCode() != null && !license.tenantCode().isBlank()) {
                var jwtPlanOpt = empresaPlanoLicencaRepository.findByEmpresaId(jwtEmpresaId);
                if (jwtPlanOpt.isPresent()) {
                    EmpresaPlanoLicenca jwtPlan = jwtPlanOpt.get();
                    if (jwtPlan.getTenantCode() != null
                            && !jwtPlan.getTenantCode().equalsIgnoreCase(license.tenantCode())
                            && jwtPlan.getLicenseKeyHash() != null
                            && !jwtPlan.getLicenseKeyHash().equals(licenseHash)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private Long resolveAuthenticatedEmpresaId(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getDetails() instanceof JwtTokenService.JwtClaims claims) {
            return claims.empresaId();
        }
        if (jwtTokenService != null) {
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                try {
                    return jwtTokenService.parseAndValidate(authorization.substring(7).trim()).empresaId();
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private void writeForbiddenTenantMismatch(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", URI.create("https://apexgestor.local/problems/403").toString());
        problem.put("title", "Licenca invalida para este tenant");
        problem.put("status", HttpStatus.FORBIDDEN.value());
        problem.put("detail", "Chave de licenca vinculada a outra empresa.");
        problem.put("code", "LICENSE_TENANT_MISMATCH");
        problem.put("path", request.getRequestURI());
        problem.put("timestamp", OffsetDateTime.now().toString());
        problem.put("traceId", request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE));

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(problem));
    }
}
