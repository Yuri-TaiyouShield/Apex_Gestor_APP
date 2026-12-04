package com.apexgestor.fiscal.service;

import Model.AuditLog;
import Model.Notificacao;
import Repository.AuditLogRepository;
import Repository.NotificacaoRepository;
import com.apexgestor.fiscal.domain.UfIbgeRegistry;
import com.apexgestor.fiscal.domain.UfIbgeRegistry.UfFiscalInfo;
import com.apexgestor.fiscal.dto.FiscalDtos.ContingenciaOutboxResponse;
import com.apexgestor.fiscal.model.AmbienteFiscal;
import com.apexgestor.fiscal.model.ConfiguracaoFiscalFilial;
import com.apexgestor.fiscal.model.ModeloDocumentoFiscal;
import com.apexgestor.fiscal.model.NotaFiscalContingenciaOutbox;
import com.apexgestor.fiscal.model.NotaFiscalSaida;
import com.apexgestor.fiscal.model.StatusContingenciaOutbox;
import com.apexgestor.fiscal.model.StatusNotaFiscal;
import com.apexgestor.fiscal.model.TipoEmissaoFiscal;
import com.apexgestor.fiscal.provider.FiscalProviderPort;
import com.apexgestor.fiscal.provider.FiscalProviderPort.AutorizacaoRequest;
import com.apexgestor.fiscal.provider.FiscalProviderPort.AutorizacaoResponse;
import com.apexgestor.fiscal.provider.FiscalProviderRouter;
import com.apexgestor.fiscal.repository.ConfiguracaoFiscalFilialRepository;
import com.apexgestor.fiscal.repository.NotaFiscalContingenciaOutboxRepository;
import com.apexgestor.fiscal.repository.NotaFiscalSaidaRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servico de contingencia fiscal com validacao legal por UF:
 * - NFC-e 65: contingencia off-line (tpEmis=9) com outbox persistente e alerta < 6h do prazo legal (24h)
 * - NF-e 55: SVC-AN (6), SVC-RS (7), EPEC (4 - bloqueado em UFs que vedam como PR/PB) e FS-DA (2)
 */
@Service
public class ContingenciaFiscalService {

    private static final int MAX_ATTEMPTS = 8;
    private static final int[] BACKOFF_MINUTES = {1, 5, 15, 30, 60, 120, 240, 360};

    private final ConfiguracaoFiscalFilialRepository configRepository;
    private final ConfiguracaoFiscalService configService;
    private final NotaFiscalContingenciaOutboxRepository outboxRepository;
    private final NotaFiscalSaidaRepository notaRepository;
    private final FiscalProviderRouter providerRouter;
    private final NotificacaoRepository notificacaoRepository;
    private final AuditLogRepository auditLogRepository;

    public ContingenciaFiscalService(
            ConfiguracaoFiscalFilialRepository configRepository,
            ConfiguracaoFiscalService configService,
            NotaFiscalContingenciaOutboxRepository outboxRepository,
            NotaFiscalSaidaRepository notaRepository,
            FiscalProviderRouter providerRouter,
            NotificacaoRepository notificacaoRepository,
            AuditLogRepository auditLogRepository) {
        this.configRepository = configRepository;
        this.configService = configService;
        this.outboxRepository = outboxRepository;
        this.notaRepository = notaRepository;
        this.providerRouter = providerRouter;
        this.notificacaoRepository = notificacaoRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public void validarRegrasLegaisContingencia(String uf, ModeloDocumentoFiscal modelo, TipoEmissaoFiscal tipo) {
        if (tipo == TipoEmissaoFiscal.NORMAL) {
            return;
        }
        UfFiscalInfo ufInfo = UfIbgeRegistry.resolve(uf);
        if (tipo == TipoEmissaoFiscal.OFFLINE_NFCE) {
            if (modelo != ModeloDocumentoFiscal.NFCE) {
                throw new IllegalArgumentException(
                        "Contingencia off-line (tpEmis=9) e exclusiva para NFC-e modelo 65; para NF-e 55 utilize SVC-AN/SVC-RS, EPEC ou FS-DA.");
            }
            if (!ufInfo.permiteOfflineNfce()) {
                throw new IllegalArgumentException("UF " + ufInfo.uf() + " nao habilitada para contingencia off-line NFC-e.");
            }
            return;
        }
        if (modelo == ModeloDocumentoFiscal.NFCE) {
            throw new IllegalArgumentException("NFC-e modelo 65 deve utilizar contingencia OFFLINE_NFCE (tpEmis=9), nao " + tipo.name() + ".");
        }
        if (tipo == TipoEmissaoFiscal.EPEC && !ufInfo.permiteEpec()) {
            throw new IllegalArgumentException(
                    "UF " + ufInfo.uf() + " veda emissao NF-e em contingencia EPEC (tpEmis=4). Utilize SVC (" + ufInfo.autorizadorContingenciaNfe() + ").");
        }
    }

    @Transactional
    public void ativarContingencia(Long empresaId, Long filialId, String tipoContingencia, String motivo, String actor) {
        if (motivo == null || motivo.trim().length() < 15) {
            throw new IllegalArgumentException("Motivo da contingencia exige ao menos 15 caracteres (regra MOC xJust).");
        }
        TipoEmissaoFiscal tipo = TipoEmissaoFiscal.fromStringOrCodigo(tipoContingencia);
        if (tipo == TipoEmissaoFiscal.NORMAL) {
            throw new IllegalArgumentException("Informe um tipo de contingencia valido (OFFLINE_NFCE, SVC_AN, SVC_RS, EPEC, FS_DA).");
        }
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        ModeloDocumentoFiscal modeloRef = tipo == TipoEmissaoFiscal.OFFLINE_NFCE
                ? ModeloDocumentoFiscal.NFCE
                : ModeloDocumentoFiscal.NFE;
        validarRegrasLegaisContingencia(cfg.getUf(), modeloRef, tipo);

        cfg.setContingenciaAtiva(true);
        cfg.setModoContingencia(tipo.name());
        cfg.setContingenciaMotivo(motivo.trim());
        cfg.setContingenciaInicio(LocalDateTime.now());
        cfg.setAtualizadoPor(actor);
        configRepository.save(cfg);

        registrarAuditoria(empresaId, filialId, actor, "CONTINGENCIA_ATIVADA", cfg.getIdConfigFiscal(),
                "Modo=" + tipo.name() + "; motivo=" + motivo.trim());
    }

    @Transactional
    public void desativarContingencia(Long empresaId, Long filialId, String actor) {
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(empresaId, filialId);
        cfg.setContingenciaAtiva(false);
        cfg.setModoContingencia(null);
        cfg.setContingenciaMotivo(null);
        cfg.setContingenciaInicio(null);
        cfg.setAtualizadoPor(actor);
        configRepository.save(cfg);

        registrarAuditoria(empresaId, filialId, actor, "CONTINGENCIA_DESATIVADA", cfg.getIdConfigFiscal(),
                "Retorno ao modo NORMAL (tpEmis=1).");
    }

    @Transactional
    public NotaFiscalContingenciaOutbox enfileirarOutbox(NotaFiscalSaida nota, String uf, TipoEmissaoFiscal tipo) {
        UfFiscalInfo ufInfo = UfIbgeRegistry.resolve(uf);
        LocalDateTime prazo = nota.getDataEmissao().plusHours(ufInfo.prazoHorasOfflineNfce());
        NotaFiscalContingenciaOutbox outbox = outboxRepository.findByNotaFiscalSaidaIdNfSaida(nota.getIdNfSaida())
                .orElseGet(NotaFiscalContingenciaOutbox::new);
        outbox.setNotaFiscalSaida(nota);
        outbox.setEmpresaId(nota.getEmpresaId());
        outbox.setFilialId(nota.getFilialId());
        outbox.setTipoContingencia(tipo.name());
        outbox.setStatus(StatusContingenciaOutbox.PENDENTE);
        outbox.setPrazoLegalAte(prazo);
        outbox.setProximaTentativaEm(LocalDateTime.now().plusMinutes(1));
        return outboxRepository.save(outbox);
    }

    @Transactional(readOnly = true)
    public List<ContingenciaOutboxResponse> listarOutbox(Long empresaId, Long filialId) {
        return outboxRepository.findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(empresaId, filialId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ContingenciaOutboxResponse reenviarNotaContingencia(Long nfSaidaId, Long empresaId, Long filialId, String actor) {
        NotaFiscalSaida nota = notaRepository.findByIdNfSaidaAndEmpresaIdAndFilialId(nfSaidaId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException("Nota fiscal nao encontrada para esta filial."));
        NotaFiscalContingenciaOutbox item = outboxRepository.findByNotaFiscalSaidaIdNfSaida(nota.getIdNfSaida())
                .orElseThrow(() -> new IllegalArgumentException("Nota fiscal nao possui registro pendente em contingencia."));
        processarItemOutbox(item, actor);
        return toResponse(item);
    }

    @Scheduled(fixedDelayString = "${apex.fiscal.contingencia.poll-ms:60000}")
    @Transactional
    public int processarOutboxPendentes() {
        LocalDateTime agora = LocalDateTime.now();
        List<NotaFiscalContingenciaOutbox> pendentes = outboxRepository
                .findByStatusInAndProximaTentativaEmLessThanEqualOrderByPrazoLegalAteAsc(
                        List.of(StatusContingenciaOutbox.PENDENTE), agora);
        int processados = 0;
        for (NotaFiscalContingenciaOutbox item : pendentes) {
            processarItemOutbox(item, "contingencia-worker");
            processados++;
        }
        return processados;
    }

    private void processarItemOutbox(NotaFiscalContingenciaOutbox item, String actor) {
        LocalDateTime agora = LocalDateTime.now();
        if (!item.isAlertaPrazoEmitido() && Duration.between(agora, item.getPrazoLegalAte()).toHours() <= 6) {
            item.setAlertaPrazoEmitido(true);
            Notificacao notif = new Notificacao();
            notif.setTipo("FISCAL_CONTINGENCIA_PRAZO");
            notif.setTitulo("Urgente: Contingencia fiscal proxima do prazo legal");
            notif.setMensagem("Nota " + item.getNotaFiscalSaida().getChaveAcesso()
                    + " emitida em contingencia com prazo legal ate " + item.getPrazoLegalAte() + ".");
            notif.setStatus("PENDENTE");
            notif.setEntidadeTipo("NOTA_FISCAL_SAIDA");
            notif.setEntidadeId(item.getNotaFiscalSaida().getIdNfSaida());
            notif.setEmpresaId(item.getEmpresaId());
            notif.setFilialId(item.getFilialId());
            notificacaoRepository.save(notif);
        }

        NotaFiscalSaida nota = item.getNotaFiscalSaida();
        ConfiguracaoFiscalFilial cfg = configService.getOrInitLocked(item.getEmpresaId(), item.getFilialId());
        AmbienteFiscal ambiente = AmbienteFiscal.fromCodigo(nota.getAmbiente());
        ModeloDocumentoFiscal modelo = ModeloDocumentoFiscal.fromCodigo(nota.getModelo());

        try {
            FiscalProviderPort provider = providerRouter.resolve(cfg.getProvedorFiscal(), ambiente);
            AutorizacaoResponse resp = provider.autorizar(new AutorizacaoRequest(
                    item.getEmpresaId(),
                    item.getFilialId(),
                    cfg.getUf(),
                    ambiente,
                    modelo,
                    nota.getChaveAcesso(),
                    nota.getTipoEmissao(),
                    nota.getXmlEnvio(),
                    cfg.getProvedorEndpoint(),
                    configService.decryptProvedorToken(cfg)));

            if (resp.autorizado()) {
                nota.setStatusSefaz(StatusNotaFiscal.AUTORIZADA);
                nota.setCodigoStatusSefaz(resp.codigoStatusSefaz());
                nota.setMotivoSefaz(resp.motivoSefaz());
                nota.setNumeroProtocolo(resp.numeroProtocolo());
                nota.setProtocoloAutorizadoEm(resp.autorizadoEm() != null ? resp.autorizadoEm() : agora);
                if (resp.xmlProtocolado() != null && !resp.xmlProtocolado().isBlank()) {
                    nota.setXmlAutorizado(resp.xmlProtocolado());
                    nota.setXmlHashSha256(sha256Hex(resp.xmlProtocolado()));
                }
                notaRepository.save(nota);

                item.setStatus(StatusContingenciaOutbox.TRANSMITIDA);
                item.setTransmitidoEm(agora);
                item.setUltimoErro(null);
                outboxRepository.save(item);
                registrarAuditoria(item.getEmpresaId(), item.getFilialId(), actor, "CONTINGENCIA_TRANSMITIDA",
                        nota.getIdNfSaida(), "Protocolo=" + resp.numeroProtocolo());
                return;
            }
            registrarFalhaOutbox(item, "Rejeicao SEFAZ " + resp.codigoStatusSefaz() + ": " + resp.motivoSefaz(), agora);
        } catch (Exception ex) {
            registrarFalhaOutbox(item, ex.getMessage(), agora);
        }
    }

    private void registrarFalhaOutbox(NotaFiscalContingenciaOutbox item, String erro, LocalDateTime agora) {
        int nextAttempt = item.getTentativas() + 1;
        item.setTentativas(nextAttempt);
        item.setUltimoErro(erro == null ? "Erro na retransmissao" : (erro.length() <= 500 ? erro : erro.substring(0, 500)));
        if (nextAttempt >= MAX_ATTEMPTS) {
            item.setStatus(StatusContingenciaOutbox.FALHA_PERMANENTE);
        } else {
            int backoffMin = BACKOFF_MINUTES[Math.min(nextAttempt - 1, BACKOFF_MINUTES.length - 1)];
            item.setStatus(StatusContingenciaOutbox.PENDENTE);
            item.setProximaTentativaEm(agora.plusMinutes(backoffMin));
        }
        outboxRepository.save(item);
    }

    private ContingenciaOutboxResponse toResponse(NotaFiscalContingenciaOutbox item) {
        NotaFiscalSaida nf = item.getNotaFiscalSaida();
        return new ContingenciaOutboxResponse(
                item.getIdContingenciaOutbox(),
                nf.getIdNfSaida(),
                nf.getChaveAcesso(),
                nf.getModelo(),
                nf.getNumero(),
                nf.getSerie(),
                item.getTipoContingencia(),
                item.getStatus(),
                item.getPrazoLegalAte(),
                item.isAlertaPrazoEmitido(),
                item.getTentativas(),
                item.getProximaTentativaEm(),
                item.getUltimoErro(),
                item.getTransmitidoEm());
    }

    private void registrarAuditoria(Long empresaId, Long filialId, String actor, String acao, Long entidadeId, String msg) {
        AuditLog log = new AuditLog();
        log.setEmpresaId(empresaId);
        log.setFilialId(filialId);
        log.setUsuarioLogin(actor == null || actor.isBlank() ? "sistema" : actor);
        log.setModulo("FISCAL");
        log.setAcao(acao);
        log.setEntidade("NOTA_FISCAL_CONTINGENCIA");
        log.setEntidadeId(entidadeId);
        log.setJustificativa(msg != null && msg.length() > 255 ? msg.substring(0, 255) : msg);
        log.setCriadoEm(LocalDateTime.now());
        auditLogRepository.save(log);
    }

    private static String sha256Hex(String content) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            return null;
        }
    }
}
