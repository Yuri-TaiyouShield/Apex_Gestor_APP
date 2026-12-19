package com.apexgestor.comercial.orcamento;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface OrcamentoComercialRepository
        extends JpaRepository<OrcamentoComercial, Long>, JpaSpecificationExecutor<OrcamentoComercial> {

    Optional<OrcamentoComercial> findByIdOrcamentoComercialAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<OrcamentoComercial> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    Page<OrcamentoComercial> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<OrcamentoComercial> findByEmpresaIdAndFilialIdAndStatus(
            Long empresaId, Long filialId, OrcamentoStatus status, Pageable pageable);
}
