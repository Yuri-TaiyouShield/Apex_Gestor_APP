package com.apexgestor.pdvsync;

import DTO.RecebimentoVendaRequestDTO;
import DTO.VendaRequestDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class PdvSyncDtos {

    private PdvSyncDtos() {
    }

    public record PdvSyncBatchRequest(
            @Size(max = 60) String terminalCodigo,
            @NotEmpty List<@Valid PdvSyncItemRequest> operations) {
    }

    public record PdvSyncItemRequest(
            @NotBlank @Size(max = 128) String idempotencyKey,
            @NotBlank @Size(max = 40) String operationType,
            LocalDateTime offlineCreatedAt,
            @Size(max = 40) String fiscalMode,
            Long expectedCashierSessionId,
            Boolean nfceContingenciaConfigurada,
            Long targetVendaId,
            @Valid VendaRequestDTO venda,
            @Valid RecebimentoVendaRequestDTO recebimento) {
    }

    public record PdvSyncReceiptResponse(
            Long operacaoId,
            String idempotencyKey,
            String operationType,
            PdvSyncOutcome outcome,
            PdvSyncOperationStatus status,
            PdvOfflineCapability fiscalMode,
            Long vendaId,
            String numeroVenda,
            String receiptCode,
            String conflictCode,
            String conflictReason,
            LocalDateTime processedAt) {
    }

    public record PdvSyncBatchResponse(
            String terminalCodigo,
            int totalReceived,
            int syncedCount,
            int duplicateCount,
            int conflictCount,
            List<PdvSyncReceiptResponse> receipts) {
    }

    public record PdvSyncConflictResolutionRequest(
            @NotBlank @Size(max = 40) String action,
            @Size(max = 500) String reason,
            Long expectedCashierSessionId,
            @Valid VendaRequestDTO updatedVenda,
            @Valid RecebimentoVendaRequestDTO updatedRecebimento) {
    }

    public record PdvSyncOperationView(
            Long id,
            Long empresaId,
            Long filialId,
            String terminalCodigo,
            String operadorLogin,
            String idempotencyKey,
            String operationType,
            PdvOfflineCapability fiscalMode,
            LocalDateTime offlineCreatedAt,
            PdvSyncOperationStatus status,
            Long vendaId,
            String numeroVenda,
            String receiptCode,
            String conflictCode,
            String conflictReason,
            String resolutionAction,
            String resolvedBy,
            LocalDateTime resolvedAt,
            LocalDateTime criadoEm,
            LocalDateTime atualizadoEm) {
    }

    public record PdvSyncAuditView(
            Long id,
            Long operacaoId,
            String idempotencyKey,
            String evento,
            String actorLogin,
            String detalhe,
            LocalDateTime criadoEm) {
    }
}
