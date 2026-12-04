package com.apexgestor.comercial.crediario;

import java.math.BigDecimal;

/**
 * Porta plugavel para consulta a bureaus de credito externos (SPC Brasil, Serasa Experian, Boa Vista).
 *
 * Conformidade LGPD (Lei 13.709/2018):
 * - Base legal padrao: Art. 7, inciso X ("para a protecao do credito") ou Art. 7, inciso V ("execucao de contrato").
 * - Toda consulta deve registrar a base legal e nao deve expor o CPF/CNPJ integral em logs de auditoria.
 */
public interface CreditBureauPort {

    record ConsultaCreditoCommand(
            Long empresaId,
            Long filialId,
            Long clienteId,
            String documentoCpfCnpj,
            BigDecimal valorPretendido,
            String baseLegalLgpd) {
    }

    record ConsultaCreditoResult(
            String providerCode,
            AnaliseCreditoStatus status,
            Integer score,
            BigDecimal limiteSugerido,
            boolean possuiRestricoes,
            String baseLegalLgpd,
            String resumoConsulta) {
    }

    String getProviderCode();

    ConsultaCreditoResult consultar(ConsultaCreditoCommand command);
}
