package com.apexgestor.logistica.config;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaParametroFilialRepository extends JpaRepository<LogisticaParametroFilial, Long> {

    Optional<LogisticaParametroFilial> findByEmpresaIdAndFilialId(Long empresaId, Long filialId);
}
