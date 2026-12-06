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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Job agendado de retencao e anonimizacao LGPD.
 * Purga apenas tokens de sessao expirados/revogados antigos e consentimentos revogados apos prazo legal,
 * e anonimiza PII de clientes inativos sem pendencias financeiras abertas — nunca exclui registros fiscais/contabeis.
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

    private final long refreshTokenRetentionDays;
    private final long revokedConsentRetentionDays;
    private final long inactiveClientRetentionDays;

    public LgpdRetentionJob(
            RefreshTokenRepository refreshTokenRepository,
            ConsentimentoPrivacidadeRepository consentimentoRepository,
            ClienteRepository clienteRepository,
            VendaRepository vendaRepository,
            ContaReceberRepository contaReceberRepository,
            CreditoClienteRepository creditoClienteRepository,
            AuditTrailService auditTrailService,
            @Value("${apex.lgpd.retention.refresh-token-days:90}") long refreshTokenRetentionDays,
            @Value("${apex.lgpd.retention.revoked-consent-days:1825}") long revokedConsentRetentionDays,
            @Value("${apex.lgpd.retention.inactive-client-days:1825}") long inactiveClientRetentionDays) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.consentimentoRepository = consentimentoRepository;
        this.clienteRepository = clienteRepository;
        this.vendaRepository = vendaRepository;
        this.contaReceberRepository = contaReceberRepository;
        this.creditoClienteRepository = creditoClienteRepository;
        this.auditTrailService = auditTrailService;
        this.refreshTokenRetentionDays = Math.max(1L, refreshTokenRetentionDays);
        this.revokedConsentRetentionDays = Math.max(30L, revokedConsentRetentionDays);
        this.inactiveClientRetentionDays = Math.max(30L, inactiveClientRetentionDays);
    }

    @Scheduled(cron = "${apex.lgpd.retention.cron:0 0 3 * * *}")
    @Transactional
    public RetentionSummary executeRetentionCycle() {
        LocalDateTime now = LocalDateTime.now();
        int purgedTokens = purgeExpiredRefreshTokens(now.minusDays(refreshTokenRetentionDays));
        int purgedConsents = purgeOldRevokedConsents(now.minusDays(revokedConsentRetentionDays));
        int anonymizedClients = anonymizeEligibleInactiveClients(now, now.minusDays(inactiveClientRetentionDays));

        if (purgedTokens > 0 || purgedConsents > 0 || anonymizedClients > 0) {
            String summary = "tokensPurgados=" + purgedTokens
                    + ";consentimentosRevogadosPurgados=" + purgedConsents
                    + ";clientesAnonimizados=" + anonymizedClients;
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
        return new RetentionSummary(purgedTokens, purgedConsents, anonymizedClients);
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
        List<ConsentimentoPrivacidade> expiredConsents = consentimentoRepository.findAll().stream()
                .filter(c -> "REVOGADO".equalsIgnoreCase(c.getStatus())
                        && c.getRevogadoEm() != null
                        && c.getRevogadoEm().isBefore(cutoff))
                .toList();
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

    private boolean isOlderThanCutoff(Cliente cliente, LocalDateTime cutoff) {
        LocalDateTime reference = cliente.getDeletedAt() != null ? cliente.getDeletedAt() : cliente.getDataCadastro();
        return reference != null && reference.isBefore(cutoff);
    }

    public record RetentionSummary(int purgedRefreshTokens, int purgedRevokedConsents, int anonymizedClients) {
    }
}
