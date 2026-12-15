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
public interface LogisticaRetornoMercadoriaRepository
        extends JpaRepository<LogisticaRetornoMercadoria, Long>, JpaSpecificationExecutor<LogisticaRetornoMercadoria> {

    Optional<LogisticaRetornoMercadoria> findByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaRetornoMercadoria> findLockedByIdLogisticaRetornoMercadoriaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<LogisticaRetornoMercadoria> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);

    List<LogisticaRetornoMercadoria> findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaRetornoMercadoria> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByCriadoEmDesc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaRetornoMercadoria> findByOcorrenciaIdInAndEmpresaIdAndFilialId(
            Collection<Long> ocorrenciaIds, Long empresaId, Long filialId);

    long countByCargaIdAndEmpresaIdAndFilialIdAndStatusIn(
            Long cargaId, Long empresaId, Long filialId, Collection<StatusRetornoMercadoria> statuses);
}
