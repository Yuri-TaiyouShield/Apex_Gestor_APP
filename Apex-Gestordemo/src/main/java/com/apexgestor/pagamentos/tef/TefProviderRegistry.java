package com.apexgestor.pagamentos.tef;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class TefProviderRegistry {

    private final Map<String, TefProviderPort> providers;
    private final PagamentosProperties properties;
    private final PagamentosEnvironmentGuard environmentGuard;

    public TefProviderRegistry(
            List<TefProviderPort> providerList,
            PagamentosProperties properties,
            PagamentosEnvironmentGuard environmentGuard) {
        this.providers = providerList.stream()
                .collect(Collectors.toMap(
                        p -> environmentGuard.normalizeProvider(p.getProviderCode(), "sandbox"),
                        Function.identity()));
        this.properties = properties;
        this.environmentGuard = environmentGuard;
    }

    public TefProviderPort resolve(String requestedProvider) {
        String code = environmentGuard.normalizeProvider(
                requestedProvider,
                environmentGuard.normalizeProvider(properties.getTef().getProvider(), TefSandboxSimulatorAdapter.PROVIDER_CODE));
        if (TefSandboxSimulatorAdapter.PROVIDER_CODE.equals(code)) {
            environmentGuard.assertSandboxAllowed("TEF");
        }
        TefProviderPort port = providers.get(code);
        if (port == null) {
            throw new IllegalArgumentException("Provedor TEF nao registrado: " + code);
        }
        return port;
    }
}
