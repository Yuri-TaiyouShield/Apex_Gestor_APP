package com.apexgestor.logistica.transporte;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaComprovanteItemRepository extends JpaRepository<LogisticaComprovanteItem, Long> {

    List<LogisticaComprovanteItem> findByComprovanteIdAndEmpresaIdAndFilialIdOrderByIdLogisticaComprovanteItemAsc(
            Long comprovanteId, Long empresaId, Long filialId);

    List<LogisticaComprovanteItem> findByComprovanteIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaComprovanteItemAsc(
            Collection<Long> comprovanteIds, Long empresaId, Long filialId);
}
