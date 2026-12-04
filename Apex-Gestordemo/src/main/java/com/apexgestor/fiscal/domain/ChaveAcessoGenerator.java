package com.apexgestor.fiscal.domain;

import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Gerador e validador oficial da Chave de Acesso NF-e / NFC-e de 44 digitos (MOC SEFAZ + NT 2019.001).
 *
 * <p>Layout: cUF(2) + AAMM(4) + CNPJ(14) + mod(2) + serie(3) + nNF(9) + tpEmis(1) + cNF(8) + cDV(1).
 */
public final class ChaveAcessoGenerator {

    private static final DateTimeFormatter AAMM_FORMATTER = DateTimeFormatter.ofPattern("yyMM");
    private static final SecureRandom RANDOM = new SecureRandom();

    public record ChaveGerada(String chave44, String cNf8, int digitoVerificador) {
    }

    private ChaveAcessoGenerator() {
    }

    public static ChaveGerada gerar(
            String uf,
            LocalDateTime dataEmissao,
            String cnpjEmitente,
            ModeloDocumentoFiscal modelo,
            int serie,
            long numeroNota,
            TipoEmissaoFiscal tipoEmissao) {
        String cUf = UfIbgeRegistry.codigoUf(uf);
        String aamm = (dataEmissao == null ? LocalDateTime.now() : dataEmissao).format(AAMM_FORMATTER);
        String cnpj = normalizeDigits(cnpjEmitente);
        if (cnpj.length() != 14) {
            throw new IllegalArgumentException("CNPJ do emitente deve conter 14 digitos para gerar chave de acesso.");
        }
        if (serie < 0 || serie > 999) {
            throw new IllegalArgumentException("Serie fiscal deve estar entre 0 e 999.");
        }
        if (numeroNota < 1 || numeroNota > 999_999_999L) {
            throw new IllegalArgumentException("Numero da nota fiscal deve estar entre 1 e 999999999.");
        }

        String cNf = gerarCodigoNumericoSeguro(numeroNota);
        String base43 = cUf
                + aamm
                + cnpj
                + modelo.getCodigo()
                + String.format("%03d", serie)
                + String.format("%09d", numeroNota)
                + tipoEmissao.getCodigo()
                + cNf;
        int dv = calcularDvMod11(base43);
        return new ChaveGerada(base43 + dv, cNf, dv);
    }

    public static ChaveGerada gerarComCodigoNumerico(
            String uf,
            LocalDateTime dataEmissao,
            String cnpjEmitente,
            ModeloDocumentoFiscal modelo,
            int serie,
            long numeroNota,
            TipoEmissaoFiscal tipoEmissao,
            String cNf8) {
        String cUf = UfIbgeRegistry.codigoUf(uf);
        String aamm = (dataEmissao == null ? LocalDateTime.now() : dataEmissao).format(AAMM_FORMATTER);
        String cnpj = normalizeDigits(cnpjEmitente);
        String cNf = normalizeDigits(cNf8);
        if (cnpj.length() != 14) {
            throw new IllegalArgumentException("CNPJ do emitente invalido.");
        }
        if (cNf.length() != 8) {
            throw new IllegalArgumentException("Codigo numerico (cNF) deve conter 8 digitos.");
        }
        String base43 = cUf
                + aamm
                + cnpj
                + modelo.getCodigo()
                + String.format("%03d", serie)
                + String.format("%09d", numeroNota)
                + tipoEmissao.getCodigo()
                + cNf;
        int dv = calcularDvMod11(base43);
        return new ChaveGerada(base43 + dv, cNf, dv);
    }

    public static int calcularDvMod11(String chave43) {
        if (chave43 == null || !chave43.matches("\\d{43}")) {
            throw new IllegalArgumentException("Base da chave deve conter exatamente 43 digitos numericos.");
        }
        int soma = 0;
        int peso = 2;
        for (int i = chave43.length() - 1; i >= 0; i--) {
            int digito = chave43.charAt(i) - '0';
            soma += digito * peso;
            peso++;
            if (peso > 9) {
                peso = 2;
            }
        }
        int resto = soma % 11;
        return (resto == 0 || resto == 1) ? 0 : (11 - resto);
    }

    public static boolean isChaveValida(String chave44) {
        if (chave44 == null || !chave44.matches("\\d{44}")) {
            return false;
        }
        int expectedDv = calcularDvMod11(chave44.substring(0, 43));
        int actualDv = chave44.charAt(43) - '0';
        return expectedDv == actualDv;
    }

    private static String gerarCodigoNumericoSeguro(long numeroNota) {
        // NT 2019.001 proibe cNF igual a nNF ou sequencias triviais
        String nNfStr = String.format("%08d", numeroNota % 100_000_000L);
        for (int attempt = 0; attempt < 16; attempt++) {
            int val = 10_000_000 + RANDOM.nextInt(89_999_999);
            String candidate = String.format("%08d", val);
            if (!candidate.equals(nNfStr) && !isSequenciaTrivial(candidate)) {
                return candidate;
            }
        }
        return String.format("%08d", (numeroNota * 7919L + 104729L) % 89_999_999L + 10_000_000L);
    }

    private static boolean isSequenciaTrivial(String cNf) {
        char first = cNf.charAt(0);
        boolean allSame = true;
        for (int i = 1; i < cNf.length(); i++) {
            if (cNf.charAt(i) != first) {
                allSame = false;
                break;
            }
        }
        return allSame || "12345678".equals(cNf) || "87654321".equals(cNf);
    }

    private static String normalizeDigits(String value) {
        return value == null ? "" : value.replaceAll("\\D", "");
    }
}
