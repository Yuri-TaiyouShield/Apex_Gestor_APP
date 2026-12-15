package com.apexgestor.logistica.transporte;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaQuestionarioQualidadeRepository extends JpaRepository<LogisticaQuestionarioQualidade, Long> {

    List<LogisticaQuestionarioQualidade> findByOrdemEntregaIdAndEmpresaIdAndFilialIdOrderByRespondidoEmDesc(
            Long ordemEntregaId, Long empresaId, Long filialId);

    List<LogisticaQuestionarioQualidade> findByOrdemEntregaIdInAndEmpresaIdAndFilialIdOrderByRespondidoEmDesc(
            Collection<Long> ordemEntregaIds, Long empresaId, Long filialId);

    List<LogisticaQuestionarioQualidade> findByComprovanteIdAndEmpresaIdAndFilialIdOrderByRespondidoEmDesc(
            Long comprovanteId, Long empresaId, Long filialId);
}
