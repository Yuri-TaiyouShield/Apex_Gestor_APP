package com.apexgestor.logistica.separacao;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaDivergenciaSeparacaoRepository extends JpaRepository<LogisticaDivergenciaSeparacao, Long> {

    Optional<LogisticaDivergenciaSeparacao> findByIdLogisticaDivergenciaSeparacaoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaDivergenciaSeparacao> findLockedByIdLogisticaDivergenciaSeparacaoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaDivergenciaSeparacao> findByLoteIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Long loteId, Long empresaId, Long filialId);

    List<LogisticaDivergenciaSeparacao> findByLoteIdInAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Collection<Long> loteIds, Long empresaId, Long filialId);

    List<LogisticaDivergenciaSeparacao> findByLoteIdAndEmpresaIdAndFilialIdAndStatusResolucao(
            Long loteId, Long empresaId, Long filialId, DivergenciaResolucaoStatus statusResolucao);

    List<LogisticaDivergenciaSeparacao> findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmDesc(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);
}
