package com.apexgestor.financeiro.analitico;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/**
 * Builders reutilizaveis de JPA {@link Specification} isoladas por empresa/filial.
 */
public final class TenantSpecificationUtils {

    private TenantSpecificationUtils() {
    }

    public static <T> Specification<T> byTenant(Long empresaId, Long filialId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (empresaId != null) {
                predicates.add(cb.equal(root.get("empresaId"), empresaId));
            }
            if (filialId != null) {
                predicates.add(cb.equal(root.get("filialId"), filialId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static <T> Specification<T> byStatus(Integer status) {
        return byStatus("status", status);
    }

    public static <T> Specification<T> byStatus(String fieldName, Integer status) {
        if (status == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get(fieldName), status);
    }

    public static <T> Specification<T> textSearch(String q, String... fields) {
        if (q == null || q.isBlank() || fields == null || fields.length == 0) {
            return null;
        }
        String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> {
            List<Predicate> likes = new ArrayList<>();
            for (String field : fields) {
                Expression<String> path = root.get(field).as(String.class);
                likes.add(cb.like(cb.lower(path), pattern));
            }
            return cb.or(likes.toArray(Predicate[]::new));
        };
    }

    public static <T> Specification<T> dateBetween(String fieldName, LocalDate inicio, LocalDate fim) {
        if (inicio == null && fim == null) {
            return null;
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (inicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get(fieldName), inicio));
            }
            if (fim != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get(fieldName), fim));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static <T> Specification<T> dateTimeBetween(String fieldName, LocalDate inicio, LocalDate fim) {
        if (inicio == null && fim == null) {
            return null;
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (inicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get(fieldName), inicio.atStartOfDay()));
            }
            if (fim != null) {
                LocalDateTime fimExclusivo = fim.plusDays(1).atStartOfDay();
                predicates.add(cb.lessThan(root.get(fieldName), fimExclusivo));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    @SafeVarargs
    public static <T> Specification<T> combine(Specification<T> base, Specification<T>... optionals) {
        Specification<T> combined = base;
        if (optionals != null) {
            for (Specification<T> opt : optionals) {
                if (opt != null) {
                    combined = combined == null ? opt : combined.and(opt);
                }
            }
        }
        return combined;
    }
}
