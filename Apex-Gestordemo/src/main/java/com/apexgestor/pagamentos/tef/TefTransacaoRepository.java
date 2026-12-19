package com.apexgestor.pagamentos.tef;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TefTransacaoRepository extends JpaRepository<TefTransacao, Long> {

    Optional<TefTransacao> findByIdTefTransacaoAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<TefTransacao> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    Page<TefTransacao> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<TefTransacao> findByEmpresaIdAndFilialIdAndStatus(
            Long empresaId, Long filialId, TefStatus status, Pageable pageable);

    List<TefTransacao> findByEmpresaIdAndFilialIdAndPendenciaComunicacaoTrue(Long empresaId, Long filialId);

    List<TefTransacao> findByEmpresaIdAndFilialIdAndIniciadoEmBetween(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);
}
