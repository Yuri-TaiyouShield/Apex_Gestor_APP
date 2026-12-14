package com.apexgestor.logistica.cadastro;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaRegiaoEntregaRepository
        extends JpaRepository<LogisticaRegiaoEntrega, Long>, JpaSpecificationExecutor<LogisticaRegiaoEntrega> {

    Optional<LogisticaRegiaoEntrega> findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    boolean existsByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);

    List<LogisticaRegiaoEntrega> findByEmpresaIdAndFilialIdAndAtivoTrueOrderByNomeAsc(Long empresaId, Long filialId);

    List<LogisticaRegiaoEntrega> findByIdLogisticaRegiaoEntregaInAndEmpresaIdAndFilialId(
            java.util.Collection<Long> ids, Long empresaId, Long filialId);
}
