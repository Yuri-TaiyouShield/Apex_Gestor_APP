package com.apexgestor.pagamentos.boleto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Calculadora oficial FEBRABAN de Fator de Vencimento (incluindo reset 22/02/2025),
 * Mod-10, Mod-11, Codigo de Barras (44 digitos) e Linha Digitavel (47 digitos).
 */
@Component
public class FebrabanCodigoBarrasCalculator {

    private static final LocalDate BASE_1997 = LocalDate.of(1997, 10, 7);
    private static final LocalDate RESET_2025 = LocalDate.of(2025, 2, 22);
    private static final String MOEDA_BRL = "9";

    public record ResultadoCodigoBarras(
            String codigoBarras44,
            String linhaDigitavel47,
            String linhaDigitavelFormatada,
            String fatorVencimento) {
    }

    public ResultadoCodigoBarras calcular(
            String codigoBanco,
            LocalDate dataVencimento,
            BigDecimal valorNominal,
            String campoLivre25) {
        String banco = onlyDigits(codigoBanco);
        if (banco.length() != 3) {
            throw new IllegalArgumentException("Codigo do banco deve ter 3 digitos.");
        }
        String campoLivre = onlyDigits(campoLivre25);
        if (campoLivre.length() != 25) {
            throw new IllegalArgumentException("Campo livre FEBRABAN deve ter exatamente 25 digitos.");
        }
        if (dataVencimento == null) {
            throw new IllegalArgumentException("Data de vencimento obrigatoria.");
        }
        if (valorNominal == null || valorNominal.signum() <= 0) {
            throw new IllegalArgumentException("Valor nominal do boleto deve ser positivo.");
        }

        String fator = calcularFatorVencimento(dataVencimento);
        long centavos = valorNominal.setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValueExact();
        if (centavos > 9_999_999_999L) {
            throw new IllegalArgumentException("Valor nominal excede o limite de 10 digitos do codigo de barras FEBRABAN.");
        }
        String valor10 = String.format(Locale.ROOT, "%010d", centavos);

        String semDv = banco + MOEDA_BRL + fator + valor10 + campoLivre;
        int dvGeral = calcularDvMod11CodigoBarras(semDv);
        String codigoBarras44 = banco + MOEDA_BRL + dvGeral + fator + valor10 + campoLivre;

        String campo1Base = codigoBarras44.substring(0, 4) + codigoBarras44.substring(19, 24);
        String campo1 = campo1Base + calcularDvMod10(campo1Base);

        String campo2Base = codigoBarras44.substring(24, 34);
        String campo2 = campo2Base + calcularDvMod10(campo2Base);

        String campo3Base = codigoBarras44.substring(34, 44);
        String campo3 = campo3Base + calcularDvMod10(campo3Base);

        String campo4 = String.valueOf(dvGeral);
        String campo5 = fator + valor10;

        String linha47 = campo1 + campo2 + campo3 + campo4 + campo5;
        String formatada = String.format(
                "%s.%s %s.%s %s.%s %s %s",
                campo1.substring(0, 5),
                campo1.substring(5),
                campo2.substring(0, 5),
                campo2.substring(5),
                campo3.substring(0, 5),
                campo3.substring(5),
                campo4,
                campo5);

        return new ResultadoCodigoBarras(codigoBarras44, linha47, formatada, fator);
    }

    public String calcularFatorVencimento(LocalDate dataVencimento) {
        if (!dataVencimento.isBefore(RESET_2025)) {
            long days = ChronoUnit.DAYS.between(RESET_2025, dataVencimento);
            int fator = 1000 + (int) (days % 9000);
            return String.format(Locale.ROOT, "%04d", fator);
        }
        if (dataVencimento.isBefore(BASE_1997)) {
            throw new IllegalArgumentException("Data de vencimento anterior a 07/10/1997 nao suportada.");
        }
        long days = ChronoUnit.DAYS.between(BASE_1997, dataVencimento);
        return String.format(Locale.ROOT, "%04d", days);
    }

    public int calcularDvMod10(String digits) {
        String clean = onlyDigits(digits);
        int soma = 0;
        int multiplicador = 2;
        for (int i = clean.length() - 1; i >= 0; i--) {
            int d = clean.charAt(i) - '0';
            int prod = d * multiplicador;
            if (prod > 9) {
                prod = (prod / 10) + (prod % 10);
            }
            soma += prod;
            multiplicador = (multiplicador == 2) ? 1 : 2;
        }
        return (10 - (soma % 10)) % 10;
    }

    public int calcularDvMod11CodigoBarras(String base43) {
        String clean = onlyDigits(base43);
        if (clean.length() != 43) {
            throw new IllegalArgumentException("Base para Mod-11 do codigo de barras deve ter 43 digitos.");
        }
        int soma = 0;
        int peso = 2;
        for (int i = clean.length() - 1; i >= 0; i--) {
            int d = clean.charAt(i) - '0';
            soma += d * peso;
            peso = (peso == 9) ? 2 : peso + 1;
        }
        int resto = soma % 11;
        int dv = 11 - resto;
        if (dv == 0 || dv == 10 || dv == 11) {
            return 1;
        }
        return dv;
    }

    public int calcularDvMod11Padrao(String digits) {
        String clean = onlyDigits(digits);
        int soma = 0;
        int peso = 2;
        for (int i = clean.length() - 1; i >= 0; i--) {
            int d = clean.charAt(i) - '0';
            soma += d * peso;
            peso = (peso == 9) ? 2 : peso + 1;
        }
        int resto = soma % 11;
        int dv = 11 - resto;
        return dv >= 10 ? 0 : dv;
    }

    public boolean validarCodigoBarras(String codigoBarras) {
        String clean = onlyDigits(codigoBarras);
        if (clean.length() != 44) {
            return false;
        }
        String base43 = clean.substring(0, 4) + clean.substring(5);
        int informedDv = clean.charAt(4) - '0';
        return calcularDvMod11CodigoBarras(base43) == informedDv;
    }

    public boolean validarLinhaDigitavel(String linhaDigitavel) {
        String clean = onlyDigits(linhaDigitavel);
        if (clean.length() != 47) {
            return false;
        }
        String c1Base = clean.substring(0, 9);
        int c1Dv = clean.charAt(9) - '0';
        String c2Base = clean.substring(10, 20);
        int c2Dv = clean.charAt(20) - '0';
        String c3Base = clean.substring(21, 31);
        int c3Dv = clean.charAt(31) - '0';
        if (calcularDvMod10(c1Base) != c1Dv
                || calcularDvMod10(c2Base) != c2Dv
                || calcularDvMod10(c3Base) != c3Dv) {
            return false;
        }
        String reconstructed = clean.substring(0, 4)
                + clean.substring(32, 33)
                + clean.substring(33, 47)
                + clean.substring(4, 9)
                + clean.substring(10, 20)
                + clean.substring(21, 31);
        return validarCodigoBarras(reconstructed);
    }

    public static String padLeftDigits(String raw, int length) {
        String digits = onlyDigits(raw);
        if (digits.length() > length) {
            return digits.substring(digits.length() - length);
        }
        return "0".repeat(length - digits.length()) + digits;
    }

    public static String onlyDigits(String raw) {
        return raw == null ? "" : raw.replaceAll("\\D", "");
    }
}
