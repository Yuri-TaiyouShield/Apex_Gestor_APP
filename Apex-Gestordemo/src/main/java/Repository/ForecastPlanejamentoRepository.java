package Repository;

import Model.ForecastPlanejamento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA derivado para cabecalhos de planejamento de forecast multi-tenant.
 */
@Repository
public interface ForecastPlanejamentoRepository
        extends JpaRepository<ForecastPlanejamento, Long>, JpaSpecificationExecutor<ForecastPlanejamento> {

    Optional<ForecastPlanejamento> findByIdForecastPlanejamentoAndEmpresaId(
            Long idForecastPlanejamento, Long empresaId);

    Optional<ForecastPlanejamento> findByEmpresaIdAndFilialIdAndIdempotencyKey(
            Long empresaId, Long filialId, String idempotencyKey);

    Optional<ForecastPlanejamento> findByEmpresaIdAndFilialIdAndCodigo(
            Long empresaId, Long filialId, String codigo);

    boolean existsByEmpresaIdAndFilialIdAndCodigo(Long empresaId, Long filialId, String codigo);

    List<ForecastPlanejamento> findByEmpresaIdOrderByAnoReferenciaDescCriadoEmDesc(Long empresaId);

    List<ForecastPlanejamento> findByEmpresaIdAndFilialIdOrderByAnoReferenciaDescCriadoEmDesc(
            Long empresaId, Long filialId);

    List<ForecastPlanejamento> findByEmpresaIdAndAnoReferenciaOrderByCriadoEmDesc(
            Long empresaId, Integer anoReferencia);
}
