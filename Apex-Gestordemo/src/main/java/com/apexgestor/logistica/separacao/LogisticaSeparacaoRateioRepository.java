package com.apexgestor.logistica.separacao;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaSeparacaoRateioRepository extends JpaRepository<LogisticaSeparacaoRateio, Long> {

    List<LogisticaSeparacaoRateio> findBySeparacaoItemIdAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
            Long separacaoItemId, Long empresaId, Long filialId);

    List<LogisticaSeparacaoRateio> findBySeparacaoItemIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaSeparacaoRateioAsc(
            Collection<Long> separacaoItemIds, Long empresaId, Long filialId);

    List<LogisticaSeparacaoRateio> findByAgendamentoIdInAndEmpresaIdAndFilialId(
            Collection<Long> agendamentoIds, Long empresaId, Long filialId);

    List<LogisticaSeparacaoRateio> findByVendaIdInAndEmpresaIdAndFilialId(
            Collection<Long> vendaIds, Long empresaId, Long filialId);
}
