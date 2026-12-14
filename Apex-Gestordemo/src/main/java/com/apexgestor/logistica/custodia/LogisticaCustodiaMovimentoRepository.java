package com.apexgestor.logistica.custodia;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaCustodiaMovimentoRepository extends JpaRepository<LogisticaCustodiaMovimento, Long> {

    Optional<LogisticaCustodiaMovimento> findByEmpresaIdAndIdempotencyKey(Long empresaId, String idempotencyKey);

    List<LogisticaCustodiaMovimento> findByVendaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Long vendaId, Long empresaId, Long filialId);

    List<LogisticaCustodiaMovimento> findByVendaIdAndProdutoIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Long vendaId, Long produtoId, Long empresaId, Long filialId);

    List<LogisticaCustodiaMovimento> findByVendaIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            java.util.Collection<Long> vendaIds, Long empresaId, Long filialId);

    List<LogisticaCustodiaMovimento> findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);
}
