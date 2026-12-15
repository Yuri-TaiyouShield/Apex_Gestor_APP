package com.apexgestor.logistica.ports;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Estrategia padrao V1 de roteirizacao: preserva a sequencia manual definida pelo despachante
 * para entrega (FIFO) e calcula automaticamente a ordem inversa para carregamento (LIFO).
 */
@Component
public class ManualSequenceStrategy implements RouteOptimizationPort {

    public static final String STRATEGY_CODE = "MANUAL_FIFO_LIFO";

    @Override
    public String getStrategyCode() {
        return STRATEGY_CODE;
    }

    @Override
    public List<SequencedStop> sequenciarParadas(Long empresaId, Long filialId, List<StopCandidate> paradas) {
        if (paradas == null || paradas.isEmpty()) {
            return List.of();
        }
        List<StopCandidate> ordered = paradas.stream()
                .sorted(Comparator.comparingInt(StopCandidate::sequenciaAtual)
                        .thenComparingInt(StopCandidate::prioridade)
                        .thenComparing(StopCandidate::ordemEntregaId, Comparator.nullsLast(Long::compareTo)))
                .toList();

        int total = ordered.size();
        List<SequencedStop> result = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            int fifo = i + 1;
            int lifo = total - i;
            result.add(new SequencedStop(ordered.get(i).ordemEntregaId(), fifo, lifo));
        }
        return result;
    }
}
