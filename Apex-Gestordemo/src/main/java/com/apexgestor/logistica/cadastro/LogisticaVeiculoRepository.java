package com.apexgestor.logistica.cadastro;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaVeiculoRepository
        extends JpaRepository<LogisticaVeiculo, Long>, JpaSpecificationExecutor<LogisticaVeiculo> {

    Optional<LogisticaVeiculo> findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaVeiculo> findLockedByIdLogisticaVeiculoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaVeiculo> findByIdLogisticaVeiculoInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    boolean existsByPlacaAndEmpresaIdAndFilialId(String placa, Long empresaId, Long filialId);
}
