package com.apexgestor.shared.web;

/**
 * Excecao lancada quando uma operacao multi-tenant e invocada sem empresa/filial ativa valida (fail-closed).
 */
public class TenantContextMissingException extends RuntimeException {

    public TenantContextMissingException(String message) {
        super(message);
    }

    public TenantContextMissingException(String message, Throwable cause) {
        super(message, cause);
    }
}
