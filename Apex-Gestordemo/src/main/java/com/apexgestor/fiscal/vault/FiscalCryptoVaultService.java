package com.apexgestor.fiscal.vault;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

/**
 * Cofre criptografico AES-256-GCM para protecao em repouso de certificados A1,
 * senhas PKCS#12, CSC de NFC-e e credenciais de provedores fiscais.
 *
 * <p>Em perfil {@code prod}, exige {@code APEX_FISCAL_MASTER_KEY} (KEK de 256 bits)
 * de forma fail-closed.
 */
@Service
public class FiscalCryptoVaultService {

    public static final String CURRENT_KEK_VERSION = "kek-v1-env";
    private static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final String NON_PROD_DEV_SEED = "apex-fiscal-non-prod-dev-vault-key";

    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${APEX_FISCAL_MASTER_KEY:${apex.fiscal.master-key:}}")
    private String configuredMasterKey;

    @Autowired(required = false)
    private Environment environment;

    public record EncryptedBlob(byte[] ciphertext, byte[] iv, String kekVersion) {
    }

    @PostConstruct
    void validateConfiguration() {
        if (isProdProfile() && (configuredMasterKey == null || configuredMasterKey.isBlank())) {
            throw new IllegalStateException(
                    "APEX_FISCAL_MASTER_KEY obrigatoria no perfil prod para criptografia AES-256-GCM do cofre fiscal.");
        }
    }

    public EncryptedBlob encrypt(byte[] plaintext) {
        if (plaintext == null || plaintext.length == 0) {
            throw new IllegalArgumentException("Conteudo para criptografia no cofre fiscal nao pode ser vazio.");
        }
        SecretKey kek = resolveKek();
        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, kek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);
            return new EncryptedBlob(ciphertext, iv, CURRENT_KEK_VERSION);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Falha ao criptografar segredo no cofre fiscal AES-256-GCM.", ex);
        }
    }

    public EncryptedBlob encryptUtf8(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("Segredo textual nao pode ser vazio.");
        }
        byte[] bytes = plaintext.getBytes(StandardCharsets.UTF_8);
        try {
            return encrypt(bytes);
        } finally {
            Arrays.fill(bytes, (byte) 0);
        }
    }

    public String encryptToBase64(String plaintext) {
        EncryptedBlob blob = encryptUtf8(plaintext);
        byte[] combined = new byte[blob.iv().length + blob.ciphertext().length];
        System.arraycopy(blob.iv(), 0, combined, 0, blob.iv().length);
        System.arraycopy(blob.ciphertext(), 0, combined, blob.iv().length, blob.ciphertext().length);
        return Base64.getEncoder().encodeToString(combined);
    }

    public String decryptFromBase64(String combinedBase64) {
        if (combinedBase64 == null || combinedBase64.isBlank()) {
            return null;
        }
        byte[] combined = Base64.getDecoder().decode(combinedBase64);
        if (combined.length <= GCM_IV_LENGTH_BYTES) {
            throw new IllegalStateException("Payload criptografado invalido no cofre fiscal.");
        }
        byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LENGTH_BYTES);
        byte[] ciphertext = Arrays.copyOfRange(combined, GCM_IV_LENGTH_BYTES, combined.length);
        byte[] plain = decrypt(ciphertext, iv);
        try {
            return new String(plain, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    public byte[] decrypt(byte[] ciphertext, byte[] iv) {
        if (ciphertext == null || ciphertext.length == 0 || iv == null || iv.length != GCM_IV_LENGTH_BYTES) {
            throw new IllegalArgumentException("Blob ou IV invalido para descriptografia no cofre fiscal.");
        }
        SecretKey kek = resolveKek();
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, kek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            return cipher.doFinal(ciphertext);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Falha ao descriptografar segredo do cofre fiscal (KEK invalida ou dado corrompido).", ex);
        }
    }

    private SecretKey resolveKek() {
        String raw = configuredMasterKey;
        if (raw == null || raw.isBlank()) {
            if (isProdProfile()) {
                throw new IllegalStateException("APEX_FISCAL_MASTER_KEY ausente em producao.");
            }
            raw = NON_PROD_DEV_SEED;
        }
        byte[] keyBytes = deriveAes256Key(raw.trim());
        return new SecretKeySpec(keyBytes, "AES");
    }

    private byte[] deriveAes256Key(String raw) {
        try {
            byte[] decoded = Base64.getDecoder().decode(raw);
            if (decoded.length == 32) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // Aceita string arbitraria fora de base64 estrito derivando 256 bits via SHA-256
        }
        try {
            return MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel.", ex);
        }
    }

    private boolean isProdProfile() {
        return environment != null && environment.acceptsProfiles(Profiles.of("prod"));
    }

    public void setConfiguredMasterKeyForTests(String key) {
        this.configuredMasterKey = key;
    }
}
