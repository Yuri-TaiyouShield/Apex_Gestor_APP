package Service;

import Model.AuditLog;
import Repository.AuditLogRepository;
import com.Apex.Apex_Gestordemo.web.RequestTraceFilter;
import com.apexgestor.shared.web.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class AuditTrailService {

    private final AuditLogRepository auditLogRepository;
    private final PrivacyGuardService privacyGuardService;
    private final DataProtectionService dataProtectionService;

    @Autowired
    public AuditTrailService(
            AuditLogRepository auditLogRepository,
            PrivacyGuardService privacyGuardService,
            @Nullable DataProtectionService dataProtectionService) {
        this.auditLogRepository = auditLogRepository;
        this.privacyGuardService = privacyGuardService;
        this.dataProtectionService = dataProtectionService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog registrarSistema(String acao, String entidade, Long entidadeId, String valorAnterior, String valorNovo) {
        HttpServletRequest currentRequest = currentRequest();
        Long empresaId = TenantContext.getEmpresaIdOptional()
                .orElseGet(() -> currentRequest == null ? null : privacyGuardService.currentEmpresaId(currentRequest));
        Long filialId = TenantContext.getFilialIdOptional()
                .orElseGet(() -> currentRequest == null ? null : privacyGuardService.currentFilialId(currentRequest));
        return registrarSistema(acao, entidade, entidadeId, valorAnterior, valorNovo, empresaId, filialId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog registrarSistema(
            String acao,
            String entidade,
            Long entidadeId,
            String valorAnterior,
            String valorNovo,
            Long empresaId,
            Long filialId) {
        AuditLog log = new AuditLog();
        log.setEmpresaId(empresaId);
        log.setFilialId(filialId);
        log.setAcao(acao);
        log.setEntidade(entidade);
        log.setEntidadeId(entidadeId);
        log.setValorAnterior(maskText(valorAnterior, 0));
        log.setValorNovo(maskText(valorNovo, 0));
        log.setIp("system");
        log.setDispositivo("backend");
        return auditLogRepository.save(log);
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            return servletAttrs.getRequest();
        }
        return null;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog registrarPrivacidade(
            String acao,
            String entidade,
            Long entidadeId,
            String modulo,
            String valorAnterior,
            String valorNovo,
            HttpServletRequest request,
            String justificativa) {
        return savePrivacyAuditLog(
                acao, entidade, entidadeId, modulo, valorAnterior, valorNovo, request, justificativa);
    }

    /**
     * Registra trilha de auditoria na transacao ativa do fluxo de negocio (sem abrir
     * segunda conexao no pool HikariCP, evitando deadlock circular sob alta concorrencia).
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog registrarPrivacidadeNaTransacaoAtual(
            String acao,
            String entidade,
            Long entidadeId,
            String modulo,
            String valorAnterior,
            String valorNovo,
            HttpServletRequest request,
            String justificativa) {
        return savePrivacyAuditLog(
                acao, entidade, entidadeId, modulo, valorAnterior, valorNovo, request, justificativa);
    }

    private AuditLog savePrivacyAuditLog(
            String acao,
            String entidade,
            Long entidadeId,
            String modulo,
            String valorAnterior,
            String valorNovo,
            HttpServletRequest request,
            String justificativa) {
        AuditLog log = new AuditLog();
        log.setUsuarioId(privacyGuardService.currentUserId(request));
        log.setUsuarioLogin(privacyGuardService.currentUserLogin(request));
        log.setEmpresaId(privacyGuardService.currentEmpresaId(request));
        log.setFilialId(privacyGuardService.currentFilialId(request));
        log.setModulo(modulo);
        log.setAcao(acao);
        log.setEntidade(entidade);
        log.setEntidadeId(entidadeId);
        log.setValorAnterior(maskText(valorAnterior, 0));
        log.setValorNovo(maskText(valorNovo, 0));
        log.setIp(resolveIp(request));
        log.setDispositivo(resolveUserAgent(request));
        log.setTraceId(resolveTraceId(request));
        log.setJustificativa(maskText(justificativa, 255));
        return auditLogRepository.save(log);
    }

    private String resolveIp(HttpServletRequest request) {
        if (request == null) {
            return "system";
        }
        return request.getRemoteAddr();
    }

    private String maskText(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        String masked = dataProtectionService != null ? dataProtectionService.maskSensitiveText(value) : value;
        if (maxLen > 0 && masked.length() > maxLen) {
            return masked.substring(0, maxLen);
        }
        return masked;
    }

    private String resolveUserAgent(HttpServletRequest request) {
        if (request == null) {
            return "backend";
        }
        String userAgent = request.getHeader("User-Agent");
        if (userAgent == null || userAgent.isBlank()) {
            return request.getHeader("X-Client-Platform");
        }
        return userAgent.length() > 160 ? userAgent.substring(0, 160) : userAgent;
    }

    private String resolveTraceId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object traceId = request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE);
        return traceId == null ? null : String.valueOf(traceId);
    }
}
