package com.apexgestor.logistica.separacao;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaSeparacaoItemRepository extends JpaRepository<LogisticaSeparacaoItem, Long> {

    List<LogisticaSeparacaoItem> findByLoteIdAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
            Long loteId, Long empresaId, Long filialId);

    List<LogisticaSeparacaoItem> findByLoteIdInAndEmpresaIdAndFilialIdOrderByOrdemPickingAscIdLogisticaSeparacaoItemAsc(
            Collection<Long> loteIds, Long empresaId, Long filialId);

    List<LogisticaSeparacaoItem> findByIdLogisticaSeparacaoItemInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaSeparacaoItem> findLockedByIdLogisticaSeparacaoItemAndLoteIdAndEmpresaIdAndFilialId(
            Long id, Long loteId, Long empresaId, Long filialId);

    List<LogisticaSeparacaoItem> findByEmpresaIdAndFilialIdAndProdutoId(
            Long empresaId, Long filialId, Long produtoId);
}
