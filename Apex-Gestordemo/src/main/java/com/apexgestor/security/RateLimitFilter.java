package com.apexgestor.security;

import com.Apex.Apex_Gestordemo.web.RequestTraceFilter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_LOGIN_BODY_BYTES = 16_384;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final boolean enabled;
    private final long loginCapacity;
    private final long loginAccountCapacity;
    private final long refreshCapacity;
    private final long licenseValidateCapacity;
    private final long consentCapacity;
    private final long windowSeconds;
    private final Cache<String, Bucket> buckets;

    public RateLimitFilter(
            @Value("${apex.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${apex.security.rate-limit.login-capacity:60}") long loginCapacity,
            @Value("${apex.security.rate-limit.login-account-capacity:20}") long loginAccountCapacity,
            @Value("${apex.security.rate-limit.refresh-capacity:60}") long refreshCapacity,
            @Value("${apex.security.rate-limit.license-validate-capacity:60}") long licenseValidateCapacity,
            @Value("${apex.security.rate-limit.consent-capacity:60}") long consentCapacity,
            @Value("${apex.security.rate-limit.window-seconds:60}") long windowSeconds) {
        this.enabled = enabled;
        this.loginCapacity = Math.max(1L, loginCapacity);
        this.loginAccountCapacity = Math.max(1L, loginAccountCapacity);
        this.refreshCapacity = Math.max(1L, refreshCapacity);
        this.licenseValidateCapacity = Math.max(1L, licenseValidateCapacity);
        this.consentCapacity = Math.max(1L, consentCapacity);
        this.windowSeconds = Math.max(1L, windowSeconds);
        this.buckets = Caffeine.newBuilder()
                .expireAfterAccess(Duration.ofSeconds(this.windowSeconds * 2L))
                .maximumSize(50_000)
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled || !HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        return resolvePolicy(request.getRequestURI()) == null;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        EndpointPolicy policy = resolvePolicy(uri);
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = normalizeIp(request.getRemoteAddr());
        HttpServletRequest downstreamRequest = request;
        String accountKey = null;

        if ("login".equals(policy.key()) && request.getContentType() != null
                && request.getContentType().toLowerCase(Locale.ROOT).contains(MediaType.APPLICATION_JSON_VALUE)
                && request.getContentLengthLong() <= MAX_LOGIN_BODY_BYTES) {
            byte[] body = request.getInputStream().readNBytes(MAX_LOGIN_BODY_BYTES + 1);
            if (body.length <= MAX_LOGIN_BODY_BYTES) {
                downstreamRequest = new CachedBodyHttpServletRequest(request, body);
                accountKey = extractLoginField(body);
            } else {
                downstreamRequest = new ReplayPrefixHttpServletRequest(request, body);
            }
        }

        ConsumptionProbe ipProbe = consume("ip:" + policy.key + ":" + clientIp, policy.ipCapacity);
        if (!ipProbe.isConsumed()) {
            writeTooManyRequests(downstreamRequest, response, ipProbe);
            return;
        }

        if (accountKey != null) {
            ConsumptionProbe accountProbe = consume("acct:" + policy.key + ":" + accountKey, loginAccountCapacity);
            if (!accountProbe.isConsumed()) {
                writeTooManyRequests(downstreamRequest, response, accountProbe);
                return;
            }
        }

        filterChain.doFilter(downstreamRequest, response);
    }

    private ConsumptionProbe consume(String key, long capacity) {
        Bucket bucket = buckets.get(key, k -> Bucket.builder()
                .addLimit(limit -> limit.capacity(capacity)
                        .refillGreedy(capacity, Duration.ofSeconds(windowSeconds)))
                .build());
        return bucket.tryConsumeAndReturnRemaining(1);
    }

    private void writeTooManyRequests(
            HttpServletRequest request,
            HttpServletResponse response,
            ConsumptionProbe probe) throws IOException {
        long nanos = Math.max(0L, probe.getNanosToWaitForRefill());
        long retryAfterSeconds = Math.max(1L, (nanos + 999_999_999L) / 1_000_000_000L);

        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", URI.create("https://apexgestor.local/problems/429").toString());
        problem.put("title", "Muitas requisicoes");
        problem.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
        problem.put("detail", "Limite de requisicoes excedido. Aguarde antes de tentar novamente.");
        problem.put("path", request.getRequestURI());
        problem.put("timestamp", OffsetDateTime.now().toString());
        problem.put("traceId", request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE));
        problem.put("retryAfterSeconds", retryAfterSeconds);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setHeader("X-RateLimit-Remaining", "0");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(problem));
    }

    private EndpointPolicy resolvePolicy(String uri) {
        if (uri == null) {
            return null;
        }
        String normalized = uri.startsWith("/api/v1/") ? "/api/" + uri.substring("/api/v1/".length()) : uri;
        return switch (normalized) {
            case "/api/auth/login" -> new EndpointPolicy("login", loginCapacity);
            case "/api/auth/refresh" -> new EndpointPolicy("refresh", refreshCapacity);
            case "/api/licenses/validate" -> new EndpointPolicy("license", licenseValidateCapacity);
            case "/api/privacy/consents" -> new EndpointPolicy("consent", consentCapacity);
            default -> null;
        };
    }

    private String extractLoginField(byte[] body) {
        if (body == null || body.length == 0) {
            return null;
        }
        try {
            JsonNode tree = objectMapper.readTree(body);
            JsonNode loginNode = tree.get("login");
            if (loginNode != null && loginNode.isTextual()) {
                String value = loginNode.asText().trim().toLowerCase(Locale.ROOT);
                return value.isBlank() ? null : value;
            }
        } catch (IOException ignored) {
            return null;
        }
        return null;
    }

    private String normalizeIp(String remoteAddr) {
        return remoteAddr == null || remoteAddr.isBlank() ? "unknown" : remoteAddr.trim();
    }

    private record EndpointPolicy(String key, long ipCapacity) {
    }

    private static final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private CachedBodyHttpServletRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return inputStream.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    // Synchronous in-memory buffer.
                }

                @Override
                public int read() {
                    return inputStream.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }

    private static final class ReplayPrefixHttpServletRequest extends HttpServletRequestWrapper {
        private final byte[] prefix;
        private final ServletInputStream delegate;

        private ReplayPrefixHttpServletRequest(HttpServletRequest request, byte[] prefix) throws IOException {
            super(request);
            this.prefix = prefix;
            this.delegate = request.getInputStream();
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                private int pos = 0;

                @Override
                public boolean isFinished() {
                    return pos >= prefix.length && delegate.isFinished();
                }

                @Override
                public boolean isReady() {
                    return pos < prefix.length || delegate.isReady();
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    delegate.setReadListener(readListener);
                }

                @Override
                public int read() throws IOException {
                    if (pos < prefix.length) {
                        return prefix[pos++] & 0xFF;
                    }
                    return delegate.read();
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    if (pos < prefix.length) {
                        int count = Math.min(len, prefix.length - pos);
                        System.arraycopy(prefix, pos, b, off, count);
                        pos += count;
                        return count;
                    }
                    return delegate.read(b, off, len);
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
