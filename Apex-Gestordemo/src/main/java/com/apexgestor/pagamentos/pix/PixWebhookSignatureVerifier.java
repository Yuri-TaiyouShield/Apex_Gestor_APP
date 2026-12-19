package com.apexgestor.pagamentos.pix;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Validacao estrita de assinatura HMAC-SHA256 e (quando habilitado) mTLS para webhooks PIX recebidos do PSP.
 * Headers mTLS nunca substituem ou burlam a validacao HMAC-SHA256.
 */
@Component
public class PixWebhookSignatureVerifier {

    private final PagamentosProperties properties;
    private final PagamentosEnvironmentGuard environmentGuard;

    @Value("${apex.pagamentos.pix.mtls-trusted-proxy:false}")
    private boolean mtlsTrustedProxy;

    @Value("${apex.pagamentos.pix.allowed-client-fingerprints:}")
    private String allowedClientFingerprints = "";

    @Autowired
    public PixWebhookSignatureVerifier(
            PagamentosProperties properties,
            PagamentosEnvironmentGuard environmentGuard) {
        this.properties = properties;
        this.environmentGuard = environmentGuard;
    }

    public PixWebhookSignatureVerifier(
            PagamentosProperties properties,
            PagamentosEnvironmentGuard environmentGuard,
            boolean mtlsTrustedProxy,
            String allowedClientFingerprints) {
        this.properties = properties;
        this.environmentGuard = environmentGuard;
        this.mtlsTrustedProxy = mtlsTrustedProxy;
        this.allowedClientFingerprints = allowedClientFingerprints == null ? "" : allowedClientFingerprints;
    }

    public void verify(String canonicalPayload, String signatureHeader, String mtlsVerifyHeader, String mtlsFingerprintHeader) {
        String configuredSecret = properties.getPix().getWebhookHmacSecret();
        boolean hasSecret = configuredSecret != null && !configuredSecret.isBlank();
        boolean mtlsRequired = properties.getPix().isMtlsRequired();

        if (mtlsRequired && !isMtlsVerified(mtlsVerifyHeader, mtlsFingerprintHeader)) {
            throw new AccessDeniedException(
                    "Webhook PIX rejeitado: mTLS obrigatorio nao verificado ou fingerprint nao autorizado.");
        }

        if (!hasSecret) {
            if (environmentGuard.isProduction()) {
                throw new AccessDeniedException(
                        "Webhook PIX rejeitado em producao: configure HMAC-SHA256 obrigatorio.");
            }
            throw new AccessDeniedException("Webhook PIX rejeitado: segredo HMAC-SHA256 nao configurado.");
        }

        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new AccessDeniedException("Assinatura HMAC-SHA256 do webhook PIX ausente.");
        }
        if (!matchesHmacSha256(configuredSecret, canonicalPayload, signatureHeader)) {
            throw new AccessDeniedException("Assinatura HMAC-SHA256 do webhook PIX invalida.");
        }
    }

    public String computeHmacHex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal((payload == null ? "" : payload).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Falha ao calcular HMAC-SHA256 do webhook PIX.", ex);
        }
    }

    private boolean matchesHmacSha256(String secret, String payload, String signatureHeader) {
        String expectedHex = computeHmacHex(secret, payload);
        byte[] expectedBytes = HexFormat.of().parseHex(expectedHex);
        String expectedBase64 = Base64.getEncoder().encodeToString(expectedBytes);

        String normalized = signatureHeader.trim();
        if (normalized.toLowerCase(Locale.ROOT).startsWith("sha256=")) {
            normalized = normalized.substring(7).trim();
        }
        boolean hexMatches = MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                normalized.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        boolean b64Matches = MessageDigest.isEqual(
                expectedBase64.getBytes(StandardCharsets.UTF_8),
                normalized.getBytes(StandardCharsets.UTF_8));
        return hexMatches || b64Matches;
    }

    private boolean isMtlsVerified(String mtlsVerifyHeader, String mtlsFingerprintHeader) {
        if (!mtlsTrustedProxy) {
            return false;
        }
        if (mtlsVerifyHeader == null || !"SUCCESS".equalsIgnoreCase(mtlsVerifyHeader.trim())) {
            return false;
        }
        String normalizedPresented = normalizeFingerprint(mtlsFingerprintHeader);
        if (normalizedPresented == null) {
            return false;
        }
        List<String> allowed = parseAllowedFingerprints();
        if (allowed.isEmpty()) {
            return false;
        }
        byte[] presentedBytes = normalizedPresented.getBytes(StandardCharsets.UTF_8);
        for (String candidate : allowed) {
            if (MessageDigest.isEqual(candidate.getBytes(StandardCharsets.UTF_8), presentedBytes)) {
                return true;
            }
        }
        return false;
    }

    private List<String> parseAllowedFingerprints() {
        if (allowedClientFingerprints == null || allowedClientFingerprints.isBlank()) {
            return List.of();
        }
        return Arrays.stream(allowedClientFingerprints.split(","))
                .map(PixWebhookSignatureVerifier::normalizeFingerprint)
                .filter(fp -> fp != null && !fp.isBlank())
                .toList();
    }

    private static String normalizeFingerprint(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().replace(":", "").replace(" ", "").toLowerCase(Locale.ROOT);
        return normalized.isBlank() ? null : normalized;
    }
}
