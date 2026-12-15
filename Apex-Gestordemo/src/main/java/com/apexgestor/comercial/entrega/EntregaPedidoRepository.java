package com.apexgestor.comercial.entrega;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface EntregaPedidoRepository
        extends JpaRepository<EntregaPedido, Long>, JpaSpecificationExecutor<EntregaPedido> {

    Optional<EntregaPedido> findByIdEntregaPedidoAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EntregaPedido> findLockedByIdEntregaPedidoAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<EntregaPedido> findByCodigoRastreioAndEmpresaIdAndFilialId(
            String codigoRastreio, Long empresaId, Long filialId);

    Optional<EntregaPedido> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    List<EntregaPedido> findByVendaIdAndEmpresaIdAndFilialIdAndStatusNot(
            Long vendaId, Long empresaId, Long filialId, EntregaStatus status);

    List<EntregaPedido> findByVendaIdInAndEmpresaIdAndFilialIdAndStatusNot(
            Collection<Long> vendaIds, Long empresaId, Long filialId, EntregaStatus status);

    Page<EntregaPedido> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<EntregaPedido> findByEmpresaIdAndFilialIdAndStatus(
            Long empresaId, Long filialId, EntregaStatus status, Pageable pageable);
}

