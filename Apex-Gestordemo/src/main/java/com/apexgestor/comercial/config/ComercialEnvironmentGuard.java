package com.apexgestor.comercial.config;

import java.util.Arrays;
import java.util.Locale;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Garante fail-closed em producao: simuladores sandbox de bureau de credito e WhatsApp
 * sao bloqueados quando o profile 'prod' esta ativo.
 */
@Component
public class ComercialEnvironmentGuard {

    private final Environment environment;

    public ComercialEnvironmentGuard(Environment environment) {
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
                            + " e estritamente bloqueado no profile prod. Configure um provedor oficial homologado.");
        }
    }

    public String normalizeProvider(String provider, String fallback) {
        if (provider == null || provider.isBlank()) {
            return fallback;
        }
        return provider.trim().toLowerCase(Locale.ROOT);
    }
}
