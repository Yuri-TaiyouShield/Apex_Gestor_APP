package com.Apex.Apex_Gestordemo.web;

import java.net.URI;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

import Service.DataProtectionService;
import com.Apex.Apex_Gestordemo.security.FeatureNotLicensedException;
import com.Apex.Apex_Gestordemo.security.SegregationOfDutiesViolationException;
import com.apexgestor.shared.web.TenantContextMissingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(basePackages = {"Controller", "com.Apex.Apex_Gestordemo", "com.apexgestor"})
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final Pattern JDBC_CREDENTIAL_PATTERN = Pattern.compile(
            "(?i)(jdbc:[a-z0-9:]+//)([^/@\\s]+):([^/@\\s]+)@|(password|passwd|pwd|secret|token)=([^\\s&;]+)");
    private static final Pattern JDBC_URL_PATTERN = Pattern.compile("(?i)jdbc:[a-z0-9:]+://[^\\s\"']+");

    private final DataProtectionService dataProtectionService;

    @Autowired
    public ApiExceptionHandler(DataProtectionService dataProtectionService) {
        this.dataProtectionService = dataProtectionService;
    }

    public ApiExceptionHandler() {
        this(new DataProtectionService());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex,
            HttpServletRequest request) {
        ProblemDetail problem = createProblem(HttpStatus.BAD_REQUEST, "Dados invalidos",
                "Revise os campos destacados e tente novamente.", request);
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            String safeMsg = sanitizeMessageText(error.getDefaultMessage());
            fieldErrors.merge(error.getField(), safeMsg, (existing, next) -> existing + "; " + next);
        }
        List<String> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + sanitizeMessageText(error.getDefaultMessage()))
                .toList();
        problem.setProperty("fieldErrors", fieldErrors);
        problem.setProperty("violations", violations);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableBody(HttpMessageNotReadableException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(createProblem(HttpStatus.BAD_REQUEST,
                "Payload invalido", "Corpo da requisicao ausente ou com formato invalido.", request));
    }

    @ExceptionHandler({EntityNotFoundException.class, NoSuchElementException.class})
    public ResponseEntity<ProblemDetail> handleNotFound(Exception ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(createProblem(HttpStatus.NOT_FOUND,
                "Registro nao encontrado", "O item solicitado nao existe ou ja foi removido.", request));
    }

    @ExceptionHandler(TenantContextMissingException.class)
    public ResponseEntity<ProblemDetail> handleTenantContextMissing(TenantContextMissingException ex,
            HttpServletRequest request) {
        ProblemDetail problem = createProblem(HttpStatus.FORBIDDEN,
                "Contexto de empresa ausente", safeBusinessMessage(ex.getMessage()), request);
        problem.setProperty("code", "TENANT_CONTEXT_MISSING");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(createProblem(HttpStatus.CONFLICT,
                "Conflito de dados", "A operacao viola uma regra de integridade do banco de dados.", request));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(ResponseStatusException ex,
            HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return ResponseEntity.status(status).body(createProblem(status, "Operacao nao concluida",
                safeBusinessMessage(ex.getReason()), request));
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> handleOptimisticLock(OptimisticLockingFailureException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(createProblem(HttpStatus.CONFLICT,
                "Conflito de concorrencia", "O registro foi alterado por outra operacao. Recarregue e tente novamente.", request));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ProblemDetail> handleDataAccess(DataAccessException ex, HttpServletRequest request) {
        String method = request != null ? sanitizeLogValue(request.getMethod(), 16) : "-";
        String path = request != null ? sanitizeLogValue(request.getRequestURI(), 160) : "-";
        Object traceIdObj = request != null ? request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE) : null;
        String traceId = traceIdObj != null ? sanitizeLogValue(String.valueOf(traceIdObj), 64) : "-";
        SQLException sqlEx = findSqlException(ex);
        String sqlState = sqlEx != null && sqlEx.getSQLState() != null ? sanitizeLogValue(sqlEx.getSQLState(), 16) : "-";
        String errorCode = sqlEx != null ? String.valueOf(sqlEx.getErrorCode()) : "-";
        Throwable root = ex.getMostSpecificCause();
        String exceptionType = root != null ? root.getClass().getSimpleName() : ex.getClass().getSimpleName();
        String safeMessage = sanitizeLogValue(root != null ? root.getMessage() : ex.getMessage(), 240);
        log.error("data_access_error traceId={} method={} path={} exceptionType={} sqlState={} errorCode={} message=\"{}\"",
                traceId, method, path, exceptionType, sqlState, errorCode, safeMessage);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(createProblem(HttpStatus.SERVICE_UNAVAILABLE,
                "Dependencia indisponivel", "O armazenamento nao esta disponivel no momento. Tente novamente.", request));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(createProblem(HttpStatus.BAD_REQUEST,
                "Requisicao invalida", safeBusinessMessage(ex.getMessage()), request));
    }

    @ExceptionHandler(FeatureNotLicensedException.class)
    public ResponseEntity<ProblemDetail> handleFeatureNotLicensed(FeatureNotLicensedException ex,
            HttpServletRequest request) {
        ProblemDetail problem = createProblem(HttpStatus.FORBIDDEN,
                "Funcionalidade nao contratada", safeBusinessMessage(ex.getMessage()), request);
        problem.setProperty("code", "FEATURE_NOT_LICENSED");
        problem.setProperty("feature", ex.getFeature() == null ? null : ex.getFeature().name());
        problem.setProperty("licenseStatus", ex.getLicenseStatus());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler(SegregationOfDutiesViolationException.class)
    public ResponseEntity<ProblemDetail> handleSodViolation(SegregationOfDutiesViolationException ex,
            HttpServletRequest request) {
        ProblemDetail problem = createProblem(HttpStatus.FORBIDDEN,
                "Segregacao de funcoes violada", safeBusinessMessage(ex.getMessage()), request);
        problem.setProperty("code", "SOD_VIOLATION");
        problem.setProperty("dominioOperacao", ex.getDominioOperacao());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(createProblem(HttpStatus.FORBIDDEN,
                "Acesso negado", safeBusinessMessage(ex.getMessage()), request));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(createProblem(HttpStatus.UNAUTHORIZED,
                "Nao autenticado", "Credenciais invalidas ou sessao expirada.", request));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ProblemDetail> handleBusiness(IllegalStateException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(createProblem(HttpStatus.BAD_REQUEST,
                "Regra de negocio nao atendida", safeBusinessMessage(ex.getMessage()), request));
    }

    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class,
            ConstraintViolationException.class,
            MissingServletRequestParameterException.class,
            MissingRequestHeaderException.class
    })
    public ResponseEntity<ProblemDetail> handleBadParameters(Exception ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(createProblem(HttpStatus.BAD_REQUEST,
                "Parametro invalido", "Revise os parametros ou filtros informados na requisicao.", request));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(createProblem(HttpStatus.METHOD_NOT_ALLOWED,
                "Metodo HTTP nao suportado", "O metodo utilizado nao e suportado para este recurso.", request));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        String method = request != null ? sanitizeLogValue(request.getMethod(), 16) : "-";
        String path = request != null ? sanitizeLogValue(request.getRequestURI(), 160) : "-";
        Object traceIdObj = request != null ? request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE) : null;
        String traceId = traceIdObj != null ? sanitizeLogValue(String.valueOf(traceIdObj), 64) : "-";
        String origin = "-";
        if (ex.getStackTrace() != null && ex.getStackTrace().length > 0) {
            StackTraceElement top = ex.getStackTrace()[0];
            origin = sanitizeLogValue(top.getClassName() + ":" + top.getLineNumber(), 120);
        }
        String safeMessage = sanitizeLogValue(ex.getMessage(), 240);
        log.error("unexpected_error traceId={} method={} path={} exceptionType={} origin={} message=\"{}\"",
                traceId, method, path, ex.getClass().getSimpleName(), origin, safeMessage);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(createProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro interno",
                "Nao foi possivel concluir a operacao agora. Tente novamente ou acione o suporte com o codigo de rastreio.",
                request));
    }

    private ProblemDetail createProblem(HttpStatus status, String title, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setType(URI.create("https://apexgestor.local/problems/" + status.value()));
        problem.setProperty("path", request != null ? request.getRequestURI() : null);
        problem.setProperty("timestamp", OffsetDateTime.now().toString());
        problem.setProperty("traceId", request != null ? request.getAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE) : null);
        return problem;
    }

    private SQLException findSqlException(Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth++ < 16) {
            if (current instanceof SQLException sqlEx) {
                return sqlEx;
            }
            current = current.getCause();
        }
        return null;
    }

    private String sanitizeLogValue(String raw, int maxLength) {
        if (raw == null || raw.isBlank()) {
            return "-";
        }
        String singleLine = raw.replace('\r', ' ').replace('\n', ' ').replace('"', '\'').trim();
        String withoutCreds = JDBC_CREDENTIAL_PATTERN.matcher(singleLine).replaceAll(match ->
                match.group(1) != null ? match.group(1) + "***:***@" : match.group(4) + "=***");
        String masked = dataProtectionService.maskSensitiveText(withoutCreds);
        if (masked == null || masked.isBlank()) {
            return "-";
        }
        return masked.length() > maxLength ? masked.substring(0, maxLength) + "..." : masked;
    }

    private String safeBusinessMessage(String message) {
        if (message == null || message.isBlank()) {
            return "A operacao nao pode ser concluida com os dados informados.";
        }
        String masked = sanitizeMessageText(message);
        return masked.length() > 240 ? masked.substring(0, 240) : masked;
    }

    private String sanitizeMessageText(String message) {
        if (message == null || message.isBlank()) {
            return "Valor invalido.";
        }
        String withoutCreds = JDBC_CREDENTIAL_PATTERN.matcher(message).replaceAll(match ->
                match.group(1) != null ? match.group(1) + "***:***@" : match.group(4) + "=***");
        String withoutJdbc = JDBC_URL_PATTERN.matcher(withoutCreds).replaceAll("jdbc:***");
        String masked = dataProtectionService.maskSensitiveText(withoutJdbc);
        return masked == null || masked.isBlank() ? "Valor invalido." : masked;
    }
}
