package com.apexgestor.logistica.ports;

import java.math.BigDecimal;
import java.util.List;

/**
 * Porta V2+ para roteirizacao e sequenciamento de paradas de entrega (FIFO entrega / LIFO carregamento).
 */
public interface RouteOptimizationPort {

    record StopCandidate(
            Long ordemEntregaId,
            int sequenciaAtual,
            int prioridade,
            String cep,
            BigDecimal latitude,
            BigDecimal longitude) {
    }

    record SequencedStop(
            Long ordemEntregaId,
            int sequenciaEntregaFifo,
            int ordemCarregamentoLifo) {
    }

    String getStrategyCode();

    List<SequencedStop> sequenciarParadas(Long empresaId, Long filialId, List<StopCandidate> paradas);
}
