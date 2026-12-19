package com.apexgestor.security;

import java.util.Arrays;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Garante fail-closed no perfil prod caso a chave de demonstracao APEX-DEMO-2026 esteja configurada.
 */
@Component
@Profile("prod")
public class ProdSecurityConfigValidator implements InitializingBean {

    private static final String DEMO_LICENSE_KEY = "APEX-DEMO-2026";

    private final String allowedKeys;
    private final String licenseCatalog;
    private final boolean cookieSecure;

    public ProdSecurityConfigValidator(
            @Value("${apex.license.allowed-keys:APEX-DEMO-2026}") String allowedKeys,
            @Value("${apex.license.catalog:}") String licenseCatalog,
            @Value("${apex.security.cookie.secure:false}") boolean cookieSecure) {
        this.allowedKeys = allowedKeys == null ? "" : allowedKeys;
        this.licenseCatalog = licenseCatalog == null ? "" : licenseCatalog;
        this.cookieSecure = cookieSecure;
    }

    @Override
    public void afterPropertiesSet() {
        boolean hasDemoInAllowed = Arrays.stream(allowedKeys.split(","))
                .map(String::trim)
                .anyMatch(DEMO_LICENSE_KEY::equalsIgnoreCase);
        boolean hasDemoInCatalog = Arrays.stream(licenseCatalog.split(";"))
                .map(String::trim)
                .filter(entry -> !entry.isBlank())
                .map(entry -> entry.split("\\|")[0].trim())
                .anyMatch(DEMO_LICENSE_KEY::equalsIgnoreCase);
        if (hasDemoInAllowed || hasDemoInCatalog) {
            throw new IllegalStateException(
                    "Configuracao insegura em prod: remova a chave de demonstracao APEX-DEMO-2026 de apex.license.allowed-keys/catalog.");
        }
        if (!cookieSecure) {
            throw new IllegalStateException(
                    "Configuracao insegura em prod: apex.security.cookie.secure deve estar habilitado.");
        }
    }
}
