package com.apexgestor.logistica.ordem;

public enum OrdemEntregaStatus {
    PENDENTE,
    AGENDADA,
    EM_SEPARACAO,
    SEPARADA,
    AGUARDANDO_CARREGAMENTO,
    CARREGADA,
    EM_TRANSPORTE,
    CHEGADA_DESTINO,
    PARCIALMENTE_ENTREGUE,
    ENTREGUE,
    NAO_REALIZADA,
    EM_RETORNO,
    REAGENDADA,
    CANCELADA
}
