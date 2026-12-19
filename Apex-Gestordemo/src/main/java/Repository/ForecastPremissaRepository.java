package Repository;

import Model.ForecastPremissa;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA derivado para premissas e drivers auditaveis do forecast.
 */
@Repository
public interface ForecastPremissaRepository extends JpaRepository<ForecastPremissa, Long> {

    List<ForecastPremissa> findByForecastVersaoIdAndEmpresaIdOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
            Long forecastVersaoId, Long empresaId);

    List<ForecastPremissa> findByForecastVersaoIdAndEmpresaIdAndAtivoTrueOrderByOrdemAplicacaoAscIdForecastPremissaAsc(
            Long forecastVersaoId, Long empresaId);
}
