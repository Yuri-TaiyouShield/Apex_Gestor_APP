package com.apexgestor.logistica.ports;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Porta V2+ para integracao com transportadoras terceiras (cotacao, despacho, rastreio e etiqueta externa).
 */
public interface CarrierIntegrationPort {

    record DespachoTransportadoraCommand(
            Long empresaId,
            Long filialId,
            Long ordemEntregaId,
            String numeroOrdem,
            String cepDestino,
            BigDecimal pesoKg,
            BigDecimal volumeM3,
            int volumes) {
    }

    record DespachoTransportadoraResult(
            String carrierCode,
            String codigoRastreioExterno,
            String statusExterno) {
    }

    String getCarrierCode();

    boolean isEnabled();

    Optional<DespachoTransportadoraResult> despachar(DespachoTransportadoraCommand command);
}
