package com.apexgestor.testing;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Gerador portavel e thread-safe de identificadores para testes automatizados.
 * Evita dependencias de comprimento ou sinal de {@link System#nanoTime()},
 * uptime de runners Linux/Windows e locale do sistema operacional.
 */
public final class TestIdGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicLong SEQUENCE = new AtomicLong(1L);
    private static final long NUMERIC_SEED = Math.abs(RANDOM.nextLong() % 900_000_000L);
    private static final String BASE36_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private TestIdGenerator() {
    }

    /**
     * Gera um codigo curto alfanumerico maiusculo com comprimento estritamente <= maxLength.
     * Combina sequencia atomica com entropia aleatoria para evitar colisoes em execucao paralela.
     */
    public static String shortCode(String prefix, int maxLength) {
        String safePrefix = prefix == null ? "" : prefix.trim().toUpperCase(Locale.ROOT);
        int suffixLen = maxLength - safePrefix.length();
        if (suffixLen <= 0) {
            throw new IllegalArgumentException(
                    "maxLength (" + maxLength + ") deve ser maior que o comprimento do prefixo '" + safePrefix + "'.");
        }
        long seq = SEQUENCE.getAndIncrement();
        long mod = pow36(suffixLen);
        long value = Math.floorMod(NUMERIC_SEED + seq, mod);
        StringBuilder suffix = new StringBuilder(suffixLen);
        for (int i = 0; i < suffixLen; i++) {
            suffix.append(BASE36_ALPHABET.charAt((int) (value % 36)));
            value /= 36;
        }
        return safePrefix + suffix.reverse();
    }

    /**
     * Gera codigo de barras numerico de 13 digitos com prefixo GS1 Brasil ("789").
     */
    public static String ean13() {
        long seq = SEQUENCE.getAndIncrement();
        long tenDigits = Math.floorMod(NUMERIC_SEED * 10L + seq, 10_000_000_000L);
        return String.format(Locale.ROOT, "789%010d", tenDigits);
    }

    /**
     * Gera identificador numerico positivo de 11 digitos (compativel com coluna cpf_cnpj).
     */
    public static String cpf11() {
        long seq = SEQUENCE.getAndIncrement();
        long elevenDigits = Math.floorMod(NUMERIC_SEED * 100L + seq, 100_000_000_000L);
        return String.format(Locale.ROOT, "%011d", elevenDigits);
    }

    /**
     * Gera identificador numerico positivo com numero exato de digitos.
     */
    public static String numericSuffix(int digits) {
        if (digits <= 0 || digits > 18) {
            throw new IllegalArgumentException("digits deve estar entre 1 e 18.");
        }
        long mod = 1L;
        for (int i = 0; i < digits; i++) {
            mod *= 10L;
        }
        long seq = SEQUENCE.getAndIncrement();
        long val = Math.floorMod(NUMERIC_SEED + seq, mod);
        return String.format(Locale.ROOT, "%0" + digits + "d", val);
    }

    /**
     * Gera identificador unico geral baseado em sequencia atomica + UUID (sem depender de nanoTime).
     */
    public static String uniqueTag(String prefix) {
        String safePrefix = prefix == null || prefix.isBlank() ? "ID" : prefix.trim();
        String uuidPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return safePrefix + "-" + SEQUENCE.getAndIncrement() + "-" + uuidPart;
    }

    private static long pow36(int exponent) {
        long result = 1L;
        for (int i = 0; i < exponent; i++) {
            if (result > Long.MAX_VALUE / 36L) {
                return Long.MAX_VALUE;
            }
            result *= 36L;
        }
        return result;
    }
}
