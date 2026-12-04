package com.apexgestor.pagamentos.pix;

import com.apexgestor.pagamentos.config.PagamentosEnvironmentGuard;
import com.apexgestor.pagamentos.config.PagamentosProperties;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Validacao de assinatura HMAC-SHA256 e/ou mTLS para webhooks PIX recebidos do PSP.
 */
@Component
public class PixWebhookSignatureVerifier {

    private final PagamentosProperties properties;
    private final PagamentosEnvironmentGuard environmentGuard;

    public PixWebhookSignatureVerifier(
            PagamentosProperties properties,
            PagamentosEnvironmentGuard environmentGuard) {
        this.properties = properties;
        this.environmentGuard = environmentGuard;
    }

    public void verify(String canonicalPayload, String signatureHeader, String mtlsVerifyHeader, String mtlsFingerprintHeader) {
        String configuredSecret = properties.getPix().getWebhookHmacSecret();
        boolean hasSecret = configuredSecret != null && !configuredSecret.isBlank();
        boolean mtlsRequired = properties.getPix().isMtlsRequired();
        boolean mtlsVerified = isMtlsVerified(mtlsVerifyHeader, mtlsFingerprintHeader);

        if (mtlsRequired && !mtlsVerified) {
            throw new AccessDeniedException("Webhook PIX rejeitado: mTLS obrigatorio nao verificado.");
        }

        if (environmentGuard.isProduction() && !hasSecret && !mtlsVerified) {
            throw new AccessDeniedException(
                    "Webhook PIX rejeitado em producao: configure HMAC-SHA256 ou mTLS verificado.");
        }

        if (hasSecret) {
            if (signatureHeader == null || signatureHeader.isBlank()) {
                if (!mtlsVerified) {
                    throw new AccessDeniedException("Assinatura HMAC-SHA256 do webhook PIX ausente.");
                }
                return;
            }
            if (!matchesHmacSha256(configuredSecret, canonicalPayload, signatureHeader)) {
                throw new AccessDeniedException("Assinatura HMAC-SHA256 do webhook PIX invalida.");
            }
            return;
        }

        // Quando nao ha segredo configurado (ex: teste unitario com header enviado explicitamente),
        // rejeita se mtlsVerified for falso e header vier invalido ou vazio caso tenha sido exigido.
        if (signatureHeader != null && !signatureHeader.isBlank() && !mtlsVerified) {
            throw new AccessDeniedException("Segredo HMAC do webhook PIX nao configurado para validar a assinatura informada.");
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
        return mtlsVerifyHeader != null
                && "SUCCESS".equalsIgnoreCase(mtlsVerifyHeader.trim())
                && mtlsFingerprintHeader != null
                && !mtlsFingerprintHeader.isBlank();
    }
}
