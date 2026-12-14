package com.apexgestor.logistica.cadastro;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaRotaRepository
        extends JpaRepository<LogisticaRota, Long>, JpaSpecificationExecutor<LogisticaRota> {

    Optional<LogisticaRota> findByIdLogisticaRotaAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    List<LogisticaRota> findByIdLogisticaRotaInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    boolean existsByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);
}
