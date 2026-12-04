package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.NotaFiscalEvento;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NotaFiscalEventoRepository extends JpaRepository<NotaFiscalEvento, Long> {

    List<NotaFiscalEvento> findByNotaFiscalSaidaIdNfSaidaAndEmpresaIdAndFilialIdOrderBySequenciaEventoAsc(
            Long nfSaidaId, Long empresaId, Long filialId);

    Optional<NotaFiscalEvento> findFirstByNotaFiscalSaidaIdNfSaidaAndTipoEventoOrderBySequenciaEventoDesc(
            Long nfSaidaId, String tipoEvento);

    List<NotaFiscalEvento> findByEmpresaIdAndFilialIdAndCriadoEmBetweenOrderByCriadoEmAsc(
            Long empresaId, Long filialId, LocalDateTime inicio, LocalDateTime fim);
}
