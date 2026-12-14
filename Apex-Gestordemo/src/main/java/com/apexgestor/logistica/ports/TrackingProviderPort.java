package com.apexgestor.logistica.ports;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Porta V2+ para integracao com provedores externos de rastreamento/telemetria veicular
 * (GPS em tempo real, cercas eletronicas e ETA dinamico).
 */
public interface TrackingProviderPort {

    record PosicaoTelemetria(
            String providerCode,
            String veiculoIdentificador,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal velocidadeKmh,
            LocalDateTime capturadoEm) {
    }

    String getProviderCode();

    boolean isConfigured();

    Optional<PosicaoTelemetria> consultarUltimaPosicao(Long empresaId, Long filialId, Long veiculoId);
}
