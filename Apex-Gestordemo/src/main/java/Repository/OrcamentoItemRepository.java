package Repository;

import Model.OrcamentoItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OrcamentoItemRepository extends JpaRepository<OrcamentoItem, Long> {

    List<OrcamentoItem> findByOrcamentoVersaoIdAndEmpresaIdOrderByCompetenciaAnoMesAscPlanoContaIdAscIdOrcamentoItemAsc(
            Long orcamentoVersaoId, Long empresaId);

    List<OrcamentoItem> findByOrcamentoVersaoIdAndEmpresaIdAndCompetenciaAnoMesOrderByPlanoContaIdAscIdOrcamentoItemAsc(
            Long orcamentoVersaoId, Long empresaId, String competenciaAnoMes);

    List<OrcamentoItem> findByOrcamentoVersaoIdInAndEmpresaId(
            List<Long> orcamentoVersaoIds, Long empresaId);

    void deleteByOrcamentoVersaoIdAndEmpresaId(Long orcamentoVersaoId, Long empresaId);
}
