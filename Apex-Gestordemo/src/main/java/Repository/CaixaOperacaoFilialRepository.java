package Repository;

import Model.CaixaOperacaoFilial;
import Model.CaixaOperacaoStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

@Repository
public interface CaixaOperacaoFilialRepository extends JpaRepository<CaixaOperacaoFilial, Long> {

    Optional<CaixaOperacaoFilial> findTopByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
            Long empresaId, Long filialId, CaixaOperacaoStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CaixaOperacaoFilial> findFirstByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
            Long empresaId, Long filialId, CaixaOperacaoStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CaixaOperacaoFilial> findByIdCaixaOperacaoAndEmpresaIdAndFilialId(
            Long idCaixaOperacao, Long empresaId, Long filialId);

    Optional<CaixaOperacaoFilial> findTopByIdCaixaOperacaoAndEmpresaIdAndFilialId(
            Long idCaixaOperacao, Long empresaId, Long filialId);

    List<CaixaOperacaoFilial> findTop20ByEmpresaIdAndFilialIdOrderByAbertoEmDesc(Long empresaId, Long filialId);
}
