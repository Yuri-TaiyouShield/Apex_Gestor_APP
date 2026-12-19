package Repository;

import Model.OrcamentoVersao;
import Model.StatusVersaoOrcamento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface OrcamentoVersaoRepository extends JpaRepository<OrcamentoVersao, Long> {

    List<OrcamentoVersao> findByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
            Long orcamentoId, Long empresaId);

    List<OrcamentoVersao> findByOrcamentoIdAndEmpresaIdAndFilialIdOrderByNumeroVersaoDesc(
            Long orcamentoId, Long empresaId, Long filialId);

    Optional<OrcamentoVersao> findByIdOrcamentoVersaoAndOrcamentoIdAndEmpresaId(
            Long idOrcamentoVersao, Long orcamentoId, Long empresaId);

    Optional<OrcamentoVersao> findByIdOrcamentoVersaoAndEmpresaId(Long idOrcamentoVersao, Long empresaId);

    Optional<OrcamentoVersao> findTopByOrcamentoIdAndEmpresaIdOrderByNumeroVersaoDesc(
            Long orcamentoId, Long empresaId);

    Optional<OrcamentoVersao> findTopByOrcamentoIdAndEmpresaIdAndStatusOrderByNumeroVersaoDesc(
            Long orcamentoId, Long empresaId, StatusVersaoOrcamento status);

    List<OrcamentoVersao> findByOrcamentoIdAndEmpresaIdAndStatus(
            Long orcamentoId, Long empresaId, StatusVersaoOrcamento status);

    List<OrcamentoVersao> findByEmpresaIdOrderByOrcamentoIdAscNumeroVersaoDesc(Long empresaId);
}
