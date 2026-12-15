package com.apexgestor.logistica.ordem;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OrdemEntregaQrSupport {

    private final byte[] hmacKeyBytes;

    public OrdemEntregaQrSupport(
            @Value("${apex.logistica.qr-secret:${apex.logistica.qr.hmac-key:change_me_before_use}}") String configuredKey) {
        String effective = (configuredKey == null || configuredKey.isBlank())
                ? "change_me_before_use"
                : configuredKey.trim();
        this.hmacKeyBytes = effective.getBytes(StandardCharsets.UTF_8);
    }

    public String newSalt() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public String deriveOpaqueToken(Long empresaId, Long filialId, String numeroOrdem, String salt) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKeyBytes, "HmacSHA256"));
            String payload = empresaId + "|" + filialId + "|" + numeroOrdem + "|" + salt;
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return "OE-" + HexFormat.of().formatHex(raw).substring(0, 32).toUpperCase();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao derivar QR token opaco da ordem de entrega.", ex);
        }
    }

    public String sha256Hex(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(token.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel.", ex);
        }
    }
}
