package com.apexgestor.logistica.cadastro;

import Model.ModalidadeEntrega;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaJanelaAtendimentoRepository
        extends JpaRepository<LogisticaJanelaAtendimento, Long>, JpaSpecificationExecutor<LogisticaJanelaAtendimento> {

    Optional<LogisticaJanelaAtendimento> findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<LogisticaJanelaAtendimento> findLockedByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    boolean existsByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);

    List<LogisticaJanelaAtendimento> findByEmpresaIdAndFilialIdAndAtivoTrueOrderByHoraInicioAsc(
            Long empresaId, Long filialId);

    List<LogisticaJanelaAtendimento> findByEmpresaIdAndFilialIdAndModalidadeAndAtivoTrueOrderByHoraInicioAsc(
            Long empresaId, Long filialId, ModalidadeEntrega modalidade);

    List<LogisticaJanelaAtendimento> findByIdLogisticaJanelaAtendimentoInAndEmpresaIdAndFilialId(
            java.util.Collection<Long> ids, Long empresaId, Long filialId);
}
