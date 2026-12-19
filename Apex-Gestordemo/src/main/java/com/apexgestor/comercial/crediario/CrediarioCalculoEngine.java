package com.apexgestor.comercial.crediario;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Motor financeiro e regulatorio do Crediario Proprio.
 * Aplica limites legais do CDC Art. 52 par. 1 (multa maxima de 2%) e juros de mora de ate 1% a.m. (pro-rata die).
 */
@Component
public class CrediarioCalculoEngine {

    public static final BigDecimal MULTA_ATRASO_MAX_PCT = new BigDecimal("2.0000");
    public static final BigDecimal JUROS_MORA_MAX_MENSAL_PCT = new BigDecimal("1.0000");
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal TRINTA = new BigDecimal("30");

    public record ParcelaGerada(int numero, LocalDate vencimento, BigDecimal valor) {
    }

    public record EncargosAtraso(
            long diasAtraso,
            BigDecimal valorMulta,
            BigDecimal valorJurosMora,
            BigDecimal valorAtualizado) {
    }

    public void validarParametrosLegais(BigDecimal jurosMoraMensalPct, BigDecimal multaAtrasoPct) {
        if (multaAtrasoPct != null) {
            if (multaAtrasoPct.signum() < 0) {
                throw new IllegalArgumentException("Multa de atraso nao pode ser negativa.");
            }
            if (multaAtrasoPct.compareTo(MULTA_ATRASO_MAX_PCT) > 0) {
                throw new IllegalArgumentException(
                        "Multa de atraso excede o teto legal de 2% previsto no Art. 52, par. 1 do CDC.");
            }
        }
        if (jurosMoraMensalPct != null) {
            if (jurosMoraMensalPct.signum() < 0) {
                throw new IllegalArgumentException("Juros de mora nao podem ser negativos.");
            }
            if (jurosMoraMensalPct.compareTo(JUROS_MORA_MAX_MENSAL_PCT) > 0) {
                throw new IllegalArgumentException(
                        "Juros de mora mensais excedem o limite legal padrao de 1% a.m.");
            }
        }
    }

    public List<ParcelaGerada> gerarCronograma(
            BigDecimal valorFinanciado,
            int quantidadeParcelas,
            BigDecimal taxaJurosMensalPct,
            LocalDate primeiroVencimento) {
        if (valorFinanciado == null || valorFinanciado.signum() <= 0) {
            throw new IllegalArgumentException("Valor financiado deve ser positivo.");
        }
        if (quantidadeParcelas < 1 || quantidadeParcelas > 60) {
            throw new IllegalArgumentException("Quantidade de parcelas deve estar entre 1 e 60.");
        }
        if (primeiroVencimento == null) {
            throw new IllegalArgumentException("Primeiro vencimento obrigatorio.");
        }

        BigDecimal taxa = taxaJurosMensalPct == null ? BigDecimal.ZERO : taxaJurosMensalPct;
        if (taxa.signum() < 0) {
            throw new IllegalArgumentException("Taxa de juros mensal nao pode ser negativa.");
        }

        BigDecimal valorTotalContrato;
        if (taxa.signum() == 0) {
            valorTotalContrato = valorFinanciado.setScale(2, RoundingMode.HALF_UP);
        } else {
            double i = taxa.divide(CEM, MathContext.DECIMAL64).doubleValue();
            double factor = (i * Math.pow(1.0 + i, quantidadeParcelas)) / (Math.pow(1.0 + i, quantidadeParcelas) - 1.0);
            BigDecimal parcelaPrice = valorFinanciado
                    .multiply(BigDecimal.valueOf(factor))
                    .setScale(2, RoundingMode.HALF_UP);
            valorTotalContrato = parcelaPrice.multiply(BigDecimal.valueOf(quantidadeParcelas))
                    .setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal baseParcela = valorTotalContrato
                .divide(BigDecimal.valueOf(quantidadeParcelas), 2, RoundingMode.DOWN);
        BigDecimal somaBase = baseParcela.multiply(BigDecimal.valueOf(quantidadeParcelas));
        BigDecimal diferencaCentavos = valorTotalContrato.subtract(somaBase);

        List<ParcelaGerada> parcelas = new ArrayList<>(quantidadeParcelas);
        for (int n = 1; n <= quantidadeParcelas; n++) {
            BigDecimal valor = baseParcela;
            if (n == quantidadeParcelas) {
                valor = valor.add(diferencaCentavos);
            }
            parcelas.add(new ParcelaGerada(
                    n,
                    primeiroVencimento.plusMonths(n - 1L),
                    valor.setScale(2, RoundingMode.HALF_UP)));
        }
        return parcelas;
    }

    public EncargosAtraso calcularEncargos(
            CrediarioParcela parcela,
            CrediarioContrato contrato,
            LocalDate dataReferencia) {
        LocalDate ref = dataReferencia != null ? dataReferencia : LocalDate.now();
        BigDecimal saldo = parcela.getSaldoDevedor() != null ? parcela.getSaldoDevedor() : BigDecimal.ZERO;
        if (saldo.signum() <= 0 || !ref.isAfter(parcela.getDataVencimento())) {
            return new EncargosAtraso(0L, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), saldo.setScale(2, RoundingMode.HALF_UP));
        }

        long dias = ChronoUnit.DAYS.between(parcela.getDataVencimento(), ref);
        BigDecimal multaPct = contrato.getMultaAtraso() != null
                ? contrato.getMultaAtraso().min(MULTA_ATRASO_MAX_PCT)
                : MULTA_ATRASO_MAX_PCT;
        BigDecimal jurosMesPct = contrato.getJurosMora() != null
                ? contrato.getJurosMora().min(JUROS_MORA_MAX_MENSAL_PCT)
                : JUROS_MORA_MAX_MENSAL_PCT;

        BigDecimal multa = saldo.multiply(multaPct)
                .divide(CEM, 2, RoundingMode.HALF_UP);
        BigDecimal juros = saldo.multiply(jurosMesPct)
                .multiply(BigDecimal.valueOf(dias))
                .divide(CEM.multiply(TRINTA), 2, RoundingMode.HALF_UP);

        BigDecimal atualizado = saldo.add(multa).add(juros).setScale(2, RoundingMode.HALF_UP);
        return new EncargosAtraso(dias, multa, juros, atualizado);
    }
}
