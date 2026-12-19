package com.apexgestor.pagamentos.config;

import java.util.Arrays;
import java.util.Locale;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Garante fail-closed em producao: simuladores sandbox de pagamento/tef nunca
 * podem operar quando o profile prod esta ativo.
 */
@Component
public class PagamentosEnvironmentGuard {

    private final Environment environment;

    public PagamentosEnvironmentGuard(Environment environment) {
        this.environment = environment;
    }

    public boolean isProduction() {
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile.trim()));
    }

    public void assertSandboxAllowed(String capability) {
        if (isProduction()) {
            throw new IllegalStateException(
                    "Simulador sandbox de " + capability
                            + " e estritamente bloqueado no profile prod. Configure um provedor real homologado.");
        }
    }

    public String normalizeProvider(String provider, String fallback) {
        if (provider == null || provider.isBlank()) {
            return fallback;
        }
        return provider.trim().toLowerCase(Locale.ROOT);
    }
}
