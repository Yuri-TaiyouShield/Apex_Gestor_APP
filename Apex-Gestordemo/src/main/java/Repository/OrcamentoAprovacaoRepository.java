package Repository;

import Model.OrcamentoAprovacao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OrcamentoAprovacaoRepository extends JpaRepository<OrcamentoAprovacao, Long> {

    List<OrcamentoAprovacao> findByOrcamentoIdAndEmpresaIdOrderByCriadoEmDescIdOrcamentoAprovacaoDesc(
            Long orcamentoId, Long empresaId);

    List<OrcamentoAprovacao> findByOrcamentoVersaoIdAndEmpresaIdOrderByCriadoEmDescIdOrcamentoAprovacaoDesc(
            Long orcamentoVersaoId, Long empresaId);

    Optional<OrcamentoAprovacao> findFirstByOrcamentoVersaoIdAndEmpresaIdAndIdempotencyKeyOrderByIdOrcamentoAprovacaoDesc(
            Long orcamentoVersaoId, Long empresaId, String idempotencyKey);
}
