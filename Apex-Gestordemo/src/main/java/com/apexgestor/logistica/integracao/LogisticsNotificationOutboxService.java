package com.apexgestor.logistica.integracao;

import Model.Notificacao;
import Repository.NotificacaoRepository;
import com.apexgestor.comercial.config.ComercialProperties;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.EnfileirarNotificacaoCommand;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.NotificacaoOutboxResponse;
import com.apexgestor.logistica.integracao.NotificacaoOutboxDtos.OutboxDispatchRequestedEvent;
import com.apexgestor.shared.pagination.PageResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class LogisticsNotificationOutboxService {

    private static final Logger log = LoggerFactory.getLogger(LogisticsNotificationOutboxService.class);

    private final LogisticaNotificacaoOutboxRepository outboxRepository;
    private final NotificacaoRepository notificacaoRepository;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ObjectProvider<ComercialProperties> comercialPropertiesProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    @Value("${apex.logistica.notifications.in-app.enabled:true}")
    private boolean inAppEnabled = true;

    @Value("${apex.messaging.email.enabled:false}")
    private boolean emailEnabled = false;

    @Value("${apex.messaging.email.from:noreply@apexgestor.local}")
    private String emailFrom = "noreply@apexgestor.local";

    @Value("${apex.logistica.whatsapp.enabled:false}")
    private boolean whatsappEnabled = false;

    @Value("${apex.messaging.outbox.max-attempts:5}")
    private int maxAttempts = 5;

    @Value("${apex.messaging.outbox.base-delay-seconds:30}")
    private long baseDelaySeconds = 30L;

    public LogisticsNotificationOutboxService(
            LogisticaNotificacaoOutboxRepository outboxRepository,
            NotificacaoRepository notificacaoRepository,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ObjectProvider<ComercialProperties> comercialPropertiesProvider,
            ApplicationEventPublisher eventPublisher) {
        this.outboxRepository = outboxRepository;
        this.notificacaoRepository = notificacaoRepository;
        this.mailSenderProvider = mailSenderProvider;
        this.comercialPropertiesProvider = comercialPropertiesProvider;
        this.eventPublisher = eventPublisher;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Grava os registros do outbox na mesma transacao de negocio (Transactional Outbox)
     * e solicita o despacho apos commit via {@link TransactionalEventListener}.
     */
    @Transactional
    public List<LogisticaNotificacaoOutbox> enfileirar(EnfileirarNotificacaoCommand cmd) {
        if (cmd == null || cmd.empresaId() == null || cmd.filialId() == null || cmd.eventoTipo() == null) {
            return List.of();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (cmd.payload() != null) {
            body.putAll(cmd.payload());
        }
        if (cmd.mensagem() != null && !cmd.mensagem().isBlank()) {
            body.putIfAbsent("mensagem", cmd.mensagem());
        }
        String payloadJson = serializeJson(body);

        List<LogisticaNotificacaoOutbox> created = new ArrayList<>(3);
        created.add(criarSeNaoExiste(cmd, NotificacaoLogisticaCanal.IN_APP, "FILIAL-" + cmd.filialId(), payloadJson));
        created.add(criarSeNaoExiste(cmd, NotificacaoLogisticaCanal.EMAIL, trimToNull(cmd.emailDestinatario()), payloadJson));
        created.add(criarSeNaoExiste(cmd, NotificacaoLogisticaCanal.WHATSAPP, trimToNull(cmd.telefoneDestinatario()), payloadJson));

        for (LogisticaNotificacaoOutbox item : created) {
            if (item != null && item.getIdLogisticaNotificacaoOutbox() != null
                    && item.getStatus() == NotificacaoOutboxStatus.PENDENTE) {
                eventPublisher.publishEvent(new OutboxDispatchRequestedEvent(item.getIdLogisticaNotificacaoOutbox()));
            }
        }
        return created;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOutboxDispatchRequested(OutboxDispatchRequestedEvent event) {
        if (event == null || event.outboxId() == null) {
            return;
        }
        processarRegistro(event.outboxId());
    }

    @Scheduled(fixedDelayString = "${apex.logistica.notifications.outbox.poll-ms:60000}")
    @Transactional
    public int processarPendentes() {
        List<LogisticaNotificacaoOutbox> pendentes = outboxRepository
                .findTop50ByStatusInAndProximaTentativaEmLessThanEqualOrderByCriadoEmAsc(
                        List.of(NotificacaoOutboxStatus.PENDENTE, NotificacaoOutboxStatus.FALHA),
                        LocalDateTime.now());
        int processed = 0;
        for (LogisticaNotificacaoOutbox item : pendentes) {
            despachar(item);
            processed++;
        }
        return processed;
    }

    @Transactional
    public void processarRegistro(Long outboxId) {
        outboxRepository.findById(outboxId).ifPresent(item -> {
            if (item.getStatus() == NotificacaoOutboxStatus.PENDENTE
                    || item.getStatus() == NotificacaoOutboxStatus.FALHA) {
                despachar(item);
            }
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificacaoOutboxResponse> listar(
            NotificacaoLogisticaEventoTipo eventoTipo,
            NotificacaoLogisticaCanal canal,
            NotificacaoOutboxStatus status,
            String referenciaTipo,
            Long referenciaId,
            Long empresaId,
            Long filialId,
            Pageable pageable) {
        Specification<LogisticaNotificacaoOutbox> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                eventoTipo == null ? null : (root, query, cb) -> cb.equal(root.get("eventoTipo"), eventoTipo),
                canal == null ? null : (root, query, cb) -> cb.equal(root.get("canal"), canal),
                status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status),
                referenciaTipo == null || referenciaTipo.isBlank()
                        ? null
                        : (root, query, cb) -> cb.equal(root.get("referenciaTipo"), referenciaTipo.trim()),
                referenciaId == null ? null : (root, query, cb) -> cb.equal(root.get("referenciaId"), referenciaId));
        Page<LogisticaNotificacaoOutbox> page = outboxRepository.findAll(spec, pageable);
        return PageResponse.from(page.map(NotificacaoOutboxResponse::from));
    }

    private LogisticaNotificacaoOutbox criarSeNaoExiste(
            EnfileirarNotificacaoCommand cmd,
            NotificacaoLogisticaCanal canal,
            String destinatario,
            String payloadJson) {
        String idempKey = cmd.baseIdempotencyKey() != null && !cmd.baseIdempotencyKey().isBlank()
                ? truncate(cmd.baseIdempotencyKey().trim() + ":" + canal.name(), 128)
                : null;
        if (idempKey != null) {
            Optional<LogisticaNotificacaoOutbox> existing = outboxRepository
                    .findByIdempotencyKeyAndEmpresaId(idempKey, cmd.empresaId());
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        LogisticaNotificacaoOutbox row = new LogisticaNotificacaoOutbox();
        row.setEmpresaId(cmd.empresaId());
        row.setFilialId(cmd.filialId());
        row.setEventoTipo(cmd.eventoTipo());
        row.setCanal(canal);
        row.setReferenciaTipo(truncate(cmd.referenciaTipo(), 40));
        row.setReferenciaId(cmd.referenciaId());
        row.setDestinatario(truncate(destinatario, 180));
        row.setAssunto(truncate(cmd.assunto(), 200));
        row.setPayloadJson(payloadJson);
        row.setStatus(NotificacaoOutboxStatus.PENDENTE);
        row.setTentativas(0);
        row.setProximaTentativaEm(LocalDateTime.now());
        row.setIdempotencyKey(idempKey);
        return outboxRepository.save(row);
    }

    private void despachar(LogisticaNotificacaoOutbox item) {
        LocalDateTime now = LocalDateTime.now();
        try {
            switch (item.getCanal()) {
                case IN_APP -> despacharInApp(item, now);
                case EMAIL -> despacharEmail(item, now);
                case WHATSAPP -> despacharWhatsApp(item, now);
            }
        } catch (RuntimeException ex) {
            int nextAttempt = item.getTentativas() + 1;
            item.setTentativas(nextAttempt);
            item.setUltimoErro(truncate(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName(), 500));
            if (nextAttempt >= Math.max(1, maxAttempts)) {
                item.setStatus(NotificacaoOutboxStatus.DEAD_LETTER);
                item.setProximaTentativaEm(null);
            } else {
                item.setStatus(NotificacaoOutboxStatus.FALHA);
                long delay = Math.max(5L, baseDelaySeconds) * (1L << Math.min(6, nextAttempt - 1));
                item.setProximaTentativaEm(now.plusSeconds(delay));
            }
            log.warn("logistica_notificacao_outbox_falha id={} canal={} tentativa={} erro={}",
                    item.getIdLogisticaNotificacaoOutbox(), item.getCanal(), nextAttempt, item.getUltimoErro());
        }
        outboxRepository.save(item);
    }

    private void despacharInApp(LogisticaNotificacaoOutbox item, LocalDateTime now) {
        if (!inAppEnabled) {
            marcarIgnorada(item, "Notificacoes IN_APP desabilitadas na configuracao.");
            return;
        }
        Notificacao notif = new Notificacao();
        notif.setEmpresaId(item.getEmpresaId());
        notif.setFilialId(item.getFilialId());
        notif.setTipo(truncate("LOGISTICA_" + item.getEventoTipo().name(), 60));
        notif.setTitulo(truncate(item.getAssunto() != null ? item.getAssunto() : item.getEventoTipo().name(), 120));
        notif.setMensagem(truncate(extrairMensagem(item), 500));
        notif.setStatus("PENDENTE");
        notif.setEntidadeTipo(truncate(item.getReferenciaTipo() != null ? item.getReferenciaTipo() : "LOGISTICA", 60));
        notif.setEntidadeId(item.getReferenciaId());
        notificacaoRepository.save(notif);

        item.setTentativas(item.getTentativas() + 1);
        item.setStatus(NotificacaoOutboxStatus.ENVIADA);
        item.setEnviadaEm(now);
        item.setProximaTentativaEm(null);
        item.setUltimoErro(null);
    }

    private void despacharEmail(LogisticaNotificacaoOutbox item, LocalDateTime now) {
        if (!emailEnabled) {
            marcarIgnorada(item, "Envio de e-mail desabilitado (apex.messaging.email.enabled=false).");
            return;
        }
        JavaMailSender mailSender = mailSenderProvider != null ? mailSenderProvider.getIfAvailable() : null;
        if (mailSender == null) {
            marcarIgnorada(item, "JavaMailSender nao configurado no ambiente.");
            return;
        }
        String to = trimToNull(item.getDestinatario());
        if (to == null || !to.contains("@")) {
            marcarIgnorada(item, "Destinatario sem e-mail valido cadastrado.");
            return;
        }
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(stripHeaderInjection(emailFrom));
        msg.setTo(stripHeaderInjection(to));
        msg.setSubject(stripHeaderInjection(item.getAssunto() != null ? item.getAssunto() : item.getEventoTipo().name()));
        msg.setText(extrairMensagem(item));
        mailSender.send(msg);

        item.setTentativas(item.getTentativas() + 1);
        item.setStatus(NotificacaoOutboxStatus.ENVIADA);
        item.setEnviadaEm(now);
        item.setProximaTentativaEm(null);
        item.setUltimoErro(null);
    }

    private void despacharWhatsApp(LogisticaNotificacaoOutbox item, LocalDateTime now) {
        if (!whatsappEnabled || !isWhatsAppCloudConfigured()) {
            marcarIgnorada(item, "Integracao WhatsApp nao configurada ou desabilitada.");
            return;
        }
        String phone = trimToNull(item.getDestinatario());
        if (phone == null || phone.replaceAll("\\D", "").length() < 10) {
            marcarIgnorada(item, "Destinatario sem telefone valido para WhatsApp.");
            return;
        }
        // Quando provedor oficial estiver configurado, despacho e delegado ao adaptador oficial.
        marcarIgnorada(item, "Provedor WhatsApp configurado apenas em modo passivo sem gateway externo ativo.");
    }

    private boolean isWhatsAppCloudConfigured() {
        ComercialProperties props = comercialPropertiesProvider != null ? comercialPropertiesProvider.getIfAvailable() : null;
        if (props == null || props.getOrcamento() == null) {
            return false;
        }
        String phoneId = props.getOrcamento().getWhatsappPhoneNumberId();
        String token = props.getOrcamento().getWhatsappBearerToken();
        return phoneId != null && !phoneId.isBlank() && token != null && !token.isBlank();
    }

    private void marcarIgnorada(LogisticaNotificacaoOutbox item, String motivo) {
        item.setTentativas(item.getTentativas() + 1);
        item.setStatus(NotificacaoOutboxStatus.IGNORADA_SEM_INTEGRACAO);
        item.setUltimoErro(truncate(motivo, 500));
        item.setProximaTentativaEm(null);
    }

    private String extrairMensagem(LogisticaNotificacaoOutbox item) {
        if (item.getPayloadJson() != null && !item.getPayloadJson().isBlank()) {
            try {
                var tree = objectMapper.readTree(item.getPayloadJson());
                if (tree.hasNonNull("mensagem")) {
                    return tree.get("mensagem").asText();
                }
            } catch (JsonProcessingException ignored) {
                // fallback abaixo
            }
        }
        return item.getAssunto() != null ? item.getAssunto() : item.getEventoTipo().name();
    }

    private String serializeJson(Map<String, Object> body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private static String stripHeaderInjection(String value) {
        return value == null ? null : value.replaceAll("[\\r\\n]+", " ").trim();
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
