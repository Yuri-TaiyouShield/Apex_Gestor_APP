package com.apexgestor.logistica.ordem;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaOrdemEntregaItemRepository extends JpaRepository<LogisticaOrdemEntregaItem, Long> {

    List<LogisticaOrdemEntregaItem> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaOrdemEntregaItem> findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemEntregaItemAsc(
            Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);

    List<LogisticaOrdemEntregaItem> findByVendaIdInAndEmpresaIdAndFilialId(
            Collection<Long> vendaIds, Long empresaId, Long filialId);

    List<LogisticaOrdemEntregaItem> findByAgendamentoItemIdInAndEmpresaIdAndFilialId(
            Collection<Long> agendamentoItemIds, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaOrdemEntregaItem> findLockedByIdLogisticaOrdemEntregaItemAndOrdemEntregaIdAndEmpresaIdAndFilialId(
            Long id, Long ordemEntregaId, Long empresaId, Long filialId);
}
