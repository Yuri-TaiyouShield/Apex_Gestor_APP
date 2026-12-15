package com.apexgestor.pagamentos.boleto;

import static com.apexgestor.pagamentos.boleto.FebrabanCodigoBarrasCalculator.onlyDigits;
import static com.apexgestor.pagamentos.boleto.FebrabanCodigoBarrasCalculator.padLeftDigits;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Gerador e parser real de arquivos CNAB 400 (FEBRABAN 400 colunas por linha).
 */
@Component
public class Cnab400Processor {

    private static final DateTimeFormatter DDMMYY = DateTimeFormatter.ofPattern("ddMMyy");

    public String gerarRemessa(
            String codigoBanco,
            String nomeBanco,
            String beneficiarioNome,
            String beneficiarioDocumento,
            String agencia,
            String contaCorrente,
            long sequencialArquivo,
            List<BoletoTitulo> titulos) {
        String banco = padLeftDigits(codigoBanco, 3);
        LocalDate hoje = LocalDate.now();
        String docBenef = padLeftDigits(beneficiarioDocumento, 14);
        String tipoInsc = onlyDigits(beneficiarioDocumento).length() <= 11 ? "01" : "02";

        List<String> lines = new ArrayList<>();
        int seq = 1;

        // 0 - Header (400 chars)
        StringBuilder header = blankLine(400);
        put(header, 0, "0");
        put(header, 1, "1");
        put(header, 2, "REMESSA");
        put(header, 9, "01");
        put(header, 11, padRight("COBRANCA", 15));
        put(header, 26, padLeftDigits(agencia, 4));
        put(header, 30, padLeftDigits(contaCorrente, 8));
        put(header, 46, padRight(sanitizeAscii(beneficiarioNome), 30));
        put(header, 76, banco);
        put(header, 79, padRight(sanitizeAscii(nomeBanco), 15));
        put(header, 94, hoje.format(DDMMYY));
        put(header, 100, "MX");
        put(header, 108, padLeftDigits(String.valueOf(sequencialArquivo), 7));
        put(header, 394, padLeftDigits(String.valueOf(seq), 6));
        lines.add(ensure400(header));

        for (BoletoTitulo titulo : titulos) {
            seq++;
            StringBuilder det = blankLine(400);
            put(det, 0, "1");
            put(det, 1, tipoInsc);
            put(det, 3, docBenef);
            put(det, 17, padLeftDigits(agencia, 4));
            put(det, 21, padLeftDigits(contaCorrente, 8));
            put(det, 37, padRight(titulo.getNumeroDocumento(), 25));
            put(det, 62, padRight(titulo.getNossoNumero(), 15));
            put(det, 107, padLeftDigits(titulo.getCarteira(), 1));
            put(det, 108, "01");
            put(det, 110, padRight(titulo.getNumeroDocumento(), 10));
            put(det, 120, titulo.getDataVencimento().format(DDMMYY));
            put(det, 126, formatMoney13(titulo.getValorNominal()));
            put(det, 139, banco);
            put(det, 147, "01");
            put(det, 149, "N");
            put(det, 150, titulo.getDataEmissao().format(DDMMYY));
            put(det, 160, formatMoney13(titulo.getValorJurosMoraDia()));
            String docPag = onlyDigits(titulo.getPagadorDocumento());
            put(det, 218, docPag.length() <= 11 ? "01" : "02");
            put(det, 220, padLeftDigits(docPag, 14));
            put(det, 274, padRight(sanitizeAscii(titulo.getPagadorNome()), 40));
            put(det, 394, padLeftDigits(String.valueOf(seq), 6));
            lines.add(ensure400(det));
        }

        seq++;
        StringBuilder trailer = blankLine(400);
        put(trailer, 0, "9");
        put(trailer, 394, padLeftDigits(String.valueOf(seq), 6));
        lines.add(ensure400(trailer));

        return String.join("\n", lines);
    }

    public List<Cnab240Processor.RetornoRegistro> parseRetorno(String conteudo) {
        if (conteudo == null || conteudo.isBlank()) {
            throw new IllegalArgumentException("Conteudo CNAB 400 de retorno vazio.");
        }
        String[] rawLines = conteudo.replace("\r\n", "\n").replace("\r", "\n").split("\n");
        List<Cnab240Processor.RetornoRegistro> registros = new ArrayList<>();

        for (String raw : rawLines) {
            if (raw.isBlank()) {
                continue;
            }
            if (raw.length() < 400) {
                throw new IllegalArgumentException(
                        "Linha CNAB 400 invalida com comprimento " + raw.length() + " (esperado >= 400).");
            }
            String line = raw.substring(0, 400);
            if (line.charAt(0) != '1') {
                continue;
            }
            String nossoNumero = line.substring(62, 77).trim();
            String ocorrencia = line.substring(108, 110).trim();
            LocalDate dataOcorrencia = parseDate6(line.substring(110, 116));
            BigDecimal valorNominal = parseMoney13(line.substring(126, 139));
            BigDecimal valorPago = parseMoney13(line.substring(253, 266));
            if (valorPago.signum() == 0 && ("06".equals(ocorrencia) || "15".equals(ocorrencia) || "17".equals(ocorrencia))) {
                valorPago = valorNominal;
            }
            String motivo = line.substring(318, 328).trim();
            registros.add(new Cnab240Processor.RetornoRegistro(
                    nossoNumero, ocorrencia, valorPago, dataOcorrencia, motivo));
        }
        return registros;
    }

    private StringBuilder blankLine(int len) {
        return new StringBuilder(" ".repeat(len));
    }

    private void put(StringBuilder sb, int start, String value) {
        if (value == null) {
            return;
        }
        for (int i = 0; i < value.length() && (start + i) < sb.length(); i++) {
            sb.setCharAt(start + i, value.charAt(i));
        }
    }

    private String ensure400(StringBuilder sb) {
        return sb.length() > 400 ? sb.substring(0, 400) : sb.toString();
    }

    private String formatMoney13(BigDecimal value) {
        long cents = (value == null ? BigDecimal.ZERO : value)
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValue();
        return padLeftDigits(String.valueOf(Math.max(0L, cents)), 13);
    }

    private BigDecimal parseMoney13(String raw) {
        String digits = onlyDigits(raw);
        if (digits.isBlank()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal(digits).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
    }

    private LocalDate parseDate6(String raw) {
        String digits = onlyDigits(raw);
        if (digits.length() != 6 || "000000".equals(digits)) {
            return LocalDate.now();
        }
        return LocalDate.parse(digits, DDMMYY);
    }

    private String padRight(String value, int length) {
        String safe = value == null ? "" : value;
        if (safe.length() >= length) {
            return safe.substring(0, length);
        }
        return safe + " ".repeat(length - safe.length());
    }

    private String sanitizeAscii(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9 ./-]", " ")
                .trim()
                .toUpperCase(Locale.ROOT);
    }
}
