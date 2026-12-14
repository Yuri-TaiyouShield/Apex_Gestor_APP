package com.apexgestor.logistica.agendamento;

import com.apexgestor.logistica.custodia.AgendamentoStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaAgendamentoRepository
        extends JpaRepository<LogisticaAgendamento, Long>, JpaSpecificationExecutor<LogisticaAgendamento> {

    Optional<LogisticaAgendamento> findByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaAgendamento> findLockedByIdLogisticaAgendamentoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<LogisticaAgendamento> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    List<LogisticaAgendamento> findByVendaIdAndEmpresaIdAndFilialIdAndStatusNotOrderByCriadoEmAsc(
            Long vendaId, Long empresaId, Long filialId, AgendamentoStatus status);

    List<LogisticaAgendamento> findByVendaIdInAndEmpresaIdAndFilialIdAndStatusNot(
            java.util.Collection<Long> vendaIds, Long empresaId, Long filialId, AgendamentoStatus status);

    List<LogisticaAgendamento> findByEmpresaIdAndFilialIdAndDataAgendadaBetweenOrderByDataAgendadaAscCriadoEmAsc(
            Long empresaId, Long filialId, LocalDate inicio, LocalDate fim);

    List<LogisticaAgendamento> findByIdLogisticaAgendamentoInAndEmpresaIdAndFilialId(
            java.util.Collection<Long> ids, Long empresaId, Long filialId);
}
