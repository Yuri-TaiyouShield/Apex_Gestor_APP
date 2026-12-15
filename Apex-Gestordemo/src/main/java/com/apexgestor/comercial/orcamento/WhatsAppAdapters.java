package com.apexgestor.comercial.orcamento;

import com.apexgestor.comercial.config.ComercialEnvironmentGuard;
import com.apexgestor.comercial.config.ComercialProperties;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Implementacoes oficiais do WhatsAppProviderPort (Meta Cloud API contract + sandbox dev/test).
 */
@Component
public class WhatsAppAdapters {

    private final Map<String, WhatsAppProviderPort> providers;
    private final ComercialProperties properties;
    private final ComercialEnvironmentGuard environmentGuard;

    public WhatsAppAdapters(
            ComercialProperties properties,
            ComercialEnvironmentGuard environmentGuard) {
        List<WhatsAppProviderPort> list = List.of(
                new WhatsAppCloudApiContract(properties),
                new WhatsAppSandboxAdapter(environmentGuard));
        this.providers = list.stream()
                .collect(Collectors.toMap(
                        p -> environmentGuard.normalizeProvider(p.getProviderCode(), "sandbox"),
                        Function.identity()));
        this.properties = properties;
        this.environmentGuard = environmentGuard;
    }

    public WhatsAppProviderPort resolve(String requested) {
        String code = environmentGuard.normalizeProvider(
                requested,
                environmentGuard.normalizeProvider(
                        properties.getOrcamento().getWhatsappProvider(),
                        WhatsAppSandboxAdapter.PROVIDER_CODE));
        if (WhatsAppSandboxAdapter.PROVIDER_CODE.equals(code)) {
            environmentGuard.assertSandboxAllowed("WhatsApp");
        }
        WhatsAppProviderPort port = providers.get(code);
        if (port == null) {
            throw new IllegalArgumentException("Provedor WhatsApp nao registrado: " + code);
        }
        return port;
    }

    /**
     * Contrato oficial Meta WhatsApp Cloud API (POST /{phoneNumberId}/messages).
     */
    public static final class WhatsAppCloudApiContract implements WhatsAppProviderPort {

        public static final String PROVIDER_CODE = "cloud-api";
        private final ComercialProperties properties;

        public WhatsAppCloudApiContract(ComercialProperties properties) {
            this.properties = properties;
        }

        @Override
        public String getProviderCode() {
            return PROVIDER_CODE;
        }

        @Override
        public EnviarMensagemResult enviarProposta(EnviarMensagemCommand command) {
            String phoneNumberId = properties.getOrcamento().getWhatsappPhoneNumberId();
            String token = properties.getOrcamento().getWhatsappBearerToken();
            if (phoneNumberId == null || phoneNumberId.isBlank() || token == null || token.isBlank()) {
                throw new IllegalStateException(
                        "WhatsApp Cloud API nao configurada: defina apex.comercial.orcamento.whatsapp-phone-number-id "
                                + "e apex.comercial.orcamento.whatsapp-bearer-token.");
            }
            throw new IllegalStateException(
                    "Despacho Meta Graph API (" + properties.getOrcamento().getWhatsappGraphApiUrl()
                            + "/" + phoneNumberId + "/messages) requer conectividade externa autorizada.");
        }
    }

    /**
     * Simulador dev/test bloqueado em producao.
     */
    public static final class WhatsAppSandboxAdapter implements WhatsAppProviderPort {

        public static final String PROVIDER_CODE = "sandbox";
        private final ComercialEnvironmentGuard environmentGuard;

        public WhatsAppSandboxAdapter(ComercialEnvironmentGuard environmentGuard) {
            this.environmentGuard = environmentGuard;
        }

        @Override
        public String getProviderCode() {
            return PROVIDER_CODE;
        }

        @Override
        public EnviarMensagemResult enviarProposta(EnviarMensagemCommand command) {
            environmentGuard.assertSandboxAllowed("WhatsApp");
            if (command.telefoneE164() == null || command.telefoneE164().replaceAll("\\D", "").length() < 10) {
                throw new IllegalArgumentException("Telefone do cliente invalido para envio via WhatsApp.");
            }
            return new EnviarMensagemResult(
                    PROVIDER_CODE,
                    "wamid.sandbox." + UUID.randomUUID().toString().replace("-", "").substring(0, 16),
                    "SENT_SANDBOX");
        }
    }
}
