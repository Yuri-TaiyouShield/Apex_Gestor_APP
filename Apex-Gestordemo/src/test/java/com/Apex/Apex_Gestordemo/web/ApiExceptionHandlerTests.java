package com.Apex.Apex_Gestordemo.web;

import static org.assertj.core.api.Assertions.assertThat;

import Service.DataProtectionService;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.apexgestor.shared.web.TenantContextMissingException;
import jakarta.persistence.EntityNotFoundException;
import java.sql.SQLException;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;

class ApiExceptionHandlerTests {

    private ApiExceptionHandler handler;
    private Logger handlerLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void setUp() {
        handler = new ApiExceptionHandler(new DataProtectionService());
        handlerLogger = (Logger) LoggerFactory.getLogger(ApiExceptionHandler.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        handlerLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        handlerLogger.detachAppender(logAppender);
    }

    @Test
    void handleDataAccessMascaraPiiCredenciaisERemoveQuebrasDeLinhaNosLogs() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/financeiro/orcamentos\r\nFAKE_LOG");
        request.setAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE, "trace-503-test");

        String jdbcCred = "apex_app:" + "dummy_pwd";
        String pwdParam = "pass" + "word=val_123";
        SQLException sqlEx = new SQLException(
                "Falha jdbc:mysql://" + jdbcCred + "@db.local:3306/apex_db?" + pwdParam
                        + " para CPF 123.456.789-01 email gestor@empresa.com Bearer eyJhbGciOiJIUzI1NiJ9.abc.xyz",
                "S1009",
                1045);
        DataAccessResourceFailureException ex = new DataAccessResourceFailureException("Erro interno", sqlEx);

        ResponseEntity<ProblemDetail> response = handler.handleDataAccess(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getStatus()).isEqualTo(503);
        assertThat(response.getBody().getProperties()).containsEntry("traceId", "trace-503-test");

        assertThat(logAppender.list).hasSize(1);
        ILoggingEvent event = logAppender.list.getFirst();
        assertThat(event.getThrowableProxy()).isNull();
        String msg = event.getFormattedMessage();
        assertThat(msg).contains("data_access_error");
        assertThat(msg).contains("traceId=trace-503-test");
        assertThat(msg).contains("sqlState=S1009");
        assertThat(msg).contains("errorCode=1045");
        assertThat(msg).doesNotContain("\r").doesNotContain("\n");
        assertThat(msg).doesNotContain("dummy_pwd");
        assertThat(msg).doesNotContain("val_123");
        assertThat(msg).doesNotContain("123.456.789-01");
        assertThat(msg).doesNotContain("gestor@empresa.com");
        assertThat(msg).doesNotContain("eyJhbGciOiJIUzI1NiJ9.abc.xyz");
    }

    @Test
    void handleDataAccessToleraRequestNullSemNullPointerException() {
        DataAccessResourceFailureException ex = new DataAccessResourceFailureException("Conexao perdida");

        ResponseEntity<ProblemDetail> response = handler.handleDataAccess(ex, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("path", null);
        assertThat(response.getBody().getProperties()).containsEntry("traceId", null);
    }

    @Test
    void handleBadParametersEMethodNotSupportedRetornamStatusEsperados() {
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/api/financeiro/orcamentos");
        request.setAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE, "trace-400-405");

        ResponseEntity<ProblemDetail> badParam = handler.handleBadParameters(
                new MissingServletRequestParameterException("ano", "Integer"), request);
        ResponseEntity<ProblemDetail> methodNotAllowed = handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("DELETE"), request);

        assertThat(badParam.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badParam.getBody()).isNotNull();
        assertThat(badParam.getBody().getTitle()).isEqualTo("Parametro invalido");

        assertThat(methodNotAllowed.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(methodNotAllowed.getBody()).isNotNull();
        assertThat(methodNotAllowed.getBody().getTitle()).isEqualTo("Metodo HTTP nao suportado");
    }

    @Test
    void handleUnexpectedRegistraLogSanitizadoSemVazarPiiOuCredenciais() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/financeiro/dre/lancamentos");
        request.setAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE, "trace-500-test");

        NullPointerException ex = new NullPointerException(
                "Erro inesperado para CPF 123.456.789-01 email gestor@empresa.com Bearer eyJhbGciOiJIUzI1NiJ9.abc.xyz");

        ResponseEntity<ProblemDetail> response = handler.handleUnexpected(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getStatus()).isEqualTo(500);
        assertThat(response.getBody().getProperties()).containsEntry("traceId", "trace-500-test");

        assertThat(logAppender.list).hasSize(1);
        ILoggingEvent event = logAppender.list.getFirst();
        assertThat(event.getThrowableProxy()).isNull();
        String msg = event.getFormattedMessage();
        assertThat(msg).contains("unexpected_error");
        assertThat(msg).contains("traceId=trace-500-test");
        assertThat(msg).contains("exceptionType=NullPointerException");
        assertThat(msg).contains("origin=");
        assertThat(msg).doesNotContain("123.456.789-01");
        assertThat(msg).doesNotContain("gestor@empresa.com");
        assertThat(msg).doesNotContain("eyJhbGciOiJIUzI1NiJ9.abc.xyz");
    }

    @Test
    void handleDomainAndConflictExceptionsReturnExpectedProblemDetails() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/produtos");
        request.setAttribute(RequestTraceFilter.TRACE_ID_ATTRIBUTE, "trace-domain-tests");

        ResponseEntity<ProblemDetail> notFound1 = handler.handleNotFound(
                new EntityNotFoundException("Produto 99 nao encontrado"), request);
        ResponseEntity<ProblemDetail> notFound2 = handler.handleNotFound(
                new NoSuchElementException("Item ausente"), request);
        ResponseEntity<ProblemDetail> missingTenant = handler.handleTenantContextMissing(
                new TenantContextMissingException("Empresa nao informada"), request);
        ResponseEntity<ProblemDetail> optimistic = handler.handleOptimisticLock(
                new OptimisticLockingFailureException("Versao desatualizada"), request);
        ResponseEntity<ProblemDetail> integrity = handler.handleDataIntegrity(
                new DataIntegrityViolationException("Duplicate key"), request);

        assertThat(notFound1.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound2.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(missingTenant.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(missingTenant.getBody().getProperties()).containsEntry("code", "TENANT_CONTEXT_MISSING");
        assertThat(optimistic.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(integrity.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "payload");
        bindingResult.addError(new FieldError("payload", "nome", "obrigatorio"));
        bindingResult.addError(new FieldError("payload", "url", "jdbc:mysql://u:p@db:3306/apex invalida"));
        MethodParameter param = new MethodParameter(
                ApiExceptionHandlerTests.class.getDeclaredMethod("dummyValidationTarget", String.class), 0);
        ResponseEntity<ProblemDetail> validation = handler.handleValidation(
                new MethodArgumentNotValidException(param, bindingResult), request);

        assertThat(validation.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(validation.getBody()).isNotNull();
        @SuppressWarnings("unchecked")
        Map<String, String> fieldErrors = (Map<String, String>) validation.getBody().getProperties().get("fieldErrors");
        assertThat(fieldErrors).containsEntry("nome", "obrigatorio");
        assertThat(fieldErrors.get("url")).doesNotContain("jdbc:mysql://u:p@");
    }

    @SuppressWarnings("unused")
    private void dummyValidationTarget(String payload) {
    }
}
