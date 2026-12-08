package Repository;

import Model.OrcamentoEmpresarial;
import Model.TipoPeriodicidadeOrcamento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface OrcamentoEmpresarialRepository
        extends JpaRepository<OrcamentoEmpresarial, Long>, JpaSpecificationExecutor<OrcamentoEmpresarial> {

    List<OrcamentoEmpresarial> findByEmpresaIdAndFilialIdOrderByAnoReferenciaDescMesInicioDescIdOrcamentoDesc(
            Long empresaId, Long filialId);

    List<OrcamentoEmpresarial> findByEmpresaIdAndFilialIdAndAnoReferenciaOrderByMesInicioAscIdOrcamentoDesc(
            Long empresaId, Long filialId, Integer anoReferencia);

    List<OrcamentoEmpresarial> findByEmpresaIdOrderByAnoReferenciaDescMesInicioDescIdOrcamentoDesc(Long empresaId);

    Optional<OrcamentoEmpresarial> findByIdOrcamentoAndEmpresaId(Long idOrcamento, Long empresaId);

    Optional<OrcamentoEmpresarial> findByIdOrcamentoAndEmpresaIdAndFilialId(
            Long idOrcamento, Long empresaId, Long filialId);

    Optional<OrcamentoEmpresarial> findByCodigoAndEmpresaIdAndFilialId(
            String codigo, Long empresaId, Long filialId);

    Optional<OrcamentoEmpresarial> findByIdempotencyKeyAndEmpresaIdAndFilialId(
            String idempotencyKey, Long empresaId, Long filialId);

    boolean existsByCodigoAndEmpresaIdAndFilialId(String codigo, Long empresaId, Long filialId);

    List<OrcamentoEmpresarial> findByEmpresaIdAndAnoReferenciaAndPeriodicidadeAndAtivoTrueOrderByIdOrcamentoDesc(
            Long empresaId, Integer anoReferencia, TipoPeriodicidadeOrcamento periodicidade);
}
