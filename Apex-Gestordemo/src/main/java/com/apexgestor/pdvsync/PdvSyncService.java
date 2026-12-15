package com.apexgestor.pdvsync;

import DTO.RecebimentoVendaRequestDTO;
import DTO.VendaRequestDTO;
import Model.CaixaSessao;
import Model.CaixaStatus;
import Model.Cliente;
import Model.FormaPagamento;
import Model.Produto;
import Model.ProdutoVenda;
import Model.Usuario;
import Model.Venda;
import Model.VendaPagamento;
import Model.VendaStatus;
import Repository.CaixaSessaoRepository;
import Repository.ClienteRepository;
import Repository.ProdutoRepository;
import Repository.VendaRepository;
import Service.AuditTrailService;
import Service.AuthorizationService;
import Service.PrivacyGuardService;
import Service.VendaService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncAuditView;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncBatchRequest;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncBatchResponse;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncConflictResolutionRequest;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncItemRequest;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncOperationView;
import com.apexgestor.pdvsync.PdvSyncDtos.PdvSyncReceiptResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PdvSyncService {

    private static final BigDecimal MAX_STANDARD_DISCOUNT_VALUE = new BigDecimal("50.00");
    private static final BigDecimal MAX_STANDARD_DISCOUNT_PCT = new BigDecimal("10.00");

    private final PdvSyncOperacaoRepository operacaoRepository;
    private final PdvSyncAuditRepository auditRepository;
    private final VendaService vendaService;
    private final VendaRepository vendaRepository;
    private final ProdutoRepository produtoRepository;
    private final ClienteRepository clienteRepository;
    private final CaixaSessaoRepository caixaSessaoRepository;
    private final AuthorizationService authorizationService;
    private final AuditTrailService auditTrailService;
    private final PrivacyGuardService privacyGuardService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTx;

    @Autowired
    public PdvSyncService(
            PdvSyncOperacaoRepository operacaoRepository,
            PdvSyncAuditRepository auditRepository,
            VendaService vendaService,
            VendaRepository vendaRepository,
            ProdutoRepository produtoRepository,
            ClienteRepository clienteRepository,
            CaixaSessaoRepository caixaSessaoRepository,
            AuthorizationService authorizationService,
            AuditTrailService auditTrailService,
            PrivacyGuardService privacyGuardService,
            ObjectProvider<ObjectMapper> objectMapperProvider,
            PlatformTransactionManager transactionManager) {
        this.operacaoRepository = operacaoRepository;
        this.auditRepository = auditRepository;
        this.vendaService = vendaService;
        this.vendaRepository = vendaRepository;
        this.produtoRepository = produtoRepository;
        this.clienteRepository = clienteRepository;
        this.caixaSessaoRepository = caixaSessaoRepository;
        this.authorizationService = authorizationService;
        this.auditTrailService = auditTrailService;
        this.privacyGuardService = privacyGuardService;
        ObjectMapper resolvedMapper = objectMapperProvider != null ? objectMapperProvider.getIfAvailable() : null;
        this.objectMapper = resolvedMapper != null ? resolvedMapper : new ObjectMapper().findAndRegisterModules();
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public PdvSyncBatchResponse processBatch(
            PdvSyncBatchRequest batchRequest,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        String terminal = normalizeTerminal(batchRequest.terminalCodigo());
        String actor = privacyGuardService.currentUserLogin(httpRequest);
        List<PdvSyncReceiptResponse> receipts = new ArrayList<>();
        int synced = 0;
        int duplicates = 0;
        int conflicts = 0;

        for (PdvSyncItemRequest item : batchRequest.operations()) {
            PdvSyncReceiptResponse receipt = processSingle(terminal, item, empresaId, filialId, actor, httpRequest);
            receipts.add(receipt);
            switch (receipt.outcome()) {
                case SYNCED -> synced++;
                case DUPLICATE_ALREADY_PROCESSED -> duplicates++;
                case CONFLICT -> conflicts++;
            }
        }

        return new PdvSyncBatchResponse(
                terminal,
                batchRequest.operations().size(),
                synced,
                duplicates,
                conflicts,
                receipts);
    }

    public PdvSyncReceiptResponse processSingle(
            String terminalCodigo,
            PdvSyncItemRequest item,
            Long empresaId,
            Long filialId,
            String actorLogin,
            HttpServletRequest httpRequest) {
        String idempotencyKey = item.idempotencyKey().trim();
        String opType = item.operationType().trim().toUpperCase(Locale.ROOT);
        String payloadHash = computePayloadHash(opType, item);
        String payloadJson = toJson(item);
        LocalDateTime offlineAt = item.offlineCreatedAt() != null ? item.offlineCreatedAt() : LocalDateTime.now();
        PdvOfflineCapability capability = PdvOfflineCapability.classifyOperation(opType);

        // 1. Idempotency check across tenant (unique by empresaId + idempotencyKey).
        Optional<PdvSyncOperacao> existingOpt = requiresNewTx.execute(
                status -> operacaoRepository.findByEmpresaIdAndIdempotencyKey(empresaId, idempotencyKey));
        if (existingOpt != null && existingOpt.isPresent()) {
            return handleExistingOperation(existingOpt.get(), filialId, payloadHash, actorLogin);
        }

        // 2. Enforce RBAC for operation-specific capabilities before mutating domain.
        enforceItemPermissions(opType, item, httpRequest);

        // 3. Enforce legal offline / contingency classification.
        if (capability == PdvOfflineCapability.ONLINE_ONLY) {
            return persistConflict(
                    empresaId, filialId, terminalCodigo, actorLogin, idempotencyKey, payloadHash,
                    opType, capability, offlineAt, payloadJson,
                    "ONLINE_ONLY_OPERATION_BLOCKED",
                    "Operacao " + opType + " exige conectividade online e nao pode ser executada offline.");
        }
        if (capability == PdvOfflineCapability.CONTINGENCY_CONDITIONAL
                && !Boolean.TRUE.equals(item.nfceContingenciaConfigurada())) {
            return persistConflict(
                    empresaId, filialId, terminalCodigo, actorLogin, idempotencyKey, payloadHash,
                    opType, capability, offlineAt, payloadJson,
                    "NFCE_CONTINGENCY_NOT_CONFIGURED",
                    "Emissao NFC-e em contingencia offline (tpEmis=9) requer certificado A1 e CSC da UF configurados na filial.");
        }

        // 4. Execute domain sync inside isolated REQUIRES_NEW transaction with pre-validation.
        try {
            PdvSyncReceiptResponse synced = requiresNewTx.execute(txStatus -> {
                DomainExecutionResult result = executeDomainOperation(
                        opType, item, empresaId, filialId, idempotencyKey, httpRequest);
                if (result.conflictCode() != null) {
                    txStatus.setRollbackOnly();
                    return PdvSyncReceiptResponseConflictMarker.of(result.conflictCode(), result.conflictReason());
                }

                LocalDateTime now = LocalDateTime.now();
                String receiptCode = generateReceiptCode(empresaId, filialId);
                PdvSyncOperacao entity = new PdvSyncOperacao();
                entity.setEmpresaId(empresaId);
                entity.setFilialId(filialId);
                entity.setTerminalCodigo(terminalCodigo);
                entity.setOperadorLogin(actorLogin);
                entity.setIdempotencyKey(idempotencyKey);
                entity.setPayloadHash(payloadHash);
                entity.setOperationType(opType);
                entity.setFiscalMode(capability);
                entity.setOfflineCreatedAt(offlineAt);
                entity.setStatus(PdvSyncOperationStatus.SYNCED);
                entity.setVendaId(result.venda() != null ? result.venda().getIdVenda() : item.targetVendaId());
                entity.setNumeroVenda(result.venda() != null ? result.venda().getNumeroVenda() : null);
                entity.setReceiptCode(receiptCode);
                entity.setPayloadJson(payloadJson);
                entity.setCriadoEm(now);
                entity.setAtualizadoEm(now);

                PdvSyncReceiptResponse response = new PdvSyncReceiptResponse(
                        null, idempotencyKey, opType, PdvSyncOutcome.SYNCED,
                        PdvSyncOperationStatus.SYNCED, capability,
                        entity.getVendaId(), entity.getNumeroVenda(), receiptCode,
                        null, null, now);
                entity.setResponseJson(toJson(response));
                PdvSyncOperacao saved = operacaoRepository.save(entity);

                recordAudit(saved, "SYNCED", actorLogin,
                        "Sincronizado com sucesso. Recibo=" + receiptCode + ", Venda=" + saved.getNumeroVenda());
                auditTrailService.registrarPrivacidade(
                        "PDV_OFFLINE_SYNCED", "PdvSyncOperacao", saved.getId(), "PDV",
                        null, "idem=" + idempotencyKey + ";receipt=" + receiptCode, httpRequest,
                        "Operacao offline sincronizada com idempotencia.");

                return new PdvSyncReceiptResponse(
                        saved.getId(), idempotencyKey, opType, PdvSyncOutcome.SYNCED,
                        PdvSyncOperationStatus.SYNCED, capability,
                        saved.getVendaId(), saved.getNumeroVenda(), receiptCode,
                        null, null, now);
            });

            if (synced != null && synced.outcome() == PdvSyncOutcome.CONFLICT) {
                return persistConflict(
                        empresaId, filialId, terminalCodigo, actorLogin, idempotencyKey, payloadHash,
                        opType, capability, offlineAt, payloadJson,
                        synced.conflictCode(), synced.conflictReason());
            }
            return synced;
        } catch (RuntimeException ex) {
            return persistConflict(
                    empresaId, filialId, terminalCodigo, actorLogin, idempotencyKey, payloadHash,
                    opType, capability, offlineAt, payloadJson,
                    "DOMAIN_EXECUTION_ERROR",
                    sanitizeReason(ex.getMessage(), "Falha de dominio ao processar sincronizacao offline."));
        }
    }

    @Transactional(readOnly = true)
    public List<PdvSyncOperationView> listOperations(Long empresaId, Long filialId, PdvSyncOperationStatus status) {
        List<PdvSyncOperacao> rows = status == null
                ? operacaoRepository.findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(empresaId, filialId)
                : operacaoRepository.findByEmpresaIdAndFilialIdAndStatusOrderByCriadoEmDesc(empresaId, filialId, status);
        return rows.stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public List<PdvSyncAuditView> listAudit(Long operacaoId, Long empresaId, Long filialId) {
        operacaoRepository.findByIdAndEmpresaIdAndFilialId(operacaoId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Operacao de sincronizacao nao encontrada no tenant."));
        return auditRepository.findByOperacaoIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
                        operacaoId, empresaId, filialId)
                .stream()
                .map(a -> new PdvSyncAuditView(
                        a.getId(), a.getOperacaoId(), a.getIdempotencyKey(),
                        a.getEvento(), a.getActorLogin(), a.getDetalhe(), a.getCriadoEm()))
                .toList();
    }

    public PdvSyncReceiptResponse resolveConflict(
            Long operacaoId,
            PdvSyncConflictResolutionRequest resolutionRequest,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        String actor = privacyGuardService.currentUserLogin(httpRequest);
        String action = resolutionRequest.action().trim().toUpperCase(Locale.ROOT);
        String reason = sanitizeReason(resolutionRequest.reason(), "Resolucao manual pelo operador.");

        PdvSyncOperacao existing = requiresNewTx.execute(tx ->
                operacaoRepository.findByIdAndEmpresaIdAndFilialId(operacaoId, empresaId, filialId)
                        .orElseThrow(() -> new IllegalArgumentException("Operacao de sincronizacao nao encontrada na filial.")));
        if (existing == null) {
            throw new IllegalArgumentException("Operacao de sincronizacao nao encontrada na filial.");
        }
        if (existing.getStatus() != PdvSyncOperationStatus.CONFLICT) {
            throw new IllegalStateException("Somente operacoes em status CONFLICT podem ser resolvidas.");
        }

        if ("DISCARD".equals(action)) {
            if (resolutionRequest.reason() == null || resolutionRequest.reason().isBlank()) {
                throw new IllegalArgumentException("Motivo obrigatorio ao descartar operacao em conflito.");
            }
            return requiresNewTx.execute(tx -> {
                PdvSyncOperacao op = operacaoRepository.findByIdAndEmpresaIdAndFilialId(operacaoId, empresaId, filialId)
                        .orElseThrow();
                LocalDateTime now = LocalDateTime.now();
                op.setStatus(PdvSyncOperationStatus.DISCARDED);
                op.setResolutionAction("DISCARD");
                op.setResolvedBy(actor);
                op.setResolvedAt(now);
                op.setAtualizadoEm(now);
                operacaoRepository.save(op);
                recordAudit(op, "DISCARDED", actor, reason);
                auditTrailService.registrarPrivacidade(
                        "PDV_OFFLINE_CONFLICT_DISCARDED", "PdvSyncOperacao", op.getId(), "PDV",
                        PdvSyncOperationStatus.CONFLICT.name(), PdvSyncOperationStatus.DISCARDED.name(),
                        httpRequest, reason);
                return new PdvSyncReceiptResponse(
                        op.getId(), op.getIdempotencyKey(), op.getOperationType(),
                        PdvSyncOutcome.SYNCED, PdvSyncOperationStatus.DISCARDED, op.getFiscalMode(),
                        op.getVendaId(), op.getNumeroVenda(), op.getReceiptCode(),
                        op.getConflictCode(), reason, now);
            });
        }

        if ("ACK_MANUAL".equals(action)) {
            return requiresNewTx.execute(tx -> {
                PdvSyncOperacao op = operacaoRepository.findByIdAndEmpresaIdAndFilialId(operacaoId, empresaId, filialId)
                        .orElseThrow();
                LocalDateTime now = LocalDateTime.now();
                op.setStatus(PdvSyncOperationStatus.RESOLVED);
                op.setResolutionAction("ACK_MANUAL");
                op.setResolvedBy(actor);
                op.setResolvedAt(now);
                op.setAtualizadoEm(now);
                operacaoRepository.save(op);
                recordAudit(op, "RESOLVED", actor, reason);
                return new PdvSyncReceiptResponse(
                        op.getId(), op.getIdempotencyKey(), op.getOperationType(),
                        PdvSyncOutcome.SYNCED, PdvSyncOperationStatus.RESOLVED, op.getFiscalMode(),
                        op.getVendaId(), op.getNumeroVenda(), op.getReceiptCode(),
                        op.getConflictCode(), reason, now);
            });
        }

        if ("RETRY".equals(action)) {
            PdvSyncItemRequest stored = fromJson(existing.getPayloadJson(), PdvSyncItemRequest.class);
            PdvSyncItemRequest retryItem = new PdvSyncItemRequest(
                    existing.getIdempotencyKey(),
                    existing.getOperationType(),
                    existing.getOfflineCreatedAt(),
                    existing.getFiscalMode().name(),
                    resolutionRequest.expectedCashierSessionId() != null
                            ? resolutionRequest.expectedCashierSessionId()
                            : stored.expectedCashierSessionId(),
                    stored.nfceContingenciaConfigurada(),
                    stored.targetVendaId(),
                    resolutionRequest.updatedVenda() != null ? resolutionRequest.updatedVenda() : stored.venda(),
                    resolutionRequest.updatedRecebimento() != null
                            ? resolutionRequest.updatedRecebimento()
                            : stored.recebimento());

            enforceItemPermissions(existing.getOperationType(), retryItem, httpRequest);

            return requiresNewTx.execute(tx -> {
                PdvSyncOperacao op = operacaoRepository.findByIdAndEmpresaIdAndFilialId(operacaoId, empresaId, filialId)
                        .orElseThrow();
                DomainExecutionResult result = executeDomainOperation(
                        op.getOperationType(), retryItem, empresaId, filialId, op.getIdempotencyKey(), httpRequest);
                LocalDateTime now = LocalDateTime.now();
                if (result.conflictCode() != null) {
                    tx.setRollbackOnly();
                    return new PdvSyncReceiptResponse(
                            op.getId(), op.getIdempotencyKey(), op.getOperationType(),
                            PdvSyncOutcome.CONFLICT, PdvSyncOperationStatus.CONFLICT, op.getFiscalMode(),
                            op.getVendaId(), op.getNumeroVenda(), op.getReceiptCode(),
                            result.conflictCode(), result.conflictReason(), now);
                }
                String receiptCode = generateReceiptCode(empresaId, filialId);
                op.setStatus(PdvSyncOperationStatus.RESOLVED);
                op.setVendaId(result.venda() != null ? result.venda().getIdVenda() : op.getVendaId());
                op.setNumeroVenda(result.venda() != null ? result.venda().getNumeroVenda() : op.getNumeroVenda());
                op.setReceiptCode(receiptCode);
                op.setConflictCode(null);
                op.setConflictReason(null);
                op.setResolutionAction("RETRY");
                op.setResolvedBy(actor);
                op.setResolvedAt(now);
                op.setAtualizadoEm(now);
                op.setPayloadJson(toJson(retryItem));
                op.setPayloadHash(computePayloadHash(op.getOperationType(), retryItem));
                operacaoRepository.save(op);
                recordAudit(op, "RESOLVED", actor, "Reprocessado com sucesso: " + reason);
                return new PdvSyncReceiptResponse(
                        op.getId(), op.getIdempotencyKey(), op.getOperationType(),
                        PdvSyncOutcome.SYNCED, PdvSyncOperationStatus.RESOLVED, op.getFiscalMode(),
                        op.getVendaId(), op.getNumeroVenda(), receiptCode,
                        null, null, now);
            });
        }

        throw new IllegalArgumentException("Acao de resolucao invalida. Use RETRY, DISCARD ou ACK_MANUAL.");
    }

    private PdvSyncReceiptResponse handleExistingOperation(
            PdvSyncOperacao existing,
            Long filialId,
            String payloadHash,
            String actorLogin) {
        if (!Objects.equals(existing.getFilialId(), filialId)) {
            return requiresNewTx.execute(tx -> {
                recordAudit(existing, "CONFLICT", actorLogin,
                        "Tentativa de reuso de Idempotency-Key em filial diferente (" + filialId + ").");
                return new PdvSyncReceiptResponse(
                        existing.getId(), existing.getIdempotencyKey(), existing.getOperationType(),
                        PdvSyncOutcome.CONFLICT, PdvSyncOperationStatus.CONFLICT, existing.getFiscalMode(),
                        null, null, null,
                        "CROSS_BRANCH_IDEMPOTENCY_REUSE",
                        "Idempotency-Key ja pertence a outra filial deste tenant.",
                        LocalDateTime.now());
            });
        }
        if (!Objects.equals(existing.getPayloadHash(), payloadHash)) {
            return requiresNewTx.execute(tx -> {
                recordAudit(existing, "CONFLICT", actorLogin,
                        "Replay da Idempotency-Key com payload divergente.");
                return new PdvSyncReceiptResponse(
                        existing.getId(), existing.getIdempotencyKey(), existing.getOperationType(),
                        PdvSyncOutcome.CONFLICT, PdvSyncOperationStatus.CONFLICT, existing.getFiscalMode(),
                        existing.getVendaId(), existing.getNumeroVenda(), existing.getReceiptCode(),
                        "IDEMPOTENCY_PAYLOAD_MISMATCH",
                        "Idempotency-Key ja utilizada anteriormente com payload diferente.",
                        LocalDateTime.now());
            });
        }
        if (existing.getStatus() == PdvSyncOperationStatus.CONFLICT) {
            return new PdvSyncReceiptResponse(
                    existing.getId(), existing.getIdempotencyKey(), existing.getOperationType(),
                    PdvSyncOutcome.CONFLICT, PdvSyncOperationStatus.CONFLICT, existing.getFiscalMode(),
                    existing.getVendaId(), existing.getNumeroVenda(), existing.getReceiptCode(),
                    existing.getConflictCode(), existing.getConflictReason(), existing.getAtualizadoEm());
        }
        return requiresNewTx.execute(tx -> {
            recordAudit(existing, "DUPLICATE_REPLAY", actorLogin,
                    "Replay idempotente atendido sem duplicar venda/estoque.");
            return new PdvSyncReceiptResponse(
                    existing.getId(), existing.getIdempotencyKey(), existing.getOperationType(),
                    PdvSyncOutcome.DUPLICATE_ALREADY_PROCESSED, existing.getStatus(), existing.getFiscalMode(),
                    existing.getVendaId(), existing.getNumeroVenda(), existing.getReceiptCode(),
                    null, null, existing.getAtualizadoEm());
        });
    }

    private PdvSyncReceiptResponse persistConflict(
            Long empresaId,
            Long filialId,
            String terminalCodigo,
            String actorLogin,
            String idempotencyKey,
            String payloadHash,
            String opType,
            PdvOfflineCapability capability,
            LocalDateTime offlineAt,
            String payloadJson,
            String conflictCode,
            String conflictReason) {
        return requiresNewTx.execute(tx -> {
            LocalDateTime now = LocalDateTime.now();
            PdvSyncOperacao op = new PdvSyncOperacao();
            op.setEmpresaId(empresaId);
            op.setFilialId(filialId);
            op.setTerminalCodigo(terminalCodigo);
            op.setOperadorLogin(actorLogin);
            op.setIdempotencyKey(idempotencyKey);
            op.setPayloadHash(payloadHash);
            op.setOperationType(opType);
            op.setFiscalMode(capability);
            op.setOfflineCreatedAt(offlineAt);
            op.setStatus(PdvSyncOperationStatus.CONFLICT);
            op.setConflictCode(conflictCode);
            op.setConflictReason(sanitizeReason(conflictReason, conflictCode));
            op.setPayloadJson(payloadJson);
            op.setCriadoEm(now);
            op.setAtualizadoEm(now);
            PdvSyncOperacao saved = operacaoRepository.save(op);
            recordAudit(saved, "CONFLICT", actorLogin, conflictCode + ": " + op.getConflictReason());

            return new PdvSyncReceiptResponse(
                    saved.getId(), idempotencyKey, opType, PdvSyncOutcome.CONFLICT,
                    PdvSyncOperationStatus.CONFLICT, capability,
                    null, null, null,
                    conflictCode, op.getConflictReason(), now);
        });
    }

    private DomainExecutionResult executeDomainOperation(
            String opType,
            PdvSyncItemRequest item,
            Long empresaId,
            Long filialId,
            String idempotencyKey,
            HttpServletRequest httpRequest) {
        return switch (opType) {
            case "PDV_PRE_VENDA", "PDV_VENDA_DIRETA", "CONTINGENCIA_NFCE" ->
                    executeOfflineSale(opType, item, empresaId, filialId, idempotencyKey, httpRequest);
            case "CAIXA_RECEBIMENTO", "CAIXA_RECEBIMENTO_DINHEIRO" ->
                    executeOfflineCashierReceipt(item, empresaId, filialId, idempotencyKey, httpRequest);
            default -> DomainExecutionResult.conflict(
                    "UNSUPPORTED_OPERATION",
                    "Tipo de operacao nao suportado para sincronizacao offline: " + opType);
        };
    }

    private DomainExecutionResult executeOfflineSale(
            String opType,
            PdvSyncItemRequest item,
            Long empresaId,
            Long filialId,
            String idempotencyKey,
            HttpServletRequest httpRequest) {
        VendaRequestDTO dto = item.venda();
        if (dto == null || dto.itens() == null || dto.itens().isEmpty()) {
            return DomainExecutionResult.conflict("INVALID_SALE_PAYLOAD", "Venda offline sem itens ou payload ausente.");
        }

        Optional<Cliente> clienteOpt = clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(
                dto.clienteId(), empresaId, filialId);
        if (clienteOpt.isEmpty()) {
            return DomainExecutionResult.conflict(
                    "CLIENT_NOT_FOUND",
                    "Cliente #" + dto.clienteId() + " nao encontrado nesta empresa/filial.");
        }

        for (VendaRequestDTO.ItemDTO reqItem : dto.itens()) {
            Optional<Produto> prodOpt = produtoRepository.findByIdProdutoAndEmpresaIdAndFilialId(
                    reqItem.produtoId(), empresaId, filialId);
            if (prodOpt.isEmpty()) {
                return DomainExecutionResult.conflict(
                        "PRODUCT_NOT_FOUND",
                        "Produto #" + reqItem.produtoId() + " nao encontrado na filial.");
            }
            Produto produto = prodOpt.get();
            if (produto.getStatus() != 1) {
                return DomainExecutionResult.conflict(
                        "PRODUCT_INACTIVE",
                        "Produto '" + produto.getDescricao() + "' foi inativado antes da sincronizacao.");
            }
            BigDecimal qty = reqItem.quantidade() == null ? BigDecimal.ZERO : reqItem.quantidade();
            BigDecimal disponivel = produto.getQuantidadeEstoque() == null ? BigDecimal.ZERO : produto.getQuantidadeEstoque();
            if (qty.compareTo(BigDecimal.ZERO) <= 0 || disponivel.compareTo(qty) < 0) {
                return DomainExecutionResult.conflict(
                        "INSUFFICIENT_STOCK",
                        "Estoque insuficiente para '" + produto.getDescricao() + "': disponivel="
                                + disponivel + ", solicitado=" + qty + ".");
            }
        }

        boolean needsCashier = "PDV_VENDA_DIRETA".equals(opType)
                || ("CONTINGENCIA_NFCE".equals(opType) && item.recebimento() != null)
                || item.expectedCashierSessionId() != null;
        if (needsCashier) {
            Optional<DomainExecutionResult> cashierConflict = validateCashierSession(
                    item.expectedCashierSessionId(), empresaId, filialId, httpRequest);
            if (cashierConflict.isPresent()) {
                return cashierConflict.get();
            }
        }

        Venda entity = toVendaEntity(dto, httpRequest);
        Venda created = vendaService.realizarVenda(entity, empresaId, filialId, httpRequest, idempotencyKey);

        if (item.recebimento() != null && ("PDV_VENDA_DIRETA".equals(opType) || "CONTINGENCIA_NFCE".equals(opType))) {
            created = vendaService.receberNoCaixa(
                    created.getIdVenda(), item.recebimento(), empresaId, filialId, httpRequest, idempotencyKey);
        }

        return DomainExecutionResult.ok(created);
    }

    private DomainExecutionResult executeOfflineCashierReceipt(
            PdvSyncItemRequest item,
            Long empresaId,
            Long filialId,
            String idempotencyKey,
            HttpServletRequest httpRequest) {
        if (item.targetVendaId() == null || item.recebimento() == null) {
            return DomainExecutionResult.conflict(
                    "INVALID_RECEIPT_PAYLOAD",
                    "Recebimento offline exige targetVendaId e dados de pagamento.");
        }
        Optional<Venda> vendaOpt = vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(
                item.targetVendaId(), empresaId, filialId);
        if (vendaOpt.isEmpty()) {
            return DomainExecutionResult.conflict(
                    "SALE_NOT_FOUND",
                    "Venda #" + item.targetVendaId() + " nao encontrada nesta empresa/filial.");
        }
        Venda venda = vendaOpt.get();
        if (venda.getStatusOperacional() == VendaStatus.CANCELADA) {
            return DomainExecutionResult.conflict(
                    "SALE_CANCELLED",
                    "Venda #" + item.targetVendaId() + " foi cancelada no servidor antes da sincronizacao.");
        }
        if (venda.getStatusOperacional() != VendaStatus.AGUARDANDO_CAIXA) {
            return DomainExecutionResult.conflict(
                    "SALE_STATUS_CONFLICT",
                    "Venda #" + item.targetVendaId() + " esta em status " + venda.getStatusOperacional()
                            + " (esperado AGUARDANDO_CAIXA).");
        }
        Optional<DomainExecutionResult> cashierConflict = validateCashierSession(
                item.expectedCashierSessionId(), empresaId, filialId, httpRequest);
        if (cashierConflict.isPresent()) {
            return cashierConflict.get();
        }
        Venda finalized = vendaService.receberNoCaixa(
                venda.getIdVenda(), item.recebimento(), empresaId, filialId, httpRequest, idempotencyKey);
        return DomainExecutionResult.ok(finalized);
    }

    private Optional<DomainExecutionResult> validateCashierSession(
            Long expectedSessionId,
            Long empresaId,
            Long filialId,
            HttpServletRequest httpRequest) {
        String login = privacyGuardService.currentUserLogin(httpRequest);
        Optional<CaixaSessao> openSession = caixaSessaoRepository
                .findTopByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                        login, empresaId, filialId, CaixaStatus.ABERTO);
        if (openSession.isEmpty()) {
            return Optional.of(DomainExecutionResult.conflict(
                    "CASHIER_SESSION_CLOSED",
                    "Nenhuma sessao de caixa aberta para o operador " + login + " nesta filial."));
        }
        if (expectedSessionId != null && !Objects.equals(openSession.get().getIdCaixaSessao(), expectedSessionId)) {
            return Optional.of(DomainExecutionResult.conflict(
                    "CASHIER_SESSION_MISMATCH",
                    "Sessao de caixa divergente: esperada #" + expectedSessionId
                            + ", ativa #" + openSession.get().getIdCaixaSessao() + "."));
        }
        return Optional.empty();
    }

    private void enforceItemPermissions(String opType, PdvSyncItemRequest item, HttpServletRequest httpRequest) {
        authorizationService.require(httpRequest, ApexPermission.SALE_CREATE, "PDV Sync", "sincronizar operacao PDV");
        if ("CAIXA_RECEBIMENTO".equals(opType)
                || "CAIXA_RECEBIMENTO_DINHEIRO".equals(opType)
                || item.recebimento() != null) {
            authorizationService.require(
                    httpRequest, ApexPermission.SALE_RECEIVE, "PDV Sync", "sincronizar recebimento de caixa");
        }
        if (item.venda() != null) {
            enforceDiscountPermissions(item.venda(), httpRequest);
        }
    }

    private void enforceDiscountPermissions(VendaRequestDTO request, HttpServletRequest httpRequest) {
        BigDecimal desconto = request.desconto() == null ? BigDecimal.ZERO : request.desconto();
        BigDecimal descontoPct = request.descontoPercentual() == null ? BigDecimal.ZERO : request.descontoPercentual();
        boolean temDescontoItem = request.itens().stream().anyMatch(item ->
                (item.descontoValor() != null && item.descontoValor().compareTo(BigDecimal.ZERO) > 0)
                        || (item.descontoPercentual() != null && item.descontoPercentual().compareTo(BigDecimal.ZERO) > 0));
        if (desconto.compareTo(BigDecimal.ZERO) <= 0 && descontoPct.compareTo(BigDecimal.ZERO) <= 0 && !temDescontoItem) {
            return;
        }
        authorizationService.require(httpRequest, ApexPermission.SALE_DISCOUNT_APPLY, "PDV Sync", "aplicar desconto offline");
        BigDecimal maxPctItem = request.itens().stream()
                .map(i -> i.descontoPercentual() == null ? BigDecimal.ZERO : i.descontoPercentual())
                .max(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        BigDecimal somaValorItens = request.itens().stream()
                .map(i -> i.descontoValor() == null ? BigDecimal.ZERO : i.descontoValor())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean acimaLimiteValor = desconto.add(somaValorItens).compareTo(MAX_STANDARD_DISCOUNT_VALUE) > 0;
        boolean acimaLimitePct = descontoPct.compareTo(MAX_STANDARD_DISCOUNT_PCT) > 0
                || maxPctItem.compareTo(MAX_STANDARD_DISCOUNT_PCT) > 0;
        if (acimaLimiteValor || acimaLimitePct) {
            if (!authorizationService.can(httpRequest, ApexPermission.SALE_DISCOUNT_OVERRIDE)
                    && !authorizationService.can(httpRequest, ApexPermission.DISCOUNT_APPROVE)) {
                authorizationService.require(httpRequest, ApexPermission.SALE_DISCOUNT_OVERRIDE, "PDV Sync",
                        "autorizar desconto offline acima da alcada");
            }
        }
    }

    private Venda toVendaEntity(VendaRequestDTO request, HttpServletRequest httpRequest) {
        Venda venda = new Venda();
        Cliente cliente = new Cliente();
        cliente.setIdCliente(request.clienteId());
        venda.setCliente(cliente);

        Usuario usuario = new Usuario();
        Long currentUserId = privacyGuardService.currentUserId(httpRequest);
        usuario.setIdUsuario(currentUserId != null ? currentUserId : request.usuarioId());
        venda.setUsuario(usuario);

        venda.setDesconto(request.desconto() == null ? BigDecimal.ZERO : request.desconto());
        venda.setDescontoTipo(request.descontoTipo());
        venda.setDescontoPercentual(request.descontoPercentual());
        venda.setMotivoDesconto(request.motivoDesconto());
        venda.setObservacao(request.observacao());
        venda.setObservacaoEntrega(request.observacaoEntrega());
        venda.setObservacaoFinanceira(request.observacaoFinanceira());
        venda.setCaixaSessaoId(request.caixaSessaoId());
        venda.setCondicaoPagamentoId(request.condicaoPagamentoId());

        List<ProdutoVenda> itens = new ArrayList<>();
        for (VendaRequestDTO.ItemDTO item : request.itens()) {
            Produto produto = new Produto();
            produto.setIdProduto(item.produtoId());
            ProdutoVenda pv = new ProdutoVenda();
            pv.setProduto(produto);
            pv.setQuantidade(item.quantidade());
            pv.setDescontoTipo(item.descontoTipo());
            pv.setDescontoValor(item.descontoValor());
            pv.setDescontoPercentual(item.descontoPercentual());
            itens.add(pv);
        }
        venda.setItens(itens);

        List<VendaPagamento> pagamentos = new ArrayList<>();
        if (request.pagamentos() != null) {
            for (VendaRequestDTO.PagamentoDTO pag : request.pagamentos()) {
                FormaPagamento fp = new FormaPagamento();
                fp.setIdFormaPagamento(pag.formaPagamentoId());
                VendaPagamento vp = new VendaPagamento();
                vp.setFormaPagamento(fp);
                vp.setValorPago(pag.valorPago());
                vp.setNumeroParcelas(pag.numeroParcelas());
                pagamentos.add(vp);
            }
        }
        venda.setPagamentos(pagamentos);
        return venda;
    }

    private void recordAudit(PdvSyncOperacao op, String evento, String actor, String detalhe) {
        PdvSyncAudit audit = new PdvSyncAudit();
        audit.setOperacaoId(op.getId());
        audit.setEmpresaId(op.getEmpresaId());
        audit.setFilialId(op.getFilialId());
        audit.setIdempotencyKey(op.getIdempotencyKey());
        audit.setEvento(evento);
        audit.setActorLogin(actor);
        audit.setDetalhe(sanitizeReason(detalhe, evento));
        audit.setCriadoEm(LocalDateTime.now());
        auditRepository.save(audit);
    }

    private PdvSyncOperationView toView(PdvSyncOperacao op) {
        return new PdvSyncOperationView(
                op.getId(),
                op.getEmpresaId(),
                op.getFilialId(),
                op.getTerminalCodigo(),
                op.getOperadorLogin(),
                op.getIdempotencyKey(),
                op.getOperationType(),
                op.getFiscalMode(),
                op.getOfflineCreatedAt(),
                op.getStatus(),
                op.getVendaId(),
                op.getNumeroVenda(),
                op.getReceiptCode(),
                op.getConflictCode(),
                op.getConflictReason(),
                op.getResolutionAction(),
                op.getResolvedBy(),
                op.getResolvedAt(),
                op.getCriadoEm(),
                op.getAtualizadoEm());
    }

    private String computePayloadHash(String opType, PdvSyncItemRequest item) {
        String canonical = opType + "|" + item.targetVendaId() + "|"
                + item.expectedCashierSessionId() + "|"
                + Boolean.TRUE.equals(item.nfceContingenciaConfigurada()) + "|"
                + toJson(item.venda()) + "|" + toJson(item.recebimento());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponivel.", ex);
        }
    }

    private String toJson(Object value) {
        if (value == null) {
            return "null";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao serializar payload de sincronizacao.", ex);
        }
    }

    private <T> T fromJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Payload armazenado invalido para reprocessamento.", ex);
        }
    }

    private String generateReceiptCode(Long empresaId, Long filialId) {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return "SYNC-" + empresaId + "-" + filialId + "-" + suffix;
    }

    private String normalizeTerminal(String terminalCodigo) {
        if (terminalCodigo == null || terminalCodigo.isBlank()) {
            return "PDV-WEB";
        }
        String trimmed = terminalCodigo.trim();
        return trimmed.length() > 60 ? trimmed.substring(0, 60) : trimmed;
    }

    private String sanitizeReason(String reason, String fallback) {
        String raw = (reason == null || reason.isBlank()) ? fallback : reason.trim();
        return raw.length() > 500 ? raw.substring(0, 500) : raw;
    }

    private record DomainExecutionResult(Venda venda, String conflictCode, String conflictReason) {
        static DomainExecutionResult ok(Venda venda) {
            return new DomainExecutionResult(venda, null, null);
        }

        static DomainExecutionResult conflict(String code, String reason) {
            return new DomainExecutionResult(null, code, reason);
        }
    }

    private static final class PdvSyncReceiptResponseConflictMarker {
        private PdvSyncReceiptResponseConflictMarker() {
        }

        static PdvSyncReceiptResponse of(String code, String reason) {
            return new PdvSyncReceiptResponse(
                    null, null, null, PdvSyncOutcome.CONFLICT, PdvSyncOperationStatus.CONFLICT,
                    PdvOfflineCapability.OFFLINE_CAPABLE, null, null, null, code, reason, LocalDateTime.now());
        }
    }
}
