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
public interface LogisticaMotoristaRepository
        extends JpaRepository<LogisticaMotorista, Long>, JpaSpecificationExecutor<LogisticaMotorista> {

    Optional<LogisticaMotorista> findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaMotorista> findLockedByIdLogisticaMotoristaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaMotorista> findByIdLogisticaMotoristaInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    boolean existsByCpfAndEmpresaIdAndFilialId(String cpf, Long empresaId, Long filialId);
}
