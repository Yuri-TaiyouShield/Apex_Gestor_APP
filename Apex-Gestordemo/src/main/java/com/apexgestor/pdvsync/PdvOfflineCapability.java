package com.apexgestor.pdvsync;

import java.util.List;
import java.util.Locale;

/**
 * Classificacao legal e operacional de operacoes no PDV/Caixa offline.
 * Nunca promete emissao fiscal offline irrestrita:
 * - OFFLINE_CAPABLE: rascunho local, lookup de catalogo em cache, fila de venda offline com Idempotency-Key e recibo nao fiscal.
 * - ONLINE_ONLY: consulta bureau de credito, confirmacao webhook PIX, autorizacao TEF online, NF-e modelo 55 padrao.
 * - CONTINGENCY_CONDITIONAL: NFC-e tpEmis=9 offline somente quando configuracao A1 + CSC da UF existir na filial.
 */
public enum PdvOfflineCapability {
    OFFLINE_CAPABLE,
    ONLINE_ONLY,
    CONTINGENCY_CONDITIONAL;

    public static List<PdvOfflinePolicyRule> defaultPolicyMatrix() {
        return List.of(
                new PdvOfflinePolicyRule("PDV_DRAFT", OFFLINE_CAPABLE,
                        "Rascunho local de carrinho, descontos e cliente persistido por empresa/filial/operador."),
                new PdvOfflinePolicyRule("CATALOG_LOOKUP", OFFLINE_CAPABLE,
                        "Consulta instantanea de produtos, precos e codigos de barras no cache local."),
                new PdvOfflinePolicyRule("PDV_PRE_VENDA", OFFLINE_CAPABLE,
                        "Enfileiramento de pre-venda offline com UUID Idempotency-Key e validacao server-side na sincronizacao."),
                new PdvOfflinePolicyRule("CASH_RECEIPT", OFFLINE_CAPABLE,
                        "Impressao de comprovante nao fiscal / recibo de caixa em impressora ESC/POS ou simulador."),
                new PdvOfflinePolicyRule("CAIXA_RECEBIMENTO_DINHEIRO", OFFLINE_CAPABLE,
                        "Recebimento em dinheiro enfileirado quando associado a sessao de caixa valida na filial."),
                new PdvOfflinePolicyRule("CONTINGENCIA_NFCE", CONTINGENCY_CONDITIONAL,
                        "NFC-e em contingencia offline (tpEmis=9) permitida SOMENTE com certificado A1 valido e CSC da UF configurados."),
                new PdvOfflinePolicyRule("CREDIT_BUREAU", ONLINE_ONLY,
                        "Consulta de credito / bureau externo exige conectividade online em tempo real."),
                new PdvOfflinePolicyRule("PIX_WEBHOOK_CONFIRMATION", ONLINE_ONLY,
                        "Confirmacao de liquidacao PIX via webhook bancario requer conexao online."),
                new PdvOfflinePolicyRule("TEF_ONLINE_AUTH", ONLINE_ONLY,
                        "Autorizacao de cartao via TEF/Pinpad online requer comunicacao com adquirente."),
                new PdvOfflinePolicyRule("NFE_55_STANDARD", ONLINE_ONLY,
                        "Emissao de NF-e modelo 55 padrao exige autorizacao sincrona junto a SEFAZ.")
        );
    }

    public static PdvOfflineCapability classifyOperation(String operationType) {
        if (operationType == null || operationType.isBlank()) {
            return ONLINE_ONLY;
        }
        String normalized = operationType.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "PDV_DRAFT", "CATALOG_LOOKUP", "PDV_PRE_VENDA", "PDV_VENDA_DIRETA",
                 "CASH_RECEIPT", "CAIXA_RECEBIMENTO", "CAIXA_RECEBIMENTO_DINHEIRO" -> OFFLINE_CAPABLE;
            case "CONTINGENCIA_NFCE", "NFCE_CONTINGENCY_OFFLINE" -> CONTINGENCY_CONDITIONAL;
            case "CREDIT_BUREAU", "PIX_WEBHOOK_CONFIRMATION", "TEF_ONLINE_AUTH", "NFE_55_STANDARD" -> ONLINE_ONLY;
            default -> ONLINE_ONLY;
        };
    }

    public record PdvOfflinePolicyRule(
            String operationType,
            PdvOfflineCapability capability,
            String description) {
    }
}
