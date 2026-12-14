package com.apexgestor.logistica.ordem;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaOrdemEntregaRepository
        extends JpaRepository<LogisticaOrdemEntrega, Long>, JpaSpecificationExecutor<LogisticaOrdemEntrega> {

    Optional<LogisticaOrdemEntrega> findByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaOrdemEntrega> findLockedByIdLogisticaOrdemEntregaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<LogisticaOrdemEntrega> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);

    Optional<LogisticaOrdemEntrega> findByQrTokenHashAndEmpresaIdAndFilialId(
            String qrTokenHash, Long empresaId, Long filialId);

    List<LogisticaOrdemEntrega> findByIdLogisticaOrdemEntregaInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    List<LogisticaOrdemEntrega> findByAgendamentoIdAndEmpresaIdAndFilialIdAndStatusNot(
            Long agendamentoId, Long empresaId, Long filialId, OrdemEntregaStatus status);

    List<LogisticaOrdemEntrega> findBySeparacaoLoteIdAndEmpresaIdAndFilialIdAndStatusNot(
            Long separacaoLoteId, Long empresaId, Long filialId, OrdemEntregaStatus status);
}
