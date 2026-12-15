package com.apexgestor.pdvsync;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "pdv_sync_operacao",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_pdv_sync_empresa_idem", columnNames = {"empresa_id", "idempotency_key"})
        },
        indexes = {
                @Index(name = "idx_pdv_sync_tenant_status", columnList = "empresa_id, filial_id, status, criado_em"),
                @Index(name = "idx_pdv_sync_terminal", columnList = "empresa_id, filial_id, terminal_codigo, criado_em")
        }
)
public class PdvSyncOperacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pdv_sync_operacao")
    private Long id;

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "filial_id", nullable = false)
    private Long filialId;

    @Column(name = "terminal_codigo", nullable = false, length = 60)
    private String terminalCodigo;

    @Column(name = "operador_login", nullable = false, length = 80)
    private String operadorLogin;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;

    @Column(name = "operation_type", nullable = false, length = 40)
    private String operationType;

    @Enumerated(EnumType.STRING)
    @Column(name = "fiscal_mode", nullable = false, length = 40)
    private PdvOfflineCapability fiscalMode = PdvOfflineCapability.OFFLINE_CAPABLE;

    @Column(name = "offline_created_at", nullable = false)
    private LocalDateTime offlineCreatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PdvSyncOperationStatus status;

    @Column(name = "venda_id")
    private Long vendaId;

    @Column(name = "numero_venda", length = 40)
    private String numeroVenda;

    @Column(name = "receipt_code", length = 64)
    private String receiptCode;

    @Column(name = "conflict_code", length = 64)
    private String conflictCode;

    @Column(name = "conflict_reason", length = 500)
    private String conflictReason;

    @Column(name = "resolution_action", length = 40)
    private String resolutionAction;

    @Column(name = "resolved_by", length = 80)
    private String resolvedBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "response_json", columnDefinition = "TEXT")
    private String responseJson;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public Long getId() {
        return id;
    }

    public Long getEmpresaId() {
        return empresaId;
    }

    public void setEmpresaId(Long empresaId) {
        this.empresaId = empresaId;
    }

    public Long getFilialId() {
        return filialId;
    }

    public void setFilialId(Long filialId) {
        this.filialId = filialId;
    }

    public String getTerminalCodigo() {
        return terminalCodigo;
    }

    public void setTerminalCodigo(String terminalCodigo) {
        this.terminalCodigo = terminalCodigo;
    }

    public String getOperadorLogin() {
        return operadorLogin;
    }

    public void setOperadorLogin(String operadorLogin) {
        this.operadorLogin = operadorLogin;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public void setPayloadHash(String payloadHash) {
        this.payloadHash = payloadHash;
    }

    public String getOperationType() {
        return operationType;
    }

    public void setOperationType(String operationType) {
        this.operationType = operationType;
    }

    public PdvOfflineCapability getFiscalMode() {
        return fiscalMode;
    }

    public void setFiscalMode(PdvOfflineCapability fiscalMode) {
        this.fiscalMode = fiscalMode;
    }

    public LocalDateTime getOfflineCreatedAt() {
        return offlineCreatedAt;
    }

    public void setOfflineCreatedAt(LocalDateTime offlineCreatedAt) {
        this.offlineCreatedAt = offlineCreatedAt;
    }

    public PdvSyncOperationStatus getStatus() {
        return status;
    }

    public void setStatus(PdvSyncOperationStatus status) {
        this.status = status;
    }

    public Long getVendaId() {
        return vendaId;
    }

    public void setVendaId(Long vendaId) {
        this.vendaId = vendaId;
    }

    public String getNumeroVenda() {
        return numeroVenda;
    }

    public void setNumeroVenda(String numeroVenda) {
        this.numeroVenda = numeroVenda;
    }

    public String getReceiptCode() {
        return receiptCode;
    }

    public void setReceiptCode(String receiptCode) {
        this.receiptCode = receiptCode;
    }

    public String getConflictCode() {
        return conflictCode;
    }

    public void setConflictCode(String conflictCode) {
        this.conflictCode = conflictCode;
    }

    public String getConflictReason() {
        return conflictReason;
    }

    public void setConflictReason(String conflictReason) {
        this.conflictReason = conflictReason;
    }

    public String getResolutionAction() {
        return resolutionAction;
    }

    public void setResolutionAction(String resolutionAction) {
        this.resolutionAction = resolutionAction;
    }

    public String getResolvedBy() {
        return resolvedBy;
    }

    public void setResolvedBy(String resolvedBy) {
        this.resolvedBy = resolvedBy;
    }

    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }

    public void setResolvedAt(LocalDateTime resolvedAt) {
        this.resolvedAt = resolvedAt;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public void setPayloadJson(String payloadJson) {
        this.payloadJson = payloadJson;
    }

    public String getResponseJson() {
        return responseJson;
    }

    public void setResponseJson(String responseJson) {
        this.responseJson = responseJson;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }

    public void setCriadoEm(LocalDateTime criadoEm) {
        this.criadoEm = criadoEm;
    }

    public LocalDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public void setAtualizadoEm(LocalDateTime atualizadoEm) {
        this.atualizadoEm = atualizadoEm;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
