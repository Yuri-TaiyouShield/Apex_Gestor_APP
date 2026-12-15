package com.apexgestor.logistica.transporte;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaHistoricoEventoRepository extends JpaRepository<LogisticaHistoricoEvento, Long> {

    List<LogisticaHistoricoEvento> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAscIdLogisticaHistoricoEventoAsc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaHistoricoEvento> findByCargaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAscIdLogisticaHistoricoEventoAsc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaHistoricoEvento> findByVendaIdAndEmpresaIdAndFilialIdOrderByOcorridoEmAscIdLogisticaHistoricoEventoAsc(
            Long vendaId, Long empresaId, Long filialId);

    Optional<LogisticaHistoricoEvento> findByEmpresaIdAndFilialIdAndClientEventIdAndEtapa(
            Long empresaId, Long filialId, String clientEventId, EtapaHistoricoLogistico etapa);
}
