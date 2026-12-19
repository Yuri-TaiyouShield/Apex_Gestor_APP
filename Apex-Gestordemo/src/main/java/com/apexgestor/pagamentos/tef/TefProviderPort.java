package com.apexgestor.pagamentos.tef;

import java.math.BigDecimal;

/**
 * Porta plugavel para comunicacao com Pinpad / Gateway TEF (SiTef, PayGo, Stone TEF, etc.).
 */
public interface TefProviderPort {

    record AutorizarCommand(
            TefTransacao transacao,
            String nsuHostInformado,
            String nsuSitefInformado,
            String codigoAutorizacaoInformado,
            String bandeiraInformada,
            String redeAdquirente,
            String ultimosDigitosCartao,
            boolean simularNegacao,
            boolean simularFalhaComunicacao,
            String motivoNegacao) {
    }

    record AutorizarResult(
            String providerCode,
            TefStatus status,
            boolean pendenciaComunicacao,
            String nsuHost,
            String nsuSitef,
            String bandeira,
            String codigoAutorizacao,
            String redeAdquirente,
            String ultimosDigitosCartao,
            String codigoRetorno,
            String mensagemRetorno,
            String comprovanteCliente,
            String comprovanteEstabelecimento) {
    }

    record CancelarCommand(
            TefTransacao transacao,
            BigDecimal valorCancelar,
            String motivo) {
    }

    record CancelarResult(
            TefStatus statusResultante,
            String codigoRetorno,
            String mensagemRetorno,
            String comprovanteCancelamento) {
    }

    String getProviderCode();

    AutorizarResult autorizar(AutorizarCommand command);

    AutorizarResult consultarPendencia(TefTransacao transacao);

    CancelarResult cancelar(CancelarCommand command);
}
