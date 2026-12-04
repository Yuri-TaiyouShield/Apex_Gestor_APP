package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.NotaFiscalInutilizacao;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NotaFiscalInutilizacaoRepository extends JpaRepository<NotaFiscalInutilizacao, Long> {

    List<NotaFiscalInutilizacao> findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(Long empresaId, Long filialId);

    List<NotaFiscalInutilizacao> findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmAsc(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);
}
