package Repository;

import Model.ForecastLinhaDreMensal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA derivado para linhas mensais projetadas da DRE gerencial de 17 linhas.
 */
@Repository
public interface ForecastLinhaDreMensalRepository extends JpaRepository<ForecastLinhaDreMensal, Long> {

    List<ForecastLinhaDreMensal> findByForecastVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscNumeroLinhaAsc(
            Long forecastVersaoId, Long empresaId);

    List<ForecastLinhaDreMensal> findByForecastVersaoIdAndEmpresaIdAndNumeroLinhaOrderByCompetenciaAnoMesAsc(
            Long forecastVersaoId, Long empresaId, Integer numeroLinha);
}
