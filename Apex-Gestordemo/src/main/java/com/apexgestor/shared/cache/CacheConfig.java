package com.apexgestor.shared.cache;

import com.apexgestor.shared.web.TenantContext;
import com.apexgestor.shared.web.TenantContextMissingException;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Configuracao de cache com isolamento estrito por tenant/filial e TTL curto.
 * Usa Caffeine localmente e oferece ponto de extensao para Redis sem exigir Redis no startup.
 */
@Configuration
public class CacheConfig {

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    public static final String CACHE_CATALOGO_PRODUTOS = "catalogoProdutos";
    public static final String CACHE_CONFIG_EMPRESA = "configEmpresa";
    public static final String CACHE_PARAMETROS_SISTEMA = "parametrosSistema";
    public static final String CACHE_PLANO_CONTAS = "planoContas";
    public static final String CACHE_CENTROS_CUSTO = "centrosCusto";
    public static final String CACHE_FILIAIS_USUARIO = "filiaisUsuario";
    public static final String CACHE_INDICADORES_PAINEL = "indicadoresPainel";
    public static final String CACHE_DRE_APURACAO = "dreApuracao";

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(5);
    private static final long DEFAULT_MAX_SIZE = 2_000L;

    private static final Map<String, CacheSpec> CACHE_SPECS = Map.of(
            CACHE_CATALOGO_PRODUTOS, new CacheSpec(Duration.ofMinutes(5), 5_000L),
            CACHE_CONFIG_EMPRESA, new CacheSpec(Duration.ofMinutes(10), 1_000L),
            CACHE_PARAMETROS_SISTEMA, new CacheSpec(Duration.ofMinutes(10), 1_000L),
            CACHE_PLANO_CONTAS, new CacheSpec(Duration.ofMinutes(10), 2_000L),
            CACHE_CENTROS_CUSTO, new CacheSpec(Duration.ofMinutes(10), 2_000L),
            CACHE_FILIAIS_USUARIO, new CacheSpec(Duration.ofMinutes(5), 2_000L),
            CACHE_INDICADORES_PAINEL, new CacheSpec(Duration.ofMinutes(2), 1_000L),
            CACHE_DRE_APURACAO, new CacheSpec(Duration.ofMinutes(2), 1_000L));

    /**
     * Contrato opcional para provedor externo (ex.: perfil Redis) sem acoplar o startup a disponibilidade de Redis.
     */
    @FunctionalInterface
    public interface DistributedCacheManagerFactory {
        CacheManager createCacheManager(Map<String, CacheSpec> specs);
    }

    public record CacheSpec(Duration ttl, long maxSize) {
    }

    @Bean
    @Primary
    public CacheManager cacheManager(
            @Value("${apex.cache.provider:caffeine}") String provider,
            ObjectProvider<DistributedCacheManagerFactory> distributedFactoryProvider) {
        if ("redis".equalsIgnoreCase(provider)) {
            DistributedCacheManagerFactory distributedFactory = distributedFactoryProvider.getIfAvailable();
            if (distributedFactory != null) {
                try {
                    CacheManager distributed = distributedFactory.createCacheManager(CACHE_SPECS);
                    if (distributed != null) {
                        log.info("cache_manager_initialized provider=redis");
                        return distributed;
                    }
                } catch (RuntimeException ex) {
                    log.warn("cache_manager_redis_fallback reason={}", ex.getClass().getSimpleName());
                }
            } else {
                log.warn("cache_manager_redis_unavailable fallback=caffeine");
            }
        }
        return createCaffeineCacheManager();
    }

    @Bean("tenantKeyGenerator")
    public KeyGenerator tenantKeyGenerator() {
        return (target, method, params) -> {
            Long empresaId = TenantContext.requireEmpresaId();
            Long filialId = TenantContext.getFilialIdOptional().orElse(null);
            String methodKey = target.getClass().getSimpleName() + "." + method.getName();
            return buildTenantKey(empresaId, filialId, methodKey, params);
        };
    }

    public static String tenantKey(Long empresaId, Long filialId, Object... parts) {
        if (empresaId == null || empresaId <= 0) {
            throw new TenantContextMissingException("Tenant obrigatorio para operacao em cache.");
        }
        if (filialId != null && filialId <= 0) {
            throw new TenantContextMissingException("Filial invalida para operacao em cache.");
        }
        return buildTenantKey(empresaId, filialId, null, parts);
    }

    public static String tenantKeyFromContext(Object... parts) {
        Long empresaId = TenantContext.requireEmpresaId();
        Long filialId = TenantContext.getFilialIdOptional().orElse(null);
        return buildTenantKey(empresaId, filialId, null, parts);
    }

    private static String buildTenantKey(Long empresaId, Long filialId, String scope, Object[] parts) {
        StringBuilder key = new StringBuilder(64);
        key.append("t:").append(empresaId);
        key.append(":f:").append(filialId != null ? filialId : "all");
        if (scope != null && !scope.isBlank()) {
            key.append(":").append(scope);
        }
        if (parts != null && parts.length > 0) {
            String suffix = Arrays.stream(parts)
                    .map(part -> Objects.toString(part, "null"))
                    .collect(Collectors.joining(":"));
            key.append(":").append(suffix);
        }
        return key.toString();
    }

    private CaffeineCacheManager createCaffeineCacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager() {
            @Override
            protected com.github.benmanes.caffeine.cache.Cache<Object, Object> createNativeCaffeineCache(String name) {
                CacheSpec spec = CACHE_SPECS.getOrDefault(name, new CacheSpec(DEFAULT_TTL, DEFAULT_MAX_SIZE));
                return Caffeine.newBuilder()
                        .expireAfterWrite(spec.ttl())
                        .maximumSize(spec.maxSize())
                        .recordStats()
                        .build();
            }
        };
        manager.setCacheNames(CACHE_SPECS.keySet());
        manager.setAllowNullValues(false);
        return manager;
    }
}
