package com.apexgestor.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.Apex.Apex_Gestordemo.web.RequestTraceFilter;
import com.apexgestor.shared.cache.CacheConfig;
import com.apexgestor.shared.openapi.OpenApiConfig;
import com.apexgestor.shared.pagination.PageResponse;
import com.apexgestor.shared.pagination.PaginationUtils;
import com.apexgestor.shared.security.CsvSanitizer;
import com.apexgestor.shared.web.TenantContext;
import com.apexgestor.shared.web.TenantContextMissingException;
import io.swagger.v3.oas.models.OpenAPI;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SharedFoundationTests {

    @AfterEach
    void cleanup() {
        TenantContext.clear();
        MDC.clear();
    }

    @Test
    void paginationUtilsCapsMaxSizeDefaultsAndValidatesSortAllowlist() {
        Pageable defaulted = PaginationUtils.toPageable(null, null, null, Set.of("nome", "id"), Sort.by("id"));
        assertThat(defaulted.getPageNumber()).isEqualTo(0);
        assertThat(defaulted.getPageSize()).isEqualTo(PaginationUtils.DEFAULT_SIZE);
        assertThat(defaulted.getSort()).isEqualTo(Sort.by("id"));

        Pageable capped = PaginationUtils.toPageable(-3, 500, "nome,desc", Set.of("nome", "id"), Sort.by("id"));
        assertThat(capped.getPageNumber()).isEqualTo(0);
        assertThat(capped.getPageSize()).isEqualTo(PaginationUtils.MAX_SIZE);
        assertThat(capped.getSort()).isEqualTo(Sort.by(Sort.Order.desc("nome")));

        assertThatThrownBy(() -> PaginationUtils.toPageable(0, 10, "senhaHash,asc", Set.of("nome", "id"), Sort.by("id")))
                .isInstanceOf(IllegalArgumentException.class);

        PageResponse<String> response = PageResponse.from(
                new PageImpl<>(List.of("a", "b"), PageRequest.of(0, 20, Sort.by("nome")), 2));
        assertThat(response.content()).containsExactly("a", "b");
        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.sort()).isEqualTo("nome,asc");
    }

    @Test
    void tenantContextFailsClosedAndAlwaysCleansUp() {
        assertThatThrownBy(TenantContext::requireEmpresaId)
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> TenantContext.set(null, 1L))
                .isInstanceOf(TenantContextMissingException.class);
        assertThatThrownBy(() -> TenantContext.set(0L, 1L))
                .isInstanceOf(TenantContextMissingException.class);

        TenantContext.runWithTenant(42L, 7L, () -> {
            assertThat(TenantContext.requireEmpresaId()).isEqualTo(42L);
            assertThat(TenantContext.requireFilialId()).isEqualTo(7L);
        });

        assertThat(TenantContext.current()).isEmpty();
        assertThatThrownBy(TenantContext::requireEmpresaId)
                .isInstanceOf(TenantContextMissingException.class);
    }

    @Test
    void cacheConfigIsolatesTenantsAndFallsBackSafelyWhenRedisFactoryAbsent() {
        CacheConfig config = new CacheConfig();
        CacheManager manager = config.cacheManager("redis", new EmptyObjectProvider<>());
        Cache cache = manager.getCache(CacheConfig.CACHE_CATALOGO_PRODUTOS);
        assertThat(cache).isNotNull();

        String keyTenant1 = CacheConfig.tenantKey(1L, 10L, "produto", 99L);
        String keyTenant2 = CacheConfig.tenantKey(2L, 10L, "produto", 99L);
        assertThat(keyTenant1).isEqualTo("t:1:f:10:produto:99");
        assertThat(keyTenant2).isEqualTo("t:2:f:10:produto:99");
        assertThat(keyTenant1).isNotEqualTo(keyTenant2);

        cache.put(keyTenant1, "Tenant-1-Value");
        cache.put(keyTenant2, "Tenant-2-Value");
        assertThat(cache.get(keyTenant1, String.class)).isEqualTo("Tenant-1-Value");
        assertThat(cache.get(keyTenant2, String.class)).isEqualTo("Tenant-2-Value");

        assertThatThrownBy(() -> CacheConfig.tenantKey(null, 10L, "produto"))
                .isInstanceOf(TenantContextMissingException.class);
    }

    @Test
    void csvSanitizerNeutralizesFormulaPrefixes() {
        assertThat(CsvSanitizer.sanitizeCell(null)).isEmpty();
        assertThat(CsvSanitizer.sanitizeCell("=CMD('calc')")).isEqualTo("'=CMD('calc')");
        assertThat(CsvSanitizer.sanitizeCell("+1+1")).isEqualTo("'+1+1");
        assertThat(CsvSanitizer.sanitizeCell("-2+3")).isEqualTo("'-2+3");
        assertThat(CsvSanitizer.sanitizeCell("@SUM(A1:A2)")).isEqualTo("'@SUM(A1:A2)");
        assertThat(CsvSanitizer.sanitizeCell("\t=1")).isEqualTo("'\t=1");
        assertThat(CsvSanitizer.sanitizeCell("\r=1")).isEqualTo("'\r=1");
        assertThat(CsvSanitizer.sanitizeCell("  =HYPERLINK(\"http://x\")")).isEqualTo("'  =HYPERLINK(\"http://x\")");
        assertThat(CsvSanitizer.sanitizeCell("Receita Bruta")).isEqualTo("Receita Bruta");
        assertThat(CsvSanitizer.formatCsvField("=1;2", ';')).isEqualTo("\"'=1;2\"");
    }

    @Test
    void openApiConfigRegistersSecuritySchemesAndGroups() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openAPI = config.apexOpenApi();
        assertThat(openAPI.getComponents().getSecuritySchemes())
                .containsKeys(OpenApiConfig.SECURITY_BEARER_JWT, OpenApiConfig.SECURITY_LICENSE_KEY,
                        OpenApiConfig.SECURITY_IDEMPOTENCY_KEY);
        assertThat(config.apiV1Group().getPathsToMatch()).containsExactly("/api/v1/**");
        assertThat(config.apiLegacyGroup().getPathsToExclude()).containsExactly("/api/v1/**");
    }

    @Test
    void requestTraceFilterPopulatesAndClearsSafeMdcFields() throws Exception {
        RequestTraceFilter filter = new RequestTraceFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/produtos");
        request.addHeader("X-Trace-Id", "trace-mdc-123");
        request.addHeader("X-Client-Platform", "web-angular");
        request.addHeader("Authorization", "Bearer secret-jwt-must-never-enter-mdc");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<String> insideTrace = new AtomicReference<>();
        AtomicReference<String> insideMethod = new AtomicReference<>();
        AtomicReference<String> insidePath = new AtomicReference<>();
        AtomicReference<String> insidePlatform = new AtomicReference<>();
        AtomicReference<String> insideTenant = new AtomicReference<>();

        TenantContext.set(11L, 22L, 33L, "usuario.privado");
        filter.doFilter(request, response, (req, res) -> {
            insideTrace.set(MDC.get("traceId"));
            insideMethod.set(MDC.get("httpMethod"));
            insidePath.set(MDC.get("requestPath"));
            insidePlatform.set(MDC.get("clientPlatform"));
            insideTenant.set(MDC.get("empresaId"));
        });

        assertThat(insideTrace.get()).isEqualTo("trace-mdc-123");
        assertThat(insideMethod.get()).isEqualTo("GET");
        assertThat(insidePath.get()).isEqualTo("/api/v1/produtos");
        assertThat(insidePlatform.get()).isEqualTo("web-angular");
        assertThat(insideTenant.get()).isEqualTo("11");
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    private static final class EmptyObjectProvider<T> implements org.springframework.beans.factory.ObjectProvider<T> {
        @Override
        public T getObject(Object... args) {
            return null;
        }

        @Override
        public T getIfAvailable() {
            return null;
        }

        @Override
        public T getIfUnique() {
            return null;
        }

        @Override
        public T getObject() {
            return null;
        }
    }
}
