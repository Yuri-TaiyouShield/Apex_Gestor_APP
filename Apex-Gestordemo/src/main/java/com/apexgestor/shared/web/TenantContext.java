package com.apexgestor.shared.web;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Holder fail-closed do contexto de tenant/filial na thread corrente.
 * Nunca assume fallback padrao (como 1L) e deve ser sempre limpo em bloco finally.
 */
public final class TenantContext {

    private static final ThreadLocal<Snapshot> HOLDER = new ThreadLocal<>();

    public record Snapshot(Long empresaId, Long filialId, Long userId, String userLogin) {
    }

    private TenantContext() {
    }

    public static void set(Long empresaId, Long filialId) {
        set(empresaId, filialId, null, null);
    }

    public static void set(Long empresaId, Long filialId, Long userId, String userLogin) {
        if (empresaId == null || empresaId <= 0) {
            throw new TenantContextMissingException("Contexto de empresa (tenant) ausente ou invalido.");
        }
        if (filialId != null && filialId <= 0) {
            throw new TenantContextMissingException("Contexto de filial invalido.");
        }
        HOLDER.set(new Snapshot(empresaId, filialId, userId, userLogin));
    }

    public static Optional<Snapshot> current() {
        return Optional.ofNullable(HOLDER.get());
    }

    public static Long requireEmpresaId() {
        Snapshot snapshot = HOLDER.get();
        if (snapshot == null || snapshot.empresaId() == null || snapshot.empresaId() <= 0) {
            throw new TenantContextMissingException("Contexto de empresa (tenant) ausente.");
        }
        return snapshot.empresaId();
    }

    public static Long requireFilialId() {
        Snapshot snapshot = HOLDER.get();
        if (snapshot == null || snapshot.empresaId() == null || snapshot.empresaId() <= 0) {
            throw new TenantContextMissingException("Contexto de empresa (tenant) ausente.");
        }
        if (snapshot.filialId() == null || snapshot.filialId() <= 0) {
            throw new TenantContextMissingException("Contexto de filial ausente.");
        }
        return snapshot.filialId();
    }

    public static Optional<Long> getEmpresaIdOptional() {
        Snapshot snapshot = HOLDER.get();
        return snapshot == null ? Optional.empty() : Optional.ofNullable(snapshot.empresaId());
    }

    public static Optional<Long> getFilialIdOptional() {
        Snapshot snapshot = HOLDER.get();
        return snapshot == null ? Optional.empty() : Optional.ofNullable(snapshot.filialId());
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static <T> T runWithTenant(Long empresaId, Long filialId, Supplier<T> action) {
        Snapshot previous = HOLDER.get();
        try {
            set(empresaId, filialId);
            return action.get();
        } finally {
            if (previous != null) {
                HOLDER.set(previous);
            } else {
                HOLDER.remove();
            }
        }
    }

    public static void runWithTenant(Long empresaId, Long filialId, Runnable action) {
        runWithTenant(empresaId, filialId, () -> {
            action.run();
            return null;
        });
    }
}
