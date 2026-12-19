package com.apexgestor.pagamentos.pix;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Porta plugavel para integracao com PSP PIX (BACEN API Pix v2, Efí, MercadoPago, Banco do Brasil, etc.).
 */
public interface PixProviderPort {

    record ChargeCommand(
            Long empresaId,
            Long filialId,
            String txid,
            String chavePix,
            String nomeRecebedor,
            String cidadeRecebedor,
            BigDecimal valor,
            LocalDateTime expiracao,
            String fallbackQrCode) {
    }

    record ChargeResult(
            String providerCode,
            String locationUrl,
            String qrCodeCopiaECola) {
    }

    record StatusResult(
            String providerCode,
            PixStatus status,
            String e2eId,
            String pagadorNome) {
    }

    record RefundCommand(
            Long empresaId,
            Long filialId,
            String txid,
            String e2eId,
            String devolucaoIdExterno,
            BigDecimal valor,
            String motivo) {
    }

    record RefundResult(
            String providerCode,
            String rtrId,
            PixDevolucaoStatus status) {
    }

    String getProviderCode();

    ChargeResult criarCobrancaDinamica(ChargeCommand command);

    StatusResult consultarCobranca(String txid, PixCobranca cobrancaAtual);

    RefundResult solicitarDevolucao(RefundCommand command);
}
