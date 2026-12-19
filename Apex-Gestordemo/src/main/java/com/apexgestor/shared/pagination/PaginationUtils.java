package com.apexgestor.shared.pagination;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Utilitarios de paginacao segura: limita tamanho maximo de pagina e valida ordenacao contra allowlist.
 */
public final class PaginationUtils {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private PaginationUtils() {
    }

    public static int sanitizePage(Integer page) {
        return page == null || page < 0 ? DEFAULT_PAGE : page;
    }

    public static int sanitizeSize(Integer size) {
        if (size == null || size < 1) {
            return DEFAULT_SIZE;
        }
        return Math.min(size, MAX_SIZE);
    }

    public static Pageable toPageable(Integer page, Integer size) {
        return PageRequest.of(sanitizePage(page), sanitizeSize(size));
    }

    public static Pageable toPageable(
            Integer page,
            Integer size,
            String sortParam,
            Set<String> allowedSortFields,
            Sort defaultSort) {
        Sort safeSort = sanitizeSort(sortParam, allowedSortFields, defaultSort);
        return PageRequest.of(sanitizePage(page), sanitizeSize(size), safeSort);
    }

    public static Pageable sanitizePageable(
            Pageable pageable,
            Set<String> allowedSortFields,
            Sort defaultSort) {
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(DEFAULT_PAGE, DEFAULT_SIZE, safeDefaultSort(defaultSort));
        }
        int safePage = sanitizePage(pageable.getPageNumber());
        int safeSize = sanitizeSize(pageable.getPageSize());
        Sort safeSort = sanitizeSort(pageable.getSort(), allowedSortFields, defaultSort);
        return PageRequest.of(safePage, safeSize, safeSort);
    }

    public static Sort sanitizeSort(String sortParam, Set<String> allowedSortFields, Sort defaultSort) {
        if (sortParam == null || sortParam.isBlank()) {
            return safeDefaultSort(defaultSort);
        }
        if (allowedSortFields == null || allowedSortFields.isEmpty()) {
            throw new IllegalArgumentException("Ordenacao nao suportada para este recurso.");
        }
        String[] expressions = sortParam.split(";");
        List<Sort.Order> orders = new ArrayList<>();
        for (String expression : expressions) {
            String trimmed = expression.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] parts = trimmed.split(",", 2);
            String field = parts[0].trim();
            if (!allowedSortFields.contains(field)) {
                throw new IllegalArgumentException("Campo de ordenacao nao permitido.");
            }
            Sort.Direction direction = parseDirection(parts.length > 1 ? parts[1].trim() : "asc");
            orders.add(new Sort.Order(direction, field));
        }
        return orders.isEmpty() ? safeDefaultSort(defaultSort) : Sort.by(orders);
    }

    public static Sort sanitizeSort(Sort sort, Set<String> allowedSortFields, Sort defaultSort) {
        if (sort == null || sort.isUnsorted()) {
            return safeDefaultSort(defaultSort);
        }
        if (allowedSortFields == null || allowedSortFields.isEmpty()) {
            throw new IllegalArgumentException("Ordenacao nao suportada para este recurso.");
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : sort) {
            String property = order.getProperty();
            if (!allowedSortFields.contains(property)) {
                throw new IllegalArgumentException("Campo de ordenacao nao permitido.");
            }
            orders.add(new Sort.Order(order.getDirection(), property));
        }
        return orders.isEmpty() ? safeDefaultSort(defaultSort) : Sort.by(orders);
    }

    private static Sort.Direction parseDirection(String rawDirection) {
        if (rawDirection.isEmpty()) {
            return Sort.Direction.ASC;
        }
        return switch (rawDirection.toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new IllegalArgumentException("Direcao de ordenacao invalida. Utilize asc ou desc.");
        };
    }

    private static Sort safeDefaultSort(Sort defaultSort) {
        return defaultSort == null ? Sort.unsorted() : defaultSort;
    }
}
