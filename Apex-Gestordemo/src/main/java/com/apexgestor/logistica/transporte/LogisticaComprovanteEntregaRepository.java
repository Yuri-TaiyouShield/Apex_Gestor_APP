package com.apexgestor.logistica.transporte;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaComprovanteEntregaRepository extends JpaRepository<LogisticaComprovanteEntrega, Long> {

    Optional<LogisticaComprovanteEntrega> findByIdLogisticaComprovanteEntregaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<LogisticaComprovanteEntrega> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);

    Optional<LogisticaComprovanteEntrega> findByClientEventIdAndEmpresaIdAndFilialId(
            String clientEventId, Long empresaId, Long filialId);

    List<LogisticaComprovanteEntrega> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByEntregueEmAscIdLogisticaComprovanteEntregaAsc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaComprovanteEntrega> findByCargaIdAndEmpresaIdAndFilialIdOrderByEntregueEmAsc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaComprovanteEntrega> findByCargaIdInAndEmpresaIdAndFilialIdOrderByEntregueEmAsc(
            java.util.Collection<Long> cargaIds, Long empresaId, Long filialId);

    List<LogisticaComprovanteEntrega> findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByEntregueEmAsc(
            java.util.Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);

    List<LogisticaComprovanteEntrega> findByEmpresaIdAndFilialIdAndEntregueEmBetweenOrderByEntregueEmDesc(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);

    List<LogisticaComprovanteEntrega> findByAnonimizadoEmIsNullAndEntregueEmBefore(LocalDateTime cutoff);
}
