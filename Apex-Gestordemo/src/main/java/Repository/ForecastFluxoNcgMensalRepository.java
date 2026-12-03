package Repository;

import Model.ForecastFluxoNcgMensal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA derivado para projecoes mensais de caixa e evolucao de capital de giro.
 */
@Repository
public interface ForecastFluxoNcgMensalRepository extends JpaRepository<ForecastFluxoNcgMensal, Long> {

    List<ForecastFluxoNcgMensal> findByForecastVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAsc(
            Long forecastVersaoId, Long empresaId);
}
