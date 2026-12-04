package com.apexgestor.fiscal.repository;

import com.apexgestor.fiscal.model.NotaFiscalContingenciaOutbox;
import com.apexgestor.fiscal.model.StatusContingenciaOutbox;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NotaFiscalContingenciaOutboxRepository extends JpaRepository<NotaFiscalContingenciaOutbox, Long> {

    Optional<NotaFiscalContingenciaOutbox> findByNotaFiscalSaidaIdNfSaida(Long nfSaidaId);

    List<NotaFiscalContingenciaOutbox> findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(Long empresaId, Long filialId);

    List<NotaFiscalContingenciaOutbox> findByStatusInAndProximaTentativaEmLessThanEqualOrderByPrazoLegalAteAsc(
            List<StatusContingenciaOutbox> statuses, LocalDateTime now);

    List<NotaFiscalContingenciaOutbox> findByEmpresaIdAndFilialIdAndStatusInOrderByPrazoLegalAteAsc(
            Long empresaId, Long filialId, List<StatusContingenciaOutbox> statuses);
}
