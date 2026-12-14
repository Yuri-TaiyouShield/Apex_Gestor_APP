package com.apexgestor.logistica.transporte;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface LogisticaEvidenciaArquivoRepository extends JpaRepository<LogisticaEvidenciaArquivo, Long> {

    Optional<LogisticaEvidenciaArquivo> findByIdLogisticaEvidenciaArquivoAndEmpresaIdAndFilialId(
            Long id, Long empresaId, Long filialId);

    List<LogisticaEvidenciaArquivo> findByReferenciaTipoAndReferenciaIdAndEmpresaIdAndFilialIdOrderByCriadoEmAsc(
            String referenciaTipo, Long referenciaId, Long empresaId, Long filialId);

    List<LogisticaEvidenciaArquivo> findByExpurgadoEmIsNullAndRetencaoAteBefore(LocalDateTime cutoff);
}
