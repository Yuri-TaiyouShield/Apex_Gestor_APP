package com.apexgestor.pagamentos.boleto;

import static com.apexgestor.pagamentos.boleto.FebrabanCodigoBarrasCalculator.onlyDigits;
import static com.apexgestor.pagamentos.boleto.FebrabanCodigoBarrasCalculator.padLeftDigits;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Gerador e parser real de arquivos CNAB 240 (FEBRABAN 240 colunas por linha).
 */
@Component
public class Cnab240Processor {

    private static final DateTimeFormatter DDMMYYYY = DateTimeFormatter.ofPattern("ddMMyyyy");
    private static final DateTimeFormatter HHMMSS = DateTimeFormatter.ofPattern("HHmmss");

    public record RetornoRegistro(
            String nossoNumero,
            String codigoOcorrencia,
            BigDecimal valorPago,
            LocalDate dataOcorrencia,
            String motivoRejeicao) {
    }

    public String gerarRemessa(
            String codigoBanco,
            String nomeBanco,
            String beneficiarioNome,
            String beneficiarioDocumento,
            String agencia,
            String contaCorrente,
            String convenio,
            long sequencialArquivo,
            List<BoletoTitulo> titulos) {
        String banco = padLeftDigits(codigoBanco, 3);
        LocalDateTime agora = LocalDateTime.now();
        String docBenef = padLeftDigits(beneficiarioDocumento, 14);
        String tipoInsc = onlyDigits(beneficiarioDocumento).length() <= 11 ? "1" : "2";
        String conv20 = padRight(convenio != null ? convenio : "", 20);
        String ag5 = padLeftDigits(agencia, 5);
        String cc12 = padLeftDigits(contaCorrente, 12);

        List<String> lines = new ArrayList<>();

        // 0 - Header de Arquivo (240 chars)
        StringBuilder hArq = blankLine(240);
        put(hArq, 0, banco);
        put(hArq, 3, "0000");
        put(hArq, 7, "0");
        put(hArq, 17, tipoInsc);
        put(hArq, 18, docBenef);
        put(hArq, 32, conv20);
        put(hArq, 52, ag5);
        put(hArq, 58, cc12);
        put(hArq, 72, padRight(sanitizeAscii(beneficiarioNome), 30));
        put(hArq, 102, padRight(sanitizeAscii(nomeBanco), 30));
        put(hArq, 142, "1");
        put(hArq, 143, agora.format(DDMMYYYY));
        put(hArq, 151, agora.format(HHMMSS));
        put(hArq, 157, padLeftDigits(String.valueOf(sequencialArquivo), 6));
        put(hArq, 163, "087");
        put(hArq, 166, "01600");
        lines.add(ensure240(hArq));

        // 1 - Header de Lote (240 chars)
        StringBuilder hLote = blankLine(240);
        put(hLote, 0, banco);
        put(hLote, 3, "0001");
        put(hLote, 7, "1");
        put(hLote, 8, "R");
        put(hLote, 9, "01");
        put(hLote, 13, "045");
        put(hLote, 17, tipoInsc);
        put(hLote, 18, padLeftDigits(docBenef, 15));
        put(hLote, 33, conv20);
        put(hLote, 53, ag5);
        put(hLote, 59, cc12);
        put(hLote, 73, padRight(sanitizeAscii(beneficiarioNome), 30));
        put(hLote, 183, padLeftDigits(String.valueOf(sequencialArquivo), 8));
        put(hLote, 191, agora.format(DDMMYYYY));
        lines.add(ensure240(hLote));

        int seqLote = 0;
        for (BoletoTitulo titulo : titulos) {
            seqLote++;
            StringBuilder segP = blankLine(240);
            put(segP, 0, banco);
            put(segP, 3, "0001");
            put(segP, 7, "3");
            put(segP, 8, padLeftDigits(String.valueOf(seqLote), 5));
            put(segP, 13, "P");
            put(segP, 15, "01");
            put(segP, 17, ag5);
            put(segP, 23, cc12);
            put(segP, 37, padRight(titulo.getNossoNumero(), 20));
            put(segP, 57, padLeftDigits(titulo.getCarteira(), 1));
            put(segP, 58, "1122");
            put(segP, 62, padRight(titulo.getNumeroDocumento(), 15));
            put(segP, 77, titulo.getDataVencimento().format(DDMMYYYY));
            put(segP, 85, formatMoney15(titulo.getValorNominal()));
            put(segP, 106, "02");
            put(segP, 108, "N");
            put(segP, 109, titulo.getDataEmissao().format(DDMMYYYY));
            put(segP, 117, "1");
            put(segP, 118, titulo.getDataVencimento().plusDays(1).format(DDMMYYYY));
            put(segP, 126, formatMoney15(titulo.getValorJurosMoraDia()));
            lines.add(ensure240(segP));

            seqLote++;
            StringBuilder segQ = blankLine(240);
            String docPag = onlyDigits(titulo.getPagadorDocumento());
            String tipoPag = docPag.length() <= 11 ? "1" : "2";
            put(segQ, 0, banco);
            put(segQ, 3, "0001");
            put(segQ, 7, "3");
            put(segQ, 8, padLeftDigits(String.valueOf(seqLote), 5));
            put(segQ, 13, "Q");
            put(segQ, 15, "01");
            put(segQ, 17, tipoPag);
            put(segQ, 18, padLeftDigits(docPag, 15));
            put(segQ, 33, padRight(sanitizeAscii(titulo.getPagadorNome()), 40));
            lines.add(ensure240(segQ));
        }

        // 5 - Trailer de Lote
        StringBuilder tLote = blankLine(240);
        put(tLote, 0, banco);
        put(tLote, 3, "0001");
        put(tLote, 7, "5");
        put(tLote, 17, padLeftDigits(String.valueOf(seqLote + 2), 6));
        lines.add(ensure240(tLote));

        // 9 - Trailer de Arquivo
        StringBuilder tArq = blankLine(240);
        put(tArq, 0, banco);
        put(tArq, 3, "9999");
        put(tArq, 7, "9");
        put(tArq, 17, "000001");
        put(tArq, 23, padLeftDigits(String.valueOf(lines.size() + 1), 6));
        lines.add(ensure240(tArq));

        return String.join("\n", lines);
    }

    public List<RetornoRegistro> parseRetorno(String conteudo) {
        if (conteudo == null || conteudo.isBlank()) {
            throw new IllegalArgumentException("Conteudo CNAB 240 de retorno vazio.");
        }
        String[] rawLines = conteudo.replace("\r\n", "\n").replace("\r", "\n").split("\n");
        List<RetornoRegistro> registros = new ArrayList<>();

        String pendingNossoNumero = null;
        String pendingOcorrencia = null;
        String pendingMotivo = null;
        BigDecimal pendingValorNominal = BigDecimal.ZERO;

        for (String raw : rawLines) {
            if (raw.isBlank()) {
                continue;
            }
            if (raw.length() < 240) {
                throw new IllegalArgumentException(
                        "Linha CNAB 240 invalida com comprimento " + raw.length() + " (esperado >= 240).");
            }
            String line = raw.substring(0, 240);
            char tipoRegistro = line.charAt(7);
            if (tipoRegistro != '3') {
                continue;
            }
            char segmento = Character.toUpperCase(line.charAt(13));
            if (segmento == 'T') {
                if (pendingNossoNumero != null) {
                    registros.add(new RetornoRegistro(
                            pendingNossoNumero, pendingOcorrencia, pendingValorNominal, LocalDate.now(), pendingMotivo));
                }
                pendingOcorrencia = line.substring(15, 17).trim();
                pendingNossoNumero = line.substring(37, 57).trim();
                pendingValorNominal = parseMoney15(line.substring(81, 96));
                pendingMotivo = line.substring(213, 223).trim();
            } else if (segmento == 'U' && pendingNossoNumero != null) {
                BigDecimal valorPago = parseMoney15(line.substring(77, 92));
                LocalDate dataOcorrencia = parseDate8(line.substring(137, 145));
                if (valorPago.signum() == 0 && ("06".equals(pendingOcorrencia) || "17".equals(pendingOcorrencia))) {
                    valorPago = pendingValorNominal;
                }
                registros.add(new RetornoRegistro(
                        pendingNossoNumero, pendingOcorrencia, valorPago, dataOcorrencia, pendingMotivo));
                pendingNossoNumero = null;
                pendingOcorrencia = null;
                pendingMotivo = null;
                pendingValorNominal = BigDecimal.ZERO;
            }
        }

        if (pendingNossoNumero != null) {
            registros.add(new RetornoRegistro(
                    pendingNossoNumero, pendingOcorrencia, pendingValorNominal, LocalDate.now(), pendingMotivo));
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

    private String ensure240(StringBuilder sb) {
        return sb.length() > 240 ? sb.substring(0, 240) : sb.toString();
    }

    private String formatMoney15(BigDecimal value) {
        long cents = (value == null ? BigDecimal.ZERO : value)
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValue();
        return padLeftDigits(String.valueOf(Math.max(0L, cents)), 15);
    }

    private BigDecimal parseMoney15(String raw) {
        String digits = onlyDigits(raw);
        if (digits.isBlank()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal(digits).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
    }

    private LocalDate parseDate8(String raw) {
        String digits = onlyDigits(raw);
        if (digits.length() != 8 || "00000000".equals(digits)) {
            return LocalDate.now();
        }
        return LocalDate.parse(digits, DDMMYYYY);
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
