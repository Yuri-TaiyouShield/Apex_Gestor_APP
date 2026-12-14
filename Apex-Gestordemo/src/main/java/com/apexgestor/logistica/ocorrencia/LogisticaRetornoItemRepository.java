package com.apexgestor.logistica.ocorrencia;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaRetornoItemRepository extends JpaRepository<LogisticaRetornoItem, Long> {

    List<LogisticaRetornoItem> findByRetornoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(
            Long retornoId, Long empresaId, Long filialId);

    List<LogisticaRetornoItem> findByRetornoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaRetornoItemAsc(
            Collection<Long> retornoIds, Long empresaId, Long filialId);
}
