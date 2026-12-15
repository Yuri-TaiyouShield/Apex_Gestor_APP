package com.apexgestor.comercial.crediario;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrediarioContratoRepository extends JpaRepository<CrediarioContrato, Long> {

    Optional<CrediarioContrato> findByIdCrediarioContratoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    Optional<CrediarioContrato> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    Page<CrediarioContrato> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<CrediarioContrato> findByEmpresaIdAndFilialIdAndClienteId(
            Long empresaId, Long filialId, Long clienteId, Pageable pageable);

    Page<CrediarioContrato> findByEmpresaIdAndFilialIdAndStatus(
            Long empresaId, Long filialId, CrediarioContratoStatus status, Pageable pageable);
}
