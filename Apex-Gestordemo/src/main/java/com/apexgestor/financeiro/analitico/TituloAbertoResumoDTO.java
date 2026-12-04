package com.apexgestor.financeiro.analitico;

import java.math.BigDecimal;

/**
 * Projecao leve para calculo exato de saldo em aberto de titulos por filial sem carregar entidades completas.
 */
public record TituloAbertoResumoDTO(
        Long filialId,
        BigDecimal saldo,
        BigDecimal valorBase,
        BigDecimal valorPago) {

    public BigDecimal calcularSaldoAberto() {
        if (saldo != null && saldo.compareTo(BigDecimal.ZERO) > 0) {
            return saldo;
        }
        BigDecimal base = valorBase == null ? BigDecimal.ZERO : valorBase;
        BigDecimal pago = valorPago == null ? BigDecimal.ZERO : valorPago;
        return base.subtract(pago).max(BigDecimal.ZERO);
    }
}
