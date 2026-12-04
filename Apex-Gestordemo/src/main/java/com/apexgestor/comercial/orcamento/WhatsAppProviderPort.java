package com.apexgestor.comercial.orcamento;

/**
 * Porta oficial para envio de propostas comerciais via WhatsApp Business Cloud API (Meta Graph API).
 * Proibido uso de automacao nao oficial, scraping ou clientes WhatsApp Web headless.
 */
public interface WhatsAppProviderPort {

    record EnviarMensagemCommand(
            Long empresaId,
            Long filialId,
            String telefoneE164,
            String nomeDestinatario,
            String numeroOrcamento,
            String mensagemTexto,
            String templateName) {
    }

    record EnviarMensagemResult(
            String providerCode,
            String mensagemId,
            String status) {
    }

    String getProviderCode();

    EnviarMensagemResult enviarProposta(EnviarMensagemCommand command);
}
