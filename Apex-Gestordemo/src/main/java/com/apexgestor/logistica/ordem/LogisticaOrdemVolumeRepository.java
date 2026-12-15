package com.apexgestor.logistica.ordem;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaOrdemVolumeRepository extends JpaRepository<LogisticaOrdemVolume, Long> {

    List<LogisticaOrdemVolume> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaOrdemVolume> findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByNumeroSequenciaAscIdLogisticaOrdemVolumeAsc(
            Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);

    Optional<LogisticaOrdemVolume> findByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(
            Long id, Long ordemEntregaId, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaOrdemVolume> findLockedByIdLogisticaOrdemVolumeAndOrdemEntregaIdAndEmpresaIdAndFilialId(
            Long id, Long ordemEntregaId, Long empresaId, Long filialId);

    Optional<LogisticaOrdemVolume> findByCodigoVolumeAndEmpresaIdAndFilialId(
            String codigoVolume, Long empresaId, Long filialId);

    Optional<LogisticaOrdemVolume> findByEtiquetaCodigoAndEmpresaIdAndFilialId(
            String etiquetaCodigo, Long empresaId, Long filialId);
}
