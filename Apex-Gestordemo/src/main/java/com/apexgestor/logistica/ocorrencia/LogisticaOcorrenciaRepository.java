package com.apexgestor.logistica.ocorrencia;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaOcorrenciaRepository
        extends JpaRepository<LogisticaOcorrencia, Long>, JpaSpecificationExecutor<LogisticaOcorrencia> {

    Optional<LogisticaOcorrencia> findByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaOcorrencia> findLockedByIdLogisticaOcorrenciaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<LogisticaOcorrencia> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);

    List<LogisticaOcorrencia> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmDesc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaOcorrencia> findByCargaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmDesc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaOcorrencia> findByOrdemEntregaIdInAndEmpresaIdAndFilialId(
            Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);
}
