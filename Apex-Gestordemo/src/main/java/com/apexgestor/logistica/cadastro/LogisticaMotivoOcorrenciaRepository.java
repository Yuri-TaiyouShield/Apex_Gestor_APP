package com.apexgestor.logistica.cadastro;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaMotivoOcorrenciaRepository
        extends JpaRepository<LogisticaMotivoOcorrencia, Long>, JpaSpecificationExecutor<LogisticaMotivoOcorrencia> {

    Optional<LogisticaMotivoOcorrencia> findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaMotivoOcorrencia> findByIdLogisticaMotivoOcorrenciaInAndEmpresaIdAndFilialId(
            Collection<Long> ids, Long empresaId, Long filialId);

    boolean existsByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);
}
