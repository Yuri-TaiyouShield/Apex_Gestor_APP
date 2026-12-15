package com.apexgestor.shared.security;

/**
 * Sanitizador para exportacoes CSV com protecao contra Formula Injection (CWE-1236).
 */
public final class CsvSanitizer {

    private CsvSanitizer() {
    }

    /**
     * Neutraliza prefixos perigosos (=, +, -, @, \t, \r) para evitar execucao de formulas em planilhas.
     */
    public static String sanitizeCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (isDangerousPrefix(first)) {
            return "'" + value;
        }
        String trimmedLeading = value.stripLeading();
        if (!trimmedLeading.isEmpty() && isDangerousFormulaStart(trimmedLeading.charAt(0))) {
            return "'" + value;
        }
        return value;
    }

    /**
     * Sanitiza contra formula injection e aplica escaping RFC 4180 para o delimitador informado.
     */
    public static String formatCsvField(String value, char delimiter) {
        String safe = sanitizeCell(value);
        boolean needsQuotes = safe.indexOf(delimiter) >= 0
                || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0
                || safe.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    public static String formatCsvField(String value) {
        return formatCsvField(value, ';');
    }

    private static boolean isDangerousPrefix(char ch) {
        return isDangerousFormulaStart(ch) || ch == '\t' || ch == '\r';
    }

    private static boolean isDangerousFormulaStart(char ch) {
        return ch == '=' || ch == '+' || ch == '-' || ch == '@';
    }
}
