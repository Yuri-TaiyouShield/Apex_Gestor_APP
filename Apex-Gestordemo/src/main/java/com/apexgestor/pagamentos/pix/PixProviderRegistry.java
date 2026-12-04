package com.apexgestor.pagamentos.pix;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class PixProviderRegistry {

    private final Map<String, PixProviderPort> providers;
    private final PagamentosProperties properties;
    private final PagamentosEnvironmentGuard environmentGuard;

    public PixProviderRegistry(
            List<PixProviderPort> providerList,
            PagamentosProperties properties,
            PagamentosEnvironmentGuard environmentGuard) {
        this.providers = providerList.stream()
                .collect(Collectors.toMap(
                        p -> environmentGuard.normalizeProvider(p.getProviderCode(), "sandbox"),
                        Function.identity()));
        this.properties = properties;
        this.environmentGuard = environmentGuard;
    }

    public PixProviderPort resolve(String requestedProvider) {
        String code = environmentGuard.normalizeProvider(
                requestedProvider,
                environmentGuard.normalizeProvider(properties.getPix().getProvider(), PixSandboxSimulatorAdapter.PROVIDER_CODE));
        if (PixSandboxSimulatorAdapter.PROVIDER_CODE.equals(code)) {
            environmentGuard.assertSandboxAllowed("PIX");
        }
        PixProviderPort port = providers.get(code);
        if (port == null) {
            throw new IllegalArgumentException("Provedor PIX nao registrado: " + code);
        }
        return port;
    }
}
