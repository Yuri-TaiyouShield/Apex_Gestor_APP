package com.apexgestor.comercial.comissao;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ComissaoApuracaoRepository extends JpaRepository<ComissaoApuracao, Long> {

    Optional<ComissaoApuracao> findByIdComissaoApuracaoAndEmpresaIdAndFilialId(Long id, Long empresaId, Long filialId);

    Optional<ComissaoApuracao> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    List<ComissaoApuracao> findByEmpresaIdAndFilialIdAndVendaId(Long empresaId, Long filialId, Long vendaId);

    List<ComissaoApuracao> findByEmpresaIdAndFilialIdAndVendedorUsuarioIdAndCompetenciaAnoMes(
            Long empresaId, Long filialId, Long vendedorUsuarioId, String competenciaAnoMes);

    List<ComissaoApuracao> findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(
            Long empresaId, Long filialId, String competenciaAnoMes);

    Page<ComissaoApuracao> findByEmpresaIdAndFilialId(Long empresaId, Long filialId, Pageable pageable);

    Page<ComissaoApuracao> findByEmpresaIdAndFilialIdAndCompetenciaAnoMes(
            Long empresaId, Long filialId, String competenciaAnoMes, Pageable pageable);
}
