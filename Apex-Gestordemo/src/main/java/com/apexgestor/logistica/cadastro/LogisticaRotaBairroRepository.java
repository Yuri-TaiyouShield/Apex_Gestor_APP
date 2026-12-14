package com.apexgestor.logistica.cadastro;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaRotaBairroRepository extends JpaRepository<LogisticaRotaBairro, Long> {

    List<LogisticaRotaBairro> findByRotaIdAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(
            Long rotaId, Long empresaId, Long filialId);

    List<LogisticaRotaBairro> findByRotaIdInAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(
            Collection<Long> rotaIds, Long empresaId, Long filialId);

    void deleteByRotaIdAndEmpresaIdAndFilialId(Long rotaId, Long empresaId, Long filialId);
}
