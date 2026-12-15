package com.apexgestor.logistica.carga;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaCargaRepository
        extends JpaRepository<LogisticaCarga, Long>, JpaSpecificationExecutor<LogisticaCarga> {

    Optional<LogisticaCarga> findByIdLogisticaCargaAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaCarga> findLockedByIdLogisticaCargaAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<LogisticaCarga> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);

    Optional<LogisticaCarga> findBySaidaIdempotencyKeyAndEmpresaId(String saidaIdempotencyKey, Long empresaId);

    List<LogisticaCarga> findByIdLogisticaCargaInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    List<LogisticaCarga> findByEmpresaIdAndFilialIdAndVeiculoIdAndDataProgramadaAndStatusIn(
            Long empresaId, Long filialId, Long veiculoId, LocalDate dataProgramada, Collection<CargaStatus> statuses);

    List<LogisticaCarga> findByEmpresaIdAndFilialIdAndMotoristaIdAndDataProgramadaAndStatusIn(
            Long empresaId, Long filialId, Long motoristaId, LocalDate dataProgramada, Collection<CargaStatus> statuses);

    List<LogisticaCarga> findByEmpresaIdAndFilialIdAndVeiculoIdAndStatusIn(
            Long empresaId, Long filialId, Long veiculoId, Collection<CargaStatus> statuses);

    List<LogisticaCarga> findByEmpresaIdAndFilialIdAndMotoristaIdAndStatusIn(
            Long empresaId, Long filialId, Long motoristaId, Collection<CargaStatus> statuses);
}
