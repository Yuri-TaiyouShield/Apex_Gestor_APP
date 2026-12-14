package com.apexgestor.logistica.integracao;

public enum NotificacaoOutboxStatus {
    PENDENTE,
    ENVIADA,
    FALHA,
    DEAD_LETTER,
    IGNORADA_SEM_INTEGRACAO
}
