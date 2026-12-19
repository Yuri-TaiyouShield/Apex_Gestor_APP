package com.apexgestor.pdvsync;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PdvSyncOperacaoRepository extends JpaRepository<PdvSyncOperacao, Long> {

    Optional<PdvSyncOperacao> findByEmpresaIdAndIdempotencyKey(Long empresaId, String idempotencyKey);

    Optional<PdvSyncOperacao> findByIdAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    List<PdvSyncOperacao> findByEmpresaIdAndFilialIdOrderByCriadoEmDesc(Long empresaId, Long filialId);

    List<PdvSyncOperacao> findByEmpresaIdAndFilialIdAndStatusOrderByCriadoEmDesc(
            Long empresaId, Long filialId, PdvSyncOperationStatus status);

    List<PdvSyncOperacao> findByEmpresaIdAndFilialIdAndTerminalCodigoOrderByCriadoEmDesc(
            Long empresaId, Long filialId, String terminalCodigo);
}
