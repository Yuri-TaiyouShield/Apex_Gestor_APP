package com.apexgestor.logistica.carga;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaCarregamentoRegistroRepository extends JpaRepository<LogisticaCarregamentoRegistro, Long> {

    List<LogisticaCarregamentoRegistro> findByCargaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAscIdLogisticaCarregamentoRegistroAsc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaCarregamentoRegistro> findByCargaIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAscIdLogisticaCarregamentoRegistroAsc(
            Collection<Long> cargaIds, Long empresaId, Long filialId);

    Optional<LogisticaCarregamentoRegistro> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);
}
