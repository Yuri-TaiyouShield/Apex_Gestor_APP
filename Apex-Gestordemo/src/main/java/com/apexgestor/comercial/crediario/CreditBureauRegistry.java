package com.apexgestor.comercial.crediario;

import com.apexgestor.comercial.config.ComercialEnvironmentGuard;
import com.apexgestor.comercial.config.ComercialProperties;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class CreditBureauRegistry {

    private final Map<String, CreditBureauPort> providers;
    private final ComercialProperties properties;
    private final ComercialEnvironmentGuard environmentGuard;

    public CreditBureauRegistry(
            List<CreditBureauPort> providerList,
            ComercialProperties properties,
            ComercialEnvironmentGuard environmentGuard) {
        this.providers = providerList.stream()
                .collect(Collectors.toMap(
                        p -> environmentGuard.normalizeProvider(p.getProviderCode(), "sandbox"),
                        Function.identity()));
        this.properties = properties;
        this.environmentGuard = environmentGuard;
    }

    public CreditBureauPort resolve(String requestedProvider) {
        String code = environmentGuard.normalizeProvider(
                requestedProvider,
                environmentGuard.normalizeProvider(
                        properties.getCrediario().getBureauProvider(),
                        CreditBureauSandboxAdapter.PROVIDER_CODE));
        if (CreditBureauSandboxAdapter.PROVIDER_CODE.equals(code)) {
            environmentGuard.assertSandboxAllowed("Bureau de Credito");
        }
        CreditBureauPort port = providers.get(code);
        if (port == null) {
            throw new IllegalArgumentException("Provedor de bureau de credito nao registrado: " + code);
        }
        return port;
    }
}
