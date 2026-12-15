package com.apexgestor.pdvsync;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PdvSyncAuditRepository extends JpaRepository<PdvSyncAudit, Long> {

    List<PdvSyncAudit> findByOperacaoIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            Long operacaoId, Long empresaId, Long filialId);
}
