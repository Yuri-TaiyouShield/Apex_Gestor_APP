package com.apexgestor.logistica.carga;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaCargaParadaRepository extends JpaRepository<LogisticaCargaParada, Long> {

    List<LogisticaCargaParada> findByCargaIdAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaCargaParada> findByCargaIdAndEmpresaIdAndFilialIdOrderByOrdemCarregamentoLifoAscIdLogisticaCargaParadaAsc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaCargaParada> findByCargaIdInAndEmpresaIdAndFilialIdOrderBySequenciaEntregaFifoAscIdLogisticaCargaParadaAsc(
            Collection<Long> cargaIds, Long empresaId, Long filialId);

    Optional<LogisticaCargaParada> findByCargaIdAndOrdemEntregaIdAndEmpresaIdAndFilialId(
            Long cargaId, Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaCargaParada> findByOrdemEntregaIdAndEmpresaIdAndFilialId(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaCargaParada> findByOrdemEntregaIdInAndEmpresaIdAndFilialId(
            Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);
}
