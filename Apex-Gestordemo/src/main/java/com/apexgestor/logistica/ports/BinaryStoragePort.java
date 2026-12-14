package com.apexgestor.logistica.ports;

/**
 * Porta de armazenamento binario isolada por tenant/filial para evidencias logisticas
 * (assinaturas POD, fotos de entrega, fotos de ocorrencia e documentos de retorno).
 */
public interface BinaryStoragePort {

    long MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;

    record StoredBinary(
            String storageKey,
            String mimeType,
            long tamanhoBytes,
            String sha256,
            String nomeOriginalSanitizado) {
    }

    StoredBinary store(
            Long empresaId,
            Long filialId,
            String categoria,
            String originalFilename,
            String declaredContentType,
            byte[] content);

    byte[] load(Long empresaId, Long filialId, String storageKey);

    boolean delete(Long empresaId, Long filialId, String storageKey);

    boolean exists(Long empresaId, Long filialId, String storageKey);
}
