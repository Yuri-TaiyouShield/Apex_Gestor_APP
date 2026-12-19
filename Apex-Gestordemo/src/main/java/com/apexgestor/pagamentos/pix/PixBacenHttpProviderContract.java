package com.apexgestor.pagamentos.pix;

import com.apexgestor.pagamentos.config.PagamentosProperties;
import org.springframework.stereotype.Component;

/**
 * Contrato HTTP/mTLS para API Pix padrao BACEN (PUT /cob/{txid}, GET /cob/{txid}, PUT /pix/{e2eId}/devolucao/{id}).
 * Nao simula aprovacoes em producao: exige URL base e credenciais mTLS configuradas.
 */
@Component
public class PixBacenHttpProviderContract implements PixProviderPort {

    public static final String PROVIDER_CODE = "bacen-http";

    private final PagamentosProperties properties;

    public PixBacenHttpProviderContract(PagamentosProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getProviderCode() {
        return PROVIDER_CODE;
    }

    @Override
    public ChargeResult criarCobrancaDinamica(ChargeCommand command) {
        assertConfigured();
        throw new IllegalStateException(
                "Integracao HTTP mTLS BACEN Pix (" + properties.getPix().getApiBaseUrl()
                        + ") requer transporte PKCS#12/OAuth2 ativo no ambiente de execucao.");
    }

    @Override
    public StatusResult consultarCobranca(String txid, PixCobranca cobrancaAtual) {
        assertConfigured();
        throw new IllegalStateException(
                "Consulta HTTP mTLS BACEN Pix requer transporte PKCS#12/OAuth2 ativo no ambiente de execucao.");
    }

    @Override
    public RefundResult solicitarDevolucao(RefundCommand command) {
        assertConfigured();
        throw new IllegalStateException(
                "Devolucao HTTP mTLS BACEN Pix requer transporte PKCS#12/OAuth2 ativo no ambiente de execucao.");
    }

    private void assertConfigured() {
        String baseUrl = properties.getPix().getApiBaseUrl();
        String clientId = properties.getPix().getClientId();
        if (baseUrl == null || baseUrl.isBlank() || clientId == null || clientId.isBlank()) {
            throw new IllegalStateException(
                    "Provedor PIX 'bacen-http' nao configurado: defina apex.pagamentos.pix.api-base-url, "
                            + "apex.pagamentos.pix.client-id e apex.pagamentos.pix.cert-alias.");
        }
    }
}
