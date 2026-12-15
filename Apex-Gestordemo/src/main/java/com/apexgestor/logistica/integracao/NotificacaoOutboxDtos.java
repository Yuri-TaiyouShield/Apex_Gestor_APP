package com.apexgestor.logistica.integracao;

import java.time.LocalDateTime;
import java.util.Map;

public final class NotificacaoOutboxDtos {

    private NotificacaoOutboxDtos() {
    }

    public record EnfileirarNotificacaoCommand(
            Long empresaId,
            Long filialId,
            NotificacaoLogisticaEventoTipo eventoTipo,
            String referenciaTipo,
            Long referenciaId,
            String emailDestinatario,
            String telefoneDestinatario,
            String assunto,
            String mensagem,
            Map<String, Object> payload,
            String baseIdempotencyKey) {
    }

    public record OutboxDispatchRequestedEvent(Long outboxId) {
    }

    public record NotificacaoOutboxResponse(
            Long id,
            NotificacaoLogisticaEventoTipo eventoTipo,
            NotificacaoLogisticaCanal canal,
            String referenciaTipo,
            Long referenciaId,
            String destinatario,
            String assunto,
            String payloadJson,
            NotificacaoOutboxStatus status,
            int tentativas,
            LocalDateTime proximaTentativaEm,
            String ultimoErro,
            LocalDateTime enviadaEm,
            LocalDateTime criadoEm) {

        public static NotificacaoOutboxResponse from(LogisticaNotificacaoOutbox e) {
            return new NotificacaoOutboxResponse(
                    e.getIdLogisticaNotificacaoOutbox(),
                    e.getEventoTipo(),
                    e.getCanal(),
                    e.getReferenciaTipo(),
                    e.getReferenciaId(),
                    e.getDestinatario(),
                    e.getAssunto(),
                    e.getPayloadJson(),
                    e.getStatus(),
                    e.getTentativas(),
                    e.getProximaTentativaEm(),
                    e.getUltimoErro(),
                    e.getEnviadaEm(),
                    e.getCriadoEm());
        }
    }
}
