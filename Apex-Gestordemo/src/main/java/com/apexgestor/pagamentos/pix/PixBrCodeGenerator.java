package com.apexgestor.pagamentos.pix;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Gerador e validador oficial de payload EMVCo / BACEN BR Code (Pix Copia e Cola)
 * com calculo real de CRC16-CCITT (polinomio 0x1021, inicial 0xFFFF).
 */
@Component
public class PixBrCodeGenerator {

    private static final String GUI_PIX = "BR.GOV.BCB.PIX";

    public String gerarPayloadDinamico(
            String chavePix,
            String nomeRecebedor,
            String cidadeRecebedor,
            BigDecimal valor,
            String txid,
            String locationUrl) {
        if (chavePix == null || chavePix.isBlank()) {
            throw new IllegalArgumentException("Chave PIX obrigatoria para gerar BR Code.");
        }
        if (txid == null || !txid.matches("^[A-Za-z0-9]{26,35}$")) {
            throw new IllegalArgumentException("txid PIX dinamico deve ter entre 26 e 35 caracteres alfanumericos.");
        }
        if (valor == null || valor.signum() <= 0) {
            throw new IllegalArgumentException("Valor da cobranca PIX deve ser positivo.");
        }

        String nome = sanitizeText(nomeRecebedor, 25, "APEX GESTOR");
        String cidade = sanitizeText(cidadeRecebedor, 15, "BRASILIA");
        String valorFormatado = valor.setScale(2, RoundingMode.HALF_UP).toPlainString();

        StringBuilder merchantAccount = new StringBuilder();
        merchantAccount.append(tlv("00", GUI_PIX));
        merchantAccount.append(tlv("01", chavePix.trim()));
        if (locationUrl != null && !locationUrl.isBlank()) {
            String sanitizedUrl = locationUrl.trim().replaceFirst("^https?://", "");
            if (sanitizedUrl.length() <= 77) {
                merchantAccount.append(tlv("25", sanitizedUrl));
            }
        }

        String additionalData = tlv("05", txid);

        StringBuilder payload = new StringBuilder();
        payload.append(tlv("00", "01"));
        payload.append(tlv("01", "12"));
        payload.append(tlv("26", merchantAccount.toString()));
        payload.append(tlv("52", "0000"));
        payload.append(tlv("53", "986"));
        payload.append(tlv("54", valorFormatado));
        payload.append(tlv("58", "BR"));
        payload.append(tlv("59", nome));
        payload.append(tlv("60", cidade));
        payload.append(tlv("62", additionalData));
        payload.append("6304");

        String crc = calcularCrc16Ccitt(payload.toString());
        return payload.append(crc).toString();
    }

    public static String calcularCrc16Ccitt(String input) {
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        int crc = 0xFFFF;
        for (byte b : bytes) {
            crc ^= (b & 0xFF) << 8;
            for (int i = 0; i < 8; i++) {
                if ((crc & 0x8000) != 0) {
                    crc = ((crc << 1) ^ 0x1021) & 0xFFFF;
                } else {
                    crc = (crc << 1) & 0xFFFF;
                }
            }
        }
        return String.format(Locale.ROOT, "%04X", crc & 0xFFFF);
    }

    public static boolean verificarCrc16(String brCode) {
        if (brCode == null || brCode.length() < 8) {
            return false;
        }
        int idx = brCode.length() - 8;
        if (!"6304".equals(brCode.substring(idx, idx + 4))) {
            return false;
        }
        String bodyWithPrefix = brCode.substring(0, idx + 4);
        String informedCrc = brCode.substring(idx + 4).toUpperCase(Locale.ROOT);
        return calcularCrc16Ccitt(bodyWithPrefix).equals(informedCrc);
    }

    private String tlv(String tag, String value) {
        String safeValue = value == null ? "" : value;
        if (safeValue.length() > 99) {
            throw new IllegalArgumentException("Campo EMV TLV excede 99 caracteres na tag " + tag);
        }
        return tag + String.format(Locale.ROOT, "%02d", safeValue.length()) + safeValue;
    }

    private String sanitizeText(String raw, int maxLen, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String ascii = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim()
                .toUpperCase(Locale.ROOT);
        if (ascii.isBlank()) {
            return fallback;
        }
        return ascii.length() > maxLen ? ascii.substring(0, maxLen).trim() : ascii;
    }
}
