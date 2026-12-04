package com.apexgestor.financeiro.analitico;

import com.apexgestor.shared.pagination.PageResponse;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executa consultas paginadas com JPA Specification dentro de transacao read-only,
 * evitando {@code LazyInitializationException} com {@code open-in-view=false}.
 */
@Service
public class PaginacaoQueryService {

    @Transactional(readOnly = true)
    public <T, R> PageResponse<R> consultar(
            JpaSpecificationExecutor<T> repository,
            Specification<T> specification,
            Pageable pageable,
            Function<T, R> mapper) {
        Objects.requireNonNull(repository, "repository obrigatorio");
        Objects.requireNonNull(pageable, "pageable obrigatorio");
        Objects.requireNonNull(mapper, "mapper obrigatorio");
        Page<T> page = repository.findAll(specification, pageable);
        return PageResponse.from(page, mapper);
    }
}
