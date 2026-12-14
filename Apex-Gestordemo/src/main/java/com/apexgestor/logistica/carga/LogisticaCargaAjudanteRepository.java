package com.apexgestor.logistica.carga;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaCargaAjudanteRepository extends JpaRepository<LogisticaCargaAjudante, Long> {

    List<LogisticaCargaAjudante> findByCargaIdAndEmpresaIdAndFilialIdOrderByIdLogisticaCargaAjudanteAsc(
            Long cargaId, Long empresaId, Long filialId);

    List<LogisticaCargaAjudante> findByCargaIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaCargaAjudanteAsc(
            Collection<Long> cargaIds, Long empresaId, Long filialId);

    void deleteByCargaIdAndEmpresaIdAndFilialId(Long cargaId, Long empresaId, Long filialId);
}
