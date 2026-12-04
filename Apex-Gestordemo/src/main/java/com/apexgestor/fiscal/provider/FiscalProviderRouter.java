package com.apexgestor.fiscal.provider;

import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ProvedorFiscalTipo;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Roteador de provedores fiscais com bloqueio fail-closed contra simulacao em producao.
 */
@Component
public class FiscalProviderRouter {

    private final Map<ProvedorFiscalTipo, FiscalProviderPort> adapters = new EnumMap<>(ProvedorFiscalTipo.class);
    private final Environment environment;

    public FiscalProviderRouter(List<FiscalProviderPort> ports, Environment environment) {
        this.environment = environment;
        for (FiscalProviderPort port : ports) {
            adapters.put(port.getTipo(), port);
        }
    }

    public FiscalProviderPort resolve(ProvedorFiscalTipo tipo, AmbienteFiscal ambiente) {
        ProvedorFiscalTipo effective = tipo == null ? ProvedorFiscalTipo.SEFAZ_NATIVO : tipo;
        if (effective == ProvedorFiscalTipo.HOMOLOGACAO_SIMULADA) {
            if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException("Provedor HOMOLOGACAO_SIMULADA proibido no perfil prod.");
            }
            if (ambiente == AmbienteFiscal.PRODUCAO) {
                throw new IllegalStateException("Provedor HOMOLOGACAO_SIMULADA proibido quando ambiente=PRODUCAO.");
            }
        }
        FiscalProviderPort port = adapters.get(effective);
        if (port == null) {
            throw new IllegalStateException("Provedor fiscal nao registrado: " + effective);
        }
        return port;
    }
}
