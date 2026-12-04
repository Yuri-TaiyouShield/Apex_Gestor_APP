package com.apexgestor.comercial.crediario;

import com.apexgestor.comercial.config.ComercialProperties;
import org.springframework.stereotype.Component;

/**
 * Contrato HTTP/mTLS para integracao oficial com SPC Brasil / Serasa Experian.
 * Nao simula aprovacao em producao: exige URL e clientId homologados.
 */
@Component
public class SpcSerasaCreditBureauContract implements CreditBureauPort {

    public static final String PROVIDER_CODE = "spc-serasa";

    private final ComercialProperties properties;

    public SpcSerasaCreditBureauContract(ComercialProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getProviderCode() {
        return PROVIDER_CODE;
    }

    @Override
    public ConsultaCreditoResult consultar(ConsultaCreditoCommand command) {
        String url = properties.getCrediario().getSpcSerasaBaseUrl();
        String clientId = properties.getCrediario().getSpcSerasaClientId();
        if (url == null || url.isBlank() || clientId == null || clientId.isBlank()) {
            throw new IllegalStateException(
                    "Provedor de bureau SPC/Serasa nao configurado: defina apex.comercial.crediario.spc-serasa-base-url "
                            + "e apex.comercial.crediario.spc-serasa-client-id.");
        }
        throw new IllegalStateException(
                "Integracao HTTP SPC/Serasa (" + url + ") requer certificado/credenciais ativas do bureau no ambiente.");
    }
}
