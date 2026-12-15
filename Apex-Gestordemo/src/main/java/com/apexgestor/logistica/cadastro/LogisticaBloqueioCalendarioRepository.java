package com.apexgestor.logistica.cadastro;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaBloqueioCalendarioRepository
        extends JpaRepository<LogisticaBloqueioCalendario, Long>, JpaSpecificationExecutor<LogisticaBloqueioCalendario> {

    Optional<LogisticaBloqueioCalendario> findByIdLogisticaBloqueioCalendarioAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaBloqueioCalendario> findByEmpresaIdAndFilialIdAndDataBloqueioAndAtivoTrue(
            Long empresaId, Long filialId, LocalDate dataBloqueio);

    List<LogisticaBloqueioCalendario> findByEmpresaIdAndFilialIdAndDataBloqueioBetweenAndAtivoTrue(
            Long empresaId, Long filialId, LocalDate inicio, LocalDate fim);
}
