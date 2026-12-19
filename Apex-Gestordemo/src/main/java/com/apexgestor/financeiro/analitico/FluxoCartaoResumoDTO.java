package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao agregada de recebiveis de cartao (total bruto e total antecipado) para o painel de fluxo de caixa.
 */
public record FluxoCartaoResumoDTO(
        BigDecimal totalBrutoCartao,
        BigDecimal totalAntecipadoCartao) {

    public FluxoCartaoResumoDTO {
        totalBrutoCartao = totalBrutoCartao == null ? BigDecimal.ZERO : totalBrutoCartao;
        totalAntecipadoCartao = totalAntecipadoCartao == null ? BigDecimal.ZERO : totalAntecipadoCartao;
    }
}
