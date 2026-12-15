package com.apexgestor.comercial.entrega;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EntregaOcorrenciaRepository extends JpaRepository<EntregaOcorrencia, Long> {

    List<EntregaOcorrencia> findByEntregaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAsc(
            Long entregaId, Long empresaId, Long filialId);

    List<EntregaOcorrencia> findByEntregaIdInAndEmpresaIdAndFilialIdOrderByOcorridoEmAsc(
            Collection<Long> entregaIds, Long empresaId, Long filialId);

    Optional<EntregaOcorrencia> findByEntregaIdAndEmpresaIdAndFilialIdAndIdempotencyKey(
            Long entregaId, Long empresaId, Long filialId, String idempotencyKey);
}
