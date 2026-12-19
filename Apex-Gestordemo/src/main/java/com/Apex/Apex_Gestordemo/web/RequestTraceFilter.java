package com.Apex.Apex_Gestordemo.web;

import Service.JwtTokenService;
import com.apexgestor.shared.web.TenantContext;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_ATTRIBUTE = "apexTraceId";
    private static final String TRACE_ID_HEADER = "X-Trace-Id";
    private static final String CLIENT_PLATFORM_HEADER = "X-Client-Platform";
    private static final String MDC_TRACE_ID = "traceId";
    private static final String MDC_HTTP_METHOD = "httpMethod";
    private static final String MDC_REQUEST_PATH = "requestPath";
    private static final String MDC_CLIENT_PLATFORM = "clientPlatform";
    private static final String MDC_EMPRESA_ID = "empresaId";
    private static final String MDC_FILIAL_ID = "filialId";
    private static final String MDC_USER_ID = "userId";
    private static final Logger LOGGER = LoggerFactory.getLogger(RequestTraceFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        String safeMethod = sanitizeToken(request.getMethod(), 16, "[A-Z]+");
        String safePath = sanitizePath(request.getRequestURI());
        String safePlatform = sanitizeToken(request.getHeader(CLIENT_PLATFORM_HEADER), 32, "[A-Za-z0-9._-]+");
        long startedAt = System.currentTimeMillis();

        request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);

        MDC.put(MDC_TRACE_ID, traceId);
        if (safeMethod != null) {
            MDC.put(MDC_HTTP_METHOD, safeMethod);
        }
        if (safePath != null) {
            MDC.put(MDC_REQUEST_PATH, safePath);
        }
        if (safePlatform != null) {
            MDC.put(MDC_CLIENT_PLATFORM, safePlatform);
        }
        populateSafeTenantMdc();

        try {
            filterChain.doFilter(request, response);
        } finally {
            populateSafeTenantMdc();
            long elapsedMs = System.currentTimeMillis() - startedAt;
            LOGGER.info("http_request method={} path={} status={} durationMs={} remote={}",
                    safeMethod != null ? safeMethod : "-",
                    safePath != null ? safePath : "-",
                    response.getStatus(),
                    elapsedMs,
                    sanitizePath(request.getRemoteAddr()));
            clearMdc();
        }
    }

    private void populateSafeTenantMdc() {
        TenantContext.current().ifPresent(snapshot -> {
            if (snapshot.empresaId() != null) {
                MDC.put(MDC_EMPRESA_ID, String.valueOf(snapshot.empresaId()));
            }
            if (snapshot.filialId() != null) {
                MDC.put(MDC_FILIAL_ID, String.valueOf(snapshot.filialId()));
            }
            if (snapshot.userId() != null) {
                MDC.put(MDC_USER_ID, String.valueOf(snapshot.userId()));
            }
        });
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getDetails() instanceof JwtTokenService.JwtClaims claims) {
            if (claims.empresaId() != null && MDC.get(MDC_EMPRESA_ID) == null) {
                MDC.put(MDC_EMPRESA_ID, String.valueOf(claims.empresaId()));
            }
            if (claims.filialId() != null && MDC.get(MDC_FILIAL_ID) == null) {
                MDC.put(MDC_FILIAL_ID, String.valueOf(claims.filialId()));
            }
            if (claims.userId() != null && MDC.get(MDC_USER_ID) == null) {
                MDC.put(MDC_USER_ID, String.valueOf(claims.userId()));
            }
        }
    }

    private void clearMdc() {
        MDC.remove(MDC_TRACE_ID);
        MDC.remove(MDC_HTTP_METHOD);
        MDC.remove(MDC_REQUEST_PATH);
        MDC.remove(MDC_CLIENT_PLATFORM);
        MDC.remove(MDC_EMPRESA_ID);
        MDC.remove(MDC_FILIAL_ID);
        MDC.remove(MDC_USER_ID);
    }

    private String resolveTraceId(HttpServletRequest request) {
        String providedTraceId = request.getHeader(TRACE_ID_HEADER);
        if (providedTraceId == null || providedTraceId.isBlank() || providedTraceId.length() > 80
                || !providedTraceId.matches("[A-Za-z0-9._:-]+")) {
            return UUID.randomUUID().toString();
        }
        return providedTraceId;
    }

    private String sanitizeToken(String raw, int maxLen, String pattern) {
        if (raw == null || raw.isBlank() || raw.length() > maxLen) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.matches(pattern) ? trimmed : null;
    }

    private String sanitizePath(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String clean = raw.replace('\r', '_').replace('\n', '_').replace('\t', '_').trim();
        return clean.length() > 160 ? clean.substring(0, 160) : clean;
    }
}
