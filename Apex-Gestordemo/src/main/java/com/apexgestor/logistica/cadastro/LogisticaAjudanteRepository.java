package com.apexgestor.logistica.cadastro;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaAjudanteRepository
        extends JpaRepository<LogisticaAjudante, Long>, JpaSpecificationExecutor<LogisticaAjudante> {

    Optional<LogisticaAjudante> findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaAjudante> findByIdLogisticaAjudanteInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);
}
