package com.apexgestor.logistica.cadastro;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaCapacidadeDiaRepository extends JpaRepository<LogisticaCapacidadeDia, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaCapacidadeDia> findLockedByIdLogisticaCapacidadeDiaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaCapacidadeDia> findLockedByEmpresaIdAndFilialIdAndDataEntregaAndJanelaIdAndRegiaoId(
            Long empresaId, Long filialId, LocalDate dataEntrega, Long janelaId, Long regiaoId);

    List<LogisticaCapacidadeDia> findByEmpresaIdAndFilialIdAndDataEntregaBetween(
            Long empresaId, Long filialId, LocalDate inicio, LocalDate fim);
}
