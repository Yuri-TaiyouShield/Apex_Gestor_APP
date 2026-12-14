package com.apexgestor.logistica.integracao;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaNotificacaoOutboxRepository
        extends JpaRepository<LogisticaNotificacaoOutbox, Long>, JpaSpecificationExecutor<LogisticaNotificacaoOutbox> {

    Optional<LogisticaNotificacaoOutbox> findByIdempotencyKeyAndEmpresaId(String idempotencyKey, Long empresaId);

    List<LogisticaNotificacaoOutbox> findTop50ByStatusInAndProximaTentativaEmLessThanEqualOrderByCriadoEmAsc(
            Collection<NotificacaoOutboxStatus> statuses, LocalDateTime now);

    List<LogisticaNotificacaoOutbox> findByEmpresaIdAndFilialIdAndReferenciaTipoAndReferenciaIdOrderByCriadoEmDesc(
            Long empresaId, Long filialId, String referenciaTipo, Long referenciaId);
}
