package Repository;

import Model.ForecastVersao;
import Model.StatusVersaoForecast;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA derivado para versoes e cenarios de forecast financeiro.
 */
@Repository
public interface ForecastVersaoRepository extends JpaRepository<ForecastVersao, Long> {

    List<ForecastVersao> findByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
            Long forecastPlanejamentoId, Long empresaId);

    Optional<ForecastVersao> findByIdForecastVersaoAndForecastPlanejamentoIdAndEmpresaId(
            Long idForecastVersao, Long forecastPlanejamentoId, Long empresaId);

    Optional<ForecastVersao> findTopByForecastPlanejamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
            Long forecastPlanejamentoId, Long empresaId);

    Optional<ForecastVersao> findTopByForecastPlanejamentoIdAndEmpresaIdAndStatusOrderByNumeroVersaoDesc(
            Long forecastPlanejamentoId, Long empresaId, StatusVersaoForecast status);

    Optional<ForecastVersao> findByEmpresaIdAndForecastPlanejamentoIdAndIdempotencyKey(
            Long empresaId, Long forecastPlanejamentoId, String idempotencyKey);

    Optional<ForecastVersao> findByEmpresaIdAndForecastPlanejamentoIdAndPublicacaoIdempotencyKey(
            Long empresaId, Long forecastPlanejamentoId, String publicacaoIdempotencyKey);

    List<ForecastVersao> findByEmpresaIdAndStatusOrderByGeradoEmDesc(
            Long empresaId, StatusVersaoForecast status);
}
