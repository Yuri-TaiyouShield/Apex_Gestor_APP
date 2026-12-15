package com.apexgestor.security;

import Model.Cliente;
import Model.ConsentimentoPrivacidade;
import Model.CreditoStatus;
import Model.FinanceiroStatus;
import Model.RefreshToken;
import Repository.ClienteRepository;
import Repository.ConsentimentoPrivacidadeRepository;
import Repository.ContaReceberRepository;
import Repository.CreditoClienteRepository;
import Repository.RefreshTokenRepository;
import Repository.VendaRepository;
import Service.AuditTrailService;
import com.apexgestor.logistica.ports.BinaryStoragePort;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntrega;
import com.apexgestor.logistica.transporte.LogisticaComprovanteEntregaRepository;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivo;
import com.apexgestor.logistica.transporte.LogisticaEvidenciaArquivoRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Job agendado de retencao e anonimizacao LGPD.
 * Purga apenas tokens de sessao expirados/revogados antigos, consentimentos revogados apos prazo legal
 * e evidencias binarias logisticas vencidas; anonimiza PII de clientes inativos sem pendencias financeiras
 * e de comprovantes de entrega (POD) vencidos — nunca exclui registros fiscais/contabeis.
 */
@Component
@ConditionalOnProperty(name = "apex.lgpd.retention.enabled", havingValue = "true")
public class LgpdRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(LgpdRetentionJob.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final ConsentimentoPrivacidadeRepository consentimentoRepository;
    private final ClienteRepository clienteRepository;
    private final VendaRepository vendaRepository;
    private final ContaReceberRepository contaReceberRepository;
    private final CreditoClienteRepository creditoClienteRepository;
    private final AuditTrailService auditTrailService;
    private final LogisticaComprovanteEntregaRepository comprovanteRepository;
    private final LogisticaEvidenciaArquivoRepository evidenciaRepository;
    private final BinaryStoragePort binaryStoragePort;

    private final long refreshTokenRetentionDays;
    private final long revokedConsentRetentionDays;
    private final long inactiveClientRetentionDays;
    private final long logisticaPodRetentionDays;

    public LgpdRetentionJob(
            RefreshTokenRepository refreshTokenRepository,
            ConsentimentoPrivacidadeRepository consentimentoRepository,
            ClienteRepository clienteRepository,
            VendaRepository vendaRepository,
            ContaReceberRepository contaReceberRepository,
            CreditoClienteRepository creditoClienteRepository,
            AuditTrailService auditTrailService,
            long refreshTokenRetentionDays,
            long revokedConsentRetentionDays,
            long inactiveClientRetentionDays) {
        this(
                refreshTokenRepository,
                consentimentoRepository,
                clienteRepository,
                vendaRepository,
                contaReceberRepository,
                creditoClienteRepository,
                auditTrailService,
                null,
                null,
                null,
                refreshTokenRetentionDays,
                revokedConsentRetentionDays,
                inactiveClientRetentionDays,
                1825L);
    }

    @Autowired
    public LgpdRetentionJob(
            RefreshTokenRepository refreshTokenRepository,
            ConsentimentoPrivacidadeRepository consentimentoRepository,
            ClienteRepository clienteRepository,
            VendaRepository vendaRepository,
            ContaReceberRepository contaReceberRepository,
            CreditoClienteRepository creditoClienteRepository,
            AuditTrailService auditTrailService,
            ObjectProvider<LogisticaComprovanteEntregaRepository> comprovanteProvider,
            ObjectProvider<LogisticaEvidenciaArquivoRepository> evidenciaProvider,
            ObjectProvider<BinaryStoragePort> binaryStorageProvider,
            @Value("${apex.lgpd.retention.refresh-token-days:90}") long refreshTokenRetentionDays,
            @Value("${apex.lgpd.retention.revoked-consent-days:1825}") long revokedConsentRetentionDays,
            @Value("${apex.lgpd.retention.inactive-client-days:1825}") long inactiveClientRetentionDays,
            @Value("${apex.lgpd.retention.logistica-pod-days:1825}") long logisticaPodRetentionDays) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.consentimentoRepository = consentimentoRepository;
        this.clienteRepository = clienteRepository;
        this.vendaRepository = vendaRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.creditoClienteRepository = creditoClienteRepository;
        this.auditTrailService = auditTrailService;
        this.comprovanteRepository = comprovanteProvider == null ? null : comprovanteProvider.getIfAvailable();
        this.evidenciaRepository = evidenciaProvider == null ? null : evidenciaProvider.getIfAvailable();
        this.binaryStoragePort = binaryStorageProvider == null ? null : binaryStorageProvider.getIfAvailable();
        this.refreshTokenRetentionDays = Math.max(1L, refreshTokenRetentionDays);
        this.revokedConsentRetentionDays = Math.max(30L, revokedConsentRetentionDays);
        this.inactiveClientRetentionDays = Math.max(30L, inactiveClientRetentionDays);
        this.logisticaPodRetentionDays = Math.max(1L, logisticaPodRetentionDays);
    }

    @Scheduled(cron = "${apex.lgpd.retention.cron:0 0 3 * * *}")
    @Transactional
    public RetentionSummary executeRetentionCycle() {
        LocalDateTime now = LocalDateTime.now();
        int purgedTokens = purgeExpiredRefreshTokens(now.minusDays(refreshTokenRetentionDays));
        int purgedConsents = purgeOldRevokedConsents(now.minusDays(revokedConsentRetentionDays));
        int anonymizedClients = anonymizeEligibleInactiveClients(now, now.minusDays(inactiveClientRetentionDays));
        int anonymizedPods = anonymizeExpiredLogisticsPods(now, now.minusDays(logisticaPodRetentionDays));
        int purgedEvidences = purgeExpiredLogisticsEvidences(now);

        if (purgedTokens > 0 || purgedConsents > 0 || anonymizedClients > 0
                || anonymizedPods > 0 || purgedEvidences > 0) {
            String summary = "tokensPurgados=" + purgedTokens
                    + ";consentimentosRevogadosPurgados=" + purgedConsents
                    + ";clientesAnonimizados=" + anonymizedClients
                    + ";podsAnonimizados=" + anonymizedPods
                    + ";evidenciasLogisticasExpurgadas=" + purgedEvidences;
            auditTrailService.registrarSistema(
                    "LGPD_RETENTION_EXECUTED",
                    "LgpdRetentionJob",
                    null,
                    null,
                    summary,
                    null,
                    null);
            log.info("lgpd_retention_executed {}", summary);
        }
        return new RetentionSummary(purgedTokens, purgedConsents, anonymizedClients, anonymizedPods, purgedEvidences);
    }

    private int purgeExpiredRefreshTokens(LocalDateTime cutoff) {
        List<RefreshToken> expiredOrOldRevoked = refreshTokenRepository
                .findByExpiresAtBeforeOrRevokedAtBefore(cutoff, cutoff);
        if (expiredOrOldRevoked.isEmpty()) {
            return 0;
        }
        refreshTokenRepository.deleteAll(expiredOrOldRevoked);
        return expiredOrOldRevoked.size();
    }

    private int purgeOldRevokedConsents(LocalDateTime cutoff) {
        List<ConsentimentoPrivacidade> expiredConsents = consentimentoRepository
                .findByStatusAndRevogadoEmBefore("REVOGADO", cutoff);
        if (expiredConsents.isEmpty()) {
            return 0;
        }
        consentimentoRepository.deleteAll(expiredConsents);
        return expiredConsents.size();
    }

    private int anonymizeEligibleInactiveClients(LocalDateTime now, LocalDateTime cutoff) {
        List<Cliente> candidates = clienteRepository.findAll().stream()
                .filter(c -> c.getAnonimizadoEm() == null && c.getStatus() == 0)
                .filter(c -> isOlderThanCutoff(c, cutoff))
                .toList();

        int anonymized = 0;
        for (Cliente candidate : candidates) {
            if (candidate.getEmpresaId() == null || candidate.getFilialId() == null) {
                continue;
            }
            long contasAberto = contaReceberRepository.countByClienteIdAndEmpresaIdAndFilialIdAndStatusIn(
                    candidate.getIdCliente(), candidate.getEmpresaId(), candidate.getFilialId(),
                    List.of(FinanceiroStatus.ABERTO, FinanceiroStatus.PARCIAL));
            long creditosAtivos = creditoClienteRepository.countByClienteIdAndEmpresaIdAndFilialIdAndStatusIn(
                    candidate.getIdCliente(), candidate.getEmpresaId(), candidate.getFilialId(),
                    List.of(CreditoStatus.DISPONIVEL, CreditoStatus.PARCIAL));
            if (contasAberto > 0 || creditosAtivos > 0) {
                continue;
            }

            long vendas = vendaRepository.countByClienteIdClienteAndEmpresaIdAndFilialId(
                    candidate.getIdCliente(), candidate.getEmpresaId(), candidate.getFilialId());
            // Nunca deleta cliente ou vendas/registros fiscais; apenas anonimiza PII cadastral.
            Cliente loaded = clienteRepository.findByIdClienteAndEmpresaIdAndFilialId(
                            candidate.getIdCliente(), candidate.getEmpresaId(), candidate.getFilialId())
                    .orElse(candidate);
            if (loaded.getAnonimizadoEm() != null) {
                continue;
            }
            loaded.setNomeRazao("Titular anonimizado " + loaded.getIdCliente());
            loaded.setNomeFantasia(null);
            loaded.setTelefone("00000000000");
            loaded.setCelular(null);
            loaded.setEmail(null);
            loaded.setTipoDocumento(0);
            loaded.setCpfCnpj(String.format("ANON%010d", loaded.getIdCliente()));
            loaded.setRgIe(null);
            loaded.setObservacoes(null);
            loaded.setStatus(0);
            if (loaded.getDeletedAt() == null) {
                loaded.setDeletedAt(now);
            }
            loaded.setDeletedBy(Objects.requireNonNullElse(loaded.getDeletedBy(), "LGPD_RETENTION_JOB"));
            loaded.setAnonimizadoEm(now);
            loaded.setAnonimizadoPor("LGPD_RETENTION_JOB");
            loaded.setBaseLegal(vendas > 0
                    ? "Cumprimento de obrigacao legal/fiscal (art. 16, I, LGPD): historico comercial preservado sem PII."
                    : "Termino do periodo de retencao LGPD (art. 15/16, LGPD).");
            loaded.setMotivoRetencao(vendas > 0
                    ? "Retencao automatica expirada; historico de " + vendas + " venda(s) preservado."
                    : "Retencao automatica expirada sem pendencias financeiras.");
            if (loaded.getEnderecos() != null) {
                loaded.getEnderecos().clear();
            }
            clienteRepository.save(loaded);
            auditTrailService.registrarSistema(
                    "LGPD_CLIENTE_ANONIMIZADO_AUTO",
                    "Cliente",
                    loaded.getIdCliente(),
                    null,
                    "vendasPreservadas=" + vendas,
                    loaded.getEmpresaId(),
                    loaded.getFilialId());
            anonymized++;
        }
        return anonymized;
    }

    private int anonymizeExpiredLogisticsPods(LocalDateTime now, LocalDateTime cutoff) {
        if (comprovanteRepository == null) {
            return 0;
        }
        List<LogisticaComprovanteEntrega> expiredPods = comprovanteRepository
                .findByAnonimizadoEmIsNullAndEntregueEmBefore(cutoff);
        if (expiredPods.isEmpty()) {
            return 0;
        }
        int anonymized = 0;
        for (LogisticaComprovanteEntrega pod : expiredPods) {
            pod.setRecebedorNome("Recebedor anonimizado #" + pod.getIdLogisticaComprovanteEntrega());
            pod.setRecebedorDocumento(null);
            pod.setLatitude(null);
            pod.setLongitude(null);
            pod.setPrecisaoM(null);
            pod.setAnonimizadoEm(now);
            comprovanteRepository.save(pod);
            auditTrailService.registrarSistema(
                    "LGPD_POD_ANONIMIZADO_AUTO",
                    "LogisticaComprovanteEntrega",
                    pod.getIdLogisticaComprovanteEntrega(),
                    null,
                    "ordemEntregaId=" + pod.getOrdemEntregaId(),
                    pod.getEmpresaId(),
                    pod.getFilialId());
            anonymized++;
        }
        return anonymized;
    }

    private int purgeExpiredLogisticsEvidences(LocalDateTime now) {
        if (evidenciaRepository == null) {
            return 0;
        }
        List<LogisticaEvidenciaArquivo> expired = evidenciaRepository
                .findByExpurgadoEmIsNullAndRetencaoAteBefore(now);
        if (expired.isEmpty()) {
            return 0;
        }
        int purged = 0;
        for (LogisticaEvidenciaArquivo ev : expired) {
            boolean deletedFile = false;
            if (binaryStoragePort != null && ev.getStorageKey() != null && !ev.getStorageKey().isBlank()) {
                try {
                    deletedFile = binaryStoragePort.delete(ev.getEmpresaId(), ev.getFilialId(), ev.getStorageKey());
                } catch (RuntimeException ex) {
                    log.warn("lgpd_evidencia_expurgo_storage_falha id={} erro={}",
                            ev.getIdLogisticaEvidenciaArquivo(), ex.getMessage());
                }
            }
            ev.setExpurgadoEm(now);
            if (ev.getAnonimizadoEm() == null) {
                ev.setAnonimizadoEm(now);
            }
            ev.setNomeOriginal("expurgado-" + ev.getIdLogisticaEvidenciaArquivo());
            evidenciaRepository.save(ev);
            auditTrailService.registrarSistema(
                    "LGPD_EVIDENCIA_LOGISTICA_EXPURGADA",
                    "LogisticaEvidenciaArquivo",
                    ev.getIdLogisticaEvidenciaArquivo(),
                    null,
                    "tipo=" + ev.getTipoEvidencia() + ",arquivoRemovido=" + deletedFile,
                    ev.getEmpresaId(),
                    ev.getFilialId());
            purged++;
        }
        return purged;
    }

    private boolean isOlderThanCutoff(Cliente cliente, LocalDateTime cutoff) {
        LocalDateTime reference = cliente.getDeletedAt() != null ? cliente.getDeletedAt() : cliente.getDataCadastro();
        return reference != null && reference.isBefore(cutoff);
    }

    public record RetentionSummary(
            int purgedRefreshTokens,
            int purgedRevokedConsents,
            int anonymizedClients,
            int anonymizedPods,
            int purgedLogisticaEvidences) {

        public RetentionSummary(int purgedRefreshTokens, int purgedRevokedConsents, int anonymizedClients) {
            this(purgedRefreshTokens, purgedRevokedConsents, anonymizedClients, 0, 0);
        }
    }
}
