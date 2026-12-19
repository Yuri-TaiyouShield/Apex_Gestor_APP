package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.RegraTributariaFiscal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RegraTributariaFiscalRepository extends JpaRepository<RegraTributariaFiscal, Long> {

    List<RegraTributariaFiscal> findByEmpresaIdAndFilialIdAndAtivoTrueOrderByPrioridadeAscIdRegraTributariaAsc(
            Long empresaId, Long filialId);

    List<RegraTributariaFiscal> findByEmpresaIdAndFilialIdOrderByPrioridadeAscIdRegraTributariaAsc(
            Long empresaId, Long filialId);

    Optional<RegraTributariaFiscal> findByIdRegraTributariaAndEmpresaIdAndFilialId(
            Long idRegraTributaria, Long empresaId, Long filialId);
}
