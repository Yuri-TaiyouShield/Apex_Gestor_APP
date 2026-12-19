package com.apexgestor.pagamentos.pix;

import Repository.ClienteRepository;
import Repository.VendaRepository;
import Service.AuditTrailService;
import Service.PrivacyGuardService;
import com.apexgestor.pagamentos.config.PagamentosTenantSupport;
import com.apexgestor.pagamentos.pix.PixDtos.CriarPixCobrancaRequest;
import com.apexgestor.pagamentos.pix.PixDtos.PixCobrancaResponse;
import com.apexgestor.pagamentos.pix.PixDtos.PixConciliacaoResumoResponse;
import com.apexgestor.pagamentos.pix.PixDtos.PixDevolucaoResponse;
import com.apexgestor.pagamentos.pix.PixDtos.PixWebhookRequest;
import com.apexgestor.pagamentos.pix.PixDtos.PixWebhookResponse;
import com.apexgestor.pagamentos.pix.PixDtos.SolicitarPixDevolucaoRequest;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PixCobrancaService {

    private static final int DEFAULT_EXPIRACAO_SEGUNDOS = 1800;

    private final PixCobrancaRepository cobrancaRepository;
    private final PixDevolucaoRepository devolucaoRepository;
    private final PixBrCodeGenerator brCodeGenerator;
    private final PixProviderRegistry providerRegistry;
    private final PixWebhookSignatureVerifier webhookSignatureVerifier;
    private final PrivacyGuardService privacyGuardService;
    private final PagamentosTenantSupport tenantSupport;
    private final VendaRepository vendaRepository;
    private final ClienteRepository clienteRepository;
    private final AuditTrailService auditTrailService;

    public PixCobrancaService(
            PixCobrancaRepository cobrancaRepository,
            PixDevolucaoRepository devolucaoRepository,
            PixBrCodeGenerator brCodeGenerator,
            PixProviderRegistry providerRegistry,
            PixWebhookSignatureVerifier webhookSignatureVerifier,
            PrivacyGuardService privacyGuardService,
            PagamentosTenantSupport tenantSupport) {
        this(cobrancaRepository, devolucaoRepository, brCodeGenerator, providerRegistry,
                webhookSignatureVerifier, privacyGuardService, tenantSupport, null, null, null);
    }

    @Autowired
    public PixCobrancaService(
            PixCobrancaRepository cobrancaRepository,
            PixDevolucaoRepository devolucaoRepository,
            PixBrCodeGenerator brCodeGenerator,
            PixProviderRegistry providerRegistry,
            PixWebhookSignatureVerifier webhookSignatureVerifier,
            PrivacyGuardService privacyGuardService,
            PagamentosTenantSupport tenantSupport,
            ObjectProvider<VendaRepository> vendaRepositoryProvider,
            ObjectProvider<ClienteRepository> clienteRepositoryProvider,
            ObjectProvider<AuditTrailService> auditTrailServiceProvider) {
        this.cobrancaRepository = cobrancaRepository;
        this.devolucaoRepository = devolucaoRepository;
        this.brCodeGenerator = brCodeGenerator;
        this.providerRegistry = providerRegistry;
        this.webhookSignatureVerifier = webhookSignatureVerifier;
        this.privacyGuardService = privacyGuardService;
        this.tenantSupport = tenantSupport;
        this.vendaRepository = vendaRepositoryProvider == null ? null : vendaRepositoryProvider.getIfAvailable();
        this.clienteRepository = clienteRepositoryProvider == null ? null : clienteRepositoryProvider.getIfAvailable();
        this.auditTrailService = auditTrailServiceProvider == null ? null : auditTrailServiceProvider.getIfAvailable();
    }

    @Transactional
    public PixCobrancaResponse criarCobranca(
            CriarPixCobrancaRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<PixCobranca> existing = cobrancaRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return toResponse(existing.get());
            }
        }

        if (request.vendaId() != null && vendaRepository != null) {
            vendaRepository.findByIdVendaAndEmpresaIdAndFilialId(request.vendaId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Venda nao encontrada no escopo da empresa/filial ativa."));
        }
        if (request.clienteId() != null && clienteRepository != null) {
            clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(request.clienteId(), empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException(
                            "Cliente nao encontrado no escopo da empresa/filial ativa."));
        }

        BigDecimal valor = request.valor().setScale(2, RoundingMode.HALF_UP);
        int expSegundos = request.expiracaoSegundos() != null ? request.expiracaoSegundos() : DEFAULT_EXPIRACAO_SEGUNDOS;
        LocalDateTime expiracao = LocalDateTime.now().plusSeconds(expSegundos);
        String txid = gerarTxidUnico();

        PixProviderPort provider = providerRegistry.resolve(request.provedor());
        String initialBrCode = brCodeGenerator.gerarPayloadDinamico(
                request.chavePix(),
                request.nomeRecebedor(),
                request.cidadeRecebedor(),
                valor,
                txid,
                null);

        PixProviderPort.ChargeResult chargeResult = provider.criarCobrancaDinamica(
                new PixProviderPort.ChargeCommand(
                        empresaId,
                        filialId,
                        txid,
                        request.chavePix().trim(),
                        request.nomeRecebedor().trim(),
                        request.cidadeRecebedor().trim(),
                        valor,
                        expiracao,
                        initialBrCode));

        String finalBrCode = (chargeResult.qrCodeCopiaECola() != null && !chargeResult.qrCodeCopiaECola().isBlank())
                ? chargeResult.qrCodeCopiaECola()
                : initialBrCode;

        PixCobranca entity = new PixCobranca();
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setVendaId(request.vendaId());
        entity.setClienteId(request.clienteId());
        entity.setTxid(txid);
        entity.setChavePix(request.chavePix().trim());
        entity.setNomeRecebedor(request.nomeRecebedor().trim());
        entity.setCidadeRecebedor(request.cidadeRecebedor().trim());
        entity.setProvedor(chargeResult.providerCode().toUpperCase(Locale.ROOT));
        entity.setValor(valor);
        entity.setValorDevolvido(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        entity.setQrCodeCopiaECola(finalBrCode);
        entity.setLocationUrl(chargeResult.locationUrl());
        entity.setExpiracao(expiracao);
        entity.setStatus(PixStatus.ATIVA);
        entity.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        entity.setCriadoPor(userLogin);

        PixCobranca saved = cobrancaRepository.save(entity);
        tenantSupport.audit(
                "PIX_COBRANCA_CRIADA",
                "PixCobranca",
                saved.getIdPixCobranca(),
                null,
                "txid=" + saved.getTxid() + ";valor=" + saved.getValor() + ";provedor=" + saved.getProvedor(),
                httpRequest,
                "Emissao de cobranca PIX dinamica.");
        return toResponse(saved);
    }

    @Transactional
    public PixCobrancaResponse consultarPorId(Long id, Long empresaId, Long filialId) {
        PixCobranca entity = cobrancaRepository.findByIdPixCobrancaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Cobranca PIX nao encontrada."));
        sincronizarExpiracaoSeNecessario(entity);
        return toResponse(entity);
    }

    @Transactional
    public PixCobrancaResponse consultarPorTxid(String txid, Long empresaId, Long filialId) {
        PixCobranca entity = cobrancaRepository.findByTxidAndEmpresaIdAndFilialId(txid, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Cobranca PIX nao encontrada para o txid informado."));
        sincronizarExpiracaoSeNecessario(entity);
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public PageResponse<PixCobrancaResponse> listar(PixStatus status, Long empresaId, Long filialId, Pageable pageable) {
        Page<PixCobranca> page = status == null
                ? cobrancaRepository.findByEmpresaIdAndFilialId(empresaId, filialId, pageable)
                : cobrancaRepository.findByEmpresaIdAndFilialIdAndStatus(empresaId, filialId, status, pageable);
        return PageResponse.from(page, this::toResponse);
    }

    @Transactional
    public PixWebhookResponse processarWebhook(
            String rawPayloadForSignature,
            PixWebhookRequest request,
            String signatureHeader,
            String mtlsVerifyHeader,
            String mtlsFingerprintHeader,
            Long expectedEmpresaId,
            Long expectedFilialId,
            HttpServletRequest httpRequest) {
        webhookSignatureVerifier.verify(rawPayloadForSignature, signatureHeader, mtlsVerifyHeader, mtlsFingerprintHeader);

        PixCobranca cobranca = cobrancaRepository.findByTxid(request.txid().trim())
                .orElseThrow(() -> new EntityNotFoundException("Cobranca PIX nao encontrada para webhook."));

        if (expectedEmpresaId != null && !expectedEmpresaId.equals(cobranca.getEmpresaId())) {
            throw new AccessDeniedException("Webhook PIX pertence a outra empresa.");
        }
        if (expectedFilialId != null && !expectedFilialId.equals(cobranca.getFilialId())) {
            throw new AccessDeniedException("Webhook PIX pertence a outra filial.");
        }

        String webhookIdempKey = (request.webhookIdempotencyKey() != null && !request.webhookIdempotencyKey().isBlank())
                ? request.webhookIdempotencyKey().trim()
                : request.txid().trim() + ":" + request.e2eId().trim();

        if (webhookIdempKey.equals(cobranca.getWebhookIdempotencyKey())
                || (cobranca.getStatus() == PixStatus.CONCLUIDA && request.e2eId().trim().equals(cobranca.getE2eId()))) {
            return new PixWebhookResponse(
                    true,
                    true,
                    cobranca.getTxid(),
                    cobranca.getStatus(),
                    cobranca.getE2eId(),
                    cobranca.getPagoEm());
        }

        if (cobranca.getStatus() == PixStatus.CANCELADA) {
            throw new IllegalStateException("Cobranca PIX cancelada nao pode receber liquidacao.");
        }
        if (sincronizarExpiracaoSeNecessario(cobranca) || cobranca.getStatus() == PixStatus.EXPIRADA) {
            throw new IllegalStateException("Cobranca PIX expirada nao pode ser liquidada.");
        }
        if (cobranca.getStatus() != PixStatus.ATIVA) {
            throw new IllegalStateException("Status atual da cobranca PIX nao permite liquidacao: " + cobranca.getStatus());
        }

        BigDecimal valorPago = request.valorPago().setScale(2, RoundingMode.HALF_UP);
        if (valorPago.compareTo(cobranca.getValor()) != 0) {
            throw new IllegalArgumentException(
                    "Valor pago no webhook (" + valorPago + ") diverge do valor da cobranca (" + cobranca.getValor() + ").");
        }

        cobranca.setStatus(PixStatus.CONCLUIDA);
        cobranca.setE2eId(request.e2eId().trim());
        cobranca.setWebhookIdempotencyKey(webhookIdempKey);
        cobranca.setPagadorNome(trimOrNull(request.pagadorNome()));
        cobranca.setPagadorDocumentoMascarado(
                request.pagadorDocumento() == null || request.pagadorDocumento().isBlank()
                        ? null
                        : privacyGuardService.maskDocument(request.pagadorDocumento()));
        cobranca.setPagoEm(request.pagoEm() != null ? request.pagoEm() : LocalDateTime.now());

        PixCobranca saved = cobrancaRepository.save(cobranca);
        if (auditTrailService != null && privacyGuardService.currentEmpresaId(httpRequest) == null) {
            auditTrailService.registrarSistema(
                    "PIX_WEBHOOK_LIQUIDADO",
                    "PixCobranca",
                    saved.getIdPixCobranca(),
                    PixStatus.ATIVA.name(),
                    "status=" + saved.getStatus() + ";e2eId=" + saved.getE2eId() + ";valor=" + saved.getValor(),
                    saved.getEmpresaId(),
                    saved.getFilialId());
        } else {
            tenantSupport.audit(
                    "PIX_WEBHOOK_LIQUIDADO",
                    "PixCobranca",
                    saved.getIdPixCobranca(),
                    PixStatus.ATIVA.name(),
                    "status=" + saved.getStatus() + ";e2eId=" + saved.getE2eId() + ";valor=" + saved.getValor(),
                    httpRequest,
                    "Liquidacao PIX confirmada via webhook.");
        }

        return new PixWebhookResponse(
                true,
                false,
                saved.getTxid(),
                saved.getStatus(),
                saved.getE2eId(),
                saved.getPagoEm());
    }

    @Transactional
    public PixDevolucaoResponse solicitarDevolucao(
            Long cobrancaId,
            SolicitarPixDevolucaoRequest request,
            Long empresaId,
            Long filialId,
            String userLogin,
            HttpServletRequest httpRequest) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            Optional<PixDevolucao> existing = devolucaoRepository.findByIdempotencyKeyAndEmpresaIdAndFilialId(
                    request.idempotencyKey().trim(), empresaId, filialId);
            if (existing.isPresent()) {
                return PixDevolucaoResponse.from(existing.get());
            }
        }

        PixCobranca cobranca = cobrancaRepository.findByIdPixCobrancaAndEmpresaIdAndFilialId(
                        cobrancaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Cobranca PIX nao encontrada."));

        if (cobranca.getStatus() != PixStatus.CONCLUIDA && cobranca.getStatus() != PixStatus.DEVOLVIDA_PARCIAL) {
            throw new IllegalStateException("Somente cobrancas PIX concluidas podem sofrer devolucao.");
        }

        BigDecimal valorSolicitado = request.valor().setScale(2, RoundingMode.HALF_UP);
        BigDecimal saldoDisponivel = cobranca.getValor().subtract(cobranca.getValorDevolvido());
        if (valorSolicitado.compareTo(saldoDisponivel) > 0) {
            throw new IllegalArgumentException(
                    "Valor de devolucao (" + valorSolicitado + ") excede o saldo disponivel (" + saldoDisponivel + ").");
        }

        String devExternoId = "DEV" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
        PixProviderPort provider = providerRegistry.resolve(cobranca.getProvedor());
        PixProviderPort.RefundResult refundResult = provider.solicitarDevolucao(
                new PixProviderPort.RefundCommand(
                        empresaId,
                        filialId,
                        cobranca.getTxid(),
                        cobranca.getE2eId(),
                        devExternoId,
                        valorSolicitado,
                        request.motivo()));

        PixDevolucao devolucao = new PixDevolucao();
        devolucao.setPixCobrancaId(cobranca.getIdPixCobranca());
        devolucao.setEmpresaId(empresaId);
        devolucao.setFilialId(filialId);
        devolucao.setDevolucaoIdExterno(devExternoId);
        devolucao.setRtrId(refundResult.rtrId());
        devolucao.setIdempotencyKey(trimOrNull(request.idempotencyKey()));
        devolucao.setValor(valorSolicitado);
        devolucao.setMotivo(trimOrNull(request.motivo()));
        devolucao.setStatus(refundResult.status());
        devolucao.setSolicitadoPor(userLogin);
        if (refundResult.status() == PixDevolucaoStatus.CONCLUIDA) {
            devolucao.setConcluidoEm(LocalDateTime.now());
        }
        PixDevolucao savedDev = devolucaoRepository.save(devolucao);

        if (refundResult.status() == PixDevolucaoStatus.CONCLUIDA) {
            BigDecimal novoTotalDevolvido = cobranca.getValorDevolvido().add(valorSolicitado).setScale(2, RoundingMode.HALF_UP);
            cobranca.setValorDevolvido(novoTotalDevolvido);
            cobranca.setStatus(novoTotalDevolvido.compareTo(cobranca.getValor()) >= 0
                    ? PixStatus.DEVOLVIDA_TOTAL
                    : PixStatus.DEVOLVIDA_PARCIAL);
            cobrancaRepository.save(cobranca);
        }

        tenantSupport.audit(
                "PIX_DEVOLUCAO_SOLICITADA",
                "PixDevolucao",
                savedDev.getIdPixDevolucao(),
                null,
                "cobranca=" + cobranca.getIdPixCobranca() + ";valor=" + valorSolicitado + ";status=" + savedDev.getStatus(),
                httpRequest,
                "Solicitacao de devolucao PIX.");

        return PixDevolucaoResponse.from(savedDev);
    }

    @Transactional
    public PixCobrancaResponse cancelarCobranca(
            Long cobrancaId, Long empresaId, Long filialId, HttpServletRequest httpRequest) {
        PixCobranca cobranca = cobrancaRepository.findByIdPixCobrancaAndEmpresaIdAndFilialId(
                        cobrancaId, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Cobranca PIX nao encontrada."));
        if (cobranca.getStatus() == PixStatus.CANCELADA) {
            return toResponse(cobranca);
        }
        if (cobranca.getStatus() != PixStatus.ATIVA && cobranca.getStatus() != PixStatus.EXPIRADA) {
            throw new IllegalStateException("Nao e possivel cancelar cobranca PIX com status " + cobranca.getStatus());
        }
        String previousStatus = cobranca.getStatus().name();
        cobranca.setStatus(PixStatus.CANCELADA);
        cobranca.setCanceladoEm(LocalDateTime.now());
        PixCobranca saved = cobrancaRepository.save(cobranca);
        tenantSupport.audit(
                "PIX_COBRANCA_CANCELADA",
                "PixCobranca",
                saved.getIdPixCobranca(),
                previousStatus,
                PixStatus.CANCELADA.name(),
                httpRequest,
                "Cancelamento manual de cobranca PIX.");
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PixConciliacaoResumoResponse resumoConciliacao(
            LocalDateTime inicio, LocalDateTime fim, Long empresaId, Long filialId) {
        LocalDateTime start = inicio != null ? inicio : LocalDateTime.now().minusDays(30);
        LocalDateTime end = fim != null ? fim : LocalDateTime.now().plusMinutes(1);
        List<PixCobranca> cobrancas = cobrancaRepository.findByEmpresaIdAndFilialIdAndCriadoEmBetween(
                empresaId, filialId, start, end);

        long ativas = 0;
        long concluidas = 0;
        long expiradas = 0;
        long canceladas = 0;
        long devolvidas = 0;
        BigDecimal totalEmitido = BigDecimal.ZERO;
        BigDecimal totalRecebido = BigDecimal.ZERO;
        BigDecimal totalDevolvido = BigDecimal.ZERO;

        for (PixCobranca c : cobrancas) {
            totalEmitido = totalEmitido.add(c.getValor());
            switch (c.getStatus()) {
                case ATIVA -> ativas++;
                case CONCLUIDA -> {
                    concluidas++;
                    totalRecebido = totalRecebido.add(c.getValor());
                }
                case EXPIRADA -> expiradas++;
                case CANCELADA -> canceladas++;
                case DEVOLVIDA_PARCIAL, DEVOLVIDA_TOTAL -> {
                    devolvidas++;
                    totalRecebido = totalRecebido.add(c.getValor());
                    totalDevolvido = totalDevolvido.add(c.getValorDevolvido());
                }
            }
        }

        BigDecimal saldoLiquido = totalRecebido.subtract(totalDevolvido).setScale(2, RoundingMode.HALF_UP);
        return new PixConciliacaoResumoResponse(
                empresaId,
                filialId,
                start,
                end,
                cobrancas.size(),
                ativas,
                concluidas,
                expiradas,
                canceladas,
                devolvidas,
                totalEmitido.setScale(2, RoundingMode.HALF_UP),
                totalRecebido.setScale(2, RoundingMode.HALF_UP),
                totalDevolvido.setScale(2, RoundingMode.HALF_UP),
                saldoLiquido);
    }

    private boolean sincronizarExpiracaoSeNecessario(PixCobranca cobranca) {
        if (cobranca.getStatus() == PixStatus.ATIVA && LocalDateTime.now().isAfter(cobranca.getExpiracao())) {
            cobranca.setStatus(PixStatus.EXPIRADA);
            cobrancaRepository.save(cobranca);
            return true;
        }
        return false;
    }

    private PixCobrancaResponse toResponse(PixCobranca entity) {
        List<PixDevolucao> devs = devolucaoRepository.findByPixCobrancaIdAndEmpresaIdAndFilialIdOrderBySolicitadoEmDesc(
                entity.getIdPixCobranca(), entity.getEmpresaId(), entity.getFilialId());
        return PixCobrancaResponse.from(entity, devs);
    }

    private String gerarTxidUnico() {
        return "APEX" + UUID.randomUUID().toString().replace("-", "").substring(0, 28).toUpperCase(Locale.ROOT);
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
