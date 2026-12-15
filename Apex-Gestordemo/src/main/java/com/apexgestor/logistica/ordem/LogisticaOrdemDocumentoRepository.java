package com.apexgestor.logistica.ordem;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaOrdemDocumentoRepository extends JpaRepository<LogisticaOrdemDocumento, Long> {

    List<LogisticaOrdemDocumento> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaOrdemDocumento> findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaOrdemDocumentoAsc(
            Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);

    Optional<LogisticaOrdemDocumento> findByIdLogisticaOrdemDocumentoAndOrdemEntregaIdAndEmpresaIdAndFilialId(
            Long id, Long ordemEntregaId, Long empresaId, Long filialId);

    boolean existsByOrdemEntregaIdAndTipoDocumentoAndReferenciaIdAndEmpresaIdAndFilialId(
            Long ordemEntregaId, TipoDocumentoOrdem tipoDocumento, Long referenciaId, Long empresaId, Long filialId);
}
