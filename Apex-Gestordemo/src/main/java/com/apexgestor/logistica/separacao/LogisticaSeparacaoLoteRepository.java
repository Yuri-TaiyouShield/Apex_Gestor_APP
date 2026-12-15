package com.apexgestor.logistica.separacao;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaSeparacaoLoteRepository
        extends JpaRepository<LogisticaSeparacaoLote, Long>, JpaSpecificationExecutor<LogisticaSeparacaoLote> {

    Optional<LogisticaSeparacaoLote> findByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaSeparacaoLote> findLockedByIdLogisticaSeparacaoLoteAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<LogisticaSeparacaoLote> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    List<LogisticaSeparacaoLote> findByIdLogisticaSeparacaoLoteInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    List<LogisticaSeparacaoLote> findByEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmDesc(
            Long empresaId, Long filialId, SeparacaoStatus status);

    List<LogisticaSeparacaoLote> findByAgendamentoIdAndEmpresaIdAndFilialIdAndStatusNot(
            Long agendamentoId, Long empresaId, Long filialId, SeparacaoStatus status);

    long countByEmpresaIdAndFilialIdAndStatus(
            Long empresaId, Long filialId, SeparacaoStatus status);

    long countByEmpresaIdAndFilialIdAndStatusAndModalidadeCanal(
            Long empresaId, Long filialId, SeparacaoStatus status, String modalidadeCanal);
}
