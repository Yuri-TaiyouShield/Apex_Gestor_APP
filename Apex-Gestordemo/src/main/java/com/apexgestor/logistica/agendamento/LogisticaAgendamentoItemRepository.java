package com.apexgestor.logistica.agendamento;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaAgendamentoItemRepository extends JpaRepository<LogisticaAgendamentoItem, Long> {

    List<LogisticaAgendamentoItem> findByAgendamentoIdAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
            Long agendamentoId, Long empresaId, Long filialId);

    List<LogisticaAgendamentoItem> findByAgendamentoIdInAndEmpresaIdAndFilialIdOrderByIdLogisticaAgendamentoItemAsc(
            Collection<Long> agendamentoIds, Long empresaId, Long filialId);

    List<LogisticaAgendamentoItem> findByVendaIdAndEmpresaIdAndFilialId(
            Long vendaId, Long empresaId, Long filialId);

    List<LogisticaAgendamentoItem> findByVendaIdInAndEmpresaIdAndFilialId(
            Collection<Long> vendaIds, Long empresaId, Long filialId);
}
