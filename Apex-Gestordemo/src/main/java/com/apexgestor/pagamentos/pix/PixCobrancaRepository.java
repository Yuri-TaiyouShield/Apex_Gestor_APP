package com.apexgestor.pagamentos.pix;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PixCobrancaRepository extends JpaRepository<PixCobranca, Long> {

    Optional<PixCobranca> findByIdPixCobrancaAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<PixCobranca> findByTxidAndEmpresaIdAndFilialId(String txid, Long empresaId, Long filialId);

    Optional<PixCobranca> findByTxid(String txid);

    Optional<PixCobranca> findByIdempotencyKeyAndEmpresaIdAndFilialId(String idempotencyKey, Long empresaId, Long filialId);

    Optional<PixCobranca> findByWebhookIdempotencyKeyAndEmpresaIdAndFilialId(
            String webhookIdempotencyKey, Long empresaId, Long filialId);

    Page<PixCobranca> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<PixCobranca> findByEmpresaIdAndFilialIdAndStatus(Long empresaId, Long filialId, PixStatus status, Pageable pageable);

    List<PixCobranca> findByEmpresaIdAndFilialIdAndCriadoEmBetween(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);
}
