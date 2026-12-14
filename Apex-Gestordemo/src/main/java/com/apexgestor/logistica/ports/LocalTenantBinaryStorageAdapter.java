package com.apexgestor.logistica.ports;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Adaptador local de armazenamento binario isolado por tenant (empresaId/filialId),
 * com validacao real de magic bytes (PNG/JPEG/WEBP), allowlist MIME, limite de 5MB,
 * hash SHA-256 e bloqueio estrito contra path traversal.
 */
@Component
public class LocalTenantBinaryStorageAdapter implements BinaryStoragePort {

    private static final Set<String> ALLOWED_MIMES = Set.of(
            "image/png",
            "image/jpeg",
            "image/webp");

    private final Path rootDir;

    public LocalTenantBinaryStorageAdapter(
            @Value("${apex.logistica.storage.root-dir:./storage/logistica-evidencias}") String rootDir) {
        if (rootDir == null || rootDir.isBlank()) {
            throw new IllegalArgumentException("Diretorio raiz de storage de evidencias logisticas invalido.");
        }
        this.rootDir = Path.of(rootDir).toAbsolutePath().normalize();
    }

    @Override
    public StoredBinary store(
            Long empresaId,
            Long filialId,
            String categoria,
            String originalFilename,
            String declaredContentType,
            byte[] content) {
        validateTenant(empresaId, filialId);
        if (content == null || content.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Arquivo de evidencia vazio.");
        }
        if (content.length > MAX_FILE_SIZE_BYTES) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Arquivo excede o limite maximo permitido de 5MB.");
        }

        String detectedMime = detectAllowedImageMime(content);
        if (detectedMime == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Conteudo binario invalido: apenas imagens reais PNG, JPEG ou WEBP sao permitidas.");
        }

        String normalizedDeclared = normalizeMime(declaredContentType);
        if (normalizedDeclared != null
                && !normalizedDeclared.equals("application/octet-stream")
                && !ALLOWED_MIMES.contains(normalizedDeclared)) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Tipo MIME nao permitido: " + normalizedDeclared + ". Permitidos: image/png, image/jpeg, image/webp.");
        }
        if (normalizedDeclared != null
                && ALLOWED_MIMES.contains(normalizedDeclared)
                && !normalizedDeclared.equals(detectedMime)) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Tipo MIME declarado (" + normalizedDeclared
                            + ") diverge da assinatura binaria real (" + detectedMime + ").");
        }

        String safeCategoria = sanitizeSegment(categoria, "evidencia");
        String safeOriginalName = sanitizeFilename(originalFilename, extensionFor(detectedMime));
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extensionFor(detectedMime);

        String tenantPrefix = tenantPrefix(empresaId, filialId);
        String storageKey = tenantPrefix + "/" + safeCategoria + "/" + fileName;

        Path targetPath = resolveSafePath(empresaId, filialId, storageKey);
        try {
            Files.createDirectories(targetPath.getParent());
            Files.write(targetPath, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao persistir evidencia binaria no storage local.", ex);
        }

        return new StoredBinary(
                storageKey,
                detectedMime,
                content.length,
                sha256Hex(content),
                safeOriginalName);
    }

    @Override
    public byte[] load(Long empresaId, Long filialId, String storageKey) {
        validateTenant(empresaId, filialId);
        Path target = resolveSafePath(empresaId, filialId, storageKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Arquivo de evidencia nao encontrado.");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao ler arquivo de evidencia.", ex);
        }
    }

    @Override
    public boolean delete(Long empresaId, Long filialId, String storageKey) {
        validateTenant(empresaId, filialId);
        Path target = resolveSafePath(empresaId, filialId, storageKey);
        try {
            return Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Falha ao expurgar arquivo de evidencia.", ex);
        }
    }

    @Override
    public boolean exists(Long empresaId, Long filialId, String storageKey) {
        validateTenant(empresaId, filialId);
        Path target = resolveSafePath(empresaId, filialId, storageKey);
        return Files.exists(target) && Files.isRegularFile(target);
    }

    public Path resolveSafePath(Long empresaId, Long filialId, String storageKey) {
        validateTenant(empresaId, filialId);
        if (storageKey == null || storageKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Storage key ausente.");
        }
        String trimmed = storageKey.trim();
        if (trimmed.contains("..")
                || trimmed.contains("\\")
                || trimmed.contains("\0")
                || trimmed.startsWith("/")
                || trimmed.contains(":")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Storage key contem caracteres proibidos.");
        }
        String expectedPrefix = tenantPrefix(empresaId, filialId) + "/";
        if (!trimmed.startsWith(expectedPrefix)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso negado ao arquivo fora do escopo do tenant.");
        }

        Path tenantRoot = rootDir.resolve("empresa-" + empresaId).resolve("filial-" + filialId).normalize();
        Path resolved = rootDir.resolve(trimmed).normalize();
        if (!resolved.startsWith(tenantRoot) || !resolved.startsWith(rootDir)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tentativa de path traversal bloqueada.");
        }
        return resolved;
    }

    public static String detectAllowedImageMime(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            // JPEG minimo pode ter < 12 bytes em fixtures sinteticas, mas PNG tem 8+ e WEBP 12+
            if (bytes != null && bytes.length >= 3 && isJpeg(bytes)) {
                return "image/jpeg";
            }
            if (bytes != null && bytes.length >= 8 && isPng(bytes)) {
                return "image/png";
            }
            return null;
        }
        if (isPng(bytes)) {
            return "image/png";
        }
        if (isJpeg(bytes)) {
            return "image/jpeg";
        }
        if (isWebp(bytes)) {
            return "image/webp";
        }
        return null;
    }

    private static boolean isPng(byte[] b) {
        return (b[0] & 0xFF) == 0x89
                && (b[1] & 0xFF) == 0x50
                && (b[2] & 0xFF) == 0x4E
                && (b[3] & 0xFF) == 0x47
                && (b[4] & 0xFF) == 0x0D
                && (b[5] & 0xFF) == 0x0A
                && (b[6] & 0xFF) == 0x1A
                && (b[7] & 0xFF) == 0x0A;
    }

    private static boolean isJpeg(byte[] b) {
        return (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isWebp(byte[] b) {
        return b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static String normalizeMime(String mime) {
        if (mime == null || mime.isBlank()) {
            return null;
        }
        String base = mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if ("image/jpg".equals(base)) {
            return "image/jpeg";
        }
        return base;
    }

    private static String extensionFor(String mime) {
        return switch (mime) {
            case "image/png" -> "png";
            case "image/jpeg" -> "jpg";
            case "image/webp" -> "webp";
            default -> "bin";
        };
    }

    private static String tenantPrefix(Long empresaId, Long filialId) {
        return "empresa-" + empresaId + "/filial-" + filialId;
    }

    private static void validateTenant(Long empresaId, Long filialId) {
        if (empresaId == null || empresaId <= 0 || filialId == null || filialId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Contexto de tenant invalido para storage.");
        }
    }

    private static String sanitizeSegment(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String cleaned = value.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        return cleaned.isBlank() ? fallback : cleaned.substring(0, Math.min(40, cleaned.length()));
    }

    private static String sanitizeFilename(String originalFilename, String fallbackExt) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "evidencia." + fallbackExt;
        }
        if (originalFilename.contains("..") || originalFilename.contains("\0")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nome de arquivo invalido (path traversal detectado).");
        }
        String base = originalFilename.replace("\\", "/");
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.isBlank() || cleaned.equals(".") || cleaned.equals("..")) {
            return "evidencia." + fallbackExt;
        }
        return cleaned.length() > 160 ? cleaned.substring(cleaned.length() - 160) : cleaned;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponivel.", ex);
        }
    }
}
