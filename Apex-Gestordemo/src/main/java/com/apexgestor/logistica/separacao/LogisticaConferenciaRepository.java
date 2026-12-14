package com.apexgestor.logistica.separacao;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaConferenciaRepository extends JpaRepository<LogisticaConferencia, Long> {

    Optional<LogisticaConferencia> findByIdLogisticaConferenciaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaConferencia> findLockedByIdLogisticaConferenciaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaConferencia> findByLoteIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
            Long loteId, Long empresaId, Long filialId);

    List<LogisticaConferencia> findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
            Collection<Long> loteIds, Long empresaId, Long filialId);

    Optional<LogisticaConferencia> findFirstByLoteIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmDesc(
            Long loteId, Long empresaId, Long filialId, ConferenciaStatus status);

    Optional<LogisticaConferencia> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);
}
